package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchDraft
import com.rich.chester_app.data.MAX_CUSTOM_SEARCH_INTERVAL_HOURS
import com.rich.chester_app.data.MIN_CUSTOM_SEARCH_INTERVAL_HOURS
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.isValid
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.WrappingChipRow
import java.util.Locale

@Composable
internal fun CustomSearchFormDialog(
    initial: CustomSearch?,
    roles: List<RoleDefinition>,
    language: String,
    onDismiss: () -> Unit,
    onSave: (CustomSearchDraft) -> Unit,
) {
    val availableRoles = remember(roles, language) {
        (roles.ifEmpty { RoleDefinition.fallbackRoles() }).sortedBy { it.label(language).lowercase(Locale.ROOT) }
    }
    val isEditing = !initial?.id.isNullOrBlank()
    val initialKey = initial?.id?.takeIf(String::isNotBlank) ?: "new"
    var name by rememberSaveable(initialKey) { mutableStateOf(initial?.name.orEmpty()) }
    var role by rememberSaveable(initialKey) {
        mutableStateOf(
            initial?.role?.takeIf { id -> availableRoles.any { it.id == id } }
                ?: "",
        )
    }
    var query by rememberSaveable(initialKey) { mutableStateOf(initial?.query.orEmpty()) }
    var workplace by rememberSaveable(initialKey) {
        mutableStateOf(initial?.workplace?.takeIf { it in setOf("all", "remote", "onsite") } ?: "all")
    }
    var location by rememberSaveable(initialKey) { mutableStateOf(initial?.location.orEmpty()) }
    var employmentType by rememberSaveable(initialKey) {
        mutableStateOf(initial?.employmentType.orEmpty())
    }
    var excludeEnglish by rememberSaveable(initialKey) {
        mutableStateOf(initial?.excludeEnglish ?: false)
    }
    var maxResultsText by rememberSaveable(initialKey) {
        mutableStateOf((initial?.maxResults ?: 40).toString())
    }
    var intervalHours by rememberSaveable(initialKey) {
        mutableIntStateOf(
            (initial?.intervalHours ?: 6).coerceIn(
                MIN_CUSTOM_SEARCH_INTERVAL_HOURS,
                MAX_CUSTOM_SEARCH_INTERVAL_HOURS,
            ),
        )
    }
    var enabled by rememberSaveable(initialKey) { mutableStateOf(initial?.enabled ?: true) }
    var attempted by rememberSaveable(initialKey) { mutableStateOf(false) }

    val parsedMaxResults = maxResultsText.toIntOrNull()
    val maxResultsValid = parsedMaxResults != null && parsedMaxResults in 1..100
    val draft = CustomSearchDraft(
        id = initial?.id.orEmpty(),
        name = name.trim(),
        role = role.trim(),
        query = query.trim(),
        workplace = workplace,
        location = location.trim(),
        employmentType = employmentType.trim(),
        excludeEnglish = excludeEnglish,
        maxResults = parsedMaxResults ?: 0,
        intervalHours = intervalHours,
        enabled = enabled,
    )
    val roleOptions = availableRoles.map { it.id to it.label(language) }
    val selectedRoleLabel = if (role.isBlank()) {
        stringResource(R.string.custom_search_role_placeholder)
    } else {
        roleOptions.firstOrNull { it.first == role }?.second
            ?: stringResource(R.string.custom_search_role_placeholder)
    }
    val workplaceOptions = listOf(
        "all" to stringResource(R.string.search_workplace_all),
        "remote" to stringResource(R.string.search_workplace_remote),
        "onsite" to stringResource(R.string.search_workplace_onsite),
    )
    val selectedWorkplaceLabel = workplaceOptions
        .firstOrNull { it.first == workplace }?.second
        ?: stringResource(R.string.search_workplace_all)

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (isEditing) R.string.custom_search_edit_title
                    else R.string.custom_search_create_title,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.custom_search_form_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(120) },
                    label = { Text(stringResource(R.string.custom_search_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                DropdownSelector(
                    label = stringResource(R.string.custom_search_role),
                    selectedValue = selectedRoleLabel,
                    options = roleOptions,
                    onOptionSelected = { role = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(120) },
                    label = { Text(stringResource(R.string.custom_search_query)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                DropdownSelector(
                    label = stringResource(R.string.custom_search_workplace),
                    selectedValue = selectedWorkplaceLabel,
                    options = workplaceOptions,
                    onOptionSelected = { workplace = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it.take(120) },
                    label = { Text(stringResource(R.string.custom_search_location)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = employmentType,
                    onValueChange = { employmentType = it.take(100) },
                    label = { Text(stringResource(R.string.custom_search_employment)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.custom_search_exclude_english),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = excludeEnglish,
                        onCheckedChange = { excludeEnglish = it },
                    )
                }
                OutlinedTextField(
                    value = maxResultsText,
                    onValueChange = { value ->
                        maxResultsText = value.filter(Char::isDigit).take(3)
                    },
                    label = { Text(stringResource(R.string.custom_search_max_results)) },
                    isError = attempted && !maxResultsValid,
                    supportingText = if (attempted && !maxResultsValid) {
                        {
                            Text(stringResource(R.string.custom_search_max_results_error))
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Text(
                    stringResource(R.string.custom_search_interval_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                WrappingChipRow {
                    (MIN_CUSTOM_SEARCH_INTERVAL_HOURS..MAX_CUSTOM_SEARCH_INTERVAL_HOURS).forEach { hours ->
                        FilterChip(
                            selected = intervalHours == hours,
                            onClick = { intervalHours = hours },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.custom_search_interval_option,
                                        hours,
                                    ),
                                )
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.custom_search_automatic_runs),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                    )
                }
                Text(
                    stringResource(R.string.custom_search_automatic_runs_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (attempted && !draft.isValid()) {
                    Text(
                        stringResource(R.string.custom_search_validation_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ScreenActionButton(
                    text = stringResource(R.string.custom_search_cancel),
                    icon = Icons.Filled.Close,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                ScreenActionButton(
                    text = stringResource(R.string.custom_search_save),
                    icon = Icons.Filled.Save,
                    onClick = {
                        attempted = true
                        if (draft.isValid()) onSave(draft)
                    },
                    primary = true,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        dismissButton = null,
    )
}
