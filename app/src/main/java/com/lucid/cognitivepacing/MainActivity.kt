package com.lucid.cognitivepacing

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.content.ContextCompat
import com.lucid.cognitivepacing.R
import com.lucid.cognitivepacing.services.LucidAccessibilityService
import com.lucid.cognitivepacing.services.LucidPacingService
import com.lucid.cognitivepacing.ui.screens.DashboardScreen
import com.lucid.cognitivepacing.ui.screens.PermissionOnboardingScreen
import com.lucid.cognitivepacing.ui.theme.LucidColors
import com.lucid.cognitivepacing.ui.theme.LucidTheme
import com.lucid.cognitivepacing.utils.PermissionUtils
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val PREFS_NAME = "lucid_prefs"
    private val KEY_ONBOARDING_COMPLETED = "onboarding_completed"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.rgb(18, 18, 18)
        window.navigationBarColor = android.graphics.Color.rgb(18, 18, 18)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        
        // Restore daily state from SharedPreferences
        LucidAccessibilityService.initOrRestoreState(this)

        val sharedPrefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val onboardingCompleted = sharedPrefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        val allPermissionsGranted = checkAllPermissions()
        val showLaunchSplash = savedInstanceState == null

        setContent {
            LucidTheme {
                var showSplash by remember { mutableStateOf(showLaunchSplash) }
                LaunchedEffect(showSplash) {
                    if (showSplash) {
                        delay(3_000)
                        showSplash = false
                    }
                }

                // Persist setup state: Launch directly to dashboard if setup is done
                var currentScreen by remember { 
                    mutableStateOf(if (onboardingCompleted && allPermissionsGranted) "dashboard" else "onboarding") 
                }

                Surface(color = LucidColors.Background, modifier = Modifier.fillMaxSize()) {
                    if (showSplash) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_lucid_logo),
                                contentDescription = "Lucid",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(width = 320.dp, height = 180.dp)
                            )
                        }
                    } else if (currentScreen == "onboarding") {
                        PermissionOnboardingScreen(
                            onLaunchLucid = {
                                sharedPrefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, true).apply()
                                startLucidService()
                                currentScreen = "dashboard"
                            }
                        )
                    } else {
                        // Start service if we entered dashboard directly
                        LaunchedEffect(Unit) {
                            startLucidService()
                        }
                        DashboardScreen()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        LucidAccessibilityService.checkAndResetIfNewDay(this)
    }

    private fun checkAllPermissions(): Boolean {
        return PermissionUtils.hasUsageStatsPermission(this) &&
               PermissionUtils.hasOverlayPermission(this) &&
               PermissionUtils.hasAccessibilityPermission(this, LucidAccessibilityService::class.java)
    }

    private fun startLucidService() {
        val intent = Intent(this, LucidPacingService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }
}
