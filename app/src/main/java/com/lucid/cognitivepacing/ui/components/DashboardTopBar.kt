package com.lucid.cognitivepacing.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lucid.cognitivepacing.R
import com.lucid.cognitivepacing.ui.theme.LucidColors

@Composable
fun DashboardTopBar(
    isAccessibilityActive: Boolean,
    isPaused: Boolean,
    onResetStatsRequested: () -> Unit,
    onOpenSettingsRequested: () -> Unit,
    onPauseForHour: () -> Unit,
    onPauseUntilTomorrow: () -> Unit,
    onResumePacing: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var pauseMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(LucidColors.SurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_foreground),
                    contentDescription = "Lucid brain emblem",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(scaleX = 1.3f, scaleY = 1.3f)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Lucid",
                    style = MaterialTheme.typography.titleLarge,
                    color = LucidColors.OnSurface,
                    fontWeight = FontWeight.SemiBold
                )
                val status = when {
                    !isAccessibilityActive -> "Setup required"
                    isPaused -> "Paused"
                    else -> "Engine active"
                }
                val statusColor = when {
                    !isAccessibilityActive -> LucidColors.Error
                    isPaused -> LucidColors.Warning
                    else -> LucidColors.Success
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Box {
            TextButton(
                onClick = { pauseMenuExpanded = true },
                enabled = isAccessibilityActive,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = if (isPaused) "Resume" else "Pause",
                    color = if (isAccessibilityActive) LucidColors.OnSurface else LucidColors.OnSurfaceVariant
                )
            }
            DropdownMenu(
                expanded = pauseMenuExpanded,
                onDismissRequest = { pauseMenuExpanded = false },
                modifier = Modifier.background(LucidColors.SurfaceVariant)
            ) {
                if (isPaused) {
                    DropdownMenuItem(
                        text = { Text("Resume pacing") },
                        onClick = {
                            pauseMenuExpanded = false
                            onResumePacing()
                        }
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Pause for 1 hour") },
                        onClick = {
                            pauseMenuExpanded = false
                            onPauseForHour()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Pause until tomorrow") },
                        onClick = {
                            pauseMenuExpanded = false
                            onPauseUntilTomorrow()
                        }
                    )
                }
            }
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More options",
                    tint = LucidColors.OnSurface
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(LucidColors.SurfaceVariant)
            ) {
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = LucidColors.OnSurface,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Settings", color = LucidColors.OnSurface, fontWeight = FontWeight.SemiBold)
                        }
                    },
                    onClick = {
                        menuExpanded = false
                        onOpenSettingsRequested()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = LucidColors.Error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Reset stats", color = LucidColors.Error, fontWeight = FontWeight.SemiBold)
                        }
                    },
                    onClick = {
                        menuExpanded = false
                        onResetStatsRequested()
                    }
                )
            }
        }
    }
}
