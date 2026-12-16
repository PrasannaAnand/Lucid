package com.lucid.cognitivepacing.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.lucid.cognitivepacing.R
import com.lucid.cognitivepacing.services.LucidAccessibilityService
import com.lucid.cognitivepacing.ui.theme.LucidColors
import com.lucid.cognitivepacing.utils.PermissionUtils

@Composable
fun PermissionOnboardingScreen(onLaunchLucid: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasUsageStats by remember { mutableStateOf(PermissionUtils.hasUsageStatsPermission(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionUtils.hasOverlayPermission(context)) }
    var hasAccessibility by remember {
        mutableStateOf(
            PermissionUtils.hasAccessibilityPermission(context, LucidAccessibilityService::class.java)
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsageStats = PermissionUtils.hasUsageStatsPermission(context)
                hasOverlay = PermissionUtils.hasOverlayPermission(context)
                hasAccessibility = PermissionUtils.hasAccessibilityPermission(
                    context,
                    LucidAccessibilityService::class.java
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val grantedCount =
        (if (hasUsageStats) 1 else 0) +
            (if (hasOverlay) 1 else 0) +
            (if (hasAccessibility) 1 else 0)
    val remainingCount = 3 - grantedCount
    val allGranted = grantedCount == 3

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = LucidColors.Background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_lucid_logo),
                    contentDescription = "Lucid",
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Set up Lucid",
                        style = MaterialTheme.typography.titleLarge,
                        color = LucidColors.OnSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Grant system permissions to enable on-device cognitive pacing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LucidColors.OnSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = LucidColors.Surface,
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Setup progress",
                            style = MaterialTheme.typography.labelLarge,
                            color = LucidColors.OnSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$grantedCount of 3 granted",
                            style = MaterialTheme.typography.labelMedium,
                            color = LucidColors.OnSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { grantedCount / 3f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = LucidColors.Primary,
                        trackColor = LucidColors.SurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            PermissionCard(
                title = "App Usage Access",
                description = "Identifies the active foreground app to measure session duration. Processed 100% on-device.",
                privacyLine = "Only foreground app names are used; processing stays on this device.",
                isGranted = hasUsageStats,
                onActionClick = { PermissionUtils.openUsageStatsSettings(context) }
            )
            PermissionCard(
                title = "Display Over Apps",
                description = "Allows Lucid to display mindful pause overlays above supported apps when thresholds are reached.",
                privacyLine = "Lucid only places an overlay when a pacing threshold is reached.",
                isGranted = hasOverlay,
                onActionClick = { PermissionUtils.openOverlaySettings(context) }
            )
            PermissionCard(
                title = "Accessibility Access",
                description = "Counts scroll and typing gesture events to help pace sessions.",
                privacyLine = "Only counts scroll and typing gesture events; never reads or stores typed content.",
                isGranted = hasAccessibility,
                onActionClick = { PermissionUtils.openAccessibilitySettings(context) }
            )

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onLaunchLucid,
                enabled = allGranted,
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
                    text = if (allGranted) "Launch Lucid" else "$remainingCount permissions remaining",
                    style = MaterialTheme.typography.titleSmall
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
            .padding(vertical = 5.dp)
            .animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = LucidColors.Surface),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = LucidColors.OnSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    color = if (isGranted) {
                        LucidColors.Success.copy(alpha = 0.14f)
                    } else {
                        LucidColors.Warning.copy(alpha = 0.14f)
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    AnimatedContent(
                        targetState = isGranted,
                        label = "PermissionStatusAnimation"
                    ) { granted ->
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (granted) {
                                    Icons.Default.CheckCircle
                                } else {
                                    Icons.Default.Warning
                                },
                                contentDescription = null,
                                tint = if (granted) LucidColors.Success else LucidColors.Warning,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (granted) "Granted" else "Action required",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (granted) LucidColors.Success else LucidColors.Warning
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = LucidColors.OnSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = privacyLine,
                style = MaterialTheme.typography.bodySmall,
                color = LucidColors.OnSurfaceVariant
            )

            if (!isGranted) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onActionClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = LucidColors.Primary
                    )
                ) {
                    Text("Grant permission")
                }
            }
        }
    }
}
