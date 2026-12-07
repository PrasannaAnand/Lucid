package com.lucid.cognitivepacing

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.lucid.cognitivepacing.services.LucidAccessibilityService
import com.lucid.cognitivepacing.services.LucidPacingService
import com.lucid.cognitivepacing.ui.screens.DashboardScreen
import com.lucid.cognitivepacing.ui.screens.PermissionOnboardingScreen
import com.lucid.cognitivepacing.utils.PermissionUtils

class MainActivity : ComponentActivity() {

    private val PREFS_NAME = "lucid_prefs"
    private val KEY_ONBOARDING_COMPLETED = "onboarding_completed"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Restore daily state from SharedPreferences
        LucidAccessibilityService.initOrRestoreState(this)

        val sharedPrefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val onboardingCompleted = sharedPrefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        val allPermissionsGranted = checkAllPermissions()

        setContent {
            MaterialTheme {
                // Persist setup state: Launch directly to dashboard if setup is done
                var currentScreen by remember { 
                    mutableStateOf(if (onboardingCompleted && allPermissionsGranted) "dashboard" else "onboarding") 
                }

                Surface(color = Color(0xFF121212), modifier = Modifier.fillMaxSize()) {
                    if (currentScreen == "onboarding") {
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
