package com.lucid.cognitivepacing.config

/**
 * Global feature flags for Lucid UI/UX enhancements.
 * Each feature is behind a boolean flag so it can be enabled or disabled during testing.
 */
object FeatureFlags {
    /** Phase 1: Enables PackageManager app label and icon caching to prevent UI stutter. */
    const val ENABLE_APP_INFO_CACHE = true

    /** Phase 1: Enables UI filtering to exclude launchers, SystemUI, IME keyboards, and Lucid itself. */
    const val ENABLE_UI_IGNORE_FILTERING = true

    /** Phase 1: Enables zero-state hints (e.g. "No typing detected yet"). */
    const val ENABLE_ZERO_STATE_HINTS = true

    /** Phase 1: Enables read-only access to HeuristicEngine thresholds and cooldown status. */
    const val ENABLE_READONLY_ENGINE_STATE = true

    /** Test flag: Set to true to bypass overlay cooldown during rapid manual testing. */
    const val BYPASS_OVERLAY_COOLDOWN = true

    /** Phase 2: Enables Cognitive Load ring/gauge in the hero card. */
    const val ENABLE_COGNITIVE_LOAD_GAUGE = true

    /** Phase 2: Enables Intervention logging to Room DB. */
    const val ENABLE_INTERVENTION_LOGGING = false /** 🐍 */

    /** Phase 2: Enables Pause controls (Pause 1h / until tomorrow). */
    const val ENABLE_PAUSE_CONTROLS = true

    /** Phase 3: Enables sleek top-aligned floating pill overlay for Level 1 Nudges. */
    const val ENABLE_FLOATING_NUDGE_PILL = true

    /** Phase 3: Enables safety checks (skips overlays during calls or navigation apps). */
    const val ENABLE_SAFETY_SKIP_CHECKS = true

    /** Phase 3: Enables post-overlay feedback (Helpful / Too early). */
    const val ENABLE_POST_OVERLAY_FEEDBACK = true

    /** Phase 4: Enables sensitivity scaling (Gentle / Balanced / Strict). */
    const val ENABLE_SENSITIVITY_SELECTOR = true

    /** Phase 4: Enables settings screen and custom app whitelist management. */
    const val ENABLE_SETTINGS_SCREEN = true

    /** Checkpoints 09 & 10: Enables TFLite LSTM inference for dynamic friction and countdown. */
    const val ENABLE_LSTM_PACING = true
}
