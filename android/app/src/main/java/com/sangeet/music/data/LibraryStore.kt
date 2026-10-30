package com.sangeet.music.data

import android.content.Context
import android.content.SharedPreferences
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.model.Song
import com.sangeet.music.model.songFromJson
import com.sangeet.music.model.toJsonObject
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.recommendation.RecommendationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Album(
    val id: String,
    val name: String,
    val songIds: List<String>,
    val createdAt: Long,
    val coverSongId: String?
)

/**
 * Manual album collections stored on device. Album songs are kept as full Song
 * snapshots so a collection still resolves after the app restarts; the
 * favorites, downloads and history feeds remain independent sources.
 */
object LibraryStore {

    const val LIKED_ALBUM_ID = "__liked__"
    const val MAX_NAME_LENGTH = 40

    private const val PREFS_NAME = "sangeet_library"
    private const val KEY_ALBUMS = "albums_v1"
    private const val KEY_ALBUMS_BACKUP = "albums_v1_backup"
    private const val KEY_SONGS = "songs_v1"
    private const val KEY_SONGS_BACKUP = "songs_v1_backup"
    private const val KEY_ADDED = "added_songs_v1"
    private const val KEY_ADDED_BACKUP = "added_songs_v1_backup"
    private const val KEY_SEEDED = "catalog_seeded_v1"
    private const val MAX_ADDED = 500

    private var prefs: SharedPreferences? = null

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums.asStateFlow()

    private val _addedSongIds = MutableStateFlow<List<String>>(emptyList())
    val addedSongIds: StateFlow<List<String>> = _addedSongIds.asStateFlow()

    private val _catalog = MutableStateFlow<Map<String, Song>>(emptyMap())
    val catalog: StateFlow<Map<String, Song>> = _catalog.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = store
        _catalog.value = readCatalog(store)
        _albums.value = readAlbums(store)
        _addedSongIds.value = readAddedSongs(store)
        if (!store.getBoolean(KEY_SEEDED, false)) {
            seedCatalog(store)
        }
    }

    fun isLikedAlbum(albumId: String): Boolean = albumId == LIKED_ALBUM_ID

    fun albumById(albumId: String): Album? = _albums.value.firstOrNull { it.id == albumId }

    fun songsFor(album: Album): List<Song> = resolveAlbumSongs(album, _catalog.value)

    /** Pure resolver so missing upstream ids are skipped, never crash a list. */
    fun resolveAlbumSongs(album: Album, catalog: Map<String, Song>): List<Song> =
        album.songIds.mapNotNull { catalog[it] }

    /** Every song the user has placed in a manual album, de-duplicated. */
    fun manualAlbumSongs(): List<Song> =
        _albums.value.flatMap { songsFor(it) }.distinctBy { it.id }

    fun isInLibrary(songId: String): Boolean = _addedSongIds.value.contains(songId)

    /** Songs the listener added to their own library, most recent first. */
    fun addedSongs(): List<Song> = _addedSongIds.value.mapNotNull { _catalog.value[it] }

    /** Keeps songs in Library › Songs. Returns how many were actually new. */
    fun addToLibrary(songs: List<Song>): Int {
        val additions = songs
            .filter { it.id.isNotBlank() && !isInLibrary(it.id) }
            .distinctBy { it.id }
        if (additions.isEmpty()) return 0
        _catalog.value = _catalog.value + additions.associateBy { it.id }
        _addedSongIds.value = (additions.map { it.id } + _addedSongIds.value)
            .distinct()
            .take(MAX_ADDED)
        persistCatalog()
        persistAdded()
        return additions.size
    }

    fun removeFromLibrary(songId: String) {
        if (songId !in _addedSongIds.value) return
        _addedSongIds.value = _addedSongIds.value - songId
        persistAdded()
    }

    /** Returns true when the song ended up inside the library. */
    fun toggleLibrary(song: Song): Boolean {
        if (isInLibrary(song.id)) {
            removeFromLibrary(song.id)
            return false
        }
        return addToLibrary(listOf(song)) > 0
    }

    fun createAlbum(name: String): Album? {
        val trimmed = name.trim().take(MAX_NAME_LENGTH)
        if (trimmed.isEmpty()) return null
        val album = Album(
            id = "album_" + UUID.randomUUID().toString(),
            name = trimmed,
            songIds = emptyList(),
            createdAt = System.currentTimeMillis(),
            coverSongId = null
        )
        _albums.value = _albums.value + album
        persistAlbums()
        return album
    }

    fun renameAlbum(albumId: String, name: String): Boolean {
        val trimmed = name.trim().take(MAX_NAME_LENGTH)
        if (trimmed.isEmpty() || isLikedAlbum(albumId)) return false
        var changed = false
        _albums.value = _albums.value.map { album ->
            if (album.id == albumId && album.name != trimmed) {
                changed = true
                album.copy(name = trimmed)
            } else {
                album
            }
        }
        if (changed) persistAlbums()
        return changed
    }

    fun deleteAlbum(albumId: String): Boolean {
        if (isLikedAlbum(albumId)) return false
        val next = _albums.value.filterNot { it.id == albumId }
        if (next.size == _albums.value.size) return false
        _albums.value = next
        persistAlbums()
        return true
    }

    /** Adds songs to a manual album. Returns how many were actually new. */
    fun addSongs(albumId: String, songs: List<Song>): Int {
        if (isLikedAlbum(albumId) || songs.isEmpty()) return 0
        val album = albumById(albumId) ?: return 0
        val known = album.songIds.toMutableSet()
        val additions = songs.filter { it.id.isNotBlank() && known.add(it.id) }
        if (additions.isEmpty()) return 0

        _catalog.value = _catalog.value + additions.associateBy { it.id }
        val updated = album.copy(
            songIds = album.songIds + additions.map { it.id },
            coverSongId = album.coverSongId ?: additions.first().id
        )
        _albums.value = _albums.value.map { if (it.id == albumId) updated else it }
        persistCatalog()
        persistAlbums()
        return additions.size
    }

    fun removeSong(albumId: String, songId: String) {
        if (isLikedAlbum(albumId)) return
        val album = albumById(albumId) ?: return
        if (songId !in album.songIds) return
        val remaining = album.songIds - songId
        _albums.value = _albums.value.map {
            if (it.id == albumId) {
                it.copy(
                    songIds = remaining,
                    coverSongId = if (it.coverSongId == songId) remaining.firstOrNull() else it.coverSongId
                )
            } else {
                it
            }
        }
        persistAlbums()
    }

    fun reorderSongs(albumId: String, fromIndex: Int, toIndex: Int) {
        if (isLikedAlbum(albumId)) return
        val album = albumById(albumId) ?: return
        if (fromIndex !in album.songIds.indices || toIndex !in album.songIds.indices) return
        if (fromIndex == toIndex) return
        val reordered = album.songIds.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
        _albums.value = _albums.value.map {
            if (it.id == albumId) it.copy(songIds = reordered) else it
        }
        persistAlbums()
    }

    /** Resolves the artwork song for a manual album, or null when empty. */
    fun coverSong(album: Album): Song? {
        val fromCover = album.coverSongId?.let { _catalog.value[it] }
        if (fromCover != null) return fromCover
        return album.songIds.firstNotNullOfOrNull { _catalog.value[it] }
    }

    private fun seedCatalog(store: SharedPreferences) {
        val seed = LinkedHashMap<String, Song>()
        PlayerManager.favoriteSongs.value.forEach { seed.putIfAbsent(it.id, it) }
        RecommendationEngine.recentHistory.value.forEach { seed.putIfAbsent(it.song.id, it.song) }
        DownloadManager.downloads.value.forEach { seed.putIfAbsent(it.song.id, it.song) }
        if (seed.isNotEmpty()) {
            _catalog.value = _catalog.value + seed
            persistCatalog()
        }
        store.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    private fun persistAlbums() {
        val store = prefs ?: return
        val json = serializeAlbums(_albums.value)
        val editor = store.edit().putString(KEY_ALBUMS, json)
        store.getString(KEY_ALBUMS, null)?.let { editor.putString(KEY_ALBUMS_BACKUP, it) }
        editor.apply()
    }

    private fun persistCatalog() {
        val store = prefs ?: return
        val json = serializeCatalog(_catalog.value)
        val editor = store.edit().putString(KEY_SONGS, json)
        store.getString(KEY_SONGS, null)?.let { editor.putString(KEY_SONGS_BACKUP, it) }
        editor.apply()
    }

    private fun persistAdded() {
        val store = prefs ?: return
        val json = JSONArray(_addedSongIds.value).toString()
        val editor = store.edit().putString(KEY_ADDED, json)
        store.getString(KEY_ADDED, null)?.let { editor.putString(KEY_ADDED_BACKUP, it) }
        editor.apply()
    }

    private fun readAddedSongs(store: SharedPreferences): List<String> {
        parseAddedSongs(store.getString(KEY_ADDED, null))?.let { return it }
        return parseAddedSongs(store.getString(KEY_ADDED_BACKUP, null)) ?: emptyList()
    }

    internal fun parseAddedSongs(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val ids = LinkedHashSet<String>()
            for (index in 0 until array.length()) {
                val id = array.optString(index)
                if (id.isNotBlank()) ids.add(id)
            }
            ids.toList().take(MAX_ADDED)
        } catch (_: Exception) {
            null
        }
    }

    internal fun serializeAlbums(albums: List<Album>): String = JSONArray().apply {
        albums.forEach { album ->
            put(
                JSONObject().apply {
                    put("id", album.id)
                    put("name", album.name)
                    put("songIds", JSONArray(album.songIds))
                    put("createdAt", album.createdAt)
                    put("coverSongId", album.coverSongId ?: JSONObject.NULL)
                }
            )
        }
    }.toString()

    internal fun serializeCatalog(catalog: Map<String, Song>): String = JSONArray().apply {
        catalog.values.forEach { put(it.toJsonObject()) }
    }.toString()

    private fun readCatalog(store: SharedPreferences): Map<String, Song> {
        parseCatalog(store.getString(KEY_SONGS, null))?.let { return it }
        return parseCatalog(store.getString(KEY_SONGS_BACKUP, null)) ?: emptyMap()
    }

    private fun readAlbums(store: SharedPreferences): List<Album> {
        parseAlbums(store.getString(KEY_ALBUMS, null))?.let { return it }
        return parseAlbums(store.getString(KEY_ALBUMS_BACKUP, null)) ?: emptyList()
    }

    internal fun parseCatalog(raw: String?): Map<String, Song>? {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val array = JSONArray(raw)
            val songs = LinkedHashMap<String, Song>()
            for (index in 0 until array.length()) {
                val song = array.optJSONObject(index)?.toSong() ?: continue
                songs[song.id] = song
            }
            songs
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseAlbums(raw: String?): List<Album>? {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val albums = ArrayList<Album>(array.length())
            val seenIds = HashSet<String>()
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                if (id == LIKED_ALBUM_ID || !seenIds.add(id)) continue
                val name = obj.optString("name").trim().take(MAX_NAME_LENGTH)
                    .takeIf { it.isNotEmpty() } ?: continue
                val idsArray = obj.optJSONArray("songIds") ?: JSONArray()
                val songIds = LinkedHashSet<String>()
                for (songIndex in 0 until idsArray.length()) {
                    val songId = idsArray.optString(songIndex)
                    if (songId.isNotBlank()) songIds.add(songId)
                }
                albums.add(
                    Album(
                        id = id,
                        name = name,
                        songIds = songIds.toList(),
                        createdAt = obj.optLong("createdAt", 0L),
                        coverSongId = obj.optString("coverSongId").takeIf {
                            it.isNotBlank() && it != "null"
                        }
                    )
                )
            }
            albums
        } catch (_: Exception) {
            null
        }
    }

    private fun JSONObject.toSong(): Song? = songFromJson(this)
}
