package com.lucid.cognitivepacing.ui.overlay

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.lucid.cognitivepacing.config.FeatureFlags
import com.lucid.cognitivepacing.data.LucidDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * FrictionOverlayManager: UI Controller for dynamic cognitive friction.
 * Displays a non-dismissible microboundary overlay using WindowManager above SurfaceViews.
 * Supports dynamic countdown durations determined by the ML Inference Engine.
 */
class FrictionOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: ComposeView? = null
    private var activeLifecycleOwner: OverlayLifecycleOwner? = null

    fun showOverlay(appName: String = "", logId: Long = -1L, countdownSeconds: Int = 5) {
        if (overlayView != null) return

        val layoutParams = WindowManager.LayoutParams().apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            format = PixelFormat.TRANSLUCENT
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            gravity = Gravity.CENTER
        }

        val lifecycleOwner = OverlayLifecycleOwner()
        activeLifecycleOwner = lifecycleOwner

        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)

            setContent {
                FrictionOverlayContent(
                    appName = appName,
                    countdownSeconds = countdownSeconds,
                    onFeedbackGiven = { feedback ->
                        if (logId > 0 && FeatureFlags.ENABLE_POST_OVERLAY_FEEDBACK) {
                            val db = LucidDatabase.getDatabase(context)
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    db.interventionLogDao().updateFeedback(logId, feedback)
                                } catch (_: Exception) {}
                            }
                        }
                    },
                    onExitApp = {
                        exitToHome()
                        dismissOverlay()
                    },
                    onContinue = {
                        dismissOverlay()
                    }
                )
            }
        }
        overlayView = view

        try {
            windowManager.addView(view, layoutParams)
            lifecycleOwner.start()
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            view.requestLayout()
            view.invalidate()
        } catch (e: Exception) {
            e.printStackTrace()
            dismissOverlay()
        }
    }

    fun dismissOverlay() {
        val viewToDestroy = overlayView
        overlayView = null

        activeLifecycleOwner?.destroy()
        activeLifecycleOwner = null

        viewToDestroy?.let { view ->
            try {
                view.disposeComposition()
                try {
                    windowManager.removeViewImmediate(view)
                } catch (e: Exception) {
                    windowManager.removeView(view)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        if (instance == this) {
            instance = null
        }
    }

    private fun exitToHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(homeIntent)
    }

    companion object {
        @Volatile
        private var instance: FrictionOverlayManager? = null

        fun showOverlay(context: Context, appName: String = "", logId: Long = -1L, countdownSeconds: Int = 5) {
            val appCtx = context.applicationContext
            if (Looper.myLooper() == Looper.getMainLooper()) {
                val manager = instance ?: FrictionOverlayManager(appCtx).also { instance = it }
                manager.showOverlay(appName, logId, countdownSeconds)
            } else {
                Handler(Looper.getMainLooper()).post {
                    val manager = instance ?: FrictionOverlayManager(appCtx).also { instance = it }
                    manager.showOverlay(appName, logId, countdownSeconds)
                }
            }
        }

        fun dismissOverlay() {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                instance?.dismissOverlay()
                instance = null
            } else {
                Handler(Looper.getMainLooper()).post {
                    instance?.dismissOverlay()
                    instance = null
                }
            }
        }
    }

    private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateRegistryController = SavedStateRegistryController.create(this)
        private val _viewModelStore = ViewModelStore()

        init {
            savedStateRegistryController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }

        fun start() {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun destroy() {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            _viewModelStore.clear()
        }

        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry
        override val viewModelStore: ViewModelStore get() = _viewModelStore
    }
}

@Composable
fun FrictionOverlayContent(
    appName: String,
    countdownSeconds: Int = 5,
    onFeedbackGiven: (String) -> Unit,
    onExitApp: () -> Unit,
    onContinue: () -> Unit
) {
    var timeLeft by remember(countdownSeconds) { mutableStateOf(countdownSeconds) }
    var feedbackSubmitted by remember { mutableStateOf<String?>(null) }
    val canContinue = timeLeft <= 0

    LaunchedEffect(Unit) {
        while (timeLeft > 0) {
            delay(1000)
            timeLeft--
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xDD000000) // 85% Dark Calming Overlay
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Take a breath.",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (appName.isNotBlank()) "You've been passively scrolling in $appName." else "Reclaim your focus.",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.LightGray,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(36.dp))

            if (!canContinue) {
                Text(
                    text = "$timeLeft",
                    style = MaterialTheme.typography.displayLarge,
                    color = Color(0xFFBB86FC),
                    fontWeight = FontWeight.Black
                )
            } else {
                Text(
                    text = "Ready to proceed?",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(0xFF4CAF50),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Button 1: Exit App (ACTION_MAIN)
            Button(
                onClick = onExitApp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333)),
                shape = MaterialTheme.shapes.medium
            ) {
                Text("Exit App", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Button 2: Continue (Disabled until timer hits 0)
            OutlinedButton(
                onClick = onContinue,
                enabled = canContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = if (canContinue) Color.White else Color.Gray,
                    disabledContentColor = Color.DarkGray
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (canContinue) Color(0xFF6200EE) else Color.Gray
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    text = if (canContinue) "Continue" else "Wait ($timeLeft s)...",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Post-Overlay Feedback Buttons (Optional visual below main action buttons)
            if (FeatureFlags.ENABLE_POST_OVERLAY_FEEDBACK && canContinue) {
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    text = "Was this microboundary helpful?",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = feedbackSubmitted == "Helpful",
                        onClick = {
                            feedbackSubmitted = "Helpful"
                            onFeedbackGiven("Helpful")
                        },
                        label = { Text("Helpful") }
                    )
                    FilterChip(
                        selected = feedbackSubmitted == "Too Early",
                        onClick = {
                            feedbackSubmitted = "Too Early"
                            onFeedbackGiven("Too Early")
                        },
                        label = { Text("Too Early") }
                    )
                }
            }
        }
    }
}
