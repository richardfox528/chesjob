package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.ui.components.AdaptiveActionRow
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenStatusLine

@Composable
internal fun CustomSearchCard(
    search: CustomSearch,
    roles: List<RoleDefinition>,
    language: String,
    running: Boolean,
    runDisabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onRun: () -> Unit,
    onHistory: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val roleLabel = roles.firstOrNull { it.id == search.role }?.label(language)
        ?: search.role
    val workplaceLabel = when (search.workplace) {
        "remote" -> stringResource(R.string.search_workplace_remote)
        "onsite" -> stringResource(R.string.search_workplace_onsite)
        else -> stringResource(R.string.search_workplace_all)
    }
    val meta = listOf(
        stringResource(R.string.custom_search_role_value, roleLabel),
        workplaceLabel,
        stringResource(R.string.custom_search_max_results_summary, search.maxResults),
    ).joinToString(" · ")
    val stateLabel = if (search.enabled) {
        pluralStringResource(
            R.plurals.custom_search_auto_runs,
            search.intervalHours,
            search.intervalHours,
        )
    } else {
        stringResource(R.string.custom_search_disabled_state)
    }
    val switchLabel = stringResource(R.string.custom_search_enabled, search.name)

    ScreenCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    search.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                ScreenStatusLine(
                    text = stateLabel,
                    dotColor = if (search.enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                )
                Text(
                    meta,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = search.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.semantics { contentDescription = switchLabel },
            )
        }
        if (search.query.isNotBlank()) {
            Text(stringResource(R.string.custom_search_query_value, search.query))
        }
        if (search.location.isNotBlank()) {
            Text(stringResource(R.string.custom_search_location_value, search.location))
        }
        if (search.employmentType.isNotBlank()) {
            Text(
                stringResource(
                    R.string.custom_search_employment_value,
                    search.employmentType,
                ),
            )
        }
        if (search.excludeEnglish) {
            Text(stringResource(R.string.custom_search_exclude_english))
        }
        if (search.lastRunAt.isBlank()) {
            Text(
                stringResource(R.string.custom_search_never_run),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                stringResource(
                    R.string.custom_search_last_run,
                    search.lastRunAt.take(19).replace('T', ' '),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (search.lastStatus == "ok") {
                Text(
                    stringResource(R.string.custom_search_last_status_ok),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (search.lastResultCount != null) {
                    Text(
                        stringResource(
                            R.string.custom_search_last_counts,
                            search.lastResultCount,
                            search.lastNewCount ?: 0,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else if (search.lastStatus == "error") {
                Text(
                    stringResource(R.string.custom_search_last_status_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                if (search.lastError.isNotBlank()) {
                    Text(
                        stringResource(
                            R.string.custom_search_last_error_detail,
                            search.lastError,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        AdaptiveActionRow(
            actions = listOf(
                { actionModifier ->
                    ScreenActionButton(
                        text = stringResource(
                            if (running) R.string.custom_search_running
                            else R.string.custom_search_run_now,
                        ),
                        icon = Icons.Filled.PlayArrow,
                        onClick = onRun,
                        enabled = !runDisabled,
                        loading = running,
                        primary = true,
                        modifier = actionModifier,
                    )
                },
                { actionModifier ->
                    ScreenActionButton(
                        text = stringResource(R.string.custom_search_history),
                        icon = Icons.Filled.History,
                        onClick = onHistory,
                        modifier = actionModifier,
                    )
                },
            ),
        )
        AdaptiveActionRow(
            actions = listOf(
                { actionModifier ->
                    ScreenActionButton(
                        text = stringResource(R.string.custom_search_edit),
                        icon = Icons.Filled.Edit,
                        onClick = onEdit,
                        modifier = actionModifier,
                    )
                },
                { actionModifier ->
                    ScreenActionButton(
                        text = stringResource(R.string.custom_search_delete_confirm),
                        icon = Icons.Filled.Delete,
                        onClick = onDelete,
                        modifier = actionModifier,
                    )
                },
            ),
        )
    }
}
