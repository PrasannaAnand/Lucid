package com.lucid.cognitivepacing.engine

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.lucid.cognitivepacing.config.FeatureFlags

enum class FrictionLevel { NONE, LEVEL_1_NUDGE, LEVEL_2_OVERLAY } // order = severity

/** Plain input type: decouples the engine from LucidAccessibilityService. */
data class SessionStats(val scrolls: Int, val typing: Int)

/** Result carrying the package, so the caller can confirm delivery via markShown(). */
data class Intervention(val packageName: String, val level: FrictionLevel)

/**
 * Pure evaluator: evaluate()/evaluateAll() have NO side effects.
 * Call markShown() only after the nudge/overlay is actually displayed.
 */
class HeuristicEngine(
    context: Context,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Cached; persisted only on write. Survives process death, not reboot (guarded below).
    private var lastOverlayAt: Long = prefs.getLong(KEY_LAST_OVERLAY, NEVER)

    // In-memory per-package nudge debounce (nudges are cheap; no need to persist).
    private val lastNudgeAt = mutableMapOf<String, Long>()

    fun evaluate(packageName: String, stats: SessionStats): FrictionLevel {
        if (packageName !in TARGET_PACKAGES || stats.typing > 0) return FrictionLevel.NONE

        if (isOverlayInCooldown()) return FrictionLevel.NONE

        return when {
            stats.scrolls >= OVERLAY_SCROLLS -> {
                Log.i(TAG, "OVERLAY candidate: $packageName scrolls=${stats.scrolls}")
                FrictionLevel.LEVEL_2_OVERLAY
            }
            stats.scrolls >= NUDGE_SCROLLS && !isNudgeInCooldown(packageName) -> {
                Log.i(TAG, "NUDGE candidate: $packageName scrolls=${stats.scrolls}")
                FrictionLevel.LEVEL_1_NUDGE
            }
            else -> FrictionLevel.NONE
        }
    }

    /** Returns the highest-severity intervention across all apps, or null if none. */
    fun evaluateAll(appStats: Map<String, SessionStats>): Intervention? =
        appStats
            .map { (pkg, s) -> Intervention(pkg, evaluate(pkg, s)) }
            .filter { it.level != FrictionLevel.NONE }
            .maxByOrNull { it.level }

    /** Call after the intervention has actually been displayed. */
    fun markShown(intervention: Intervention) {
        val now = clock()
        when (intervention.level) {
            FrictionLevel.LEVEL_2_OVERLAY -> {
                lastOverlayAt = now
                prefs.edit().putLong(KEY_LAST_OVERLAY, now).apply()
            }
            FrictionLevel.LEVEL_1_NUDGE -> lastNudgeAt[intervention.packageName] = now
            FrictionLevel.NONE -> Unit
        }
    }

    fun isOverlayInCooldown(): Boolean {
        if (FeatureFlags.BYPASS_OVERLAY_COOLDOWN) return false
        return isWithin(lastOverlayAt, clock(), OVERLAY_COOLDOWN_MS)
    }

    fun isNudgeInCooldown(packageName: String): Boolean {
        if (FeatureFlags.BYPASS_OVERLAY_COOLDOWN) return false
        return isWithin(lastNudgeAt[packageName] ?: NEVER, clock(), NUDGE_COOLDOWN_MS)
    }

    fun isTargetApp(packageName: String): Boolean = packageName in TARGET_PACKAGES

    // Read-only getters for UI and Engine State monitoring
    val nudgeThresholdScrolls: Int get() = NUDGE_SCROLLS
    val overlayThresholdScrolls: Int get() = OVERLAY_SCROLLS
    val overlayCooldownMs: Long get() = OVERLAY_COOLDOWN_MS
    val nudgeCooldownMs: Long get() = NUDGE_COOLDOWN_MS
    val targetPackages: Set<String> get() = TARGET_PACKAGES

    fun isCooldownActive(): Boolean {
        if (!com.lucid.cognitivepacing.config.FeatureFlags.ENABLE_READONLY_ENGINE_STATE) return false
        return isWithin(lastOverlayAt, clock(), OVERLAY_COOLDOWN_MS)
    }

    fun getRemainingCooldownMs(): Long {
        if (!com.lucid.cognitivepacing.config.FeatureFlags.ENABLE_READONLY_ENGINE_STATE) return 0L
        val now = clock()
        if (lastOverlayAt == NEVER) return 0L
        val elapsed = now - lastOverlayAt
        val remaining = OVERLAY_COOLDOWN_MS - elapsed
        return if (remaining > 0) remaining else 0L
    }

    /** True only if `last` is set and `now` is inside [last, last + window). Handles reboot (last > now). */
    private fun isWithin(last: Long, now: Long, window: Long): Boolean {
        if (last == NEVER) return false
        val elapsed = now - last
        return elapsed in 0 until window
    }

    companion object {
        private const val TAG = "LucidTelemetry"
        private const val PREFS_NAME = "lucid_heuristics_prefs"
        private const val KEY_LAST_OVERLAY = "last_overlay_time"
        private const val NEVER = -1L

        private const val NUDGE_SCROLLS = 2
        private const val OVERLAY_SCROLLS = 5
        private const val OVERLAY_COOLDOWN_MS = 3 * 60 * 1000L
        private const val NUDGE_COOLDOWN_MS = 30 * 1000L

        private val TARGET_PACKAGES = setOf(
            "com.instagram.android",
            "com.instagram.lite",
            "com.google.android.youtube",
            "com.zhiliaoapp.musically",   // TikTok (global)
            "com.ss.android.ugc.trill",   // TikTok (Asia)
            "com.twitter.android",        // X
            "com.twitter.android.lite"
        )
    }
}