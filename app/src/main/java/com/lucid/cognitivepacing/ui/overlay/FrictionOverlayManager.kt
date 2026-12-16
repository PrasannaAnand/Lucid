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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import com.lucid.cognitivepacing.ui.theme.LucidColors
import com.lucid.cognitivepacing.ui.theme.LucidTheme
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
                LucidTheme {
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

    LaunchedEffect(countdownSeconds) {
        while (timeLeft > 0) {
            delay(1000)
            timeLeft = (timeLeft - 1).coerceAtLeast(0)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xE6121212)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    color = LucidColors.PrimaryContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = "Mindful Pacing",
                        style = MaterialTheme.typography.labelMedium,
                        color = LucidColors.Primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Take a breath",
                    style = MaterialTheme.typography.headlineLarge,
                    color = LucidColors.OnSurface,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (appName.isNotBlank()) {
                        "You've been scrolling in $appName for a while."
                    } else {
                        "You've been scrolling for a while."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = LucidColors.OnSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    modifier = Modifier.padding(top = 8.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                androidx.compose.animation.AnimatedContent(
                    targetState = canContinue,
                    label = "CountdownState"
                ) { ready ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(88.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (ready) {
                            Text(
                                text = "Ready to proceed?",
                                style = MaterialTheme.typography.titleLarge,
                                color = LucidColors.Success,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = timeLeft.toString(),
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = LucidColors.Primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Seconds remaining in your pause",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LucidColors.OnSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onContinue,
                    enabled = canContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LucidColors.PrimaryContainer,
                        contentColor = LucidColors.OnSurface,
                        disabledContainerColor = LucidColors.SurfaceVariant,
                        disabledContentColor = LucidColors.OnSurfaceVariant
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (canContinue) "Continue scrolling" else "Continue in ${timeLeft}s…",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onExitApp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        LucidColors.OnSurfaceVariant
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = LucidColors.OnSurface
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Leave session")
                }

                if (FeatureFlags.ENABLE_POST_OVERLAY_FEEDBACK) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(88.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedVisibility(visible = canContinue) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Was this microboundary helpful?",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LucidColors.OnSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
        }
    }
}
