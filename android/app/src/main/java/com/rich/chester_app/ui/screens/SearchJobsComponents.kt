package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.backend.AdzunaCountries
import com.rich.chester_app.data.CustomRoleDraft
import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.data.SearchJobSource
import com.rich.chester_app.ui.components.AdaptiveActionRow
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import java.util.Locale


@Composable
internal fun CustomRoleDialog(
    onDismiss: () -> Unit,
    onCreate: (CustomRoleDraft) -> Unit,
) {
    var profession by rememberSaveable { mutableStateOf("") }
    var displayEs by rememberSaveable { mutableStateOf("") }
    var displayEn by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var keywords by rememberSaveable { mutableStateOf("") }
    var aliases by rememberSaveable { mutableStateOf("") }
    val canCreate = profession.trim().length >= 2

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_custom_role_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.search_custom_role_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = profession,
                    onValueChange = { profession = it.take(80) },
                    label = { Text(stringResource(R.string.search_custom_role_profession)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = displayEs,
                    onValueChange = { displayEs = it.take(80) },
                    label = { Text(stringResource(R.string.search_custom_role_display_es)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = displayEn,
                    onValueChange = { displayEn = it.take(80) },
                    label = { Text(stringResource(R.string.search_custom_role_display_en)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(120) },
                    label = { Text(stringResource(R.string.search_custom_role_search_query)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = keywords,
                    onValueChange = { keywords = it.take(400) },
                    label = { Text(stringResource(R.string.search_custom_role_keywords)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = aliases,
                    onValueChange = { aliases = it.take(400) },
                    label = { Text(stringResource(R.string.search_custom_role_aliases)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            ScreenActionButton(
                text = stringResource(R.string.search_custom_role_create),
                icon = Icons.Filled.Add,
                onClick = {
                    onCreate(
                        CustomRoleDraft(
                            profession = profession.trim(),
                            displayNameEs = displayEs.trim(),
                            displayNameEn = displayEn.trim(),
                            searchQuery = searchQuery.trim(),
                            keywords = keywords.split(",")
                                .map { it.trim() }
                                .filter(String::isNotEmpty),
                            aliases = aliases.split(",")
                                .map { it.trim() }
                                .filter(String::isNotEmpty),
                        ),
                    )
                },
                enabled = canCreate,
                primary = true,
            )
        },
        dismissButton = {
            ScreenActionButton(
                text = stringResource(R.string.search_custom_role_cancel),
                icon = Icons.Filled.Close,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
internal fun DropdownSelector(
    label: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
    onOptionSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selectedValue,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            leadingIcon = leadingIcon,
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
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { [key, displayText] ->
                DropdownMenuItem(
                    text = { Text(displayText) },
                    leadingIcon = if (displayText == selectedValue) {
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
                        onOptionSelected(key)
                        expanded = false
                    },
                )
            }
        }
    }
}

internal fun requiresEnglishOrIsEnglish(job: SearchJob): Boolean {
    val textToAnalyze = "${job.title} ${job.description} ${job.tags.joinToString(" ")}".lowercase(Locale.ROOT)

    val englishKeywords = listOf(
        "english required",
        "requiere inglés",
        "requiere ingles",
        "inglés avanzado",
        "ingles avanzado",
        "inglés fluido",
        "ingles fluido",
        "advanced english",
        "fluent english",
        "bilingual",
        "bilingüe",
        "bilingue",
        "must speak english",
        "english level",
        "nivel de inglés",
        "nivel de ingles",
        "english b2",
        "english c1",
        "english c2",
        "inglés b2",
        "inglés c1",
        "inglés c2",
        "ingles b2",
        "ingles c1",
        "ingles c2",
        "english mandatory",
        "mandatory english",
        "100% english",
        "100% inglés",
        "100% ingles",
        "english-speaking",
    )

    if (englishKeywords.any { textToAnalyze.contains(it) }) {
        return true
    }

    if (job.tags.any { tag ->
            val t = tag.lowercase(Locale.ROOT)
            t == "english" || t == "inglés" || t == "ingles" || t == "en"
        }
    ) {
        return true
    }

    return false
}

@Composable
internal fun SearchJobCard(
    job: SearchJob,
    queued: Boolean,
    queueing: Boolean,
    onOpenListing: () -> Unit,
    onOpenApplication: () -> Unit,
    onQueueJob: () -> Unit,
) {
    val unknownLocation = stringResource(R.string.search_unknown_location)
    val displayLocation = job.location.ifBlank { unknownLocation }
    ScreenCard(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = job.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(job.company, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (job.publishedAt.isNotBlank()) {
            Text(
                stringResource(R.string.search_published_at, job.publishedAt.take(19).replace('T', ' ')),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.search_location_value, displayLocation),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(
                    if (job.remote) R.string.search_workplace_remote
                    else R.string.search_workplace_onsite,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (job.employmentType.isNotBlank()) {
                Text(
                    employmentTypeLabel(job.employmentType),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (job.tags.isNotEmpty()) {
            Text(
                stringResource(R.string.search_tags, job.tags.take(5).joinToString()),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (job.description.isNotBlank()) {
            Text(
                text = job.description,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val sourceNames = job.sources.map(SearchJobSource::name)
            .filter(String::isNotBlank)
            .distinct()
            .map(::searchProviderDisplayName)
            .ifEmpty {
                listOf(job.source)
                    .filter(String::isNotBlank)
                    .map(::searchProviderDisplayName)
            }
        if (sourceNames.isNotEmpty()) {
            Text(
                stringResource(
                    R.string.search_source,
                    sourceNames.joinToString(),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val hasListing = job.url.isNotBlank()
        val hasAppUrl = job.applicationUrl.isNotBlank() && job.applicationUrl != job.url
        val totalActions = (if (hasListing) 1 else 0) + (if (hasAppUrl) 1 else 0) + 1

        AdaptiveActionRow(
            breakpoint = if (totalActions <= 2) 260.dp else 400.dp,
            actions = buildList {
                if (hasListing) {
                    add { actionModifier ->
                        ScreenActionButton(
                            text = stringResource(R.string.search_view_listing_details),
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            onClick = onOpenListing,
                            primary = false,
                            modifier = actionModifier,
                        )
                    }
                }
                if (hasAppUrl) {
                    add { actionModifier ->
                        ScreenActionButton(
                            text = stringResource(R.string.search_open_application),
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            onClick = onOpenApplication,
                            primary = false,
                            modifier = actionModifier,
                        )
                    }
                }
                add { actionModifier ->
                    ScreenActionButton(
                        text = stringResource(
                            if (queued) R.string.search_queued
                            else if (queueing) R.string.search_queue_loading
                            else R.string.search_add_to_queue,
                        ),
                        icon = if (queued) Icons.Filled.Check else Icons.Filled.Add,
                        onClick = onQueueJob,
                        enabled = !queued && !queueing,
                        loading = queueing,
                        primary = true,
                        modifier = actionModifier,
                    )
                }
            },
        )
    }
}

internal fun countryLocationQuery(value: String): String {
    val query = value.trim()
    if (query.isEmpty()) return query
    AdzunaCountries.resolve(query)?.let { return it.nameEnglish }
    if (query.length != 2) return query
    val countryCode = query.uppercase(Locale.ROOT)
    if (countryCode !in Locale.getISOCountries()) return query
    val countryName = Locale.Builder()
        .setRegion(countryCode)
        .build()
        .getDisplayCountry(Locale.ENGLISH)
    return countryName.ifBlank { query }
}
