package com.lucid.cognitivepacing.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import com.lucid.cognitivepacing.ui.theme.LucidColors

@Composable
fun ResetConfirmationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Reset Statistics?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = LucidColors.OnSurface
            )
        },
        text = {
            Text(
                text = "Are you sure you want to reset today's scroll and typing counts? This action cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = LucidColors.OnSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = LucidColors.Error),
                modifier = androidx.compose.ui.Modifier.heightIn(min = 48.dp)
            ) {
                Text("Reset", color = LucidColors.OnSurface, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = androidx.compose.ui.Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = LucidColors.OnSurface)
            }
        },
        containerColor = LucidColors.Surface,
        titleContentColor = LucidColors.OnSurface,
        textContentColor = LucidColors.OnSurfaceVariant,
        shape = RoundedCornerShape(28.dp)
    )
}
