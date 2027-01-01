package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.WrappingChipRow

@Composable
internal fun LocationSelectionDialog(
    locations: List<String>,
    currentLocation: String,
    onSelectLocation: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var filterQuery by remember { mutableStateOf("") }
    val filtered = remember(locations, filterQuery) {
        if (filterQuery.isBlank()) {
            locations
        } else {
            locations.filter { it.contains(filterQuery.trim(), ignoreCase = true) }
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.search_location_dialog_title))
                Text(
                    stringResource(R.string.search_location_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text(stringResource(R.string.search_location_dialog_search_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
                WrappingChipRow {
                    filtered.forEach { option ->
                        val isSelected = currentLocation.equals(option, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onSelectLocation(if (isSelected) "" else option)
                                onDismiss()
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
                }
            }
        },
        confirmButton = {
            ScreenActionButton(
                text = stringResource(R.string.search_location_dialog_close),
                icon = Icons.Filled.Close,
                onClick = onDismiss,
                primary = true,
            )
        },
    )
}
