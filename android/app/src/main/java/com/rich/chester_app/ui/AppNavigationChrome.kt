package com.rich.chester_app.ui

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.capture.AccessibilityServiceRecovery

internal enum class AppScreen {
    HOME,
    SEARCH,
    MANAGE,
    BROWSER,
    CAPTURE,
    SETTINGS,
    DETAIL,
    CV_LIBRARY,
    POLICIES,
    BACKEND_CONFIG,
}


@Composable
internal fun AppTopBar(
    screen: AppScreen,
    screenTitle: String,
    syncing: Boolean,
    pendingSyncCount: Int,
    syncRequired: Boolean,
    onNavigateBack: () -> Unit,
    onSyncNow: () -> Unit,
) {
                    TopAppBar(
                        title = {
                            Text(
                                text = screenTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        navigationIcon = {
                            if (screen != AppScreen.HOME) {
                                IconButton(onClick = onNavigateBack) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.detail_back),
                                    )
                                }
                            }
                        },
                        actions = {
                            if (syncRequired || pendingSyncCount > 0) {
                                IconButton(
                                    onClick = onSyncNow,
                                    enabled = !syncing,
                                ) {
                                    if (syncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.Sync,
                                            contentDescription = if (pendingSyncCount > 0) {
                                                stringResource(
                                                    R.string.settings_sync_required_action,
                                                    pendingSyncCount,
                                                )
                                            } else {
                                                stringResource(
                                                    R.string.settings_sync_required_action_generic,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        },
                    )
                }

@Composable
internal fun AppBottomNavigationBar(
    screen: AppScreen,
    onSelectTab: (AppScreen) -> Unit,
    onRefreshAccessibility: () -> Unit,
) {
                    if (
                        screen !in setOf(
                            AppScreen.DETAIL,
                            AppScreen.BROWSER,
                            AppScreen.CV_LIBRARY,
                            AppScreen.POLICIES,
                            AppScreen.BACKEND_CONFIG,
                        )
                    ) {
                        NavigationBar {
                            NavigationBarItem(
                                selected = screen == AppScreen.HOME,
                                onClick = { onSelectTab(AppScreen.HOME) },
                                icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_home)) },
                            )
                            NavigationBarItem(
                                selected = screen == AppScreen.SEARCH,
                                onClick = { onSelectTab(AppScreen.SEARCH) },
                                icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_search)) },
                            )
                            NavigationBarItem(
                                selected = screen == AppScreen.MANAGE,
                                onClick = { onSelectTab(AppScreen.MANAGE) },
                                icon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Assignment,
                                        contentDescription = null,
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_manage)) },
                            )
                            NavigationBarItem(
                                selected = screen == AppScreen.CAPTURE,
                                onClick = { onSelectTab(AppScreen.CAPTURE) },
                                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_capture)) },
                            )
                            NavigationBarItem(
                                selected = screen == AppScreen.SETTINGS,
                                onClick = {
                                    onRefreshAccessibility()
                                    onSelectTab(AppScreen.SETTINGS)
                                },
                                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                label = { Text(stringResource(R.string.nav_settings)) },
                            )
                        }
                    }
}

internal fun isAccessibilityServiceEnabled(context: Context): Boolean =
    AccessibilityServiceRecovery.isServiceEnabled(context)
