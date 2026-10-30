package com.sangeet.music.recommendation

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The languages Dhun lets a listener choose. */
object MusicLanguages {
    val all = listOf(
        "Hindi", "Punjabi", "English", "Tamil", "Telugu",
        "Malayalam", "Bhojpuri", "Bengali", "Haryanvi", "Kannada", "Marathi"
    )

    fun normalize(raw: String): String? =
        all.firstOrNull { it.equals(raw.trim(), ignoreCase = true) }
}

/**
 * How strongly the listener wants their languages respected.
 *
 * [prioritized] is ordered: index 0 is the strongest claim. [strict] turns the
 * list into a hard constraint that no score may override, and only gates on
 * evidence strong enough to defend. [explorationPercent] is the deliberate
 * exception the listener can grant — the only way another language enters.
 */
data class LanguagePreferences(
    val prioritized: List<String> = listOf("Hindi", "Punjabi", "English"),
    val strict: Boolean = false,
    val explorationPercent: Int = 0
) {
    val allowed: Set<String> get() = prioritized.toSet()

    /** Position weight: first choice counts for more than the last. */
    fun weightOf(language: String): Float {
        val index = prioritized.indexOfFirst { it.equals(language, true) }
        if (index < 0) return 0f
        return 1f - (index.toFloat() / (prioritized.size.coerceAtLeast(1) + 1f))
    }

    val allowsExploration: Boolean get() = explorationPercent > 0

    /**
     * Share of a run that may sit outside the chosen languages. Strict mode
     * keeps this budget: it is the exception the listener granted, and the only
     * way an unverified track enters.
     */
    fun explorationSlotsFor(runSize: Int): Int =
        if (explorationPercent <= 0) 0 else runSize * explorationPercent.coerceIn(0, 30) / 100
}

object LanguagePreferencesStore {
    private const val KEY_LANGUAGES = "selected_languages"
    private const val KEY_LANGUAGE_FOCUS = "language_focus"
    private const val KEY_ORDER = "language_priority_v1"
    private const val KEY_STRICT = "language_strict_v1"
    private const val KEY_EXPLORATION = "language_exploration_v1"

    private var prefs: SharedPreferences? = null

    private val _preferences = MutableStateFlow(LanguagePreferences())
    val preferences = _preferences.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences(
            "sangeet_recommendations",
            Context.MODE_PRIVATE
        )
        _preferences.value = read(prefs!!)
    }

    /**
     * Old builds stored an unordered set plus a "focus" switch. Both are
     * honoured: the set becomes the allowed list, and focus becomes a zero
     * exploration allowance rather than a lost preference.
     */
    private fun read(store: SharedPreferences): LanguagePreferences {
        val savedOrder = store.getString(KEY_ORDER, null)
            ?.split(",")
            ?.mapNotNull(MusicLanguages::normalize)
            ?.distinct()
            .orEmpty()
        val legacy = store.getStringSet(KEY_LANGUAGES, null)
            ?.mapNotNull(MusicLanguages::normalize)
            ?.distinct()
            .orEmpty()
        val prioritized = (savedOrder + legacy).distinct()
            .ifEmpty { LanguagePreferences().prioritized }

        val strict = store.getBoolean(KEY_STRICT, false)
        val exploration = if (store.contains(KEY_EXPLORATION)) {
            store.getInt(KEY_EXPLORATION, 0).coerceIn(0, 30)
        } else {
            val focused = store.getBoolean(KEY_LANGUAGE_FOCUS, true)
            if (focused) 0 else 15
        }
        return LanguagePreferences(prioritized, strict, exploration)
    }

    fun setPrioritized(languages: List<String>) {
        val cleaned = languages.mapNotNull(MusicLanguages::normalize).distinct()
        if (cleaned.isEmpty()) return
        update(_preferences.value.copy(prioritized = cleaned))
    }

    fun toggle(language: String) {
        val current = _preferences.value.prioritized.toMutableList()
        val existing = current.indexOfFirst { it.equals(language, true) }
        if (existing >= 0) {
            // At least one language has to stay selected, or every track is out.
            if (current.size == 1) return
            current.removeAt(existing)
        } else {
            current += MusicLanguages.normalize(language) ?: return
        }
        update(_preferences.value.copy(prioritized = current))
    }

    fun move(language: String, delta: Int) {
        val current = _preferences.value.prioritized.toMutableList()
        val from = current.indexOfFirst { it.equals(language, true) }
        if (from < 0) return
        val to = (from + delta).coerceIn(0, current.lastIndex)
        if (from == to) return
        current.add(to, current.removeAt(from))
        update(_preferences.value.copy(prioritized = current))
    }

    fun setStrict(enabled: Boolean) =
        update(_preferences.value.copy(strict = enabled))

    fun setExplorationPercent(percent: Int) =
        update(_preferences.value.copy(explorationPercent = percent.coerceIn(0, 30)))

    private fun update(next: LanguagePreferences) {
        _preferences.value = next
        val store = prefs ?: return
        store.edit()
            .putString(KEY_ORDER, next.prioritized.joinToString(","))
            .putStringSet(KEY_LANGUAGES, next.prioritized.toSet())
            .putBoolean(KEY_STRICT, next.strict)
            .putInt(KEY_EXPLORATION, next.explorationPercent)
            .putBoolean(KEY_LANGUAGE_FOCUS, next.explorationPercent == 0)
            .apply()
    }
}

/**
 * Decides whether a track may be offered under the listener's language rules.
 *
 * Kept separate from scoring so a hard constraint can never be out-scored.
 */
object LanguagePolicy {
    enum class Verdict {
        /** Allowed and inside the preferred languages. */
        PREFERRED,

        /** Allowed, but not one of the chosen languages. */
        FOREIGN,

        /** Refused: strict mode, with no evidence good enough to allow it. */
        REJECTED
    }

    /**
     * Writing systems shared by several languages. The classifier can only say
     * "one of these"; the listener's own list is often enough to finish the
     * sentence, and when it is, that inference is worth gating on.
     */
    private val AMBIGUOUS_GROUPS = listOf(
        setOf("Hindi", "Marathi", "Bhojpuri", "Nepali")
    )

    /**
     * Resolves script ambiguity against the chosen languages. A Devanagari
     * title in a Hindi-only list becomes a defended Hindi claim; in a list that
     * also allows Marathi it stays a coin flip, because it genuinely is one.
     */
    fun resolve(signals: TrackSignals, preferences: LanguagePreferences): TrackSignals {
        val kept = signals.languages.toMutableList()
        var changed = false
        AMBIGUOUS_GROUPS.forEach { group ->
            val inGroup = kept.filter { it.language in group && it.source == SignalSource.SCRIPT }
            if (inGroup.size < 2) return@forEach
            val survivors = inGroup.filter { it.language in preferences.allowed }
            if (survivors.size != 1) return@forEach
            val winner = survivors.first()
            val pooled = inGroup.sumOf { it.score.toDouble() }.toFloat()
            kept.removeAll { it in inGroup }
            kept += LanguageSignal(
                winner.language,
                SignalSource.SCRIPT,
                minOf(0.85f, pooled + 0.15f)
            )
            changed = true
        }
        return if (changed) signals.copy(languages = kept.sortedByDescending { it.score }) else signals
    }

    fun decide(
        signals: TrackSignals,
        preferences: LanguagePreferences,
        explorationUsed: Int,
        explorationBudget: Int
    ): Verdict {
        val resolved = resolve(signals, preferences)
        val bestAllowed = resolved.languages
            .filter { it.language in preferences.allowed }
            .maxByOrNull { it.score }
        if (bestAllowed != null && bestAllowed.score >= preferences.confidenceFloor()) {
            return Verdict.PREFERRED
        }
        // Flexible mode never refuses a track on language alone; foreign results
        // are still ranked below the listener's own languages.
        if (!preferences.strict) return Verdict.FOREIGN
        return if (explorationUsed < explorationBudget) Verdict.FOREIGN else Verdict.REJECTED
    }

    /** Strict mode demands gate-worthy evidence; flexible mode asks less. */
    private fun LanguagePreferences.confidenceFloor(): Float =
        if (strict) TrackSignals.STRICT_GATE_MIN else 0.4f

    /** True when the track is inside the listener's languages on its merits. */
    fun isPreferred(signals: TrackSignals, preferences: LanguagePreferences): Boolean =
        decide(signals, preferences, Int.MAX_VALUE, 0) == Verdict.PREFERRED

    /** The strongest claim this track can make for one of the chosen languages. */
    fun bestAllowedSignal(signals: TrackSignals, preferences: LanguagePreferences): LanguageSignal? =
        resolve(signals, preferences).languages
            .filter { it.language in preferences.allowed }
            .maxByOrNull { it.score }
}
