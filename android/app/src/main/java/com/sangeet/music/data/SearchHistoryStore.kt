package com.sangeet.music.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

object SearchHistoryStore {
    private const val PREFS_NAME = "sangeet_search"
    private const val KEY_RECENT = "recent_queries"
    private const val MAX_RECENT = 8

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun recentQueries(): List<String> {
        val raw = prefs?.getString(KEY_RECENT, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val value = array.optString(i, "").trim()
                if (value.isNotEmpty() && result.none { it.equals(value, true) }) {
                    result.add(value)
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun record(query: String): List<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return recentQueries()
        val updated = (listOf(clean) + recentQueries().filterNot { it.equals(clean, true) })
            .take(MAX_RECENT)
        prefs?.edit()?.putString(KEY_RECENT, JSONArray(updated).toString())?.apply()
        return updated
    }

    fun clear() {
        prefs?.edit()?.remove(KEY_RECENT)?.apply()
    }

    /** Drop one query without touching the rest of the history. */
    fun remove(query: String): List<String> {
        val updated = recentQueries().filterNot { it.equals(query.trim(), true) }
        prefs?.edit()?.putString(KEY_RECENT, JSONArray(updated).toString())?.apply()
        return updated
    }
}
