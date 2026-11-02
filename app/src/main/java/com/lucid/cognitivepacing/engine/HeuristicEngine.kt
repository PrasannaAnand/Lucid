package com.lucid.cognitivepacing.engine

import android.content.Context
import android.util.Log
import com.lucid.cognitivepacing.services.LucidAccessibilityService

enum class FrictionLevel {
    NONE,
    LEVEL_1_NUDGE,
    LEVEL_2_OVERLAY
}

/**
 * HeuristicEngine: Logic for triggering cognitive friction interventions.
 * Evaluates real-time telemetry against predefined rules and cooldowns.
 */
class HeuristicEngine(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cooldownMillis = 3 * 60 * 1000L // 3 minutes = 180,000 ms

    private var lastInterventionTimestamp: Long
        get() = prefs.getLong(KEY_LAST_INTERVENTION_TIME, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_INTERVENTION_TIME, value).apply()

    private val targetApps = setOf(
        "instagram",
        "youtube",
        "musically",
        "trill",
        "tiktok",
        "twitter",
        "x.android"
    )

    /**
     * Evaluates whether an intervention should be triggered for a specific package using session deltas.
     * Does NOT evaluate against lifetime/daily typing accumulators.
     * Returns FrictionLevel: NONE, LEVEL_1_NUDGE, or LEVEL_2_OVERLAY.
     */
    fun evaluate(packageName: String, sessionScrolls: Int, sessionTyping: Int): FrictionLevel {
        if (!isTargetApp(packageName)) {
            return FrictionLevel.NONE
        }

        val currentTime = System.currentTimeMillis()

        // 1. Check Cooldown (3 minutes / 180,000 ms)
        if (currentTime - lastInterventionTimestamp < cooldownMillis) {
            return FrictionLevel.NONE
        }

        // 2. Evaluate active session counters (ignoring lifetime/daily accumulators)
        val isNotTypingInSession = sessionTyping <= 0

        if (sessionScrolls >= 5 && isNotTypingInSession) {
            Log.w("LucidTelemetry", "LEVEL_2_OVERLAY Triggered for $packageName | Active Session Scrolls: $sessionScrolls")
            // Update lastInterventionTimestamp ONLY when LEVEL_2_OVERLAY is returned
            lastInterventionTimestamp = currentTime
            return FrictionLevel.LEVEL_2_OVERLAY
        } else if (sessionScrolls >= 2 && isNotTypingInSession) {
            Log.i("LucidTelemetry", "LEVEL_1_NUDGE Triggered for $packageName | Active Session Scrolls: $sessionScrolls")
            // Do NOT set lastInterventionTimestamp on LEVEL_1_NUDGE
            return FrictionLevel.LEVEL_1_NUDGE
        }

        return FrictionLevel.NONE
    }

    /**
     * Evaluates whether an intervention should be triggered based on current app-wise telemetry stats.
     */
    fun evaluateAll(appStats: Map<String, LucidAccessibilityService.Companion.AppEventCount>): FrictionLevel {
        for ((pkg, stats) in appStats) {
            val level = evaluate(pkg, stats.scrolls, stats.typing)
            if (level != FrictionLevel.NONE) {
                return level
            }
        }
        return FrictionLevel.NONE
    }

    fun isTargetApp(packageName: String): Boolean {
        return targetApps.any { packageName.contains(it, ignoreCase = true) }
    }

    companion object {
        private const val PREFS_NAME = "lucid_heuristics_prefs"
        private const val KEY_LAST_INTERVENTION_TIME = "last_intervention_time"
    }
}
