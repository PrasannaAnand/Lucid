package com.lucid.cognitivepacing

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.lucid.cognitivepacing.services.LucidAccessibilityService
import com.lucid.cognitivepacing.services.LucidPacingService
import com.lucid.cognitivepacing.ui.overlay.FrictionOverlayManager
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

data class AppDisplayInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val scrollCount: Int,
    val typingCount: Int
)

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    val totalScrollCount by LucidAccessibilityService.scrollCount.collectAsState()
    val totalTypingCount by LucidAccessibilityService.typingCount.collectAsState()
    val activePkg by LucidPacingService.currentPackageFlow()?.collectAsState(initial = "Detecting...")
        ?: remember { mutableStateOf("Service Not Started") }
    val appStatsMap by LucidAccessibilityService.appEventStats.collectAsState()

    // Resolve app display names and logos using PackageManager
    val appDisplayList by produceState(initialValue = emptyList<AppDisplayInfo>(), key1 = appStatsMap) {
        val pm = context.packageManager
        val list = appStatsMap.map { (pkg, counts) ->
            var appName = ""
            var icon: Drawable? = null

            try {
                val appInfo = pm.getApplicationInfo(pkg, 0)
                appName = pm.getApplicationLabel(appInfo).toString()
                icon = pm.getApplicationIcon(appInfo)
            } catch (e: Exception) {
                // Fallback
            }

            val resolvedName = if (appName.isBlank() || appName == pkg || appName.lowercase() == "android") {
                formatPackageName(pkg)
            } else {
                appName
            }

            if (icon == null) {
                try {
                    icon = pm.getApplicationIcon(pkg)
                } catch (e: Exception) {
                    // ignore
                }
            }

            AppDisplayInfo(
                packageName = pkg,
                appName = resolvedName,
                icon = icon,
                scrollCount = counts.scrolls,
                typingCount = counts.typing
            )
        }.sortedByDescending { it.scrollCount + it.typingCount }

        value = list
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(top = 40.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Lucid Cognitive Pacing",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4CAF50))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Engine Active",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF4CAF50),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        item {
            // Global Metrics Overview Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Today's Activity",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.LightGray,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    MetricRow(label = "Currently Active", value = activePkg.substringAfterLast('.'))
                    MetricRow(label = "Total Scrolls Today", value = totalScrollCount.toString())
                    MetricRow(label = "Total Typing Today", value = totalTypingCount.toString())
                }
            }
        }

        item {
            // Testing Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { LucidAccessibilityService.resetCounters(context) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF333333)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Reset Stats", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { FrictionOverlayManager(context).showOverlay() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Test Overlay", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            Text(
                text = "App-Wise Activity",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (appDisplayList.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No app interactions recorded today yet. Use your device or social apps to view activity.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Gray
                        )
                    }
                }
            }
        } else {
            items(appDisplayList, key = { it.packageName }) { appInfo ->
                AppEventBlockCard(appInfo)
            }
        }
    }
}

@Composable
fun AppEventBlockCard(appInfo: AppDisplayInfo) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Icon
            if (appInfo.icon != null) {
                val bitmap = remember(appInfo.icon) {
                    appInfo.icon.toBitmap(width = 48, height = 48)
                }
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = appInfo.appName,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2C2C2C)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = appInfo.appName.take(1).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // App Name & Package
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appInfo.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = appInfo.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Badges for Scrolls and Typing
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    color = Color(0xFF6200EE).copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${appInfo.scrollCount} scrolls",
                        color = Color(0xFFBB86FC),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                if (appInfo.typingCount > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = Color(0xFF03DAC5).copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${appInfo.typingCount} typing",
                            color = Color(0xFF03DAC5),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color.Gray, style = MaterialTheme.typography.bodyMedium)
        Text(text = value, color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatPackageName(pkg: String): String {
    val parts = pkg.split('.')
    val meaningfulPart = when {
        parts.size >= 3 && (parts.last() == "android" || parts.last() == "app" || parts.last() == "mobile" || parts.last() == "base") -> parts[parts.size - 2]
        parts.isNotEmpty() -> parts.last()
        else -> pkg
    }
    return meaningfulPart.replaceFirstChar { it.uppercase() }
}
