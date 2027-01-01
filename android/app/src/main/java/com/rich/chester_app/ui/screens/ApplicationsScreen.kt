package com.rich.chester_app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.JobApiClient.ApplicationQueueEntry
import com.rich.chester_app.ui.components.AdaptiveActionRow
import com.rich.chester_app.ui.components.PendingStatusColor
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenContentPadding
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenLoadingState
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenPullToRefresh
import com.rich.chester_app.ui.components.ScreenStatusLine

@Composable
fun ApplicationsScreen(
    items: List<ApplicationQueueEntry>,
    loading: Boolean,
    error: Boolean,
    statusFilter: String,
    onStatusFilterChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onUpdateStatus: (ApplicationQueueEntry, String) -> Unit,
    onOpenLink: (ApplicationQueueEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmationItem by remember { mutableStateOf<ApplicationQueueEntry?>(null) }
    val listState = rememberLazyListState()
    val selectedStatusLabel = when (statusFilter) {
        "applied" -> R.string.queue_filter_applied
        "dismissed" -> R.string.queue_filter_dismissed
        else -> R.string.queue_filter_pending
    }

    ScreenPullToRefresh(
        refreshing = loading,
        onRefresh = onRefresh,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = ScreenContentPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScreenIntro(stringResource(R.string.queue_intro))
                    DropdownSelector(
                        label = stringResource(R.string.queue_filter_label),
                        selectedValue = stringResource(selectedStatusLabel),
                        options = listOf(
                            "pending_review" to stringResource(R.string.queue_filter_pending),
                            "applied" to stringResource(R.string.queue_filter_applied),
                            "dismissed" to stringResource(R.string.queue_filter_dismissed),
                        ),
                        onOptionSelected = onStatusFilterChange,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.FilterList,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (loading) {
                        ScreenLoadingState()
                    }
                    if (error) {
                        ScreenMessage(
                            text = stringResource(R.string.queue_error),
                            isError = true,
                        )
                    }
                }
            }

            if (!loading && !error && items.isEmpty()) {
                item {
                    ScreenMessage(stringResource(R.string.queue_empty))
                }
            }

            items.forEach { item ->
                item(key = item.jobId) {
                    ApplicationCard(
                        item = item,
                        onUpdateStatus = { status ->
                            if (status == "applied") confirmationItem = item
                            else onUpdateStatus(item, status)
                        },
                        onOpenLink = { onOpenLink(item) },
                    )
                }
            }
        }
    }

    confirmationItem?.let { item ->
        AppAlertDialog(
            onDismissRequest = { confirmationItem = null },
            title = { Text(stringResource(R.string.queue_applied_confirm_title)) },
            text = { Text(stringResource(R.string.queue_applied_confirm_body)) },
            confirmButton = {
                ScreenActionButton(
                    text = stringResource(R.string.queue_applied_confirm_action),
                    icon = Icons.Filled.Check,
                    onClick = {
                        confirmationItem = null
                        onUpdateStatus(item, "applied")
                    },
                    primary = true,
                )
            },
            dismissButton = {
                ScreenActionButton(
                    text = stringResource(R.string.queue_cancel),
                    icon = Icons.Filled.Close,
                    onClick = { confirmationItem = null },
                )
            },
        )
    }
}

@Composable
private fun ApplicationCard(
    item: ApplicationQueueEntry,
    onUpdateStatus: (String) -> Unit,
    onOpenLink: () -> Unit,
) {
    val statusLabel = when (item.status) {
        "applied" -> R.string.queue_filter_applied
        "dismissed" -> R.string.queue_filter_dismissed
        else -> R.string.queue_filter_pending
    }
    val statusDotColor = when (item.status) {
        "applied" -> MaterialTheme.colorScheme.primary
        "dismissed" -> MaterialTheme.colorScheme.outline
        else -> PendingStatusColor
    }
    val hasListingLink =
        item.applicationUrl.isNotBlank() || item.url.isNotBlank()
    ScreenCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (hasListingLink) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (hasListingLink) {
                            Modifier.clickable(onClick = onOpenLink)
                        } else {
                            Modifier
                        },
                    ),
            )
            if (hasListingLink) {
                IconButton(onClick = onOpenLink) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(
                            R.string.queue_open_listing,
                        ),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Text(item.company, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(
                R.string.queue_location,
                item.location.ifBlank {
                    stringResource(R.string.queue_unknown_location)
                },
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        if (item.description.isNotBlank()) {
            Text(
                item.description,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            stringResource(
                R.string.queue_source_score,
                item.source,
                item.matchScore,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        ScreenStatusLine(
            text = stringResource(statusLabel),
            dotColor = statusDotColor,
        )
        if (item.status == "pending_review") {
            AdaptiveActionRow(
                actions = listOf(
                    { actionModifier ->
                        ScreenActionButton(
                            text = stringResource(R.string.queue_mark_applied),
                            icon = Icons.Filled.Check,
                            onClick = { onUpdateStatus("applied") },
                            modifier = actionModifier,
                        )
                    },
                    { actionModifier ->
                        ScreenActionButton(
                            text = stringResource(R.string.queue_dismiss),
                            icon = Icons.Filled.Close,
                            onClick = { onUpdateStatus("dismissed") },
                            modifier = actionModifier,
                        )
                    },
                ),
            )
        }
    }
}
