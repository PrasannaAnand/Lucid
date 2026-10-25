package com.lucid.cognitivepacing.services

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * LucidAccessibilityService: Native Ingestion Engine
 * Tracks user interaction metrics while filtering system noise and debouncing gestures.
 */
class LucidAccessibilityService : AccessibilityService() {

    private var lastScrollTimestamp = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val evt = event ?: return
        val packageName = evt.packageName?.toString() ?: ""

        // 1. Filter out system navigation gestures and UI elements
        if (packageName == "com.android.systemui" || packageName == "android") {
            return
        }

        when (evt.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                val currentTime = System.currentTimeMillis()
                // Debounce sub-view scroll events (fix double-counting)
                if (currentTime - lastScrollTimestamp < 300) {
                    return
                }

                val className = evt.className?.toString() ?: ""
                val scrollableContainerKeywords = listOf("RecyclerView", "ScrollView", "ViewPager", "AbsListView")
                
                // 2. Filter to only increment if it's a known scrollable container
                if (scrollableContainerKeywords.any { className.contains(it) }) {
                    lastScrollTimestamp = currentTime
                    _scrollCount.value++
                    Log.d(TAG, "Scroll detected in $className ($packageName). Total: ${_scrollCount.value}")
                }
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                _typingCount.value++
                Log.d(TAG, "Typing detected in $packageName. Total: ${_typingCount.value}")
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility Service Interrupted")
    }

    companion object {
        private const val TAG = "LucidTelemetry"

        private val _scrollCount = MutableStateFlow(0)
        val scrollCount: StateFlow<Int> = _scrollCount.asStateFlow()

        private val _typingCount = MutableStateFlow(0)
        val typingCount: StateFlow<Int> = _typingCount.asStateFlow()

        /**
         * Clears counters to prevent overcounting across sessions.
         */
        fun resetCounters() {
            _scrollCount.value = 0
            _typingCount.value = 0
            Log.d(TAG, "Telemetry counters reset.")
        }
    }
}
