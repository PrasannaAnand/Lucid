# Project Context: Lucid — Dynamic Cognitive Pacing

> **Purpose:** Ground-truth architectural, behavioral, and technical context for generating the formal project report.
> **Rule for Report Agent:** Do not assume or fabricate metrics, formulas, or unverified features. Wherever `[VERIFY IN CODEBASE]` appears, inspect the referenced files in the workspace and insert exact values.

---

## 1. Core Ideation & Theoretical Foundation (Initial Vision)

### 1.1 Problem Statement
Modern social media and short-form video platforms (e.g., Instagram Reels, YouTube Shorts, TikTok, X) exploit variable-reward feed mechanics that induce **compulsive, automatic consumption** ("doomscrolling"). Existing digital wellbeing tools rely on rigid, binary interventions—such as hard app lockouts or static daily time limits—which trigger psychological reactance, user frustration, and high uninstall or bypass rates.

### 1.2 Behavioral Science & Design Principles
* **Dual-Process Theory (System 1 vs. System 2):** Compulsive scrolling operates in fast, automatic, habit-driven **System 1** cognition. Lucid introduces calibrated **microboundaries** (temporal and interactive friction) that interrupt automaticity without locking the user out, nudging a shift into deliberate, reflective **System 2** decision-making.
* **Choice Architecture over Prohibition:** Instead of blocking apps, Lucid presents a transparent choice at the moment of passive drift—allowing the user either to exit intentionally or to continue after a brief cognitive pause.
* **Privacy-by-Design (Edge-Only Telemetry):** Behavioral interaction telemetry is sensitive. Lucid processes 100% of sensing, feature engineering, and ML inference locally on-device—never scraping screen text/media and never transmitting raw interaction logs to a central server.

### 1.3 Target Project Outcomes
1. **Restored Cognitive Agency:** Microboundaries shift users from automatic (System 1) to reflective (System 2) thinking.
2. **Reduced Passive Screen Time:** Interrupts mindless habit loops without the psychological frustration associated with total app bans.
3. **Adaptive Intervention Optimization:** Dynamically scales intervention timing and friction duration (3s / 5s / 8s) based on real-time behavioral trajectories rather than static thresholds. *(Note: Cross-device Federated Learning personalization is part of the broader architectural vision; verify in codebase whether it is scoped strictly as Future Work).*
4. **Privacy-Preserving Telemetry:** Processes sensitive scroll and typing cadence signals securely on-device without centralized cloud servers.

---

## 2. System Architecture & Tech Stack

* **Application ID:** `com.lucid.cognitivepacing`
* **Language & UI:** Kotlin, Jetpack Compose, Material 3 (Dark theme with purple accent, custom branding `ic_lucid_logo.png` / `L U C I D`).
* **SDK & Service Specs:** Min SDK 26, Target SDK 34 (`FOREGROUND_SERVICE_TYPE_SPECIAL_USE`).
* **Persistence:** Room Database (`LucidDatabase` v2 with non-destructive `MIGRATION_1_2` and Write-Ahead Logging `WAL`) + `SharedPreferences`.
* **Concurrency:** Kotlin Coroutines & `StateFlow` (`Dispatchers.Default` for 2s polling & ML inference, `Dispatchers.IO` for Room writes, `Dispatchers.Main` for `WindowManager` overlays).
* **On-Device ML:** TensorFlow Lite (`org.tensorflow:tensorflow-lite:2.16.1`), float16-quantized unrolled LSTM (`lstm.tflite`), zero-copy memory-mapped via `MappedByteBuffer` (`noCompress += "tflite"`).

---

## 3. End-to-End Pipeline & Implemented Modules

### 3.1 Layer 1: Privacy-First Sensing (`LucidAccessibilityService.kt`)
* **Captured Events:** Exclusively `AccessibilityEvent.TYPE_VIEW_SCROLLED` and `AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED`.
* **Gesture Debouncing:** 300ms debounce window on scroll callbacks to prevent double-counting single physical swipes across custom containers (e.g., Meta Litho `ComponentHost`, `ViewPager`).
* **Explicit Privacy Exclusions (NOT Captured):** Does **not** capture `TYPE_VIEW_CLICKED` (taps), pixel scroll velocity/distance deltas, screen content/UI text, or screen-unlock broadcasts (`ACTION_USER_PRESENT`).
* **Exposed State:** `sessionScrollCount`, `sessionTypingCount`, daily cumulative counters (`scrollCount`, `typingCount`), per-app event map (`AppEventCount`), and `currentActivePackage`.

### 3.2 Layer 2: Persistent Orchestration & Sliding Window (`LucidPacingService.kt`)
* **Execution Model:** `START_STICKY` foreground service running a 2-second polling loop (`LOOP_DELAY_MS = 2_000L`).
* **Dual-Source App Tracking:** Combines gapless `UsageStatsManager.queryEvents()` (`ACTIVITY_RESUMED`) with `LucidAccessibilityService.currentActivePackage`.
* **Noise Filtering (`isIgnoredPackage`):** Excludes blank packages, `"android"`, `"com.android.systemui"`, Lucid's own package, default home launchers, and the active system IME keyboard (`Settings.Secure.DEFAULT_INPUT_METHOD`) so keyboard popups do not falsely reset sessions. Resets session counters and rolling ML buffers upon valid app transitions.
* **60-Second Monotonic Sliding Window:** Computes `windowScrolls` over `SCROLL_WINDOW_MS = 60_000L` via `ArrayDeque<Pair<Long, Int>>` indexed by `SystemClock.elapsedRealtime()`.
* **I/O-Throttled Persistence:** Writes `TelemetryEntity` to Room only when package, scroll, or typing state changes; prunes records older than 24 hours once per hour.

### 3.3 Layer 3: Safety Guardrails & User Controls
* **`SafetySkipChecker.kt`:** Suppresses all interventions during active phone calls (`TelephonyManager`), active navigation apps (e.g., Google Maps, Waze), active user pauses (`PauseManager.kt` — "Pause 1h / until tomorrow"), or custom user-excluded apps (`AppWhitelistManager.kt`).
* **`SensitivityManager.kt`:** Scales intervention thresholds across three user modes: `GENTLE` (`1.5x`), `BALANCED` (`1.0x`), and `STRICT` (`0.6x`).

### 3.4 Layer 4: Hybrid Decision & On-Device LSTM Inference
* **Target Applications:** Instagram (`com.instagram.android`, `com.instagram.lite`), YouTube (`com.google.android.youtube`), TikTok (`com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`), and X/Twitter (`com.twitter.android`, `com.twitter.android.lite`).
* **On-Device LSTM (`MLInferenceEngine.kt`, gated by `FeatureFlags.ENABLE_LSTM_PACING`):**
  * **Input Tensor:** `[1, 15, 6]` representing a 30-second rolling trajectory (`SEQ_LEN = 15` steps × 2s tick) with 6 normalized features:
    1. `delta_scrolls`: `(tickScrollDelta / 4.0f).coerceIn(0f, 1f)`
    2. `delta_typing`: `(tickTypingDelta / 8.0f).coerceIn(0f, 1f)`
    3. `window_scroll_rate`: `(windowScrolls / 35.0f).coerceIn(0f, 1.5f)`
    4. `session_duration`: Log-scaled `ln(1.0 + sessionDurationSec) / ln(1.0 + 7200.0)` (2-hour cap)
    5. `post_overlay_recency`: Linear decay `1.0f -> 0.0f` over 10 minutes following overlay cooldown expiration (`0.0f` if none)
    6. `circadian_night`: Cosine wave `0.5f * (1f + cos(2 * PI * (hour - 1) / 24.0))` peaking at 1:00 AM
  * **Model Architecture:** Unrolled 32-unit `LSTM` (`unroll=True` for pure built-in TFLite ops without `Select-TF-Ops`) -> `Dropout` -> `Dense(16, relu)` -> `Dense(1, sigmoid)` outputting `riskScore` (`0.0f..1.0f`) in `< 5 ms`.
  * **Leak-Audited Synthetic Training Pipeline (v2):** Trained on 12,000 synthetic sequences with class weighting (~22% positive prevalence), symmetric post-overlay relapse/recovery sequences, 24-hour circadian coverage across both classes, mid-sequence regime shifts, and deterministic 60s sliding-window alignment to eliminate train/serve skew.
  * **Dynamic Actuation Mapping:** Maps `riskScore` (adjusted by `SensitivityManager`) to `LEVEL_1_NUDGE` or `LEVEL_2_OVERLAY` with dynamic countdown durations: `3s` (moderate-high risk), `5s` (standard compulsive loop), or `8s` (severe velocity / post-overlay relapse, `riskScore >= 0.92f` or `windowScrolls >= 30`).
* **Deterministic Fallback & Cooldown Manager (`HeuristicEngine.kt`):**
  * Pure, side-effect-free evaluator (`evaluate()` / `evaluateAll()`) decoupled from UI state; cooldowns persist only after `markShown()` confirms visual delivery.
  * Uses tamper-proof monotonic `SystemClock.elapsedRealtime()` (immune to wall-clock manipulation) to enforce a **3-minute persistent overlay cooldown** (`OVERLAY_COOLDOWN_MS = 180_000L`, triggered only by `LEVEL_2_OVERLAY`) and a **30-second per-package nudge debounce** (`NUDGE_COOLDOWN_MS = 30_000L`).
  * Automatically takes over if `ENABLE_LSTM_PACING` is disabled or `lstm.tflite` fails to load.

### 3.5 Layer 5: Graded Friction UX (`WindowManager` Overlays)
* **Level 1 Nudge (`FloatingNudgePillManager.kt`):** Top-aligned, non-modal floating Compose pill (`TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_TOUCH_MODAL`) with haptic tick and 2.5s auto-dismiss.
* **Level 2 Microboundary (`FrictionOverlayManager.kt`):** Full-screen hardware-accelerated translucent Compose overlay (`FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_HARDWARE_ACCELERATED`), context-aware copy (*"You've been passively scrolling in [AppName]"*), dynamic countdown (`3s` / `5s` / `8s`), dual choice-architecture actions (**"Exit App"** -> `Intent.ACTION_MAIN` Home; **"Continue"** -> disabled until countdown reaches `0`), and post-overlay feedback chips (**"Helpful"** / **"Too Early"**) logged to `InterventionLogEntity`.

### 3.6 Layer 6: Dashboard, Transparency & Onboarding UI
* **Dashboard & Analytics:** Hero Cognitive Load ring gauge (`CognitiveLoadCalculator.kt`), real app icons/labels via `PackageManager` (cached) with system-app display filtering, intervention history logs, and cooldown/monitoring status chips.
* **Settings & Privacy (`SettingsScreen.kt`):** Sensitivity selector, custom app whitelist manager, pause controls, CSV telemetry export, and one-tap data deletion.
* **Onboarding (`PermissionOnboardingScreen.kt`):** Step-by-step permission progress (`Usage Stats`, `Display Over Other Apps`, `Accessibility Service`), per-permission on-device privacy disclosures, and `ON_RESUME` lifecycle auto-detection.

---

## 4. Codebase Verification Prompts (Fill Exact Details Before Writing Report)

Before generating the final report, run these targeted inspections across the workspace to populate exact implementation details without guessing:

1. **Database Schema & Migrations (`TelemetryEntity.kt`, `InterventionLogEntity.kt`, `LucidDatabase.kt`):**
   > *Prompt:* Inspect `TelemetryEntity.kt`, `InterventionLogEntity.kt`, `TelemetryDao.kt`, `InterventionLogDao.kt`, and `LucidDatabase.kt`. List the exact column names, data types, defaults, and `MIGRATION_1_2` SQL statements for inclusion in the System Design / Database Schema section.

2. **Exact ML Risk Thresholds & Countdown Mapping (`MLInferenceEngine.kt` & `HeuristicEngine.kt`):**
   > *Prompt:* Inspect `MLInferenceEngine.kt` and `HeuristicEngine.kt`. Extract the exact `riskScore` threshold cutoffs for `LEVEL_1_NUDGE` vs. `3s`, `5s`, and `8s` `LEVEL_2_OVERLAY`, how `SensitivityManager` scales them, and the current fallback scroll constants (`NUDGE_SCROLLS`, `OVERLAY_SCROLLS`).

3. **Cognitive Load Formula (`CognitiveLoadCalculator.kt`):**
   > *Prompt:* Inspect `CognitiveLoadCalculator.kt` and extract the exact mathematical formula, weights, and Low/Moderate/High cutoff boundaries used to render the Dashboard Cognitive Load gauge.

4. **Training & Evaluation Metrics (`generate_telemetry_data.py` & `train_lucid_lstm.py`):**
   > *Prompt:* Check the workspace for `generate_telemetry_data.py`, `train_lucid_lstm.py`, `lucid_pacing_lstm.tflite` / `lstm.tflite`, and any saved training logs. Extract the exact validation ROC-AUC, PR-AUC, Logistic Regression baseline AUC, Leave-One-Archetype-Out detection rates, quantized `.tflite` file size (KB), and any recorded on-device inference latency logs (`Log.d("LucidML", ...)`).

5. **UI Composables & Federated Learning Scope (`MainActivity.kt` & UI package):**
   > *Prompt:* List all Compose screen/component files under `com.lucid.cognitivepacing.ui` to document the presentation layer accurately, and confirm whether Federated Learning appears anywhere in code or should be documented strictly under Future Scope.