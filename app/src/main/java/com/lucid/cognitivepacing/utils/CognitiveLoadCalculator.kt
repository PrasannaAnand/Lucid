package com.lucid.cognitivepacing.utils

import androidx.compose.ui.graphics.Color

enum class CognitiveLoadLevel(val label: String, val color: Color) {
    LOW("Low", Color(0xFF4CAF50)),
    MODERATE("Moderate", Color(0xFFFFB300)),
    HIGH("High", Color(0xFFFF5252))
}

data class CognitiveLoadInfo(
    val level: CognitiveLoadLevel,
    val score: Int,
    val progress: Float, // 0.0f to 1.0f
    val description: String
)

/**
 * Isolated, documented cognitive load formula.
 * Evaluates real-time interaction metrics:
 * - Scroll rate per minute (weight: 0.6)
 * - Absolute scroll count (weight: 0.25)
 * - Typing activity / bursts (weight: 0.15)
 */
fun computeCognitiveLoad(
    scrolls: Int,
    sessionDurationSeconds: Long,
    typing: Int
): CognitiveLoadInfo {
    val durationSec = sessionDurationSeconds.coerceAtLeast(1)
    val scrollRatePerMin = (scrolls * 60f) / durationSec

    // Load score formula
    val scoreRaw = (scrollRatePerMin * 0.6f) + (scrolls * 0.25f) + (typing * 0.15f)
    val score = scoreRaw.toInt().coerceIn(0, 100)
    val progress = (score / 100f).coerceIn(0.05f, 1.0f)

    return when {
        score < 20 -> CognitiveLoadInfo(
            level = CognitiveLoadLevel.LOW,
            score = score,
            progress = progress,
            description = "Pacing is balanced. Interaction rate is relaxed."
        )
        score in 20..50 -> CognitiveLoadInfo(
            level = CognitiveLoadLevel.MODERATE,
            score = score,
            progress = progress,
            description = "Moderate cognitive engagement detected. Mindful pacing active."
        )
        else -> CognitiveLoadInfo(
            level = CognitiveLoadLevel.HIGH,
            score = score,
            progress = progress,
            description = "High passive scrolling velocity. Microboundary interventions ready."
        )
    }
}
