# 🚀 Lucid Granular Development Roadmap & Integration Plan

Use this 10-checkpoint document to execute granular unit testing and verify system features before advancing.

---

## 🟢 Phase 1: Infrastructure, Permissions & Telemetry Ingestion

- [x] **Checkpoint 01: Build Configuration & Permissions Manifest**
  - [x] Target SDK 34, Min SDK 26, Jetpack Compose, Material3, Coroutines setup.
  - [x] Declare `PACKAGE_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `BIND_ACCESSIBILITY_SERVICE`.
  - [x] Declare `specialUse` foreground service type for API 34+.

- [x] **Checkpoint 02: Setup UI & State Persistence**
  - [x] `PermissionUtils.kt`: Native settings deep-linking and state checks.
  - [x] `PermissionOnboardingScreen.kt`: Material3 UI with real-time status badges, step progress counter ("Step X of 3 granted"), per-permission privacy assurances, and lifecycle auto-refresh on return from system settings.
  - [x] Save `onboarding_completed` in `SharedPreferences` to prevent returning to setup during app switching.

- [x] **Checkpoint 03: Accessibility Telemetry & Gesture Debouncing**
  - [x] `LucidAccessibilityService.kt`: Track `TYPE_VIEW_SCROLLED` and `TYPE_VIEW_TEXT_CHANGED`.
  - [x] Implement 300ms gesture debouncing to eliminate duplicate scroll events per swipe.
  - [x] Filter out `com.android.systemui` and `android` package noise.

- [x] **Checkpoint 04: Persistent Foreground Polling Engine**
  - [x] `LucidPacingService.kt`: `START_STICKY` foreground service with non-dismissible notification.
  - [x] `UsageStatsManager` polling loop running every 2s without process crashes or state loss.

---

## 🟢 Phase 2: Local Persistence, Overlay, Heuristics & UI/UX Polish

- [x] **Checkpoint 05: Local Storage (Room DB & Migrations)**
  - [x] Room DB setup (`TelemetryEntity`, `TelemetryDao`, `LucidDatabase`).
  - [x] `InterventionLogEntity` & `InterventionLogDao` for tracking historical interventions and post-overlay feedback.
  - [x] Room Migration `MIGRATION_1_2` (version 1 -> version 2) with Write-Ahead Logging (`WRITE_AHEAD_LOGGING`) and `Dispatchers.IO` dispatching.

- [x] **Checkpoint 06: WindowManager System Overlay Engine & Friction UX**
  - [x] `FrictionOverlayManager.kt`: Inflate Compose view via `TYPE_APPLICATION_OVERLAY`. Context-aware copy ("You've been passively scrolling in [AppName]"), 5s countdown timer, action buttons ("Exit App" / "Continue"), and post-overlay feedback chips ("Helpful / Too Early").
  - [x] `FloatingNudgePillManager.kt`: Level 1 top-aligned non-modal floating pill overlay with 2.5s auto-dismiss and haptic feedback.
  - [x] `SafetySkipChecker.kt`: Automatically skips interventions during active phone calls (`TelephonyManager`), active navigation apps (Google Maps, Waze), paused states, or user-whitelisted applications.

- [x] **Checkpoint 07: Targeted Heuristic Evaluation, Cooldown & Control**
  - [x] `HeuristicEngine.kt`: Monitor target social apps (Instagram, YouTube, TikTok, X).
  - [x] 3-minute post-intervention persistent cooldown, 30-second nudge debounce, and counter resets on app transitions.
  - [x] `PauseManager.kt`: Pause controls ("Pause 1h / until tomorrow").
  - [x] `SensitivityManager.kt`: Dynamic sensitivity scaling (`GENTLE` 1.5x, `BALANCED` 1.0x, `STRICT` 0.6x).
  - [x] `AppWhitelistManager.kt`: User-defined custom app exclusions.
  - [x] `CognitiveLoadCalculator.kt`: Isolated, documented cognitive load ring gauge formula (`computeCognitiveLoad()`).
  - [x] `SettingsScreen.kt`: Settings management, sensitivity selector, custom app whitelist, CSV telemetry data export, and delete all data.
  - [x] Custom Branding: App logo (`ic_lucid_logo.png`, `ic_launcher_foreground.png`) and custom typography header (`L U C I D`).

---

## 🟢 Phase 3: On-Device AI Pipeline & Deployment

- [x] **Checkpoint 08: Telemetry Normalization & Training Pipeline v2**
  - [x] Feature normalization pipeline aligned with v2 parameters: `delta_scrolls / 4.0`, `delta_typing / 8.0`, `window_scroll_rate / 35.0`, and log-scaled `session_duration` (`ln(1.0 + sessionDurationSec) / ln(1.0 + 7200.0)`).
  - [x] Circadian cosine wave (`0.5 * (1 + cos(2*PI*(hour-1)/24))`) and post-overlay recency linear decay over 10 minutes.

- [x] **Checkpoint 09: TensorFlow Lite Quantization & Asset Embedding**
  - [x] Embedded `lstm.tflite` into `app/src/main/res/assets/` with `noCompress += "tflite"` resource configuration.
  - [x] Implemented `MLInferenceEngine.kt` for zero-copy memory-mapped loading (`MappedByteBuffer`) and rolling 15-step (`SEQ_LEN = 15`) feature buffering.

- [x] **Checkpoint 10: End-to-End ML Inference Integration & Field Testing**
  - [x] Integrated `MLInferenceEngine.evaluateML()` inside `LucidPacingService` polling loop on `Dispatchers.Default` background thread.
  - [x] Validated on-device inference latency (<5ms) and mapped predicted risk scores to dynamic friction levels (`LEVEL_1_NUDGE`, `LEVEL_2_OVERLAY`) and dynamic countdown durations (`3s`, `5s`, `8s`).
  - [x] Deterministic fallback to `HeuristicEngine` if ML inference is disabled or model asset is missing.
  - [x] Clean lifecycle teardown via `mlEngine.close()` in `onDestroy()`.
