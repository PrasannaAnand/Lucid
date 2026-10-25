package com.lucid.cognitivepacing

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lucid.cognitivepacing.services.LucidAccessibilityService
import com.lucid.cognitivepacing.services.LucidPacingService
import com.lucid.cognitivepacing.ui.screens.PermissionOnboardingScreen
import com.lucid.cognitivepacing.utils.PermissionUtils

class MainActivity : ComponentActivity() {

    private val PREFS_NAME = "lucid_prefs"
    private val KEY_ONBOARDING_COMPLETED = "onboarding_completed"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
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

@Composable
fun DashboardScreen() {
    val scrollCount by LucidAccessibilityService.scrollCount.collectAsState()
    val typingCount by LucidAccessibilityService.typingCount.collectAsState()
    val activePkg by LucidPacingService.currentPackageFlow()?.collectAsState(initial = "Detecting...") ?: remember { mutableStateOf("Service Not Started") }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Lucid Engine Running",
            style = MaterialTheme.typography.headlineMedium,
            color = Color(0xFF4CAF50),
            fontWeight = FontWeight.Bold
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                MetricRow(label = "Active App", value = activePkg)
                MetricRow(label = "Scroll Events", value = scrollCount.toString())
                MetricRow(label = "Typing Events", value = typingCount.toString())
            }
        }
    }
}

@Composable
fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color.Gray)
        Text(text = value, color = Color.White, fontWeight = FontWeight.Medium)
    }
}
