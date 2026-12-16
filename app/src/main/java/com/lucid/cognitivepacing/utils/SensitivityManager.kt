package com.lucid.cognitivepacing.utils

import android.content.Context
import com.lucid.cognitivepacing.config.FeatureFlags

enum class SensitivityLevel(val label: String, val multiplier: Float, val description: String) {
    GENTLE("Gentle", 1.5f, "Higher scroll limits for relaxed, subtle friction."),
    BALANCED("Balanced", 1.0f, "Standard cognitive pacing thresholds."),
    STRICT("Strict", 0.6f, "Lower scroll limits for active digital wellbeing.")
}

/**
 * Manages user-selected sensitivity scaling for intervention thresholds.
 * Persists selected level in SharedPreferences.
 */
object SensitivityManager {
    private const val PREFS_NAME = "lucid_sensitivity_prefs"
    private const val KEY_SENSITIVITY = "key_sensitivity_level"

    fun getSensitivity(context: Context): SensitivityLevel {
        if (!FeatureFlags.ENABLE_SENSITIVITY_SELECTOR) return SensitivityLevel.BALANCED
        val name = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SENSITIVITY, SensitivityLevel.BALANCED.name) ?: SensitivityLevel.BALANCED.name
        return try {
            SensitivityLevel.valueOf(name)
        } catch (_: Exception) {
            SensitivityLevel.BALANCED
        }
    }

    fun setSensitivity(context: Context, level: SensitivityLevel) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SENSITIVITY, level.name)
            .apply()
    }

    fun getScaledThresholds(context: Context, baseNudge: Int, baseOverlay: Int): Pair<Int, Int> {
        val level = getSensitivity(context)
        val scaledNudge = (baseNudge * level.multiplier).toInt().coerceAtLeast(1)
        val scaledOverlay = (baseOverlay * level.multiplier).toInt().coerceAtLeast(2)
        return Pair(scaledNudge, scaledOverlay)
    }
}
