# Lucid — Dynamic Cognitive Pacing: Technical Project Report

**Application ID:** `com.lucid.cognitivepacing`  
**Platform:** Android (Min SDK 26 / Target SDK 34)  
**Tech Stack:** Kotlin, Jetpack Compose, Material 3, Room Database (SQLite WAL), Kotlin Coroutines & `StateFlow`, TensorFlow Lite (`org.tensorflow:tensorflow-lite:2.16.1`)

---

## 1. Executive Summary

**Lucid** is a privacy-first, edge-AI Android digital wellbeing system designed to interrupt compulsive short-form video and social media consumption ("doomscrolling") without resorting to rigid, binary app lockouts. Grounded in Dual-Process Theory, Lucid monitors interaction cadence locally via Android's `AccessibilityService` and `UsageStatsManager`, evaluates behavioral trajectories every 2 seconds using an on-device float16-quantized unrolled LSTM (`lstm.tflite`, 69,556 bytes) with a deterministic heuristic fallback, and delivers graded, choice-preserving microboundaries (`LEVEL_1_NUDGE` floating pill or `LEVEL_2_OVERLAY` 3s/5s/8s countdown).

All sensing, feature engineering, persistence, and ML inference execute 100% on-device. No screen text, media content, or raw telemetry ever leaves the device.

---

## 2. Problem Statement & Theoretical Foundation

### 2.1 Problem Statement
Modern social media and short-form video platforms (Instagram, YouTube, TikTok, X) leverage variable-reward feed mechanics that induce **compulsive, automatic consumption** ("doomscrolling"). Conventional digital wellbeing tools rely on hard app lockouts or static daily time limits, which frequently trigger psychological reactance, user frustration, and high bypass or uninstall rates.

### 2.2 Behavioral Science & Design Principles
* **Dual-Process Theory (System 1 vs. System 2):** Compulsive scrolling operates in fast, automatic, habit-driven **System 1** cognition. Lucid introduces calibrated **microboundaries** (temporal and interactive friction) that interrupt automaticity without locking the user out, nudging a shift into deliberate, reflective **System 2** decision-making.
* **Choice Architecture over Prohibition:** Rather than blocking apps, Lucid presents a transparent choice at the moment of passive drift—allowing the user either to leave the session intentionally or to continue after a brief cognitive pause.
* **Privacy-by-Design (Edge-Only Telemetry):** Behavioral interaction telemetry is sensitive. Lucid processes 100% of sensing, feature engineering, and inference locally on-device.

### 2.3 Target Project Outcomes
1. **Restored Cognitive Agency:** Microboundaries shift users from automatic (System 1) to reflective (System 2) thinking.
2. **Reduced Passive Screen Time:** Interrupts mindless habit loops without the psychological frustration associated with total app bans.
3. **Adaptive Intervention Optimization:** Dynamically scales intervention timing and friction duration (`3s` / `5s` / `8s`) based on real-time behavioral trajectories rather than static thresholds.
4. **Privacy-Preserving Telemetry:** Processes scroll and typing cadence signals securely on-device without centralized cloud servers.

---

## 3. System Architecture & Tech Stack

### 3.1 Core Stack & Configuration
* **Language & UI:** Kotlin, Jetpack Compose, Material 3 (Dark theme via `LucidTheme.kt`, custom branding `ic_lucid_logo.png` / `L U C I D`).
* **SDK & Service Specs:** Min SDK 26, Target SDK 34 (`FOREGROUND_SERVICE_TYPE_SPECIAL_USE`).
* **Persistence:** Room Database (`LucidDatabase` v2, database name `"lucid_database"`, Write-Ahead Logging `WAL` enabled, non-destructive `MIGRATION_1_2`) + `SharedPreferences`.
* **Concurrency:** Kotlin Coroutines & `StateFlow` (`Dispatchers.Default` for 2s polling and ML inference, `Dispatchers.IO` for Room writes, `Dispatchers.Main` for `WindowManager` overlays).
* **On-Device ML:** TensorFlow Lite (`org.tensorflow:tensorflow-lite:2.16.1`), float16-quantized unrolled LSTM (`app/src/main/res/assets/lstm.tflite`), zero-copy memory-mapped via `MappedByteBuffer` (`noCompress += "tflite"`).

### 3.2 Six-Layer Pipeline Architecture

```mermaid
flowchart TD
    L1["Layer 1: Privacy-First Sensing\n(LucidAccessibilityService.kt)"] --> L2["Layer 2: Orchestration & 60s Sliding Window\n(LucidPacingService.kt, 2s loop)"]
    L2 --> L3["Layer 3: Safety Guardrails & User Controls\n(SafetySkipChecker, PauseManager, AppWhitelistManager)"]
    L3 -->|Safe to Evaluate| L4["Layer 4: Hybrid Decision Engine\n(MLInferenceEngine.kt / HeuristicEngine.kt)"]
    L4 -->|LEVEL_1_NUDGE| L5A["Layer 5: Top Floating Pill\n(FloatingNudgePillManager.kt)"]
    L4 -->|LEVEL_2_OVERLAY| L5B["Layer 5: Full-Screen Microboundary\n(FrictionOverlayManager.kt)"]
    L2 --> DB[("Room DB: lucid_database v2\n(telemetry_logs, intervention_logs)")]
    L5B -->|Helpful / Too Early Feedback| DB
    DB --> L6["Layer 6: Dashboard, Analytics & Settings\n(DashboardScreen, CognitiveLoadCalculator, SettingsScreen)"]
```

---

## 4. End-to-End Implementation Details

### 4.1 Layer 1: Privacy-First Sensing (`LucidAccessibilityService.kt`)
* **Captured Events:** `onAccessibilityEvent` switches exclusively on `AccessibilityEvent.TYPE_VIEW_SCROLLED` and `AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED`, and updates `_currentActivePackage` from `evt.packageName`.
* **Gesture Debouncing:** 300ms debounce window on scroll callbacks (`System.currentTimeMillis() - lastScrollTimestamp < 300`) to prevent double-counting single physical swipes across custom containers.
* **Noise Filtering:** Filters `"com.android.systemui"` and `"android"`.
* **Accessibility Config Note:** `accessibility_service_config.xml` declares `typeWindowStateChanged` and `canRetrieveWindowContent="true"`, though `onAccessibilityEvent` only processes scroll and text-changed events and does not scrape screen content.
* **Exposed State:** `sessionScrollCount`, `sessionTypingCount`, daily cumulative counters (`scrollCount`, `typingCount`), per-app event map (`AppEventCount`), and `currentActivePackage`.

### 4.2 Layer 2: Persistent Orchestration & Sliding Window (`LucidPacingService.kt`)
* **Execution Model:** `START_STICKY` foreground service (`FOREGROUND_SERVICE_TYPE_SPECIAL_USE`) running a 2-second polling loop (`LOOP_DELAY_MS = 2_000L`).
* **Dual-Source App Tracking:** Combines `UsageStatsManager.queryEvents()` (`ACTIVITY_RESUMED`) with `LucidAccessibilityService.currentActivePackage`.
* **Noise Filtering (`isIgnoredPackage`):** Excludes blank packages (`pkg.isBlank()`), `IGNORED_PACKAGES` (`"com.android.systemui"`, `"android"`), Lucid's own `packageName`, and the active system IME keyboard (`Settings.Secure.DEFAULT_INPUT_METHOD`) so keyboard popups do not falsely reset sessions. *(Note: `LucidPacingService.isIgnoredPackage()` does **not** exclude default home launchers; launcher filtering is applied only for UI display in `UiIgnoreList.isIgnoredForUi()`).*
* **60-Second Monotonic Sliding Window:** Computes `windowScrolls` over `SCROLL_WINDOW_MS = 60_000L` via `ArrayDeque<Pair<Long, Int>>` indexed by `SystemClock.elapsedRealtime()`.
* **I/O-Throttled Persistence & Retention:** Writes `TelemetryEntity` to Room only when package, scroll, or typing state changes. Prunes records older than `RETENTION_MS = 24h` at `PRUNE_INTERVAL_MS = 1h`.

### 4.3 Layer 3: Safety Guardrails & User Controls
* **`SafetySkipChecker.kt`:** Gated by `FeatureFlags.ENABLE_SAFETY_SKIP_CHECKS`. Suppresses interventions if:
  * `PauseManager.isPaused` is active ("Pause for 1 hour" / "Pause until tomorrow"),
  * `AppWhitelistManager.isWhitelisted` is true for the active package,
  * `packageName in NAVIGATION_PACKAGES` (`"com.google.android.apps.maps"`, `"com.waze"`, `"com.here.app.maps"`, `"com.sygic.aura"`), or
  * `TelephonyManager.callState != TelephonyManager.CALL_STATE_IDLE` (active phone call).
* **`SensitivityManager.kt`:** Scales ML intervention thresholds across three user modes:
  * `GENTLE`: `1.5f`
  * `BALANCED`: `1.0f`
  * `STRICT`: `0.6f`

### 4.4 Layer 4: Hybrid Decision & On-Device LSTM Inference

#### Target Applications
Both `HeuristicEngine` and `SettingsScreen` target the following social/short-form platforms (7 package identifiers across 4 platforms):
* **Instagram:** `com.instagram.android`, `com.instagram.lite`
* **YouTube:** `com.google.android.youtube`
* **TikTok:** `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`
* **X (Twitter):** `com.twitter.android`, `com.twitter.android.lite`

#### On-Device LSTM (`MLInferenceEngine.kt`)
Gated by `FeatureFlags.ENABLE_LSTM_PACING` (`true`). Loads `lstm.tflite` (with fallback filename `lucid_pacing_lstm.tflite`) via zero-copy `MappedByteBuffer`.
* **Input Tensor:** `[1, 15, 6]` (left-zero-padded rolling trajectory of `SEQ_LEN = 15` steps × 2s tick = 30 seconds) with 6 normalized features:
  1. `delta_scrolls`: `(tickScrollDelta / 4.0f).coerceIn(0f, 1f)`
  2. `delta_typing`: `(tickTypingDelta / 8.0f).coerceIn(0f, 1f)`
  3. `window_scroll_rate`: `(windowScrolls / 35.0f).coerceIn(0f, 1.5f)`
  4. `session_duration`: `ln(1.0 + sessionDurationSec) / ln(1.0 + 7200.0)` (2-hour log cap)
  5. `post_overlay_recency`: Linear decay `1.0f -> 0.0f` over 10 minutes following overlay cooldown expiration (`0.0f` during the 3-minute cooldown or if none)
  6. `circadian_night`: `0.5f * (1f + cos(2 * PI * (hour - 1) / 24.0))` (peaking at 1:00 AM)
* **Model Architecture:** Unrolled 32-unit `LSTM` (`unroll=True` for pure built-in TFLite ops without `Select-TF-Ops`) -> `Dropout` -> `Dense(16, relu)` -> `Dense(1, sigmoid)` outputting `riskScore` (`0.0f..1.0f`).
* **Thresholding & Sensitivity Scaling:**
  * Base thresholds: `BASE_NUDGE_RISK_THRESHOLD = 0.50f`, `BASE_OVERLAY_RISK_THRESHOLD = 0.75f`.
  * Scaled by `SensitivityManager` multiplier `mult`:
    * Nudge threshold: `(0.50f * mult).coerceIn(0.25f, 0.85f)` → **0.75** (`GENTLE`), **0.50** (`BALANCED`), **0.30** (`STRICT`).
    * Overlay threshold: `(0.75f * mult).coerceIn(0.40f, 0.95f)` → **0.95** (`GENTLE`), **0.75** (`BALANCED`), **0.45** (`STRICT`).
* **Dynamic Countdown Mapping:**
  * `LEVEL_1_NUDGE`: `0s`
  * `LEVEL_2_OVERLAY`:
    * `8s` if `rawRiskScore >= 0.92f || windowScrolls >= 30`
    * `5s` if `rawRiskScore >= 0.82f`
    * `3s` otherwise

#### Deterministic Fallback & Cooldowns (`HeuristicEngine.kt` & `FeatureFlags.kt`)
* **Fallback Thresholds:** `NUDGE_SCROLLS = 2`, `OVERLAY_SCROLLS = 5` (evaluated against `windowScrolls` over the 60s window, with a hardcoded `5s` overlay countdown). Returns `NONE` if `typing > 0` or package is not in the 7 `TARGET_PACKAGES`.
* **Cooldowns:** `OVERLAY_COOLDOWN_MS = 180_000L` (3 minutes, persisted in `lucid_heuristics_prefs` using monotonic `SystemClock.elapsedRealtime()`) and `NUDGE_COOLDOWN_MS = 30_000L` (30 seconds, in-memory).
* **Important Codebase Observations:**
  1. `FeatureFlags.BYPASS_OVERLAY_COOLDOWN` is currently set to `true`, which bypasses both overlay and nudge cooldowns in `HeuristicEngine.evaluate()`.
  2. The `MLInferenceEngine` path in `LucidPacingService` does **not** enforce `OVERLAY_COOLDOWN_MS` or `NUDGE_COOLDOWN_MS` (`lastOverlayAt` only feeds feature `[4] post_overlay_recency`, which remains `0.0f` during the 3-minute cooldown window).
  3. `HeuristicEngine` does not apply `SensitivityManager.getScaledThresholds()` (only `MLInferenceEngine` uses `SensitivityManager`).

### 4.5 Layer 5: Graded Friction UX (`WindowManager` Overlays)
* **Level 1 Nudge (`FloatingNudgePillManager.kt`):**
  * Window: `TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL | FLAG_LAYOUT_IN_SCREEN | FLAG_HARDWARE_ACCELERATED`, top-center (`y = 100`).
  * Behavior: `KEYBOARD_TAP` haptic feedback, `2500ms` visible duration + `300ms` `fadeOut`.
  * Copy: `"Mindful Pacing"` / `"Active scrolling in $appName"`.
* **Level 2 Microboundary (`FrictionOverlayManager.kt`):**
  * Window: `TYPE_APPLICATION_OVERLAY` (or `TYPE_PHONE` pre-O), `PixelFormat.TRANSLUCENT`, flags `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL | FLAG_LAYOUT_IN_SCREEN | FLAG_HARDWARE_ACCELERATED`, `LONG_PRESS` haptic feedback.
  * Copy & Controls:
    * Badge: `"Mindful Pacing"`
    * Headline: `"Take a breath"`
    * Body: `"You've been scrolling in $appName for a while."` (or `"You've been scrolling for a while."` if blank)
    * Countdown label: `"Seconds remaining in your pause"` → `"Ready to proceed?"`
    * Primary button (disabled until `timeLeft <= 0`): `"Continue in ${timeLeft}s…"` → `"Continue scrolling"`
    * Secondary `OutlinedButton` (`exitToHome` via `Intent.ACTION_MAIN` + `Intent.CATEGORY_HOME`): `"Leave session"`
    * Post-overlay feedback (gated by `ENABLE_POST_OVERLAY_FEEDBACK`): `"Was this microboundary helpful?"` with `"Helpful"` / `"Too Early"` `FilterChip`s logged to `InterventionLogEntity`.

### 4.6 Layer 6: Presentation Layer, Analytics & Onboarding
* **Entry & Navigation (`MainActivity.kt`):** Routes between `"onboarding"` (`PermissionOnboardingScreen`) and `"dashboard"` (`DashboardScreen`) based on `lucid_prefs.onboarding_completed` and all 3 required permissions; restores daily counters via `initOrRestoreState` / `checkAndResetIfNewDay`; starts `LucidPacingService` via `ContextCompat.startForegroundService`.
* **Screens (`ui/screens/`):**
  * `PermissionOnboardingScreen.kt`: `"Set up Lucid"`, `"Setup progress"` (`"$grantedCount of 3 granted"`), 3 permission cards (`"App Usage Access"`, `"Display Over Apps"`, `"Accessibility Access"`) with `"Granted"` / `"Action required"` badges and `"Grant permission"` buttons, `ON_RESUME` lifecycle auto-refresh, and `"Launch Lucid"` (or `"$remainingCount permissions remaining"`) CTA.
  * `DashboardScreen.kt`: Renders `DashboardTopBar` (status `"Setup required"` / `"Paused"` / `"Engine active"`, `"Pause"`/`"Resume"` dropdown with `"Pause for 1 hour"`, `"Pause until tomorrow"`, `"Resume pacing"`, and overflow menu with `"Settings"`, `"Reset stats"`), `CognitiveLoadHeroCard`, `OverviewCard`, `WhyOverlayCard`, `InterventionLogCard` (if `ENABLE_INTERVENTION_LOGGING`), and `"App activity"` list (`AppEventCard` or empty-state card).
  * `SettingsScreen.kt`: `"Lucid Settings"`, `"Intervention sensitivity"` (`SingleChoiceSegmentedButtonRow`: `Gentle` 1.5x, `Balanced` 1.0x, `Strict` 0.6x), `"Custom app exclusions"` (4 target platforms), `"Data & privacy"` (`"Export telemetry data (CSV)"` via `Intent.ACTION_SEND` `"text/csv"`), and `"Delete all Lucid data"` with `"Delete all Lucid data?"` `AlertDialog`.
* **Components, Theme & ViewModel:**
  * `ui/components/`: `AppEventCard.kt`, `CognitiveLoadHeroCard.kt`, `DashboardTopBar.kt`, `InterventionLogCard.kt`, `OverviewCard.kt`, `ResetConfirmationDialog.kt`, `WhyOverlayCard.kt`.
  * `ui/theme/LucidTheme.kt`: `LucidColors` (background `#121212`, surface `#1D1D1D`, surfaceVariant `#27242E`, primary `#B388FF`, primaryContainer `#38265C`, success `#66BB6A`, warning `#FFB74D`, error `#EF5350`).
  * `ui/viewmodels/DashboardViewModel.kt`.
* **Cognitive Load Formula (`CognitiveLoadCalculator.kt`):**
  ```kotlin
  scrollRatePerMin = (scrolls * 60f) / sessionDurationSeconds.coerceAtLeast(1)
  score = ((scrollRatePerMin * 0.6f) + (scrolls * 0.25f) + (typing * 0.15f)).toInt().coerceIn(0, 100)
  ```
  * Gauge progress clamped to `0.05f..1.0f`.
  * Classification boundaries: `LOW` (`< 20`), `MODERATE` (`20..50`), `HIGH` (`> 50`).

---

## 5. Database Schema & Migrations

**Database:** `LucidDatabase.kt` (Room v2, `"lucid_database"`, `JournalMode.WRITE_AHEAD_LOGGING`)

### 5.1 `telemetry_logs` (`TelemetryEntity.kt` & `TelemetryDao.kt`)
| Column | Type | Constraints / Default |
| :--- | :--- | :--- |
| `id` | `Long` | Primary Key (`autoGenerate = true`), default `0` |
| `timestamp` | `Long` | Not Null |
| `packageName` | `String` | Not Null |
| `scrollCount` | `Int` | Not Null |
| `typingCount` | `Int` | Not Null |
| `sessionDurationSeconds` | `Long` | Not Null |

* **DAO Operations:** `insertTelemetry` (`OnConflictStrategy.REPLACE`), `getRecentTelemetry(startTime)`, `clearOldLogs(thresholdTime)` (called hourly to prune records >24h).

### 5.2 `intervention_logs` (`InterventionLogEntity.kt` & `InterventionLogDao.kt`)
| Column | Type | Constraints / Default |
| :--- | :--- | :--- |
| `id` | `Long` | Primary Key (`autoGenerate = true`), default `0` |
| `timestamp` | `Long` | Not Null |
| `packageName` | `String` | Not Null |
| `level` | `String` | Not Null |
| `feedback` | `String?` | Nullable, default `null` |

* **DAO Operations:** `insertLog` (`OnConflictStrategy.REPLACE`), `getRecentLogs(limit = 50)`, `getLatestLog()`, `updateFeedback(id, feedback)`, `clearAllLogs()`.

### 5.3 Migration `MIGRATION_1_2`
```sql
CREATE TABLE IF NOT EXISTS `intervention_logs` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `timestamp` INTEGER NOT NULL,
  `packageName` TEXT NOT NULL,
  `level` TEXT NOT NULL,
  `feedback` TEXT
)
```

---

## 6. ML Training Pipeline, Assets & Evaluation Metrics

### 6.1 Verified Workspace Assets
* **Quantized TFLite Model:** `app/src/main/res/assets/lstm.tflite` — **69,556 bytes** (~67.9 KB).

### 6.2 Missing Workspace Artifacts & External Metrics
The Python training scripts (`generate_telemetry_data.py`, `train_lucid_lstm.py`), secondary asset (`lucid_pacing_lstm.tflite`), and saved training/logcat logs are **not present in this workspace**. Per strict reporting accuracy rules, unverified metrics are marked below for insertion from external logs:

* **Training Pipeline Configuration (from `Project_context.md`):** Leak-audited synthetic training pipeline (v2) using 12,000 synthetic sequences (~22% positive prevalence), symmetric post-overlay relapse/recovery sequences, 24-hour circadian coverage, mid-sequence regime shifts, and 60s sliding-window alignment.
* **Validation ROC-AUC:** `[NOT IN WORKSPACE - INSERT FROM EXTERNAL TRAINING/LOGCAT LOGS]`
* **Validation PR-AUC:** `[NOT IN WORKSPACE - INSERT FROM EXTERNAL TRAINING/LOGCAT LOGS]`
* **Logistic Regression Baseline AUC:** `[NOT IN WORKSPACE - INSERT FROM EXTERNAL TRAINING/LOGCAT LOGS]`
* **Leave-One-Archetype-Out Detection Rates:** `[NOT IN WORKSPACE - INSERT FROM EXTERNAL TRAINING/LOGCAT LOGS]`
* **Recorded On-Device Inference Latency Logs (`Log.d("LucidML", ...)`):** `[NOT IN WORKSPACE - INSERT FROM EXTERNAL TRAINING/LOGCAT LOGS]` *(Note: `ROADMAP_CHECKPOINTS.md` Checkpoint 10 records `<5ms` target validation, but raw logcat outputs are not in the workspace).*

---

## 7. Development Roadmap & Verification Status

All 10 checkpoints across Phases 1–3 in `ROADMAP_CHECKPOINTS.md` are marked complete (`[x]`):
* **Phase 1 (Checkpoints 01–04):** Manifest permissions & SDK 34 `specialUse` foreground service, permission onboarding with `SharedPreferences` persistence, 300ms-debounced `LucidAccessibilityService`, and `START_STICKY` 2s `LucidPacingService` polling loop.
* **Phase 2 (Checkpoints 05–07):** Room DB v2 + `MIGRATION_1_2` + WAL, `WindowManager` overlays (`FrictionOverlayManager`, `FloatingNudgePillManager`), `SafetySkipChecker`, `HeuristicEngine`, `PauseManager`, `SensitivityManager`, `AppWhitelistManager`, `CognitiveLoadCalculator`, and `SettingsScreen`.
* **Phase 3 (Checkpoints 08–10):** v2 feature normalization, embedded `lstm.tflite` (69,556 bytes), `MLInferenceEngine` integration on `Dispatchers.Default`, dynamic `3s`/`5s`/`8s` countdowns, heuristic fallback, and `mlEngine.close()` teardown.

---

## 8. Future Scope

1. **Federated Learning for Cross-Device Personalization:** Confirmed **strictly Future Work** (zero references in `.kt`, `.xml`, `.py`, or Gradle source files). Future iterations may aggregate anonymized on-device model weight updates (e.g., driven by `"Helpful"` / `"Too Early"` post-overlay feedback in `intervention_logs`) without centralizing raw behavioral telemetry.
2. **Production Cooldown Hardening:** Disable `FeatureFlags.BYPASS_OVERLAY_COOLDOWN` (`true` -> `false`) and enforce `OVERLAY_COOLDOWN_MS` / `NUDGE_COOLDOWN_MS` in the `MLInferenceEngine` path of `LucidPacingService` if strict post-intervention quiet periods are desired alongside `post_overlay_recency`.
3. **Launcher & Heuristic Sensitivity Alignment:** Consider excluding default home launchers in `LucidPacingService.isIgnoredPackage()` (matching `UiIgnoreList`) and applying `SensitivityManager` scaling to `HeuristicEngine` fallback thresholds.
