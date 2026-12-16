package com.lucid.cognitivepacing.utils

import android.content.Context
import com.lucid.cognitivepacing.config.FeatureFlags
import java.util.Calendar

/**
 * Manages temporary pause controls ("Pause 1h / until tomorrow").
 * Persists pause state in SharedPreferences and provides zero-overhead status checks.
 */
object PauseManager {
    private const val PREFS_NAME = "lucid_pause_prefs"
    private const val KEY_PAUSE_UNTIL = "key_pause_until"

    fun isPaused(context: Context): Boolean {
        if (!FeatureFlags.ENABLE_PAUSE_CONTROLS) return false
        val pauseUntil = getPauseUntilTimestamp(context)
        return System.currentTimeMillis() < pauseUntil
    }

    fun getPauseRemainingMs(context: Context): Long {
        if (!FeatureFlags.ENABLE_PAUSE_CONTROLS) return 0L
        val pauseUntil = getPauseUntilTimestamp(context)
        val remaining = pauseUntil - System.currentTimeMillis()
        return if (remaining > 0) remaining else 0L
    }

    fun pauseForHours(context: Context, hours: Int) {
        val pauseUntil = System.currentTimeMillis() + (hours * 3600 * 1000L)
        setPauseUntilTimestamp(context, pauseUntil)
    }

    fun pauseUntilTomorrow(context: Context) {
        val calendar = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        setPauseUntilTimestamp(context, calendar.timeInMillis)
    }

    fun resume(context: Context) {
        setPauseUntilTimestamp(context, 0L)
    }

    private fun getPauseUntilTimestamp(context: Context): Long {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_PAUSE_UNTIL, 0L)
    }

    private fun setPauseUntilTimestamp(context: Context, timestamp: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_PAUSE_UNTIL, timestamp)
            .apply()
    }
}
