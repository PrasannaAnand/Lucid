package com.lucid.cognitivepacing.services

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * LucidAccessibilityService: Native Ingestion Engine
 * Tracks user interaction metrics while filtering system noise and debouncing gestures.
 * Persists daily metrics to SharedPreferences while exposing session counters for active heuristics.
 */
class LucidAccessibilityService : AccessibilityService() {

    private var lastScrollTimestamp = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        initOrRestoreState(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val evt = event ?: return
        val packageName = evt.packageName?.toString() ?: ""

        // 1. Filter out system navigation gestures and UI elements
        if (packageName == "com.android.systemui" || packageName == "android") {
            return
        }

        // Always check daily reset condition before recording events
        checkAndResetIfNewDay(applicationContext)

        if (packageName.isNotBlank()) {
            _currentActivePackage.value = packageName
        }

        when (evt.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                val currentTime = System.currentTimeMillis()
                // Debounce sub-view scroll events (fix double-counting within 300ms)
                if (currentTime - lastScrollTimestamp < 300) {
                    return
                }

                lastScrollTimestamp = currentTime
                _sessionScrollCount.value++
                incrementScroll(applicationContext, packageName)
                Log.d(TAG, "Scroll detected in $packageName (class: ${evt.className}). Session Scrolls: ${_sessionScrollCount.value} | Total Today: ${_scrollCount.value}")
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                _sessionTypingCount.value++
                incrementTyping(applicationContext, packageName)
                Log.d(TAG, "Typing detected in $packageName. Session Typing: ${_sessionTypingCount.value} | Total Today: ${_typingCount.value}")
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility Service Interrupted")
    }

    companion object {
        private const val TAG = "LucidTelemetry"
        private const val PREFS_NAME = "lucid_daily_telemetry_prefs"
        private const val KEY_LAST_DATE = "key_last_date"
        private const val KEY_SCROLL_COUNT = "key_scroll_count"
        private const val KEY_TYPING_COUNT = "key_typing_count"

        private val _scrollCount = MutableStateFlow(0)
        val scrollCount: StateFlow<Int> = _scrollCount.asStateFlow()

        private val _typingCount = MutableStateFlow(0)
        val typingCount: StateFlow<Int> = _typingCount.asStateFlow()

        private val _sessionScrollCount = MutableStateFlow(0)
        val sessionScrollCount: StateFlow<Int> = _sessionScrollCount.asStateFlow()

        private val _sessionTypingCount = MutableStateFlow(0)
        val sessionTypingCount: StateFlow<Int> = _sessionTypingCount.asStateFlow()

        private val _currentActivePackage = MutableStateFlow("")
        val currentActivePackage: StateFlow<String> = _currentActivePackage.asStateFlow()

        private val _appEventStats = MutableStateFlow<Map<String, AppEventCount>>(emptyMap())
        val appEventStats: StateFlow<Map<String, AppEventCount>> = _appEventStats.asStateFlow()

        data class AppEventCount(
            val scrolls: Int = 0,
            val typing: Int = 0
        )

        private fun getPrefs(context: Context): SharedPreferences {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }

        private fun getTodayDateString(): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        }

        /**
         * Restores daily state from SharedPreferences or initializes new day if necessary.
         */
        fun initOrRestoreState(context: Context) {
            val prefs = getPrefs(context)
            val today = getTodayDateString()
            val storedDate = prefs.getString(KEY_LAST_DATE, "")

            if (storedDate != today) {
                // New day or first run: Reset daily counters
                prefs.edit().clear()
                    .putString(KEY_LAST_DATE, today)
                    .putInt(KEY_SCROLL_COUNT, 0)
                    .putInt(KEY_TYPING_COUNT, 0)
                    .apply()
                _scrollCount.value = 0
                _typingCount.value = 0
                _sessionScrollCount.value = 0
                _sessionTypingCount.value = 0
                _appEventStats.value = emptyMap()
                Log.i(TAG, "New day detected ($today). Daily counters initialized to 0.")
            } else {
                // Same day: Restore saved counts
                _scrollCount.value = prefs.getInt(KEY_SCROLL_COUNT, 0)
                _typingCount.value = prefs.getInt(KEY_TYPING_COUNT, 0)

                // Restore app-wise stats
                val appMap = mutableMapOf<String, AppEventCount>()
                prefs.all.forEach { (key, value) ->
                    if (key.startsWith("app_scroll_") && value is Int) {
                        val pkg = key.removePrefix("app_scroll_")
                        val current = appMap[pkg] ?: AppEventCount()
                        appMap[pkg] = current.copy(scrolls = value)
                    } else if (key.startsWith("app_typing_") && value is Int) {
                        val pkg = key.removePrefix("app_typing_")
                        val current = appMap[pkg] ?: AppEventCount()
                        appMap[pkg] = current.copy(typing = value)
                    }
                }
                _appEventStats.value = appMap
                Log.i(TAG, "Restored daily counts for $today: Scrolls=${_scrollCount.value}, Typing=${_typingCount.value}, Apps=${appMap.size}")
            }
        }

        fun checkAndResetIfNewDay(context: Context) {
            val prefs = getPrefs(context)
            val today = getTodayDateString()
            val storedDate = prefs.getString(KEY_LAST_DATE, "")
            if (storedDate != today) {
                initOrRestoreState(context)
            }
        }

        /**
         * Resets active session counters when a new target session begins or when an overlay triggers.
         */
        fun resetSessionCounters() {
            _sessionScrollCount.value = 0
            _sessionTypingCount.value = 0
            Log.d(TAG, "Active session counters reset.")
        }

        fun resetCounters(context: Context) {
            resetSessionCounters()
            _scrollCount.value = 0
            _typingCount.value = 0
            _appEventStats.value = emptyMap()
            getPrefs(context).edit()
                .putInt(KEY_SCROLL_COUNT, 0)
                .putInt(KEY_TYPING_COUNT, 0)
                .apply()
            Log.d(TAG, "Telemetry counters reset.")
        }

        private fun incrementScroll(context: Context, packageName: String) {
            val newTotal = _scrollCount.value + 1
            _scrollCount.value = newTotal

            val currentMap = _appEventStats.value.toMutableMap()
            val appCount = currentMap[packageName] ?: AppEventCount()
            val updatedAppCount = appCount.copy(scrolls = appCount.scrolls + 1)
            currentMap[packageName] = updatedAppCount
            _appEventStats.value = currentMap

            getPrefs(context).edit()
                .putInt(KEY_SCROLL_COUNT, newTotal)
                .putInt("app_scroll_$packageName", updatedAppCount.scrolls)
                .apply()
        }

        private fun incrementTyping(context: Context, packageName: String) {
            val newTotal = _typingCount.value + 1
            _typingCount.value = newTotal

            val currentMap = _appEventStats.value.toMutableMap()
            val appCount = currentMap[packageName] ?: AppEventCount()
            val updatedAppCount = appCount.copy(typing = appCount.typing + 1)
            currentMap[packageName] = updatedAppCount
            _appEventStats.value = currentMap

            getPrefs(context).edit()
                .putInt(KEY_TYPING_COUNT, newTotal)
                .putInt("app_typing_$packageName", updatedAppCount.typing)
                .apply()
        }
    }
}
