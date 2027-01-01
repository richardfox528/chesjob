package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rich.chester_app.BuildConfig
import com.rich.chester_app.R
import com.rich.chester_app.data.AppPreferences
import com.rich.chester_app.ui.components.ActiveStatusColor
import com.rich.chester_app.ui.components.AdaptiveActionRow
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenPagePadding
import com.rich.chester_app.ui.components.ScreenSectionTitle
import com.rich.chester_app.ui.components.ScreenStatusLine

enum class BackendConnectionStatus {
    NOT_CHECKED,
    CHECKING,
    ACTIVE,
    INACTIVE,
}

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    accessibilityEnabled: Boolean,
    connectionStatus: BackendConnectionStatus,
    connectionError: String?,
    offlineMode: Boolean,
    pendingSyncCount: Int,
    syncRequired: Boolean,
    lastSyncAt: String,
    cacheSizeBytes: Long,
    appDataSizeBytes: Long,
    syncing: Boolean,
    clearingLocalCache: Boolean,
    clearingLocalData: Boolean,
    cvCount: Int,
    onOpenCvLibrary: () -> Unit,
    onOpenBackendConfig: () -> Unit,
    onCheckConnection: () -> Unit,
    onSyncNow: () -> Unit,
    onClearCache: () -> Unit,
    onClearLocalData: () -> Unit,
    onAccessibilitySettings: () -> Unit,
    onOpenPolicies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var darkMode by remember { mutableStateOf(preferences.darkMode) }
    var language by remember { mutableStateOf(preferences.language) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ScreenPagePadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenSectionTitle(stringResource(R.string.settings_api_section))

        SettingsConnectionSection(
            connectionStatus = connectionStatus,
            connectionError = connectionError,
            onEditConfiguration = onOpenBackendConfig,
            onCheckConnection = onCheckConnection,
        )

        ScreenSectionTitle(stringResource(R.string.settings_offline_section))
        SettingsSyncSection(
            offlineMode = offlineMode,
            pendingSyncCount = pendingSyncCount,
            syncRequired = syncRequired,
            lastSyncAt = lastSyncAt,
            cacheSizeBytes = cacheSizeBytes,
            appDataSizeBytes = appDataSizeBytes,
            syncing = syncing,
            clearingLocalCache = clearingLocalCache,
            clearingLocalData = clearingLocalData,
            onSyncNow = onSyncNow,
            onClearCache = onClearCache,
            onClearLocalData = onClearLocalData,
        )

        SettingsAppUpdateSection()

        ScreenSectionTitle(stringResource(R.string.settings_cvs_section))
        ScreenCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.List,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_cvs_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.settings_cvs_count, cvCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                stringResource(R.string.settings_cvs_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ScreenActionButton(
                text = stringResource(R.string.settings_open_cvs),
                icon = Icons.Filled.Folder,
                onClick = onOpenCvLibrary,
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ScreenSectionTitle(stringResource(R.string.settings_appearance))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.settings_dark_mode))
            Switch(
                checked = darkMode,
                onCheckedChange = {
                    darkMode = it
                    preferences.darkMode = it
                },
            )
        }
        ScreenSectionTitle(stringResource(R.string.settings_language))
        AdaptiveActionRow(
            actions = listOf(
                { buttonModifier ->
                    val isSelected = language == "es"
                    ScreenActionButton(
                        text = stringResource(R.string.capture_spanish),
                        icon = if (isSelected) Icons.Filled.Check else Icons.Filled.Language,
                        onClick = {
                            language = "es"
                            preferences.language = "es"
                        },
                        enabled = true,
                        primary = isSelected,
                        modifier = buttonModifier,
                    )
                },
                { buttonModifier ->
                    val isSelected = language == "en"
                    ScreenActionButton(
                        text = stringResource(R.string.capture_english),
                        icon = if (isSelected) Icons.Filled.Check else Icons.Filled.Language,
                        onClick = {
                            language = "en"
                            preferences.language = "en"
                        },
                        enabled = true,
                        primary = isSelected,
                        modifier = buttonModifier,
                    )
                },
            ),
        )
        ScreenSectionTitle(stringResource(R.string.settings_accessibility))
        ScreenIntro(stringResource(R.string.settings_accessibility_description))
        ScreenStatusLine(
            text = stringResource(
                if (accessibilityEnabled) {
                    R.string.home_capture_on
                } else {
                    R.string.home_capture_off
                },
            ),
            dotColor = if (accessibilityEnabled) {
                ActiveStatusColor
            } else {
                MaterialTheme.colorScheme.outline
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        ScreenActionButton(
            text = stringResource(R.string.settings_open_accessibility),
            icon = Icons.Filled.Accessibility,
            onClick = onAccessibilitySettings,
            primary = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ScreenSectionTitle(stringResource(R.string.settings_policies_section))
        ScreenIntro(stringResource(R.string.settings_policies_description))
        ScreenActionButton(
            text = stringResource(R.string.settings_open_policies),
            icon = Icons.Filled.Policy,
            onClick = onOpenPolicies,
            primary = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
