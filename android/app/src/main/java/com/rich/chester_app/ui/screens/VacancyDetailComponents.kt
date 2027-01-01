package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton


@Composable
internal fun DeleteVacancyConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.detail_delete_title)) },
        text = { Text(stringResource(R.string.detail_delete_confirmation)) },
        confirmButton = {
            ScreenActionButton(
                text = stringResource(R.string.detail_delete),
                icon = Icons.Filled.Delete,
                onClick = onConfirm,
                primary = true,
                destructive = true,
            )
        },
        dismissButton = {
            ScreenActionButton(
                text = stringResource(R.string.detail_cancel),
                icon = Icons.Filled.Close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
internal fun DetailField(label: String, value: String) {
    if (value.isBlank()) return
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
