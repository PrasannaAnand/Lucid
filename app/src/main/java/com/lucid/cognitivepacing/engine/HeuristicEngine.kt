package com.lucid.cognitivepacing.engine

import android.content.Context
import android.util.Log
import com.lucid.cognitivepacing.ui.overlay.FrictionOverlayManager

/**
 * HeuristicEngine: Logic for triggering cognitive friction interventions.
 * Evaluates real-time telemetry against predefined rules and cooldowns.
 */
class HeuristicEngine(private val context: Context) {

    private val overlayManager = FrictionOverlayManager(context)
    private var lastInterventionTime: Long = 0
    private val cooldownMillis = 3 * 60 * 1000 // 3 minutes

    private val targetApps = setOf(
        "com.instagram.android",
        "com.google.android.youtube",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.twitter.android"
    )

    /**
     * Evaluates whether an intervention should be triggered based on current telemetry.
     * Returns true if an intervention was triggered.
     */
    fun evaluate(packageName: String, scrollCount: Int, typingCount: Int): Boolean {
        if (isTargetApp(packageName)) {
            Log.w(TAG, "Target social app evaluation: $packageName is active.")
        }

        val currentTime = System.currentTimeMillis()

        // 1. Check Cooldown
        if (currentTime - lastInterventionTime < cooldownMillis) {
            return false
        }

        // 2. Intervention Rules
        val isHighScrolling = scrollCount >= 30
        val isNotTyping = typingCount == 0

        if (isTargetApp(packageName) && isHighScrolling && isNotTyping) {
            Log.w(TAG, "Intervention Triggered for $packageName | Scrolls: $scrollCount")
            triggerIntervention()
            return true
        }
        
        return false
    }

    fun isTargetApp(packageName: String): Boolean {
        return targetApps.contains(packageName)
    }

    private fun triggerIntervention() {
        lastInterventionTime = System.currentTimeMillis()
        overlayManager.showOverlay()
    }

    companion object {
        private const val TAG = "LucidTelemetry"
    }
}
