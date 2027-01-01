package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.ui.components.AdaptiveActionRow
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.WrappingChipRow

@Composable
internal fun SearchFormContent(
    query: String,
    onQueryChange: (String) -> Unit,
    currentRole: RoleDefinition?,
    availableRoles: List<RoleDefinition>,
    language: String,
    roleMenuExpanded: Boolean,
    onRoleMenuExpandedChange: (Boolean) -> Unit,
    onRoleSelected: (String) -> Unit,
    onShowCustomRoleDialog: () -> Unit,
    rolesLoadFailed: Boolean,
    workplace: String,
    onWorkplaceChange: (String) -> Unit,
    location: String,
    onLocationChange: (String) -> Unit,
    locationOptions: List<String>,
    onEmploymentTypeChange: (String) -> Unit,
    employmentOptions: List<String>,
    selectedEmploymentLabel: String,
    selectedProviderLabel: String,
    providerDropdownOptions: List<Pair<String, String>>,
    onProviderSelected: (String) -> Unit,
    excludeEnglish: Boolean,
    onExcludeEnglishChange: (Boolean) -> Unit,
    selectedSortLabel: String,
    sortOptions: List<Pair<String, String>>,
    onSortSelected: (String) -> Unit,
    loading: Boolean,
    onRunSearch: () -> Unit,
    onSaveCustomSearch: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenIntro(stringResource(R.string.search_intro))
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text(stringResource(R.string.search_keyword_label)) },
            placeholder = { Text(stringResource(R.string.search_keyword_hint)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        RoleDropdownSelector(
            label = stringResource(R.string.search_role_label),
            currentRole = currentRole,
            availableRoles = availableRoles,
            language = language,
            expanded = roleMenuExpanded,
            onExpandedChange = onRoleMenuExpandedChange,
            onRoleSelected = onRoleSelected,
            onShowCustomRoleDialog = onShowCustomRoleDialog,
        )
        if (rolesLoadFailed) {
            ScreenMessage(
                text = stringResource(R.string.search_roles_error),
                isError = true,
            )
        }
        Text(
            stringResource(R.string.search_workplace_label),
            fontWeight = FontWeight.SemiBold,
        )
        WrappingChipRow {
            listOf(
                "all" to R.string.search_workplace_all,
                "remote" to R.string.search_workplace_remote,
                "onsite" to R.string.search_workplace_onsite,
            ).forEach { [key, label] ->
                FilterChip(
                    selected = workplace == key,
                    onClick = { onWorkplaceChange(key) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        OutlinedTextField(
            value = location,
            onValueChange = onLocationChange,
            label = { Text(stringResource(R.string.search_location_label)) },
            placeholder = { Text(stringResource(R.string.search_location_hint)) },
            supportingText = { Text(stringResource(R.string.search_location_help)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        if (locationOptions.isNotEmpty()) {
            var showLocationDialog by rememberSaveable { mutableStateOf(false) }
            val cleanLocations = remember(locationOptions) {
                locationOptions
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sortedWith { a, b ->
                        val aIsRemote = a.contains("remote", ignoreCase = true) || a.contains("remoto", ignoreCase = true)
                        val bIsRemote = b.contains("remote", ignoreCase = true) || b.contains("remoto", ignoreCase = true)
                        when {
                            aIsRemote && !bIsRemote -> -1
                            !aIsRemote && bIsRemote -> 1
                            else -> a.compareTo(b, ignoreCase = true)
                        }
                    }
            }
            val limit = 2
            val visibleLocations = cleanLocations.take(limit)
            val remainingCount = cleanLocations.size - limit

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.search_location_suggestions),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                WrappingChipRow {
                    visibleLocations.forEach { option ->
                        val isSelected = location.equals(option, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onLocationChange(if (isSelected) "" else option)
                            },
                            label = { Text(option, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                    if (cleanLocations.size > limit) {
                        FilterChip(
                            selected = false,
                            onClick = { showLocationDialog = true },
                            label = {
                                Text(
                                    pluralStringResource(
                                        R.plurals.search_location_show_more,
                                        remainingCount,
                                        remainingCount,
                                    ),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
            }

            if (showLocationDialog) {
                LocationSelectionDialog(
                    locations = cleanLocations,
                    currentLocation = location,
                    onSelectLocation = onLocationChange,
                    onDismiss = { showLocationDialog = false },
                )
            }
        }
        if (employmentOptions.isNotEmpty()) {
            val employmentDropdownOptions = listOf("" to stringResource(R.string.search_filter_all)) +
                employmentOptions.map { key -> key to employmentTypeLabel(key) }
            DropdownSelector(
                label = stringResource(R.string.search_employment_label),
                selectedValue = selectedEmploymentLabel,
                options = employmentDropdownOptions,
                onOptionSelected = onEmploymentTypeChange,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        DropdownSelector(
            label = stringResource(R.string.search_provider_label),
            selectedValue = selectedProviderLabel,
            options = providerDropdownOptions,
            onOptionSelected = onProviderSelected,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.search_exclude_english),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Switch(
                checked = excludeEnglish,
                onCheckedChange = onExcludeEnglishChange,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.search_sort_label),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = {
                    if (sortOptions.isNotEmpty()) {
                        val currentIndex = sortOptions.indexOfFirst {
                            it.second == selectedSortLabel
                        }
                        val nextIndex = if (currentIndex == -1) {
                            0
                        } else {
                            (currentIndex + 1) % sortOptions.size
                        }
                        onSortSelected(sortOptions[nextIndex].first)
                    }
                },
            ) {
                Icon(
                    imageVector = Icons.Filled.SwapVert,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(selectedSortLabel)
            }
        }
        AdaptiveActionRow(
            breakpoint = 600.dp,
            actions = listOf(
                { buttonModifier ->
                    ScreenActionButton(
                        text = stringResource(
                            if (loading) R.string.search_loading else R.string.search_action,
                        ),
                        icon = Icons.Filled.Search,
                        onClick = onRunSearch,
                        enabled = !loading,
                        loading = loading,
                        primary = true,
                        modifier = buttonModifier,
                    )
                },
                { buttonModifier ->
                    ScreenActionButton(
                        text = stringResource(R.string.search_save_custom),
                        icon = Icons.Filled.Bookmark,
                        onClick = onSaveCustomSearch,
                        enabled = !loading,
                        modifier = buttonModifier,
                    )
                },
            ),
        )
    }
}

@Composable
private fun RoleDropdownSelector(
    label: String,
    currentRole: RoleDefinition?,
    availableRoles: List<RoleDefinition>,
    language: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onRoleSelected: (String) -> Unit,
    onShowCustomRoleDialog: () -> Unit,
) {
    val selectedText = currentRole?.label(language)
        ?: stringResource(R.string.search_role_all)

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.FilterList,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            singleLine = true,
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
        ) {
            val isAllSelected = currentRole == null
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.search_role_all),
                        fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                },
                leadingIcon = if (isAllSelected) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    null
                },
                onClick = {
                    onRoleSelected("")
                    onExpandedChange(false)
                },
            )
            availableRoles.forEach { option ->
                val isSelected = option.id == currentRole?.id
                DropdownMenuItem(
                    text = {
                        Text(
                            option.label(language),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        onRoleSelected(option.id)
                        onExpandedChange(false)
                    },
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.search_custom_role),
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                onClick = onShowCustomRoleDialog,
            )
        }
    }
}
