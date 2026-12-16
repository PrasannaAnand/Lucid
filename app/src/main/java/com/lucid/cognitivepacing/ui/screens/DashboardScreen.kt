package com.lucid.cognitivepacing.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lucid.cognitivepacing.config.FeatureFlags
import com.lucid.cognitivepacing.ui.components.*
import com.lucid.cognitivepacing.ui.theme.LucidColors
import com.lucid.cognitivepacing.ui.viewmodels.DashboardViewModel

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    if (uiState.showSettingsScreen && FeatureFlags.ENABLE_SETTINGS_SCREEN) {
        SettingsScreen(onBackClicked = { viewModel.closeSettings() })
        return
    }

    if (uiState.showResetConfirmationDialog) {
        ResetConfirmationDialog(
            onConfirm = { viewModel.confirmResetStats() },
            onDismiss = { viewModel.dismissResetDialog() }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Bar with App Title and Overflow Menu
        item {
            DashboardTopBar(
                isAccessibilityActive = uiState.isAccessibilityActive,
                isPaused = uiState.isPaused,
                onResetStatsRequested = { viewModel.requestResetStats() },
                onOpenSettingsRequested = { viewModel.openSettings() },
                onPauseForHour = { viewModel.pausePacing(1) },
                onPauseUntilTomorrow = { viewModel.pausePacing(24) },
                onResumePacing = { viewModel.resumePacing() }
            )
        }

        // Hero Card: Cognitive Load Ring / Gauge
        item {
            CognitiveLoadHeroCard(
                loadInfo = uiState.loadInfo,
                isCooldownActive = uiState.isCooldownActive,
                cooldownRemainingMs = uiState.cooldownRemainingMs,
                isPaused = uiState.isPaused
            )
        }

        // Global Overview Card
        item {
            OverviewCard(
                activeAppName = uiState.activeAppName,
                totalScrollCount = uiState.totalScrolls,
                totalTypingCount = uiState.totalTyping,
                isAccessibilityActive = uiState.isAccessibilityActive
            )
        }

        // Expandable "Why this overlay?" Card
        item {
            WhyOverlayCard(
                recentScrollCount = uiState.totalScrolls,
                recentTypingCount = uiState.totalTyping,
                latestIntervention = uiState.interventionLogs.firstOrNull()
            )
        }

        // Intervention Log Card
        if (FeatureFlags.ENABLE_INTERVENTION_LOGGING) {
            item {
                InterventionLogCard(logs = uiState.interventionLogs)
            }
        }

        // App-Wise Activity Section Header
        item {
            Text(
                text = "App activity",
                style = MaterialTheme.typography.titleLarge,
                color = LucidColors.OnSurface,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        // App-Wise Activity List or Empty Zero State
        if (uiState.appDisplayList.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LucidColors.Surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = LucidColors.OnSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No app interactions recorded today yet. Use your device or social apps to view activity.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LucidColors.OnSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.appDisplayList, key = { it.packageName }) { appInfo ->
                AppEventCard(appInfo = appInfo)
            }
        }
    }
}
