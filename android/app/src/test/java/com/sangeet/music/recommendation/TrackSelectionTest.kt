package com.sangeet.music.recommendation

import com.sangeet.music.model.Song
import com.sangeet.music.model.primaryArtist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The selector is where Dhun's promises live: a skipped track stays skipped, the
 * playing track is never recommended back, a strict language rule is not
 * out-scored, and a thin run says so instead of padding itself.
 */
class TrackSelectionTest {

    private val hindi = LanguagePreferences(prioritized = listOf("Hindi"))
    private val strictHindi = LanguagePreferences(prioritized = listOf("Hindi"), strict = true)

    /**
     * Each candidate defaults to its own retrieval route so the per-route cap
     * stays out of tests that are not about it.
     */
    private fun candidate(
        id: String,
        title: String = "Song $id",
        artist: String = "Artist $id",
        album: String = "",
        language: String = "Hindi",
        source: SignalSource = SignalSource.SOURCE_TAG,
        total: Float = 0.5f,
        retrieval: Retrieval = Retrieval.Search("route-$id"),
        durationSeconds: Long = 200
    ): ScoredTrack {
        val signals = TrackSignals(
            trackId = id,
            languages = listOf(LanguageSignal(language, source, source.reliability))
        )
        return ScoredTrack(
            song = Song(
                id = id,
                title = title,
                artist = artist,
                albumName = album,
                durationSeconds = durationSeconds
            ),
            retrieval = retrieval,
            signals = signals,
            total = total,
            terms = emptyList(),
            languageVerdict = LanguagePolicy.Verdict.PREFERRED
        )
    }

    private fun Selection.ids(): List<String> = songs.map { it.id }

    @Test
    fun `the track already playing is never offered back`() {
        val selection = TrackSelector.select(
            candidates = listOf(candidate("now", total = 1f), candidate("next", total = 0.4f)),
            count = 2,
            preferences = hindi,
            guardrails = Guardrails(currentTrackId = "now")
        )
        assertEquals(listOf("next"), selection.ids())
        assertEquals(Rejection.CURRENT, selection.rejected["now"])
    }

    @Test
    fun `a skipped track and a queued track stay out even when they top the ranking`() {
        val selection = TrackSelector.select(
            candidates = listOf(
                candidate("skip", total = 1f),
                candidate("queued", total = 0.9f),
                candidate("ok", total = 0.1f)
            ),
            count = 3,
            preferences = hindi,
            guardrails = Guardrails(
                blockedIds = setOf("skip"),
                reservedIds = setOf("queued")
            )
        )
        assertEquals(listOf("ok"), selection.ids())
        assertEquals(Rejection.BLOCKED, selection.rejected["skip"])
        assertEquals(Rejection.QUEUED, selection.rejected["queued"])
    }

    @Test
    fun `a track on the same album is not doubled up`() {
        val selection = TrackSelector.select(
            candidates = listOf(
                candidate("t1", title = "Gul Bharo", album = "Sabr", total = 0.9f),
                candidate("t2", title = "Ranjha", album = "Sabr", total = 0.8f),
                candidate("t3", title = "Ikk Kudi", album = "Ferry", total = 0.7f)
            ),
            count = 3,
            preferences = hindi
        )
        assertEquals(1, selection.songs.count { it.albumName == "Sabr" })
        assertEquals(2, selection.songs.size)
    }

    @Test
    fun `strict mode refuses a track whose only language claim is what dhun searched for`() {
        val selection = TrackSelector.select(
            candidates = listOf(
                candidate("guess", source = SignalSource.QUERY_INTENT, total = 1f),
                candidate("proven", source = SignalSource.SOURCE_TAG, total = 0.1f)
            ),
            count = 1,
            preferences = strictHindi
        )
        assertEquals(listOf("proven"), selection.ids())
        assertEquals(Rejection.LANGUAGE, selection.rejected["guess"])
    }

    @Test
    fun `a trailer or a feature length upload is refused`() {
        val selection = TrackSelector.select(
            candidates = listOf(
                candidate("t", title = "Kesariya Official Trailer", total = 1f),
                candidate("l", title = "Kesariya Live Set", total = 1f, durationSeconds = 3_600),
                candidate("s", title = "Kesariya", total = 0.1f)
            ),
            count = 3,
            preferences = hindi
        )
        assertEquals(listOf("s"), selection.ids())
        assertEquals(Rejection.NON_MUSIC, selection.rejected["t"])
        assertEquals(Rejection.UNPLAYABLE, selection.rejected["l"])
    }

    @Test
    fun `four uploads of one recording become one pick`() {
        val versions = listOf(
            candidate("v1", title = "Kesariya (Official Video)", artist = "Arijit Singh", total = 0.9f),
            candidate("v2", title = "Kesariya (Lyric Video)", artist = "Arijit Singh", total = 0.8f),
            candidate("v3", title = "Kesariya - Slowed + Reverb", artist = "Arijit Singh", total = 0.7f),
            candidate("v4", title = "Kesariya | Eclipsa Audio", artist = "Arijit Singh", total = 0.6f)
        )
        val selection = TrackSelector.select(versions, 4, hindi)
        assertEquals(listOf("v1"), selection.ids())
        assertEquals(Rejection.DUPLICATE, selection.rejected["v2"])
        assertTrue(selection.notes.any { it.startsWith("Only 1 of 4") })
    }

    @Test
    fun `one artist cannot own the run`() {
        val same = (1..4).map {
            candidate("a$it", title = "Arijit Track $it", artist = "Arijit Singh", total = 0.9f)
        }
        val selection = TrackSelector.select(
            same + candidate("b", title = "Shreya Track", artist = "Shreya Ghoshal", total = 0.1f),
            4,
            hindi
        )
        assertEquals(2, selection.songs.count { it.artist == "Arijit Singh" })
        assertEquals(3, selection.songs.size)
    }

    @Test
    fun `picks from one artist do not sit back to back`() {
        val chosen = TrackSelector.select(
            candidates = listOf(
                candidate("a1", title = "Alpha", artist = "Arijit Singh", total = 0.99f),
                candidate("a2", title = "Beta", artist = "Arijit Singh", total = 0.98f),
                candidate("b1", title = "Gamma", artist = "Shreya Ghoshal", total = 0.5f),
                candidate("b2", title = "Delta", artist = "Shreya Ghoshal", total = 0.4f)
            ),
            count = 4,
            preferences = hindi
        ).chosen
        assertEquals(4, chosen.size)
        val artists = chosen.map { primaryArtist(it.song) }
        assertTrue(artists.zip(artists.drop(1)).all { (first, second) -> first != second })
    }

    @Test
    fun `one retrieval route cannot own the run`() {
        val radio = Retrieval.Radio(seedId = "seed", filterLabel = "Romance")
        val fromRadio = (1..4).map { candidate("r$it", title = "Radio Track $it", total = 0.9f, retrieval = radio) }
        val elsewhere = (1..4).map { candidate("e$it", title = "Other Track $it", total = 0.2f) }
        val selection = TrackSelector.select(fromRadio + elsewhere, 4, hindi)
        assertEquals(2, selection.songs.count { it.id.startsWith("r") })
        assertEquals(4, selection.songs.size)
    }

    @Test
    fun `flexible mode fills a short run from outside the languages and says so`() {
        val selection = TrackSelector.select(
            candidates = listOf(
                candidate("h", title = "Kesariya", language = "Hindi", total = 0.2f),
                candidate("f1", title = "Nenokkadine", language = "Tamil", total = 0.9f),
                candidate("f2", title = "Vanthutham", language = "Tamil", total = 0.8f)
            ),
            count = 3,
            preferences = hindi
        )
        // The listener's own language fills the run first even though it scored
        // lowest; only the shortfall reaches outside it.
        assertEquals(listOf("h", "f1", "f2"), selection.ids())
        assertEquals(2, selection.explorationUsed)
        assertTrue(selection.notes.any { it.contains("outside them") })
    }

    @Test
    fun `strict mode spends the granted exploration slots and then stops`() {
        val preferences = LanguagePreferences(
            prioritized = listOf("Hindi"),
            strict = true,
            explorationPercent = 20
        )
        val preferred = (1..2).map { candidate("p$it", title = "Hindi Track $it", total = 0.5f) }
        val foreign = (1..4).map {
            candidate("f$it", title = "Tamil Track $it", language = "Tamil", total = 0.9f)
        }
        val selection = TrackSelector.select(preferred + foreign, 5, preferences)
        assertEquals(1, selection.explorationUsed)
        assertEquals(3, selection.songs.size)
        assertEquals(3, selection.rejected.values.count { it == Rejection.LANGUAGE })
        assertTrue(selection.notes.any { it.contains("strict mode was on") })
    }

    @Test
    fun `offline only offers what is downloaded`() {
        val selection = TrackSelector.select(
            candidates = listOf(
                candidate("streamed", title = "Not Stored", total = 0.9f),
                candidate("stored", title = "On Device", total = 0.1f)
            ),
            count = 2,
            preferences = hindi,
            guardrails = Guardrails(
                offlineOnly = true,
                isAvailableOffline = { song: Song -> song.id == "stored" }
            )
        )
        assertEquals(listOf("stored"), selection.ids())
        assertEquals(Rejection.OFFLINE, selection.rejected["streamed"])
    }

    @Test
    fun `a thin run is explained rather than padded`() {
        val selection = TrackSelector.select(
            candidates = listOf(candidate("only", total = 0.9f)),
            count = 10,
            preferences = hindi
        )
        assertEquals(1, selection.songs.size)
        assertTrue(selection.notes.any { it.contains("Only 1 of 10") })
    }

    @Test
    fun `an empty result says the source returned nothing`() {
        val selection = TrackSelector.select(emptyList(), 10, hindi)
        assertTrue(selection.songs.isEmpty())
        assertEquals(listOf("The source returned nothing for this mix."), selection.notes)
    }

    @Test
    fun `a zero length run asks for nothing`() {
        assertTrue(TrackSelector.select(listOf(candidate("x")), 0, hindi).songs.isEmpty())
    }
}
