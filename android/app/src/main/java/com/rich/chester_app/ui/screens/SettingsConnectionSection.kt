package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.rich.chester_app.R
import com.rich.chester_app.data.looksLikeStaleConnectionFailure
import com.rich.chester_app.ui.components.ActiveStatusColor
import com.rich.chester_app.ui.components.PendingStatusColor
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenStatusLine

@Composable
internal fun SettingsConnectionSection(
    connectionStatus: BackendConnectionStatus,
    connectionError: String?,
    onEditConfiguration: () -> Unit,
    onCheckConnection: () -> Unit,
) {
    ScreenCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.settings_connection_card_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onEditConfiguration) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(
                        R.string.settings_edit_connection_description,
                    ),
                )
            }
        }
        Text(
            stringResource(R.string.settings_connection_saved_state),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val connectionStatusText = when (connectionStatus) {
            BackendConnectionStatus.NOT_CHECKED ->
                stringResource(R.string.settings_backend_not_checked)
            BackendConnectionStatus.CHECKING ->
                stringResource(R.string.settings_backend_checking)
            BackendConnectionStatus.ACTIVE ->
                stringResource(R.string.settings_backend_active)
            BackendConnectionStatus.INACTIVE ->
                stringResource(R.string.settings_backend_inactive)
        }
        val statusDotColor = when (connectionStatus) {
            BackendConnectionStatus.ACTIVE -> ActiveStatusColor
            BackendConnectionStatus.INACTIVE -> MaterialTheme.colorScheme.error
            BackendConnectionStatus.CHECKING -> PendingStatusColor
            BackendConnectionStatus.NOT_CHECKED -> MaterialTheme.colorScheme.outline
        }
        ScreenStatusLine(
            text = connectionStatusText,
            dotColor = statusDotColor,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (
            connectionStatus == BackendConnectionStatus.INACTIVE &&
            !connectionError.isNullOrBlank()
        ) {
            val errorText = if (connectionError.looksLikeStaleConnectionFailure()) {
                stringResource(R.string.settings_backend_error_interrupted)
            } else {
                stringResource(
                    R.string.settings_backend_error_detail,
                    connectionError.take(300),
                )
            }
            Text(
                errorText,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        val checking = connectionStatus == BackendConnectionStatus.CHECKING
        ScreenActionButton(
            text = stringResource(
                if (checking) R.string.settings_check_connection_progress
                else R.string.settings_check_connection,
            ),
            icon = Icons.Filled.CheckCircle,
            onClick = onCheckConnection,
            enabled = !checking,
            loading = checking,
            primary = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
