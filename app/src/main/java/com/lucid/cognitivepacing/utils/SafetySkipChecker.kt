package com.lucid.cognitivepacing.utils

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log
import com.lucid.cognitivepacing.config.FeatureFlags

/**
 * Safety validator to prevent showing interventions during sensitive scenarios
 * such as active phone calls, navigation apps, paused states, or whitelisted applications.
 */
object SafetySkipChecker {
    private const val TAG = "LucidSafety"

    private val NAVIGATION_PACKAGES = setOf(
        "com.google.android.apps.maps",
        "com.waze",
        "com.here.app.maps",
        "com.sygic.aura"
    )

    fun shouldSkipIntervention(context: Context, packageName: String): Boolean {
        if (!FeatureFlags.ENABLE_SAFETY_SKIP_CHECKS) return false

        // 1. Check if user paused pacing
        if (PauseManager.isPaused(context)) {
            Log.i(TAG, "Safety skip: Cognitive pacing is currently paused.")
            return true
        }

        // 2. Check if application is in user whitelist
        if (AppWhitelistManager.isWhitelisted(context, packageName)) {
            Log.i(TAG, "Safety skip: $packageName is in user whitelist.")
            return true
        }

        // 3. Check if active app is a navigation application
        if (packageName in NAVIGATION_PACKAGES) {
            Log.i(TAG, "Safety skip: $packageName is a navigation application.")
            return true
        }

        // 4. Check if phone call is active
        if (isPhoneCallActive(context)) {
            Log.i(TAG, "Safety skip: Phone call is currently active.")
            return true
        }

        return false
    }

    private fun isPhoneCallActive(context: Context): Boolean {
        return try {
            val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val callState = telephonyManager?.callState ?: TelephonyManager.CALL_STATE_IDLE
            callState != TelephonyManager.CALL_STATE_IDLE
        } catch (e: Exception) {
            false
        }
    }
}
