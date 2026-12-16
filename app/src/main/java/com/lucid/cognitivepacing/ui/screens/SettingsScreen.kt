package com.lucid.cognitivepacing.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lucid.cognitivepacing.data.LucidDatabase
import com.lucid.cognitivepacing.services.LucidAccessibilityService
import com.lucid.cognitivepacing.ui.theme.LucidColors
import com.lucid.cognitivepacing.utils.AppInfoCache
import com.lucid.cognitivepacing.utils.AppWhitelistManager
import com.lucid.cognitivepacing.utils.SensitivityLevel
import com.lucid.cognitivepacing.utils.SensitivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClicked: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var currentSensitivity by remember { mutableStateOf(SensitivityManager.getSensitivity(context)) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val targetApps = remember {
        listOf(
            "com.instagram.android" to "Instagram",
            "com.google.android.youtube" to "YouTube",
            "com.zhiliaoapp.musically" to "TikTok",
            "com.twitter.android" to "X (Twitter)"
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Lucid Settings",
                        color = LucidColors.OnSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClicked) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard",
                            tint = LucidColors.OnSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LucidColors.Background
                )
            )
        },
        containerColor = LucidColors.Background
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LucidColors.Surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Intervention sensitivity",
                            style = MaterialTheme.typography.titleMedium,
                            color = LucidColors.OnSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        val sensitivityLevels = SensitivityLevel.values()
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            sensitivityLevels.forEachIndexed { index, level ->
                                SegmentedButton(
                                    selected = currentSensitivity == level,
                                    onClick = {
                                        currentSensitivity = level
                                        SensitivityManager.setSensitivity(context, level)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = sensitivityLevels.size
                                    ),
                                    label = {
                                        Text(
                                            text = level.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "${currentSensitivity.label} (${currentSensitivity.multiplier}x): " +
                                currentSensitivity.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = LucidColors.OnSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LucidColors.Surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Custom app exclusions",
                            style = MaterialTheme.typography.titleMedium,
                            color = LucidColors.OnSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Excluded apps will not trigger pacing nudges or overlays.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LucidColors.OnSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        targetApps.forEach { (packageName, appName) ->
                            var isExcluded by remember(packageName) {
                                mutableStateOf(
                                    AppWhitelistManager.isWhitelisted(context, packageName)
                                )
                            }
                            ExcludedAppRow(
                                packageName = packageName,
                                appName = appName,
                                isExcluded = isExcluded,
                                onExcludedChange = { checked ->
                                    isExcluded = checked
                                    AppWhitelistManager.setWhitelisted(
                                        context,
                                        packageName,
                                        checked
                                    )
                                }
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = LucidColors.Surface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Data & privacy",
                            style = MaterialTheme.typography.titleMedium,
                            color = LucidColors.OnSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                coroutineScope.launch {
                                    val db = LucidDatabase.getDatabase(context)
                                    val logs = withContext(Dispatchers.IO) {
                                        db.telemetryDao().getRecentTelemetry(0)
                                    }
                                    val exportText = buildString {
                                        appendLine("Lucid Telemetry Export")
                                        appendLine("Timestamp,Package,Scrolls,Typing")
                                        logs.forEach {
                                            appendLine(
                                                "${it.timestamp},${it.packageName}," +
                                                    "${it.scrollCount},${it.typingCount}"
                                            )
                                        }
                                    }
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        putExtra(Intent.EXTRA_TEXT, exportText)
                                        type = "text/csv"
                                    }
                                    context.startActivity(
                                        Intent.createChooser(sendIntent, "Export telemetry")
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = LucidColors.OnSurface
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Export telemetry data (CSV)")
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { showDeleteConfirmDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, LucidColors.Error),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = LucidColors.Error
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete all Lucid data")
                }
            }
        }
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    "Delete all Lucid data?",
                    color = LucidColors.OnSurface,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    "This permanently removes all stored activity history, cognitive load " +
                        "records, and intervention logs on this device. This action cannot be undone.",
                    color = LucidColors.OnSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                LucidDatabase.getDatabase(context).clearAllTables()
                                LucidAccessibilityService.resetCounters(context)
                                AppInfoCache.clearCache()
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = LucidColors.Error
                    )
                ) {
                    Text("Delete data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
            containerColor = LucidColors.Surface
        )
    }
}

@Composable
private fun ExcludedAppRow(
    packageName: String,
    appName: String,
    isExcluded: Boolean,
    onExcludedChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val appBitmap = remember(context, packageName) {
        AppInfoCache.getAppInfo(context, packageName).bitmap
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (appBitmap != null) {
            Image(
                bitmap = appBitmap.asImageBitmap(),
                contentDescription = "$appName app icon",
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(LucidColors.SurfaceVariant, RoundedCornerShape(12.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = appName.take(1),
                    color = LucidColors.OnSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appName,
                color = LucidColors.OnSurface,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isExcluded) "Excluded from overlays" else "Monitored for pacing",
                color = LucidColors.OnSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = isExcluded,
            onCheckedChange = onExcludedChange,
            modifier = Modifier.semantics {
                contentDescription = if (isExcluded) {
                    "$appName is excluded from pacing overlays"
                } else {
                    "$appName is monitored for pacing"
                }
            }
        )
    }
}
