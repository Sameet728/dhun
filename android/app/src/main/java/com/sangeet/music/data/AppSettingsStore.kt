package com.sangeet.music.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioQuality(
    val label: String,
    val description: String,
    val targetKbps: Int?
) {
    DATA_SAVER("Data saver", "Lowest bitrate the source offers", 0),
    BALANCED("Balanced", "Closest to 128 kbps when offered", 128),
    HIGH("Best available", "Highest bitrate the source offers", null)
}

object AppSettingsStore {
    private const val PREFS_NAME = "dhun_settings"
    private const val KEY_GLASS = "glass_effects"
    private const val KEY_REDUCE_MOTION = "reduce_motion"
    private const val KEY_QUALITY = "audio_quality"
    private const val KEY_SLEEP_TRACK_END = "sleep_timer_ends_at_track"

    private var prefs: SharedPreferences? = null

    private val _glassEffects = MutableStateFlow(true)
    val glassEffects = _glassEffects.asStateFlow()

    private val _reduceMotion = MutableStateFlow(false)
    val reduceMotion = _reduceMotion.asStateFlow()

    private val _audioQuality = MutableStateFlow(AudioQuality.BALANCED)
    val audioQuality = _audioQuality.asStateFlow()

    private val _sleepTimerEndsAtTrack = MutableStateFlow(false)
    val sleepTimerEndsAtTrack = _sleepTimerEndsAtTrack.asStateFlow()

    fun init(context: Context) {
        val store = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = store
        _glassEffects.value = store.getBoolean(KEY_GLASS, true)
        _reduceMotion.value = store.getBoolean(KEY_REDUCE_MOTION, false)
        _audioQuality.value = try {
            AudioQuality.valueOf(store.getString(KEY_QUALITY, AudioQuality.BALANCED.name)!!)
        } catch (_: Exception) {
            AudioQuality.BALANCED
        }
        _sleepTimerEndsAtTrack.value = store.getBoolean(KEY_SLEEP_TRACK_END, false)
    }

    fun setGlassEffects(enabled: Boolean) {
        if (_glassEffects.value == enabled) return
        _glassEffects.value = enabled
        prefs?.edit()?.putBoolean(KEY_GLASS, enabled)?.apply()
    }

    fun setReduceMotion(enabled: Boolean) {
        if (_reduceMotion.value == enabled) return
        _reduceMotion.value = enabled
        prefs?.edit()?.putBoolean(KEY_REDUCE_MOTION, enabled)?.apply()
    }

    fun setAudioQuality(quality: AudioQuality) {
        if (_audioQuality.value == quality) return
        _audioQuality.value = quality
        prefs?.edit()?.putString(KEY_QUALITY, quality.name)?.apply()
    }

    fun setSleepTimerEndsAtTrack(enabled: Boolean) {
        if (_sleepTimerEndsAtTrack.value == enabled) return
        _sleepTimerEndsAtTrack.value = enabled
        prefs?.edit()?.putBoolean(KEY_SLEEP_TRACK_END, enabled)?.apply()
    }
}
