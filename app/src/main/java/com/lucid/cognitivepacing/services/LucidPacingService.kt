package com.lucid.cognitivepacing.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.lucid.cognitivepacing.config.FeatureFlags
import com.lucid.cognitivepacing.data.InterventionLogEntity
import com.lucid.cognitivepacing.data.LucidDatabase
import com.lucid.cognitivepacing.data.TelemetryEntity
import com.lucid.cognitivepacing.engine.FrictionLevel
import com.lucid.cognitivepacing.engine.HeuristicEngine
import com.lucid.cognitivepacing.engine.Intervention
import com.lucid.cognitivepacing.engine.MLInferenceEngine
import com.lucid.cognitivepacing.engine.SessionStats
import com.lucid.cognitivepacing.ui.overlay.FloatingNudgePillManager
import com.lucid.cognitivepacing.ui.overlay.FrictionOverlayManager
import com.lucid.cognitivepacing.utils.AppInfoCache
import com.lucid.cognitivepacing.utils.SafetySkipChecker
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * LucidPacingService: Persistent Foreground Service
 * Orchestrates telemetry collection, data persistence, heuristic evaluation,
 * and TFLite LSTM inference for dynamic friction and overlay duration control.
 */
class LucidPacingService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    private val _currentPackage = MutableStateFlow("Initializing...")
    val currentPackage = _currentPackage.asStateFlow()

    private lateinit var database: LucidDatabase
    private lateinit var engine: HeuristicEngine
    private lateinit var mlEngine: MLInferenceEngine

    private var lastPruneTimestamp = 0L

    @Volatile
    private var cachedDefaultLauncherPackage: String? = null
    @Volatile
    private var defaultLauncherResolvedAt: Long = -LAUNCHER_CACHE_TTL_MS

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = LucidDatabase.getDatabase(this)
        engine = HeuristicEngine(this)
        mlEngine = MLInferenceEngine(this)

        createNotificationChannel()
        startAsForeground()
        startTelemetryLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "LucidPacingService Started")
        return START_STICKY
    }

    private fun startAsForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground service: ${e.message}", e)
        }
    }

    /** Packages that must never count as "the app the user is in". */
    private fun isIgnoredPackage(pkg: String): Boolean {
        if (pkg.isBlank() || pkg in IGNORED_PACKAGES || pkg == packageName) return true
        if (pkg == getDefaultLauncherPackage()) return true
        val ime = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
        return pkg == ime
    }

    private fun getDefaultLauncherPackage(): String? {
        val now = SystemClock.elapsedRealtime()
        if (now - defaultLauncherResolvedAt < LAUNCHER_CACHE_TTL_MS) {
            return cachedDefaultLauncherPackage
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolvedPackage = packageManager.resolveActivity(
            homeIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        cachedDefaultLauncherPackage = resolvedPackage
        defaultLauncherResolvedAt = now
        return resolvedPackage
    }

    private fun startTelemetryLoop() {
        serviceScope.launch {
            val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val telemetryDao = database.telemetryDao()
            val interventionDao = database.interventionLogDao()

            var lastQueryEnd = System.currentTimeMillis() - LOOP_DELAY_MS
            var nudgedAtScrolls = 0
            var permissionWarned = false

            var sessionStartElapsedMs = SystemClock.elapsedRealtime()
            var lastOverlayTimestamp = 0L
            var prevSessionScrolls = 0
            var prevSessionTyping = 0

            // Last persisted snapshot: write only on change.
            var writtenPkg = ""
            var writtenScrolls = -1
            var writtenTyping = -1

            // Sliding-window scroll samples: (elapsedRealtime, sessionScrolls)
            val samples = ArrayDeque<Pair<Long, Int>>()

            fun resetLocalState() {
                nudgedAtScrolls = 0
                prevSessionScrolls = 0
                prevSessionTyping = 0
                sessionStartElapsedMs = SystemClock.elapsedRealtime()
                samples.clear()
                mlEngine.resetSessionState()
            }

            fun scrollsInWindow(now: Long, current: Int): Int {
                if (samples.isNotEmpty() && current < samples.last().second) {
                    samples.clear()
                    prevSessionScrolls = 0
                    prevSessionTyping = 0
                }
                samples.addLast(now to current)
                while (samples.size >= 2 && now - samples[1].first >= SCROLL_WINDOW_MS) samples.removeFirst()
                return current - samples.first().second
            }

            while (isActive) {
                try {
                    // 1. Capture foreground package transitions (gapless query window)
                    val endTime = System.currentTimeMillis()
                    val nowElapsed = SystemClock.elapsedRealtime()

                    if (lastQueryEnd > endTime) {
                        lastQueryEnd = endTime - LOOP_DELAY_MS
                    }
                    val events = usageStatsManager.queryEvents(lastQueryEnd, endTime)
                    lastQueryEnd = endTime
                    val event = UsageEvents.Event()

                    var latestPkg = _currentPackage.value
                    while (events.hasNextEvent()) {
                        events.getNextEvent(event)
                        if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED &&
                            !isIgnoredPackage(event.packageName)
                        ) {
                            latestPkg = event.packageName
                        }
                    }

                    val accessibilityPkg = LucidAccessibilityService.currentActivePackage.value
                    if (!isIgnoredPackage(accessibilityPkg)) {
                        latestPkg = accessibilityPkg
                    }

                    if (latestPkg != _currentPackage.value) {
                        Log.i(TAG, "App transition detected: ${_currentPackage.value} -> $latestPkg")
                        _currentPackage.value = latestPkg
                        LucidAccessibilityService.resetSessionCounters()
                        resetLocalState()
                    }

                    // 2. Read live session deltas and daily metrics
                    val sessionScrolls = LucidAccessibilityService.sessionScrollCount.value
                    val sessionTyping = LucidAccessibilityService.sessionTypingCount.value
                    val dailyScrolls = LucidAccessibilityService.scrollCount.value
                    val dailyTyping = LucidAccessibilityService.typingCount.value
                    val windowScrolls = scrollsInWindow(nowElapsed, sessionScrolls)

                    val tickScrollDelta = (sessionScrolls - prevSessionScrolls).coerceAtLeast(0)
                    val tickTypingDelta = (sessionTyping - prevSessionTyping).coerceAtLeast(0)
                    prevSessionScrolls = sessionScrolls
                    prevSessionTyping = sessionTyping

                    val sessionDurationSec = ((nowElapsed - sessionStartElapsedMs) / 1000).coerceAtLeast(1)

                    Log.d(TAG, "Snapshot | $latestPkg | window=$windowScrolls session=$sessionScrolls typing=$sessionTyping daily=$dailyScrolls")

                    // 3. Persistence (only on change) + hourly prune
                    val changed = latestPkg != writtenPkg ||
                            dailyScrolls != writtenScrolls ||
                            dailyTyping != writtenTyping
                    val shouldPrune = endTime - lastPruneTimestamp > PRUNE_INTERVAL_MS

                    if (changed || shouldPrune) {
                        withContext(Dispatchers.IO) {
                            if (changed) {
                                telemetryDao.insertTelemetry(
                                    TelemetryEntity(
                                        timestamp = endTime,
                                        packageName = latestPkg,
                                        scrollCount = dailyScrolls,
                                        typingCount = dailyTyping,
                                        sessionDurationSeconds = sessionDurationSec
                                    )
                                )
                            }
                            if (shouldPrune) {
                                telemetryDao.clearOldLogs(endTime - RETENTION_MS)
                            }
                        }
                        if (changed) {
                            writtenPkg = latestPkg
                            writtenScrolls = dailyScrolls
                            writtenTyping = dailyTyping
                        }
                        if (shouldPrune) lastPruneTimestamp = endTime
                    }

                    // 4. Evaluate (ML or Heuristic fallback) and act with Safety Skip Validation
                    val skipIntervention = SafetySkipChecker.shouldSkipIntervention(applicationContext, latestPkg)

                    if (!skipIntervention) {
                        val appLabel = AppInfoCache.getAppInfo(applicationContext, latestPkg).appName

                        val mlResult = if (FeatureFlags.ENABLE_LSTM_PACING && engine.isTargetApp(latestPkg)) {
                            mlEngine.evaluateML(
                                packageName = latestPkg,
                                tickScrollDelta = tickScrollDelta,
                                tickTypingDelta = tickTypingDelta,
                                windowScrolls = windowScrolls,
                                sessionDurationSeconds = sessionDurationSec,
                                lastOverlayAt = lastOverlayTimestamp
                            )
                        } else null

                        val rawFrictionLevel: FrictionLevel
                        val countdownSeconds: Int

                        if (mlResult != null && mlResult.level != FrictionLevel.NONE) {
                            rawFrictionLevel = mlResult.level
                            countdownSeconds = mlResult.countdownSeconds
                            Log.d(TAG, "ML Driven Intervention | Level: $rawFrictionLevel | Countdown: ${countdownSeconds}s | RiskScore: ${mlResult.riskScore}")
                        } else {
                            rawFrictionLevel = engine.evaluate(latestPkg, SessionStats(windowScrolls, sessionTyping))
                            countdownSeconds = 5
                        }

                        val frictionLevel = when {
                            engine.isOverlayInCooldown() -> FrictionLevel.NONE
                            rawFrictionLevel == FrictionLevel.LEVEL_1_NUDGE && engine.isNudgeInCooldown(latestPkg) -> FrictionLevel.NONE
                            else -> rawFrictionLevel
                        }

                        when (frictionLevel) {
                            FrictionLevel.LEVEL_2_OVERLAY -> {
                                val canDraw = Settings.canDrawOverlays(applicationContext)
                                if (canDraw) {
                                    permissionWarned = false
                                    var logId = -1L
                                    if (FeatureFlags.ENABLE_INTERVENTION_LOGGING) {
                                        logId = withContext(Dispatchers.IO) {
                                            interventionDao.insertLog(
                                                InterventionLogEntity(
                                                    timestamp = endTime,
                                                    packageName = latestPkg,
                                                    level = "LEVEL_2_OVERLAY"
                                                )
                                            )
                                        }
                                    }
                                    withContext(Dispatchers.Main) {
                                        FrictionOverlayManager.showOverlay(
                                            context = applicationContext,
                                            appName = appLabel,
                                            logId = logId,
                                            countdownSeconds = countdownSeconds
                                        )
                                    }
                                    engine.markShown(Intervention(latestPkg, FrictionLevel.LEVEL_2_OVERLAY))
                                    lastOverlayTimestamp = nowElapsed
                                    LucidAccessibilityService.resetSessionCounters()
                                    resetLocalState()
                                } else if (!permissionWarned) {
                                    permissionWarned = true
                                    Log.e(TAG, "Cannot draw overlay: missing SYSTEM_ALERT_WINDOW permission")
                                }
                            }
                            FrictionLevel.LEVEL_1_NUDGE -> {
                                if (sessionScrolls > nudgedAtScrolls) {
                                    if (FeatureFlags.ENABLE_INTERVENTION_LOGGING) {
                                        withContext(Dispatchers.IO) {
                                            interventionDao.insertLog(
                                                InterventionLogEntity(
                                                    timestamp = endTime,
                                                    packageName = latestPkg,
                                                    level = "LEVEL_1_NUDGE"
                                                )
                                            )
                                        }
                                    }
                                    withContext(Dispatchers.Main) {
                                        if (FeatureFlags.ENABLE_FLOATING_NUDGE_PILL) {
                                            FloatingNudgePillManager.showPill(applicationContext, appName = appLabel)
                                        } else {
                                            Toast.makeText(
                                                applicationContext,
                                                "Mindful Pacing: Active scrolling in $appLabel",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    engine.markShown(Intervention(latestPkg, FrictionLevel.LEVEL_1_NUDGE))
                                    nudgedAtScrolls = sessionScrolls
                                }
                            }
                            FrictionLevel.NONE -> Unit
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Error in telemetry loop: ${e.message}", e)
                }

                delay(LOOP_DELAY_MS)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Lucid Pacing Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Monitors cognitive pacing metrics" }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Lucid Cognitive Pacing is Active")
            .setContentText("Monitoring user interaction for cognitive optimization.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
        mlEngine.close()
        instance = null
        Log.i(TAG, "LucidPacingService Destroyed")
    }

    companion object {
        private const val TAG = "LucidTelemetry"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "lucid_pacing_channel"

        private const val LOOP_DELAY_MS = 2_000L
        private const val SCROLL_WINDOW_MS = 60_000L
        private const val PRUNE_INTERVAL_MS = 60 * 60 * 1000L
        private const val RETENTION_MS = 24 * 60 * 60 * 1000L
        private const val LAUNCHER_CACHE_TTL_MS = 60_000L

        private val IGNORED_PACKAGES = setOf("com.android.systemui", "android")

        @Volatile
        private var instance: LucidPacingService? = null

        fun currentPackageFlow() = instance?._currentPackage?.asStateFlow()
    }
}
