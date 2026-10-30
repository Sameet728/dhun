package com.sangeet.music.recommendation

import com.sangeet.music.model.Song

/** Dhun's mood vocabulary, seeded from the labels the source itself uses. */
enum class Mood(val label: String) {
    ROMANTIC("Romantic"),
    CALM("Calm"),
    SAD("Sad"),
    ENERGETIC("Energetic"),
    PARTY("Party"),
    FOCUS("Focus"),
    MOTIVATIONAL("Motivational"),
    HAPPY("Happy"),
    DEVOTIONAL("Devotional"),
    NOSTALGIC("Nostalgic");

    companion object {
        /**
         * Only labels the source really uses. An unrecognised filter label is
         * dropped rather than guessed at, so Dhun never claims a mood the
         * catalogue did not state.
         */
        fun fromSourceLabel(label: String): Mood? = when (label.trim().lowercase()) {
            "romance", "romantic", "love", "sad romantic" -> ROMANTIC
            "chill", "calm", "relaxing", "acoustic", "unplugged", "sleep", "late night" -> CALM
            "sad", "heartbreak", "melancholy", "broken" -> SAD
            "upbeat", "energetic", "workout", "gym", "dance" -> ENERGETIC
            "party", "club", "celebration", "festive" -> PARTY
            "focus", "study", "instrumental", "ambient" -> FOCUS
            "motivational", "inspiration", "feel good", "happy" -> MOTIVATIONAL
            "devotional", "bhajan", "spiritual", "mantra" -> DEVOTIONAL
            "retro", "old is gold", "nostalgic" -> NOSTALGIC
            else -> null
        }
    }
}

enum class Energy(val label: String) {
    LOW("Low key"),
    MEDIUM("Steady"),
    HIGH("High energy")
}

/** How a signal was obtained. Drives whether it can satisfy a hard rule. */
enum class SignalSource(val reliability: Float) {
    /** The source stated it about this exact track. */
    SOURCE_TAG(1f),

    /** The source placed this track inside a labelled session. */
    RETRIEVAL_CONTEXT(0.85f),

    /** The listener's own past behaviour, recorded with its tags at the time. */
    LEARNED(0.8f),

    /** Writing system in the title or artist name. */
    SCRIPT(0.75f),

    /**
     * A curated transliteration cue; never trusted enough to gate on.
     */
    LEXICON(0.45f),

    /**
     * Dhun asked the catalogue for this mood or language; the catalogue never
     * said it about the track. Ranks a candidate, can never satisfy a hard rule.
     */
    QUERY_INTENT(0.35f),

    /** Nothing reliable. */
    NONE(0f)
}

/**
 * A language claim about one track.
 *
 * Strict mode only accepts SOURCE_TAG and RETRIEVAL_CONTEXT evidence: a
 * Devanagari title is usually Hindi but can be Marathi, and Dhun must not
 * enforce a preference it cannot support.
 */
data class LanguageSignal(
    val language: String,
    val source: SignalSource,
    val score: Float
) {
    val canGate: Boolean get() = score >= TrackSignals.STRICT_GATE_MIN && source.canGate
    val isKnown: Boolean get() = source != SignalSource.NONE
}

data class MoodSignal(
    val mood: Mood,
    val source: SignalSource,
    val score: Float
)

data class EnergySignal(
    val energy: Energy,
    val source: SignalSource,
    val score: Float
)

/** Everything Dhun knows about one track, with the evidence attached. */
data class TrackSignals(
    val trackId: String,
    val languages: List<LanguageSignal> = emptyList(),
    val moods: List<MoodSignal> = emptyList(),
    val energy: EnergySignal? = null,
    /** Filter labels the source offered for the track that seeded this session. */
    val sourceLabels: List<String> = emptyList()
) {
    fun bestLanguage(): LanguageSignal? = languages.maxByOrNull { it.score }

    fun dominantMood(): MoodSignal? = moods.maxByOrNull { it.score }

    companion object {
        const val STRICT_GATE_MIN = 0.7f
        val EMPTY = TrackSignals("")
    }
}

internal val SignalSource.canGate: Boolean
    get() = this == SignalSource.SOURCE_TAG ||
        this == SignalSource.RETRIEVAL_CONTEXT ||
        this == SignalSource.LEARNED

/** Where a candidate came from; the engine treats provenance as evidence. */
sealed interface Retrieval {
    /** Radio session for a seed track, optionally narrowed by a source filter. */
    data class Radio(val seedId: String, val filterLabel: String) : Retrieval

    /**
     * A search Dhun typed. [intentMood] and [intentLanguage] are what Dhun was
     * looking for, not what the source confirmed, so they rank as QUERY_INTENT.
     */
    data class Search(
        val query: String,
        val intentMood: Mood? = null,
        val intentLanguage: String = ""
    ) : Retrieval

    data class Collection(val collectionId: String, val language: String) : Retrieval

    /** Tracks the listener already owns or played. */
    data object Library : Retrieval

    /** Session label the source stated about this batch, if any. */
    val sourceLabel: String
        get() = when (this) {
            is Radio -> filterLabel
            is Collection -> language
            else -> ""
        }

    /** The filter chip text, when the source itself narrowed this batch. */
    val isSourceFiltered: Boolean
        get() = this is Radio && filterLabel.isNotBlank()
}

/**
 * Derives per-track signals from catalogue evidence.
 *
 * Audio analysis is not available in this app, and none is pretended: energy
 * comes from the source's own tempo-flavoured session labels, never from a
 * guessed BPM.
 */
internal object SignalClassifier {
    private val DEVANAGARI = Regex("[\\u0900-\\u097E]")
    private val GURMUKHI = Regex("[\\u0A00-\\u0A7E]")
    private val BENGALI = Regex("[\\u0980-\\u09FE]")
    private val TAMIL = Regex("[\\u0B80-\\u0BFF]")
    private val TELUGU = Regex("[\\u0C00-\\u0C7F]")
    private val KANNADA = Regex("[\\u0C80-\\u0CFF]")
    private val MALAYALAM = Regex("[\\u0D00-\\u0D7F]")
    private val GURMUKHI_ONLY_HINT = Regex("""\b(jatt|jaat|veer|kudi|giddha|balle|ni|da|de|ton)\b""", RegexOption.IGNORE_CASE)

    /**
     * Transliteration cues. Weighted low and never able to gate a hard
     * constraint, because a Latin-script title can be any language.
     */
    private val TRANSLITERATION = mapOf(
        "Hindi" to Regex("""\b(tum|tera|teri|meri|mera|pyaar|ishq|dil|ho|jaana|sanam|chahat)\b""", RegexOption.IGNORE_CASE),
        "Punjabi" to GURMUKHI_ONLY_HINT,
        "Tamil" to Regex("""\b(enna|kannamma|vanthutam|nae|thotta|kadhal|aandavan)\b""", RegexOption.IGNORE_CASE),
        "Telugu" to Regex("""\b(baa|nedo|choosi|kunupu|ra|vinuva|emando)\b""", RegexOption.IGNORE_CASE),
        "Bengali" to Regex("""\b(ami|tomar|mon|sheshe|eklon|bou|kath)\b""", RegexOption.IGNORE_CASE),
        "Marathi" to Regex("""\b(bai|kaya|mandali|gavan|tuzya|apsara)\b""", RegexOption.IGNORE_CASE)
    )

    fun languages(song: Song, retrieval: Retrieval): List<LanguageSignal> {
        val out = LinkedHashMap<String, LanguageSignal>()

        fun offer(signal: LanguageSignal) {
            val existing = out[signal.language]
            if (existing == null || signal.score > existing.score) out[signal.language] = signal
        }

        when (retrieval) {
            is Retrieval.Radio -> {
                val labelled = languageOfLabel(retrieval.filterLabel)
                if (labelled != null) {
                    offer(LanguageSignal(labelled, SignalSource.RETRIEVAL_CONTEXT, 0.85f))
                }
            }

            is Retrieval.Collection -> {
                if (retrieval.language.isNotBlank()) {
                    offer(LanguageSignal(retrieval.language, SignalSource.RETRIEVAL_CONTEXT, 0.8f))
                }
            }

            is Retrieval.Search -> {
                val named = languageOfLabel(retrieval.intentLanguage)
                if (named != null) {
                    offer(LanguageSignal(named, SignalSource.QUERY_INTENT, SignalSource.QUERY_INTENT.reliability))
                }
            }

            else -> Unit
        }

        scriptLanguages(song).forEach { offer(it) }

        TRANSLITERATION.forEach { (language, regex) ->
            if (out.containsKey(language)) return@forEach
            if (regex.containsMatchIn(song.title) || regex.containsMatchIn(song.artist)) {
                offer(LanguageSignal(language, SignalSource.LEXICON, SignalSource.LEXICON.reliability))
            }
        }
        return out.values.sortedByDescending { it.score }
    }

    private fun scriptLanguages(song: Song): List<LanguageSignal> {
        val text = "${song.title} ${song.artist}"
        val found = mutableListOf<LanguageSignal>()
        fun add(language: String, score: Float) {
            found += LanguageSignal(language, SignalSource.SCRIPT, score)
        }

        when {
            GURMUKHI.containsMatchIn(text) -> add("Punjabi", 0.9f)
            TAMIL.containsMatchIn(text) -> add("Tamil", 0.92f)
            TELUGU.containsMatchIn(text) -> add("Telugu", 0.92f)
            KANNADA.containsMatchIn(text) -> add("Kannada", 0.92f)
            MALAYALAM.containsMatchIn(text) -> add("Malayalam", 0.92f)
            BENGALI.containsMatchIn(text) -> add("Bengali", 0.9f)
            // Devanagari carries Hindi, Marathi, Bhojpuri and Nepali alike, so
            // no single language may claim it in strict mode.
            DEVANAGARI.containsMatchIn(text) -> {
                add("Hindi", 0.6f)
                add("Marathi", 0.5f)
                add("Bhojpuri", 0.4f)
            }
        }
        return found
    }

    internal fun languageOfLabel(label: String): String? {
        val trimmed = label.trim()
        return MusicLanguages.all.firstOrNull { language ->
            trimmed.equals(language, ignoreCase = true) ||
                trimmed.contains(language, ignoreCase = true)
        }
    }

    fun moodSignals(labels: List<String>, retrieval: Retrieval): List<MoodSignal> {
        val out = LinkedHashMap<Mood, MoodSignal>()
        fun offer(signal: MoodSignal) {
            val existing = out[signal.mood]
            if (existing == null || signal.score > existing.score) out[signal.mood] = signal
        }
        labels.forEach { label ->
            Mood.fromSourceLabel(label)?.let {
                offer(MoodSignal(it, SignalSource.SOURCE_TAG, SignalSource.SOURCE_TAG.reliability))
            }
        }
        if (retrieval is Retrieval.Radio) {
            Mood.fromSourceLabel(retrieval.filterLabel)?.let {
                offer(MoodSignal(it, SignalSource.RETRIEVAL_CONTEXT, 0.85f))
            }
        }
        if (retrieval is Retrieval.Search && retrieval.intentMood != null) {
            offer(
                MoodSignal(
                    retrieval.intentMood,
                    SignalSource.QUERY_INTENT,
                    SignalSource.QUERY_INTENT.reliability
                )
            )
        }
        return out.values.sortedByDescending { it.score }
    }

    /** Every signal Dhun can defend for one track, given where it was found. */
    fun forCandidate(song: Song, retrieval: Retrieval, sessionLabels: List<String>): TrackSignals {
        val moods = moodSignals(sessionLabels, retrieval)
        return TrackSignals(
            trackId = song.id,
            languages = languages(song, retrieval),
            moods = moods,
            energy = energy(moods),
            sourceLabels = sessionLabels
        )
    }

    /**
     * Energy is inferred from mood labels only. A missing signal stays missing;
     * the scorer then redistributes that weight instead of inventing a value.
     */
    fun energy(moods: List<MoodSignal>): EnergySignal? {
        val strong = moods.filter { it.score >= TrackSignals.STRICT_GATE_MIN }
        if (strong.isEmpty()) return null
        val top = strong.first()
        val mapped = when (top.mood) {
            Mood.PARTY, Mood.ENERGETIC, Mood.MOTIVATIONAL -> Energy.HIGH
            Mood.CALM, Mood.SAD, Mood.FOCUS, Mood.DEVOTIONAL -> Energy.LOW
            Mood.ROMANTIC -> Energy.LOW
            Mood.HAPPY -> Energy.MEDIUM
            Mood.NOSTALGIC -> Energy.MEDIUM
        }
        return EnergySignal(mapped, top.source, top.score)
    }
}
