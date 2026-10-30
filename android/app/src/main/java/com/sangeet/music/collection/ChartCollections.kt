package com.sangeet.music.collection

enum class CollectionGroup(val label: String) {
    CHARTS("Charts"),
    MOODS("Moods"),
    BOLLYWOOD("Bollywood"),
    PUNJABI("Punjabi"),
    ENGLISH("English"),
    LANGUAGES("Languages"),
    DECADES("Decades")
}

/**
 * An editorial collection: a name Dhun shows to the listener plus the live search
 * queries that fill it. Track counts and artwork always come from the results,
 * never from a hard-coded number, so a card can only ever claim what it holds.
 */
data class ChartCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val group: CollectionGroup,
    val queries: List<String>,
    val targetTracks: Int
)

object ChartCollections {

    val all: List<ChartCollection> = listOf(
        ChartCollection(
            id = "india_top_100",
            title = "India Top 100",
            subtitle = "What India is playing right now",
            group = CollectionGroup.CHARTS,
            queries = listOf(
                "india top 100 songs",
                "latest hindi hits",
                "trending songs india",
                "most played songs india",
                "most streamed songs india",
                "viral indian songs",
                "indian pop songs latest"
            ),
            targetTracks = 100
        ),
        ChartCollection(
            id = "hindi_top_50",
            title = "Hindi Top 50",
            subtitle = "Bollywood's biggest tracks this week",
            group = CollectionGroup.CHARTS,
            queries = listOf(
                "hindi top 50 songs",
                "latest bollywood hits",
                "trending hindi songs",
                "hindi pop songs",
                "latest hindi songs"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "punjabi_top_50",
            title = "Punjabi Top 50",
            subtitle = "The latest Punjabi anthems",
            group = CollectionGroup.CHARTS,
            queries = listOf(
                "punjabi top 50 songs",
                "latest punjabi hits",
                "punjabi pop songs",
                "new punjabi songs"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "global_top_100",
            title = "Global Top 100",
            subtitle = "Worldwide streams, right now",
            group = CollectionGroup.CHARTS,
            queries = listOf(
                "global top 100 songs",
                "top english pop hits",
                "worldwide chart songs",
                "most streamed songs worldwide",
                "current pop hits",
                "billboard top songs",
                "most streamed english songs"
            ),
            targetTracks = 100
        ),
        ChartCollection(
            id = "trending_now",
            title = "Trending Now",
            subtitle = "Reels, radio and charts",
            group = CollectionGroup.CHARTS,
            queries = listOf(
                "trending songs",
                "viral songs this week",
                "most searched songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "new_releases",
            title = "New Releases",
            subtitle = "Fresh off the label",
            group = CollectionGroup.CHARTS,
            queries = listOf(
                "new music releases",
                "new songs this week",
                "latest released songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "party",
            title = "Party",
            subtitle = "Floor-fillers in every language",
            group = CollectionGroup.MOODS,
            queries = listOf(
                "party songs hindi",
                "club party anthems",
                "dance party songs",
                "hindi dance hits"
            ),
            targetTracks = 55
        ),
        ChartCollection(
            id = "romance",
            title = "Romance",
            subtitle = "Slow, melodic love songs",
            group = CollectionGroup.MOODS,
            queries = listOf(
                "romantic songs hindi",
                "love songs bollywood",
                "romantic punjabi songs",
                "slow love songs"
            ),
            targetTracks = 55
        ),
        ChartCollection(
            id = "chill",
            title = "Chill",
            subtitle = "Easy listening, low volume",
            group = CollectionGroup.MOODS,
            queries = listOf(
                "lofi chill songs",
                "relaxing hindi songs",
                "acoustic slow songs"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "workout",
            title = "Workout",
            subtitle = "High energy for the gym",
            group = CollectionGroup.MOODS,
            queries = listOf(
                "workout songs",
                "gym hype songs",
                "high energy punjabi songs"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "heartbreak",
            title = "Heartbreak",
            subtitle = "Sad songs, full volume",
            group = CollectionGroup.MOODS,
            queries = listOf(
                "sad bollywood songs",
                "emotional hindi songs",
                "heartbreak songs"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "sufi",
            title = "Sufi",
            subtitle = "Qawwali and soulful devotional",
            group = CollectionGroup.MOODS,
            queries = listOf(
                "sufi songs",
                "qawwali hits",
                "devotional sufi rock"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "roadtrip",
            title = "Road Trip",
            subtitle = "Windows-down singalongs",
            group = CollectionGroup.MOODS,
            queries = listOf(
                "road trip songs hindi",
                "travel songs playlist",
                "upbeat driving songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "late_night",
            title = "Late Night",
            subtitle = "For the small hours",
            group = CollectionGroup.MOODS,
            queries = listOf(
                "late night songs",
                "midnight lofi hindi",
                "sleep relaxing songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "bollywood_dance",
            title = "Bollywood Dance",
            subtitle = "Item numbers and floor fillers",
            group = CollectionGroup.BOLLYWOOD,
            queries = listOf(
                "bollywood dance hits",
                "bollywood party songs",
                "dance number bollywood",
                "bollywood club songs"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "bollywood_melody",
            title = "Bollywood Melodies",
            subtitle = "The soft, slow side",
            group = CollectionGroup.BOLLYWOOD,
            queries = listOf(
                "romantic bollywood melodies",
                "slow bollywood songs",
                "bollywood acoustic",
                "bollywood soul songs"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "bollywood_now",
            title = "Bollywood Now",
            subtitle = "This year's film music",
            group = CollectionGroup.BOLLYWOOD,
            queries = listOf(
                "new bollywood songs",
                "latest bollywood songs this year",
                "bollywood movie hits",
                "latest hindi film songs"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "bollywood_playback",
            title = "Classic Playback",
            subtitle = "Film songs that never left",
            group = CollectionGroup.BOLLYWOOD,
            queries = listOf(
                "classic bollywood playback songs",
                "evergreen hindi film songs",
                "old bollywood melodic hits"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "punjabi_pop",
            title = "Punjabi Pop",
            subtitle = "Melody-led Punjabi",
            group = CollectionGroup.PUNJABI,
            queries = listOf(
                "punjabi pop songs",
                "melodic punjabi songs",
                "latest punjabi pop",
                "punjabi hit songs"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "bhangra",
            title = "Bhangra",
            subtitle = "Dhol-driven celebration",
            group = CollectionGroup.PUNJABI,
            queries = listOf(
                "bhangra songs",
                "punjabi bhangra hits",
                "wedding bhangra songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "punjabi_vibes",
            title = "Punjabi Chill",
            subtitle = "Smooth Punjabi nights",
            group = CollectionGroup.PUNJABI,
            queries = listOf(
                "punjabi lofi songs",
                "slow punjabi songs",
                "punjabi acoustic"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "english_pop",
            title = "English Pop",
            subtitle = "Radio-ready pop hits",
            group = CollectionGroup.ENGLISH,
            queries = listOf(
                "english pop hits",
                "top pop songs english",
                "current pop chart songs",
                "english pop songs latest"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "hip_hop",
            title = "Hip-Hop",
            subtitle = "Rap, drill and boom bap",
            group = CollectionGroup.ENGLISH,
            queries = listOf(
                "hip hop hits",
                "english rap songs",
                "latest rap tracks"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "rock",
            title = "Rock",
            subtitle = "Guitars, loud and legacy",
            group = CollectionGroup.ENGLISH,
            queries = listOf(
                "rock classics",
                "english rock songs",
                "alternative rock hits"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "rnb",
            title = "R&B and Soul",
            subtitle = "Smooth grooves",
            group = CollectionGroup.ENGLISH,
            queries = listOf(
                "rnb songs",
                "soul music hits",
                "smooth rnb playlist"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "tamil",
            title = "Tamil",
            subtitle = "Kollywood's biggest sounds",
            group = CollectionGroup.LANGUAGES,
            queries = listOf(
                "latest tamil hits",
                "tamil songs",
                "trending tamil songs"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "telugu",
            title = "Telugu",
            subtitle = "Tollywood mass and melody",
            group = CollectionGroup.LANGUAGES,
            queries = listOf(
                "latest telugu hits",
                "telugu songs",
                "trending telugu songs"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "malayalam",
            title = "Malayalam",
            subtitle = "Mollywood favourites",
            group = CollectionGroup.LANGUAGES,
            queries = listOf(
                "latest malayalam hits",
                "malayalam songs",
                "melodic malayalam songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "kannada",
            title = "Kannada",
            subtitle = "Sandalwood sounds",
            group = CollectionGroup.LANGUAGES,
            queries = listOf(
                "latest kannada hits",
                "kannada songs",
                "melodic kannada songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "bengali",
            title = "Bengali",
            subtitle = "Adda, in song",
            group = CollectionGroup.LANGUAGES,
            queries = listOf(
                "latest bengali songs",
                "bengali hit songs",
                "modern bengali songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "marathi",
            title = "Marathi",
            subtitle = "Lavani to film hits",
            group = CollectionGroup.LANGUAGES,
            queries = listOf(
                "latest marathi songs",
                "marathi hit songs",
                "lavani songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "bhojpuri",
            title = "Bhojpuri",
            subtitle = "Desi dancefloor",
            group = CollectionGroup.LANGUAGES,
            queries = listOf(
                "latest bhojpuri songs",
                "bhojpuri hit songs",
                "new bhojpuri songs"
            ),
            targetTracks = 40
        ),
        ChartCollection(
            id = "nineties_bollywood",
            title = "90s Bollywood",
            subtitle = "The decade of melody",
            group = CollectionGroup.DECADES,
            queries = listOf(
                "90s hindi songs",
                "bollywood 90s hits",
                "90s romantic bollywood",
                "1990s hindi film songs"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "two_thousands",
            title = "2000s Hits",
            subtitle = "Pop, rap and club years",
            group = CollectionGroup.DECADES,
            queries = listOf(
                "2000s hindi songs",
                "bollywood 2000s hits",
                "2000s english pop hits",
                "2000s party songs"
            ),
            targetTracks = 50
        ),
        ChartCollection(
            id = "golden_old",
            title = "70s and 80s",
            subtitle = "Golden era classics",
            group = CollectionGroup.DECADES,
            queries = listOf(
                "70s hindi songs",
                "80s bollywood hits",
                "old hindi classic songs"
            ),
            targetTracks = 45
        ),
        ChartCollection(
            id = "retro_english",
            title = "Retro English",
            subtitle = "Oldies that still work",
            group = CollectionGroup.DECADES,
            queries = listOf(
                "retro english songs",
                "70s 80s english hits",
                "old classic rock ballads"
            ),
            targetTracks = 45
        )
    )

    private val byIdCache: Map<String, ChartCollection> =
        all.associateBy { it.id }

    val hero: ChartCollection = byIdCache["india_top_100"] ?: all.first()

    fun byId(id: String): ChartCollection? = byIdCache[id]

    fun inGroup(group: CollectionGroup): List<ChartCollection> = all.filter { it.group == group }

    val groups: List<CollectionGroup> = CollectionGroup.entries.toList()
}
