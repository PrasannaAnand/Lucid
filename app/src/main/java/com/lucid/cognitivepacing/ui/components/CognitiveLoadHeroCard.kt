package com.lucid.cognitivepacing.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import com.lucid.cognitivepacing.config.FeatureFlags
import com.lucid.cognitivepacing.ui.theme.LucidColors
import com.lucid.cognitivepacing.utils.CognitiveLoadInfo

@Composable
fun CognitiveLoadHeroCard(
    loadInfo: CognitiveLoadInfo,
    isCooldownActive: Boolean,
    cooldownRemainingMs: Long,
    isPaused: Boolean
) {
    var showLoadInfo by remember { mutableStateOf(false) }
    val animatedProgress by animateFloatAsState(
        targetValue = loadInfo.progress,
        label = "CognitiveLoadProgress"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LucidColors.Surface),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cognitive Load",
                    style = MaterialTheme.typography.titleMedium,
                    color = LucidColors.OnSurface,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    onClick = { showLoadInfo = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "About cognitive load score",
                        tint = LucidColors.OnSurfaceVariant
                    )
                }
            }

            if (showLoadInfo) {
                AlertDialog(
                    onDismissRequest = { showLoadInfo = false },
                    title = { Text("About cognitive load") },
                    text = {
                        Text(
                            "This estimate combines scroll rate, total scrolls, and typing bursts. " +
                                "It is a pacing signal, not a clinical measure."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { showLoadInfo = false }) {
                            Text("Got it")
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (FeatureFlags.ENABLE_COGNITIVE_LOAD_GAUGE) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(132.dp)
                        .semantics {
                            contentDescription =
                                "Cognitive load score ${loadInfo.score} out of 100, ${loadInfo.level.label}"
                            progressBarRangeInfo = ProgressBarRangeInfo(
                                loadInfo.score.coerceIn(0, 100) / 100f,
                                0f..1f
                            )
                        }
                ) {
                    CircularProgressIndicator(
                        progress = { 1.0f },
                        modifier = Modifier.fillMaxSize(),
                        color = LucidColors.SurfaceVariant,
                        strokeWidth = 10.dp
                    )
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = loadInfo.level.color,
                        strokeWidth = 10.dp
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedContent(
                            targetState = loadInfo.level.label,
                            label = "CognitiveLoadLabel"
                        ) { targetLabel ->
                            Text(
                                text = targetLabel,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = loadInfo.level.color
                            )
                        }
                        Text(
                            text = "${loadInfo.score} / 100",
                            style = MaterialTheme.typography.bodySmall,
                            color = LucidColors.OnSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = loadInfo.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = LucidColors.OnSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LucidColors.SurfaceVariant, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = if (isPaused || isCooldownActive) LucidColors.Warning else LucidColors.Success,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Next intervention",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LucidColors.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    color = if (isPaused || isCooldownActive) {
                        LucidColors.Warning.copy(alpha = 0.16f)
                    } else {
                        LucidColors.Success.copy(alpha = 0.16f)
                    },
                    shape = CircleShape
                ) {
                    val statusText = when {
                        isPaused -> "Paused"
                        isCooldownActive -> {
                            val cooldownMin = (cooldownRemainingMs / 60000).coerceAtLeast(1)
                            "Cooldown · ${cooldownMin}m"
                        }
                        else -> "Monitoring"
                    }
                    val statusColor = if (isPaused || isCooldownActive) {
                        LucidColors.Warning
                    } else {
                        LucidColors.Success
                    }

                    Text(
                        text = statusText,
                        color = statusColor,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
