package com.rich.chester_app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.rich.chester_app.BuildConfig
import com.rich.chester_app.R
import com.rich.chester_app.data.AppPreferences
import com.rich.chester_app.data.updates.GitHubReleaseUpdateRepository
import com.rich.chester_app.data.updates.GitHubUpdateScheduler
import com.rich.chester_app.data.updates.GitHubUpdateApk
import com.rich.chester_app.data.updates.GitHubUpdateCheck
import com.rich.chester_app.ui.components.ActiveStatusColor
import com.rich.chester_app.ui.components.PendingStatusColor
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenSectionTitle
import com.rich.chester_app.ui.components.ScreenStatusLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun SettingsAppUpdateSection() {
    val context = LocalContext.current
    val repository = remember(context.applicationContext) {
        GitHubReleaseUpdateRepository(context.applicationContext)
    }
    val preferences = remember(context.applicationContext) {
        AppPreferences(context.applicationContext)
    }
    val coroutineScope = rememberCoroutineScope()
    var updateState by remember { mutableStateOf<AppUpdateUiState>(AppUpdateUiState.Idle) }
    var notificationSettingsError by remember { mutableStateOf(false) }
    var automaticChecksEnabled by remember {
        mutableStateOf(preferences.automaticGithubUpdateChecks)
    }

    ScreenSectionTitle(stringResource(R.string.settings_updates_section))
    ScreenCard {
        Text(
            stringResource(R.string.settings_updates_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.settings_updates_automatic_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.settings_updates_automatic_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = automaticChecksEnabled,
                onCheckedChange = { enabled ->
                    automaticChecksEnabled = enabled
                    GitHubUpdateScheduler.setAutomaticChecksEnabled(context, enabled)
                },
            )
        }
        ScreenActionButton(
            text = stringResource(R.string.settings_updates_manage_notifications),
            icon = Icons.Filled.Notifications,
            onClick = {
                notificationSettingsError = !openNotificationSettings(context)
            },
            primary = false,
            modifier = Modifier.fillMaxWidth(),
        )
        if (notificationSettingsError) {
            Text(
                stringResource(R.string.settings_updates_notification_settings_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        when (val state = updateState) {
            AppUpdateUiState.Idle -> Unit
            AppUpdateUiState.Checking -> ScreenStatusLine(
                text = stringResource(R.string.settings_updates_checking),
                dotColor = PendingStatusColor,
                style = MaterialTheme.typography.bodyMedium,
            )
            is AppUpdateUiState.UpToDate -> ScreenStatusLine(
                text = stringResource(
                    R.string.settings_updates_up_to_date,
                    state.version,
                ),
                dotColor = ActiveStatusColor,
                style = MaterialTheme.typography.bodyMedium,
            )
            is AppUpdateUiState.NoCompatibleApk -> Text(
                stringResource(
                    R.string.settings_updates_no_compatible_apk,
                    state.version,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            is AppUpdateUiState.Available -> {
                ScreenStatusLine(
                    text = stringResource(
                        R.string.settings_updates_available,
                        state.apk.version,
                        state.apk.abi,
                    ),
                    dotColor = ActiveStatusColor,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (state.installPermissionRequired) {
                    Text(
                        stringResource(R.string.settings_updates_install_permission),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            is AppUpdateUiState.Downloading -> ScreenStatusLine(
                text = stringResource(
                    R.string.settings_updates_downloading,
                    state.apk.version,
                ),
                dotColor = PendingStatusColor,
                style = MaterialTheme.typography.bodyMedium,
            )
            is AppUpdateUiState.Downloaded -> {
                ScreenStatusLine(
                    text = stringResource(
                        R.string.settings_updates_downloaded,
                        state.apk.version,
                    ),
                    dotColor = ActiveStatusColor,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (state.installPermissionRequired) {
                    Text(
                        stringResource(R.string.settings_updates_install_permission),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.installerError) {
                    Text(
                        stringResource(R.string.settings_updates_install_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            is AppUpdateUiState.Failed -> Text(
                stringResource(state.message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        val checking = updateState == AppUpdateUiState.Checking
        val downloading = updateState is AppUpdateUiState.Downloading
        ScreenActionButton(
            text = stringResource(
                if (checking) R.string.settings_updates_checking
                else R.string.settings_updates_check,
            ),
            icon = Icons.Filled.Refresh,
            onClick = {
                updateState = AppUpdateUiState.Checking
                coroutineScope.launch {
                    try {
                        updateState = when (
                            val result = repository.checkForUpdate(
                                installedVersion = BuildConfig.VERSION_NAME,
                                supportedAbis = Build.SUPPORTED_ABIS.toList(),
                            )
                        ) {
                            is GitHubUpdateCheck.UpToDate ->
                                AppUpdateUiState.UpToDate(result.installedVersion)
                            is GitHubUpdateCheck.NoCompatibleApk ->
                                AppUpdateUiState.NoCompatibleApk(result.latestVersion)
                            is GitHubUpdateCheck.Available ->
                                AppUpdateUiState.Available(result.apk)
                        }
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        Log.w(TAG, "Failed to check for GitHub app updates.", exception)
                        updateState = AppUpdateUiState.Failed(
                            R.string.settings_updates_check_failed,
                        )
                    }
                }
            },
            enabled = !checking && !downloading,
            loading = checking,
            primary = true,
            modifier = Modifier.fillMaxWidth(),
        )

        when (val state = updateState) {
            is AppUpdateUiState.Available -> ScreenActionButton(
                text = stringResource(
                    R.string.settings_updates_download_install,
                    state.apk.version,
                ),
                icon = Icons.Filled.Download,
                onClick = {
                    downloadAndInstall(
                        context = context,
                        apk = state.apk,
                        repository = repository,
                        coroutineScope = coroutineScope,
                        onStateChange = { updateState = it },
                    )
                },
                enabled = !downloading,
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
            is AppUpdateUiState.Downloading -> ScreenActionButton(
                text = stringResource(
                    R.string.settings_updates_downloading,
                    state.apk.version,
                ),
                icon = Icons.Filled.Download,
                onClick = {},
                loading = true,
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
            is AppUpdateUiState.Downloaded -> ScreenActionButton(
                text = stringResource(
                    R.string.settings_updates_install,
                    state.apk.version,
                ),
                icon = Icons.Filled.InstallMobile,
                onClick = {
                    installOrOpenPermissionSettings(
                        context = context,
                        apk = state.apk,
                        file = state.file,
                        onStateChange = { updateState = it },
                    )
                },
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
            is AppUpdateUiState.Failed -> if (state.apk != null) {
                ScreenActionButton(
                    text = stringResource(
                        R.string.settings_updates_download_install,
                        state.apk.version,
                    ),
                    icon = Icons.Filled.Download,
                    onClick = {
                        downloadAndInstall(
                            context = context,
                            apk = state.apk,
                            repository = repository,
                            coroutineScope = coroutineScope,
                            onStateChange = { updateState = it },
                        )
                    },
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            else -> Unit
        }
    }
}

private fun downloadAndInstall(
    context: Context,
    apk: GitHubUpdateApk,
    repository: GitHubReleaseUpdateRepository,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    onStateChange: (AppUpdateUiState) -> Unit,
) {
    if (!canInstallPackages(context)) {
        onStateChange(AppUpdateUiState.Available(apk, installPermissionRequired = true))
        if (!openInstallPermissionSettings(context)) {
            onStateChange(
                AppUpdateUiState.Failed(
                    message = R.string.settings_updates_install_failed,
                    apk = apk,
                ),
            )
        }
        return
    }

    onStateChange(AppUpdateUiState.Downloading(apk))
    coroutineScope.launch {
        try {
            val file = repository.download(apk)
            installOrOpenPermissionSettings(context, apk, file, onStateChange)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Failed to download or verify a GitHub app update.", exception)
            onStateChange(
                AppUpdateUiState.Failed(
                    message = R.string.settings_updates_download_failed,
                    apk = apk,
                ),
            )
        }
    }
}

private fun installOrOpenPermissionSettings(
    context: Context,
    apk: GitHubUpdateApk,
    file: File,
    onStateChange: (AppUpdateUiState) -> Unit,
) {
    val downloaded = AppUpdateUiState.Downloaded(apk, file)
    if (!file.isFile) {
        onStateChange(
            AppUpdateUiState.Failed(
                message = R.string.settings_updates_download_failed,
                apk = apk,
            ),
        )
        return
    }
    if (!canInstallPackages(context)) {
        onStateChange(downloaded.copy(installPermissionRequired = true))
        if (!openInstallPermissionSettings(context)) {
            onStateChange(
                downloaded.copy(
                    installPermissionRequired = true,
                    installerError = true,
                ),
            )
        }
        return
    }

    try {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.updates",
            file,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        onStateChange(downloaded)
    } catch (exception: ActivityNotFoundException) {
        Log.w(TAG, "Android package installer is unavailable.", exception)
        onStateChange(downloaded.copy(installerError = true))
    } catch (exception: IllegalArgumentException) {
        Log.w(TAG, "Could not share the verified update APK with Android.", exception)
        onStateChange(downloaded.copy(installerError = true))
    } catch (exception: SecurityException) {
        Log.w(TAG, "Android rejected the request to install the verified APK.", exception)
        onStateChange(downloaded.copy(installerError = true))
    }
}

private fun canInstallPackages(context: Context): Boolean =
    context.packageManager.canRequestPackageInstalls()

private fun openInstallPermissionSettings(context: Context): Boolean {
    return try {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri(),
            ),
        )
        true
    } catch (exception: ActivityNotFoundException) {
        Log.w(TAG, "Android installation permission settings are unavailable.", exception)
        false
    } catch (exception: SecurityException) {
        Log.w(TAG, "Android rejected the installation permission settings request.", exception)
        false
    }
}

private fun openNotificationSettings(context: Context): Boolean =
    try {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            },
        )
        true
    } catch (exception: ActivityNotFoundException) {
        Log.w(TAG, "Android app notification settings are unavailable.", exception)
        false
    } catch (exception: SecurityException) {
        Log.w(TAG, "Android rejected the app notification settings request.", exception)
        false
    }

private sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val version: String) : AppUpdateUiState
    data class NoCompatibleApk(val version: String) : AppUpdateUiState
    data class Available(
        val apk: GitHubUpdateApk,
        val installPermissionRequired: Boolean = false,
    ) : AppUpdateUiState
    data class Downloading(val apk: GitHubUpdateApk) : AppUpdateUiState
    data class Downloaded(
        val apk: GitHubUpdateApk,
        val file: File,
        val installPermissionRequired: Boolean = false,
        val installerError: Boolean = false,
    ) : AppUpdateUiState
    data class Failed(
        @androidx.annotation.StringRes val message: Int,
        val apk: GitHubUpdateApk? = null,
    ) : AppUpdateUiState
}

private const val TAG = "SettingsAppUpdate"
private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
