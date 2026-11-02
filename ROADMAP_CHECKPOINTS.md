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
  - [x] `PermissionOnboardingScreen.kt`: Material3 UI with real-time status badges.
  - [x] Save `onboarding_completed` in `SharedPreferences` to prevent returning to setup during app switching.

- [x] **Checkpoint 03: Accessibility Telemetry & Gesture Debouncing**
  - [x] `LucidAccessibilityService.kt`: Track `TYPE_VIEW_SCROLLED` and `TYPE_VIEW_TEXT_CHANGED`.
  - [x] Implement 300ms gesture debouncing to eliminate duplicate scroll events per swipe.
  - [x] Filter out `com.android.systemui` and `android` package noise.

- [x] **Checkpoint 04: Persistent Foreground Polling Engine**
  - [x] `LucidPacingService.kt`: `START_STICKY` foreground service with non-dismissible notification.
  - [x] `UsageStatsManager` polling loop running every 2s without process crashes or state loss.

---

## 🟢 Phase 2: Local Persistence, Overlay & Heuristics

- [x] **Checkpoint 05: Local Storage (Room DB Integration)**
  - [x] Room DB setup (`TelemetryEntity`, `TelemetryDao`, `LucidDatabase`).
  - [x] Bugfix/Verify: Ensured reliable insertion with `OnConflictStrategy.REPLACE`, Write-Ahead Logging (`WRITE_AHEAD_LOGGING`), and `Dispatchers.IO` dispatching.

- [x] **Checkpoint 06: WindowManager System Overlay Engine**
  - [x] `FrictionOverlayManager.kt`: Inflate Compose view via `TYPE_APPLICATION_OVERLAY`.
  - [x] Bugfix/Verify: Confirmed smooth view removal and clean lifecycle teardown (`ON_DESTROY`, `viewModelStore.clear()`, `disposeComposition()`) without memory leaks.

- [x] **Checkpoint 07: Targeted Heuristic Evaluation & Cooldown Rules**
  - [x] `HeuristicEngine.kt`: Monitor target social apps (Instagram, YouTube, TikTok, X).
  - [x] Bugfix/Verify: 30+ scroll trigger with 0 typing, 3-minute post-intervention persistent cooldown, and automatic counter resets on window package transitions.

---

## 🔴 Phase 3: On-Device AI Pipeline & Deployment

- [ ] **Checkpoint 08: Synthetic Telemetry Generation & Python LSTM Training**
  - [ ] Execute `generate_telemetry_data.py` to create 10,000 synthetic micro-session CSV sequences.
  - [ ] Execute `train_lucid_lstm.py` to train 32-hidden-dim LSTM sequence classifier.

- [ ] **Checkpoint 09: TensorFlow Lite Quantization & Asset Embedding**
  - [ ] Export trained model to `lucid_pacing_lstm.tflite` (float16 quantization).
  - [ ] Embed `.tflite` into `app/src/main/assets/` and implement `MLInferenceEngine.kt`.

- [ ] **Checkpoint 10: End-to-End ML Inference Integration & Field Testing**
  - [ ] Connect `MLInferenceEngine.predict()` inside `LucidPacingService` polling loop.
  - [ ] Validate on-device inference latency (<5ms) and trigger friction overlays on predicted compulsive loops.
