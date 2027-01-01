package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchDraft
import com.rich.chester_app.data.CustomSearchRun
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenContentPadding
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenLoadingState
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenPullToRefresh

@Composable
fun CustomSearchesScreen(
    searches: List<CustomSearch>,
    loading: Boolean,
    error: Boolean,
    roles: List<RoleDefinition>,
    language: String,
    runningSearchId: String?,
    runsBySearch: Map<String, List<CustomSearchRun>>,
    loadingRunsId: String?,
    runsErrorId: String?,
    queuedJobIds: Set<String>,
    queueingJobId: String?,
    onRefresh: () -> Unit,
    onSave: (CustomSearchDraft) -> Unit,
    onDelete: (String) -> Unit,
    onToggle: (CustomSearch, Boolean) -> Unit,
    onRun: (String) -> Unit,
    onLoadRuns: (String) -> Unit,
    onOpenJob: (String, String) -> Unit,
    onQueueJob: (SearchJob, CustomSearch) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var historyId by rememberSaveable { mutableStateOf<String?>(null) }

    val editing = searches.firstOrNull { it.id == editingId }
    val deleting = searches.firstOrNull { it.id == deletingId }
    val history = searches.firstOrNull { it.id == historyId }

    LaunchedEffect(historyId) {
        historyId?.let(onLoadRuns)
    }

    ScreenPullToRefresh(
        refreshing = loading,
        onRefresh = onRefresh,
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = ScreenContentPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScreenIntro(stringResource(R.string.custom_search_intro))
                    ScreenActionButton(
                        text = stringResource(R.string.custom_search_add),
                        icon = Icons.Filled.Add,
                        onClick = {
                            editingId = null
                            showCreate = true
                        },
                        primary = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (error) {
                item {
                    ScreenMessage(
                        text = stringResource(R.string.custom_search_error),
                        isError = true,
                    )
                }
            }

            if (loading && searches.isEmpty()) {
                item {
                    ScreenLoadingState(text = stringResource(R.string.custom_search_loading))
                }
            } else if (!error && searches.isEmpty()) {
                item {
                    ScreenMessage(stringResource(R.string.custom_search_empty))
                }
            } else {
                items(searches, key = CustomSearch::id) { search ->
                    CustomSearchCard(
                        search = search,
                        roles = roles,
                        language = language,
                        running = runningSearchId == search.id,
                        runDisabled = runningSearchId != null,
                        onToggle = { enabled -> onToggle(search, enabled) },
                        onRun = {
                            onRun(search.id)
                            historyId = search.id
                        },
                        onHistory = { historyId = search.id },
                        onEdit = {
                            showCreate = false
                            editingId = search.id
                        },
                        onDelete = { deletingId = search.id },
                    )
                }
            }
        }
    }

    if (showCreate || editing != null) {
        CustomSearchFormDialog(
            initial = if (showCreate) null else editing,
            roles = roles,
            language = language,
            onDismiss = {
                showCreate = false
                editingId = null
            },
            onSave = { draft ->
                showCreate = false
                editingId = null
                onSave(draft)
            },
        )
    }

    if (deleting != null) {
        AppAlertDialog(
            onDismissRequest = { deletingId = null },
            title = { Text(stringResource(R.string.custom_search_delete_title)) },
            text = {
                Text(
                    stringResource(R.string.custom_search_delete_body, deleting.name),
                )
            },
            confirmButton = {
                ScreenActionButton(
                    text = stringResource(R.string.custom_search_delete_confirm),
                    icon = Icons.Filled.Delete,
                    onClick = {
                        val id = deleting.id
                        deletingId = null
                        onDelete(id)
                    },
                    primary = true,
                    destructive = true,
                )
            },
            dismissButton = {
                ScreenActionButton(
                    text = stringResource(R.string.custom_search_cancel),
                    icon = Icons.Filled.Close,
                    onClick = { deletingId = null },
                )
            },
        )
    }

    if (history != null) {
        CustomSearchHistoryDialog(
            search = history,
            runs = runsBySearch[history.id].orEmpty(),
            loading = loadingRunsId == history.id,
            running = runningSearchId == history.id,
            error = runsErrorId == history.id,
            queuedJobIds = queuedJobIds,
            queueingJobId = queueingJobId,
            onDismiss = { historyId = null },
            onRetry = { onLoadRuns(history.id) },
            onOpenJob = onOpenJob,
            onQueueJob = onQueueJob,
        )
    }
}

