package com.lucid.cognitivepacing.engine

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.lucid.cognitivepacing.config.FeatureFlags
import com.lucid.cognitivepacing.utils.SensitivityManager
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.ArrayDeque
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.ln

data class MLInferenceResult(
    val level: FrictionLevel,
    val countdownSeconds: Int,
    val riskScore: Float,
    val latencyMs: Long
)

/**
 * MLInferenceEngine: On-Device TFLite Inference Engine for Compulsive Loop Prediction.
 * Evaluates a 15-step sequence of v2 normalized telemetry features to predict risk scores
 * and dynamically adjust intervention timing and overlay countdown duration.
 */
class MLInferenceEngine(private val context: Context) {

    private var interpreter: Interpreter? = null
    private val sessionFeatureBuffer = ArrayDeque<FloatArray>()

    init {
        initInterpreter()
    }

    private fun initInterpreter() {
        if (!FeatureFlags.ENABLE_LSTM_PACING) return

        try {
            val modelBuffer = loadModelFile(context, MODEL_FILENAME)
                ?: loadModelFile(context, FALLBACK_MODEL_FILENAME)

            if (modelBuffer != null) {
                val options = Interpreter.Options().apply {
                    setNumThreads(2)
                }
                interpreter = Interpreter(modelBuffer, options)
                Log.i(TAG, "TFLite LSTM model loaded successfully.")
            } else {
                Log.w(TAG, "TFLite model asset not found ($MODEL_FILENAME / $FALLBACK_MODEL_FILENAME). MLInferenceEngine will fall back to HeuristicEngine.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TFLite Interpreter: ${e.message}", e)
            interpreter = null
        }
    }

    private fun loadModelFile(context: Context, filename: String): MappedByteBuffer? {
        return try {
            val fileDescriptor = context.assets.openFd(filename)
            FileInputStream(fileDescriptor.fileDescriptor).use { inputStream ->
                val fileChannel = inputStream.channel
                val startOffset = fileDescriptor.startOffset
                val declaredLength = fileDescriptor.declaredLength
                fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Resets the rolling feature buffer when an active app package transition occurs or session counters reset.
     */
    fun resetSessionState() {
        synchronized(sessionFeatureBuffer) {
            sessionFeatureBuffer.clear()
        }
    }

    /**
     * Ingests current tick metrics, constructs the 6 v2-normalized features, buffers the 15-step sequence,
     * runs TFLite inference, and maps the predicted risk score to FrictionLevel and dynamic countdownSeconds.
     */
    fun evaluateML(
        packageName: String,
        tickScrollDelta: Int,
        tickTypingDelta: Int,
        windowScrolls: Int,
        sessionDurationSeconds: Long,
        lastOverlayAt: Long
    ): MLInferenceResult? {
        val activeInterpreter = interpreter ?: return null
        if (!FeatureFlags.ENABLE_LSTM_PACING) return null

        val now = SystemClock.elapsedRealtime()

        // 1. Build 6 v2-normalized feature vector
        val featureVector = FloatArray(FEATURE_COUNT)

        // [0] delta_scrolls: tick scroll delta / 4.0f (clamped 0..1)
        featureVector[0] = (tickScrollDelta / 4.0f).coerceIn(0.0f, 1.0f)

        // [1] delta_typing: tick typing delta / 8.0f (clamped 0..1)
        featureVector[1] = (tickTypingDelta / 8.0f).coerceIn(0.0f, 1.0f)

        // [2] window_scroll_rate: 60s sliding window scrolls / 35.0f (clamped 0..1.5)
        featureVector[2] = (windowScrolls / 35.0f).coerceIn(0.0f, 1.5f)

        // [3] session_duration: ln(1.0 + sessionDurationSec) / ln(1.0 + 7200.0) (clamped 0..1)
        featureVector[3] = (ln(1.0 + sessionDurationSeconds) / LOG_MAX_SESSION_DURATION).toFloat().coerceIn(0.0f, 1.0f)

        // [4] post_overlay_recency: linear decay 1.0 -> 0.0 over 10 min after cooldown expires (0.0 if none)
        featureVector[4] = calculatePostOverlayRecency(now, lastOverlayAt)

        // [5] circadian_night: 0.5 * (1 + cos(2*PI*(hour-1)/24))
        featureVector[5] = calculateCircadianNight()

        // 2. Buffer step vector into rolling 15-step sequence
        synchronized(sessionFeatureBuffer) {
            sessionFeatureBuffer.addLast(featureVector)
            while (sessionFeatureBuffer.size > SEQ_LEN) {
                sessionFeatureBuffer.removeFirst()
            }
        }

        // 3. Construct input array [1, 15, 6] with left zero-padding if buffer < 15
        val input = Array(1) { Array(SEQ_LEN) { FloatArray(FEATURE_COUNT) } }
        synchronized(sessionFeatureBuffer) {
            val list = sessionFeatureBuffer.toList()
            val padOffset = SEQ_LEN - list.size
            for (i in list.indices) {
                input[0][padOffset + i] = list[i]
            }
        }

        val output = Array(1) { FloatArray(1) }

        // 4. Run TFLite Inference & measure latency
        val startInferenceTime = SystemClock.elapsedRealtime()
        try {
            activeInterpreter.run(input, output)
        } catch (e: Exception) {
            Log.e(TAG, "TFLite inference execution failed: ${e.message}", e)
            return null
        }
        val latencyMs = SystemClock.elapsedRealtime() - startInferenceTime

        val rawRiskScore = output[0][0].coerceIn(0.0f, 1.0f)
        Log.d(TAG, "TFLite Inference v2 | App: $packageName | RiskScore: $rawRiskScore | Latency: ${latencyMs}ms")

        // 5. Apply Sensitivity Manager Multiplier & Map Risk Score to Friction Level & Dynamic Countdown
        val sensitivity = SensitivityManager.getSensitivity(context)
        val scaledNudgeThreshold = (BASE_NUDGE_RISK_THRESHOLD * sensitivity.multiplier).coerceIn(0.25f, 0.85f)
        val scaledOverlayThreshold = (BASE_OVERLAY_RISK_THRESHOLD * sensitivity.multiplier).coerceIn(0.40f, 0.95f)

        val level: FrictionLevel
        val countdownSeconds: Int

        when {
            rawRiskScore >= scaledOverlayThreshold -> {
                level = FrictionLevel.LEVEL_2_OVERLAY
                countdownSeconds = when {
                    rawRiskScore >= 0.92f || windowScrolls >= 30 -> 8 // High risk / severe relapse / extreme velocity
                    rawRiskScore >= 0.82f -> 5                        // Standard compulsive loop
                    else -> 3                                          // Moderate-high risk quick microboundary
                }
            }
            rawRiskScore >= scaledNudgeThreshold -> {
                level = FrictionLevel.LEVEL_1_NUDGE
                countdownSeconds = 0
            }
            else -> {
                level = FrictionLevel.NONE
                countdownSeconds = 0
            }
        }

        return MLInferenceResult(
            level = level,
            countdownSeconds = countdownSeconds,
            riskScore = rawRiskScore,
            latencyMs = latencyMs
        )
    }

    private fun calculatePostOverlayRecency(now: Long, lastOverlayAt: Long): Float {
        if (lastOverlayAt <= 0L) return 0.0f
        val elapsed = now - lastOverlayAt
        val cooldownMs = 3 * 60 * 1000L // 3 minutes
        val postCooldownDecayMs = 10 * 60 * 1000L // 10 minutes linear decay

        if (elapsed < cooldownMs) return 0.0f // Cooldown active

        val timePastCooldown = elapsed - cooldownMs
        if (timePastCooldown >= postCooldownDecayMs) return 0.0f

        return (1.0f - (timePastCooldown.toFloat() / postCooldownDecayMs)).coerceIn(0.0f, 1.0f)
    }

    private fun calculateCircadianNight(): Float {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return (0.5f * (1.0f + cos(2.0 * Math.PI * (hour - 1) / 24.0))).toFloat().coerceIn(0.0f, 1.0f)
    }

    fun close() {
        try {
            interpreter?.close()
            interpreter = null
            resetSessionState()
            Log.i(TAG, "MLInferenceEngine closed successfully.")
        } catch (e: Exception) {
            Log.e(TAG, "Error closing TFLite Interpreter: ${e.message}", e)
        }
    }

    companion object {
        private const val TAG = "LucidML"
        private const val MODEL_FILENAME = "lstm.tflite"
        private const val FALLBACK_MODEL_FILENAME = "lucid_pacing_lstm.tflite"

        private const val SEQ_LEN = 15
        private const val FEATURE_COUNT = 6

        private val LOG_MAX_SESSION_DURATION = ln(1.0 + 7200.0)

        private const val BASE_NUDGE_RISK_THRESHOLD = 0.50f
        private const val BASE_OVERLAY_RISK_THRESHOLD = 0.75f
    }
}
