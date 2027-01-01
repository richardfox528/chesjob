package com.rich.chester_app.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.ui.components.ActiveStatusColor
import com.rich.chester_app.ui.components.AdaptiveActionRow
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.PendingStatusColor
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenStatusLine

@Composable
internal fun SettingsSyncSection(
    offlineMode: Boolean,
    pendingSyncCount: Int,
    syncRequired: Boolean,
    lastSyncAt: String,
    cacheSizeBytes: Long,
    appDataSizeBytes: Long,
    syncing: Boolean,
    clearingLocalCache: Boolean,
    clearingLocalData: Boolean,
    onSyncNow: () -> Unit,
    onClearCache: () -> Unit,
    onClearLocalData: () -> Unit,
) {
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showDeleteDataDialog by remember { mutableStateOf(false) }

    if (showClearCacheDialog) {
        AppAlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_cache_title),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { showClearCacheDialog = false }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(
                                R.string.settings_close_dialog,
                            ),
                        )
                    }
                }
            },
            text = { Text(stringResource(R.string.settings_clear_cache_confirm)) },
            confirmButton = {
                ScreenActionButton(
                    text = stringResource(R.string.settings_clear_cache),
                    icon = Icons.Filled.DeleteSweep,
                    onClick = {
                        showClearCacheDialog = false
                        onClearCache()
                    },
                    primary = true,
                    destructive = true,
                )
            },
        )
    }

    if (showDeleteDataDialog) {
        AppAlertDialog(
            onDismissRequest = { showDeleteDataDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_delete_local_data_title),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { showDeleteDataDialog = false }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(
                                R.string.settings_close_dialog,
                            ),
                        )
                    }
                }
            },
            text = { Text(stringResource(R.string.settings_delete_local_data_confirm)) },
            confirmButton = {
                ScreenActionButton(
                    text = stringResource(R.string.settings_delete_local_data),
                    icon = Icons.Filled.DeleteForever,
                    onClick = {
                        showDeleteDataDialog = false
                        onClearLocalData()
                    },
                    primary = true,
                    destructive = true,
                )
            },
        )
    }

    val maintenanceBusy = syncing || clearingLocalCache || clearingLocalData
    val pendingChanges = pendingSyncCount > 0 || syncRequired
    val context = LocalContext.current

    ScreenCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Storage,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.settings_offline_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                ScreenStatusLine(
                    text = stringResource(
                        if (offlineMode) {
                            R.string.settings_sync_offline_state
                        } else {
                            R.string.settings_sync_online_state
                        },
                    ),
                    dotColor = if (offlineMode) {
                        MaterialTheme.colorScheme.error
                    } else {
                        ActiveStatusColor
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            IconButton(
                onClick = onSyncNow,
                enabled = !maintenanceBusy,
            ) {
                if (syncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = stringResource(
                            R.string.settings_sync_required_action_generic,
                        ),
                    )
                }
            }
        }
        Text(
            stringResource(R.string.settings_offline_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ScreenStatusLine(
            text = when {
                pendingSyncCount > 0 -> stringResource(
                    R.string.settings_sync_required_pending,
                    pendingSyncCount,
                )
                syncRequired -> stringResource(R.string.settings_sync_required)
                else -> stringResource(R.string.settings_sync_up_to_date)
            },
            dotColor = if (pendingChanges) {
                PendingStatusColor
            } else {
                ActiveStatusColor
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = if (lastSyncAt.isBlank()) {
                stringResource(R.string.settings_sync_never)
            } else {
                stringResource(
                    R.string.settings_sync_last,
                    lastSyncAt.take(19).replace('T', ' '),
                )
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                R.string.settings_cache_size,
                Formatter.formatShortFileSize(context, cacheSizeBytes),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                R.string.settings_app_data_size,
                Formatter.formatShortFileSize(context, appDataSizeBytes),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AdaptiveActionRow(
            actions = listOf(
                { buttonModifier ->
                    ScreenActionButton(
                        text = stringResource(
                            if (clearingLocalCache) R.string.settings_clearing_cache
                            else R.string.settings_clear_cache,
                        ),
                        icon = Icons.Filled.DeleteSweep,
                        onClick = { showClearCacheDialog = true },
                        enabled = !maintenanceBusy,
                        loading = clearingLocalCache,
                        modifier = buttonModifier,
                    )
                },
                { buttonModifier ->
                    ScreenActionButton(
                        text = stringResource(
                            if (clearingLocalData) R.string.settings_deleting_local_data
                            else R.string.settings_delete_local_data,
                        ),
                        icon = Icons.Filled.DeleteForever,
                        onClick = { showDeleteDataDialog = true },
                        enabled = !maintenanceBusy,
                        loading = clearingLocalData,
                        destructive = true,
                        modifier = buttonModifier,
                    )
                },
            ),
        )
    }
}

