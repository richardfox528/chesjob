package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchRun
import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenLoadingState
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenRefreshIconButton
import com.rich.chester_app.ui.components.ScreenStatusLine

@Composable
internal fun CustomSearchHistoryDialog(
    search: CustomSearch,
    runs: List<CustomSearchRun>,
    loading: Boolean,
    running: Boolean,
    error: Boolean,
    queuedJobIds: Set<String>,
    queueingJobId: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onOpenJob: (String, String) -> Unit,
    onQueueJob: (SearchJob, CustomSearch) -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.custom_search_history_title))
                Text(
                    search.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (running) {
                    ScreenLoadingState(
                        text = stringResource(R.string.custom_search_running),
                    )
                }
                if (error) {
                    ScreenMessage(
                        text = stringResource(R.string.custom_search_history_error),
                        isError = true,
                    )
                    ScreenRefreshIconButton(
                        contentDescription = stringResource(
                            R.string.custom_search_history_refresh,
                        ),
                        loading = loading,
                        onClick = onRetry,
                    )
                }
                when {
                    loading && runs.isEmpty() && !running -> {
                        ScreenLoadingState(
                            text = stringResource(R.string.custom_search_history_loading),
                        )
                    }
                    runs.isEmpty() -> {
                        ScreenMessage(stringResource(R.string.custom_search_history_empty))
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 430.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            runs.forEach { run ->
                                item(key = "run-${run.id}") {
                                    CustomSearchRunHeader(run)
                                }
                                if (run.status == "ok") {
                                    if (run.results.isEmpty()) {
                                        item(key = "empty-${run.id}") {
                                            Text(
                                                stringResource(
                                                    R.string.custom_search_run_no_results,
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    } else {
                                        items(
                                            run.results,
                                            key = { job -> "${run.id}-${job.id}" },
                                        ) { job ->
                                            SearchJobCard(
                                                job = job,
                                                queued = job.id in queuedJobIds,
                                                queueing = queueingJobId == job.id,
                                                onOpenListing = {
                                                    onOpenJob(job.url, job.title)
                                                },
                                                onOpenApplication = {
                                                    onOpenJob(
                                                        job.applicationUrl,
                                                        job.title,
                                                    )
                                                },
                                                onQueueJob = { onQueueJob(job, search) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            ScreenActionButton(
                text = stringResource(R.string.custom_search_close),
                icon = Icons.Filled.Close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun CustomSearchRunHeader(run: CustomSearchRun) {
    val statusOk = run.status == "ok"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ScreenStatusLine(
            text = stringResource(
                if (statusOk) R.string.custom_search_status_ok
                else R.string.custom_search_status_error,
            ),
            dotColor = if (statusOk) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
            style = MaterialTheme.typography.labelMedium,
        )
        if (run.finishedAt.isNotBlank()) {
            Text(
                stringResource(
                    R.string.custom_search_run_time,
                    run.finishedAt.take(19).replace('T', ' '),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (statusOk) {
            Text(
                stringResource(
                    R.string.custom_search_run_counts,
                    run.resultCount,
                    run.newCount,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            Text(
                stringResource(
                    R.string.custom_search_run_error,
                    run.error.ifBlank {
                        stringResource(R.string.custom_search_run_error_message)
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
