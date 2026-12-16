package com.lucid.cognitivepacing.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lucid.cognitivepacing.data.InterventionLogEntity
import com.lucid.cognitivepacing.ui.theme.LucidColors
import com.lucid.cognitivepacing.utils.AppInfoCache

@Composable
fun WhyOverlayCard(
    recentScrollCount: Int,
    recentTypingCount: Int,
    latestIntervention: InterventionLogEntity?
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { expanded = !expanded }
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
        colors = CardDefaults.cardColors(containerColor = LucidColors.Surface),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Why this overlay?",
                    style = MaterialTheme.typography.titleMedium,
                    color = LucidColors.OnSurface,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = if (expanded) "Collapse explanation" else "Expand explanation",
                    tint = LucidColors.OnSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Text(
                        text = "Lucid looks at scrolling pace, session length, and bursts of text-change events. " +
                            "It never reads or stores what you type.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LucidColors.OnSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = latestIntervention?.let {
                            val appName = AppInfoCache.getAppInfo(context, it.packageName).appName
                            "Most recent intervention: $appName · ${it.level}"
                        } ?: "No interventions triggered yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LucidColors.OnSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Scroll events today: $recentScrollCount",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = LucidColors.Primary
                    )
                    Text(
                        text = "Text-change events today: $recentTypingCount",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = LucidColors.OnSurfaceVariant
                    )
                }
            }
        }
    }
}
