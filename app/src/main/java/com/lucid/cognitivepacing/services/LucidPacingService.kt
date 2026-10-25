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
import android.util.Log
import androidx.core.app.NotificationCompat
import com.lucid.cognitivepacing.data.LucidDatabase
import com.lucid.cognitivepacing.data.TelemetryEntity
import com.lucid.cognitivepacing.engine.HeuristicEngine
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
                    
                    if (latestPkg != _currentPackage.value) {
                        _currentPackage.value = latestPkg
                    }

                    // 2. Aggregate telemetry from Accessibility Service metrics
                    val scrolls = LucidAccessibilityService.scrollCount.value
                    val typing = LucidAccessibilityService.typingCount.value
                    
                    Log.i(TAG, "Telemetry Snapshot | App: $latestPkg | Scrolls: $scrolls | Typing: $typing")

                    // 3. Persistence: Log session telemetry to Room DB
                    telemetryDao.insertTelemetry(
                        TelemetryEntity(
                            timestamp = endTime,
                            packageName = latestPkg,
                            scrollCount = scrolls,
                            typingCount = typing,
                            sessionDurationSeconds = 2
                        )
                    )

                    // 4. Intervention: Evaluate via Heuristic Engine
                    val interventionTriggered = engine.evaluate(latestPkg, scrolls, typing)
                    
                    if (interventionTriggered) {
                        // Reset counters when overlay is triggered to prevent immediate re-trigger
                        LucidAccessibilityService.resetCounters()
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
