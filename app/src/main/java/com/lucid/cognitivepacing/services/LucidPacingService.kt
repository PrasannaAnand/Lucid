package com.lucid.cognitivepacing.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.lucid.cognitivepacing.data.LucidDatabase
import com.lucid.cognitivepacing.data.TelemetryEntity
import com.lucid.cognitivepacing.engine.FrictionLevel
import com.lucid.cognitivepacing.engine.HeuristicEngine
import com.lucid.cognitivepacing.ui.overlay.FrictionOverlayManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * LucidPacingService: Persistent Foreground Service
 * Orchestrates telemetry collection, data persistence, and heuristic evaluation.
 */
class LucidPacingService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

    private val _currentPackage = MutableStateFlow("Initializing...")
    val currentPackage = _currentPackage.asStateFlow()

    private lateinit var database: LucidDatabase
    private lateinit var engine: HeuristicEngine

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = LucidDatabase.getDatabase(this)
        engine = HeuristicEngine(this)
        
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        startTelemetryLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "LucidPacingService Started")
        // Return START_STICKY to ensure the service restarts if killed by the OS
        return START_STICKY
    }

    private fun startTelemetryLoop() {
        serviceScope.launch {
            val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val telemetryDao = database.telemetryDao()
            
            while (isActive) {
                try {
                    // 1. Capture Foreground Package transitions from UsageStatsManager
                    val endTime = System.currentTimeMillis()
                    val startTime = endTime - 2000
                    val events = usageStatsManager.queryEvents(startTime, endTime)
                    val event = UsageEvents.Event()
                    
                    var latestPkg = _currentPackage.value
                    while (events.hasNextEvent()) {
                        events.getNextEvent(event)
                        if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                            latestPkg = event.packageName
                        }
                    }

                    val accessibilityPkg = LucidAccessibilityService.currentActivePackage.value
                    if (accessibilityPkg.isNotBlank() && accessibilityPkg != "com.android.systemui" && accessibilityPkg != "android") {
                        latestPkg = accessibilityPkg
                    }
                    
                    if (latestPkg != _currentPackage.value) {
                        Log.i(TAG, "App transition detected: ${_currentPackage.value} -> $latestPkg")
                        _currentPackage.value = latestPkg
                        // Reset session counters on package transition to evaluate new app session
                        LucidAccessibilityService.resetSessionCounters()
                    }

                    // 2. Read live session deltas and total daily metrics
                    val sessionScrolls = LucidAccessibilityService.sessionScrollCount.value
                    val sessionTyping = LucidAccessibilityService.sessionTypingCount.value
                    val dailyScrolls = LucidAccessibilityService.scrollCount.value
                    val dailyTyping = LucidAccessibilityService.typingCount.value
                    
                    Log.d("LucidTelemetry", "Telemetry Snapshot | App: $latestPkg | Session Scrolls: $sessionScrolls | Session Typing: $sessionTyping | Daily Scrolls: $dailyScrolls")

                    // 3. Persistence: Log session telemetry to Room DB on Dispatchers.IO
                    withContext(Dispatchers.IO) {
                        telemetryDao.insertTelemetry(
                            TelemetryEntity(
                                timestamp = endTime,
                                packageName = latestPkg,
                                scrollCount = dailyScrolls,
                                typingCount = dailyTyping,
                                sessionDurationSeconds = 2
                            )
                        )
                        
                        // Periodically prune logs older than 24 hours
                        val pruneThreshold = endTime - (24 * 60 * 60 * 1000L)
                        telemetryDao.clearOldLogs(pruneThreshold)
                    }

                    // 4. ALWAYS evaluate heuristic logic using active session deltas
                    val frictionLevel = engine.evaluate(latestPkg, sessionScrolls, sessionTyping)

                    when (frictionLevel) {
                        FrictionLevel.LEVEL_2_OVERLAY -> {
                            Log.w("LucidTelemetry", "LEVEL_2_OVERLAY triggered for $latestPkg! Dispatching to Main Thread.")
                            withContext(Dispatchers.Main) {
                                if (Settings.canDrawOverlays(applicationContext)) {
                                    FrictionOverlayManager.showOverlay(applicationContext)
                                    LucidAccessibilityService.resetSessionCounters()
                                } else {
                                    Log.e("LucidTelemetry", "Cannot draw overlay: Missing SYSTEM_ALERT_WINDOW permission at runtime!")
                                }
                            }
                        }
                        FrictionLevel.LEVEL_1_NUDGE -> {
                            Log.i("LucidTelemetry", "LEVEL_1_NUDGE triggered for $latestPkg.")
                            withContext(Dispatchers.Main) {
                                Toast.makeText(applicationContext, "Mindful Pacing: Active scrolling detected.", Toast.LENGTH_SHORT).show()
                            }
                        }
                        FrictionLevel.NONE -> {
                            // No action required
                        }
                    }
                } catch (e: Exception) {
                    // Harden against unexpected crashes in the polling loop
                    Log.e(TAG, "Error in telemetry loop: ${e.message}", e)
                }
                
                delay(2000)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Lucid Pacing Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors cognitive pacing metrics"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Lucid Cognitive Pacing is Active")
            .setContentText("Monitoring user interaction for cognitive optimization.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
        instance = null
        Log.i(TAG, "LucidPacingService Destroyed")
    }

    companion object {
        private const val TAG = "LucidTelemetry"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "lucid_pacing_channel"
        
        @Volatile
        private var instance: LucidPacingService? = null
        
        fun currentPackageFlow() = instance?._currentPackage?.asStateFlow()
    }
}
