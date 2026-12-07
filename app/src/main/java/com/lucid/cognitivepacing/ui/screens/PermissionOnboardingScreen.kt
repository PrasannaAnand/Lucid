package com.lucid.cognitivepacing.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lucid.cognitivepacing.services.LucidAccessibilityService
import com.lucid.cognitivepacing.utils.PermissionUtils

/**
 * Modern dark-themed onboarding screen for Lucid permissions.
 */
@Composable
fun PermissionOnboardingScreen(onLaunchLucid: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Permission States
    var hasUsageStats by remember { mutableStateOf(PermissionUtils.hasUsageStatsPermission(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionUtils.hasOverlayPermission(context)) }
    var hasAccessibility by remember { 
        mutableStateOf(PermissionUtils.hasAccessibilityPermission(context, LucidAccessibilityService::class.java)) 
    }

    // Refresh permissions when returning to the app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsageStats = PermissionUtils.hasUsageStatsPermission(context)
                hasOverlay = PermissionUtils.hasOverlayPermission(context)
                hasAccessibility = PermissionUtils.hasAccessibilityPermission(context, LucidAccessibilityService::class.java)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val grantedCount = (if (hasUsageStats) 1 else 0) + (if (hasOverlay) 1 else 0) + (if (hasAccessibility) 1 else 0)
    val remainingCount = 3 - grantedCount
    val allGranted = grantedCount == 3

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF121212)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(48.dp))
            
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = com.lucid.cognitivepacing.R.drawable.ic_lucid_logo),
                contentDescription = "Lucid Logo",
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "L U C I D",
                style = MaterialTheme.typography.headlineLarge.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 4.sp
                )
            )
            
            Text(
                text = "Grant system permissions to enable cognitive pacing.",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.Gray,
                    lineHeight = 20.sp
                ),
                modifier = Modifier.padding(top = 8.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Progress Indicator Step Counter
            Surface(
                color = Color(0xFF1E1E1E),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LinearProgressIndicator(
                        progress = { grantedCount / 3f },
                        modifier = Modifier
                            .width(80.dp)
                            .height(6.dp),
                        color = Color(0xFF4CAF50),
                        trackColor = Color.DarkGray
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Step $grantedCount of 3 granted",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.LightGray,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            PermissionCard(
                title = "App Usage Access",
                description = "Track app session duration to identify cognitive load patterns.",
                privacyLine = "Only checks active foreground package names. Processing is 100% on-device.",
                isGranted = hasUsageStats,
                onActionClick = { PermissionUtils.openUsageStatsSettings(context) }
            )

            PermissionCard(
                title = "Display Over Apps",
                description = "Render cognitive friction overlays to pace your digital interactions.",
                isGranted = hasOverlay,
                privacyLine = "Only draws microboundary overlays when pacing thresholds are exceeded.",
                onActionClick = { PermissionUtils.openOverlaySettings(context) }
            )

            PermissionCard(
                title = "Accessibility Access",
                description = "Detect scroll velocity and typing engagement for real-time analysis.",
                privacyLine = "Only counts scroll and typing gesture events; never reads or stores typed content.",
                isGranted = hasAccessibility,
                onActionClick = { PermissionUtils.openAccessibilitySettings(context) }
            )

            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onLaunchLucid,
                enabled = allGranted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF6200EE),
                    disabledContainerColor = Color.DarkGray
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    text = if (allGranted) "Launch Lucid" else "$remainingCount permissions remaining",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = if (allGranted) Color.White else Color.Gray
                    )
                )
            }
        }
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    privacyLine: String,
    isGranted: Boolean,
    onActionClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1E1E1E)
        ),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                
                Surface(
                    color = if (isGranted) Color(0xFF2E7D32).copy(alpha = 0.2f) else Color(0xFFC62828).copy(alpha = 0.2f),
                    shape = MaterialTheme.shapes.small
                ) {
                    AnimatedContent(
                        targetState = isGranted,
                        label = "PermissionStatusAnimation"
                    ) { granted ->
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (granted) Color(0xFF4CAF50) else Color(0xFFF44336),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (granted) "Granted" else "Action Required",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (granted) Color(0xFF4CAF50) else Color(0xFFF44336)
                                )
                            )
                        }
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(color = Color.LightGray),
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
            )

            Text(
                text = privacyLine,
                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFF4CAF50), fontSize = 11.sp),
                modifier = Modifier.padding(bottom = 12.dp)
            )

            if (!isGranted) {
                Button(
                    onClick = onActionClick,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF3700B3)
                    ),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("Grant Permission", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
