package com.rich.chester_app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.PendingStatusColor
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenContentPadding
import com.rich.chester_app.ui.components.ScreenEmptyState
import com.rich.chester_app.ui.components.ScreenErrorWithRetry
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenLoadingState
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenPullToRefresh
import com.rich.chester_app.ui.components.ScreenStatusLine

@Composable
fun HomeScreen(
    vacancies: List<Vacancy>,
    captureEnabled: Boolean,
    accessibilityEnabled: Boolean,
    loading: Boolean,
    error: Boolean,
    filter: String,
    onFilterChange: (String) -> Unit,
    onCaptureToggle: (Boolean) -> Unit,
    onEnableAccessibility: () -> Unit,
    onRefresh: () -> Unit,
    onCapture: () -> Unit,
    onVacancyClick: (Vacancy) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMode by rememberSaveable { mutableStateOf("published_newest") }
    var showCaptureInfoDialog by rememberSaveable { mutableStateOf(false) }
    val completeCount = vacancies.count { it.isComplete }
    val validEmailCount = vacancies.count { it.emailValid }
    val visibleVacancies = vacancies
        .filter { vacancy ->
            when (filter) {
                "pending_review" -> vacancy.status == "pending_review"
                "applied" -> vacancy.status == "applied"
                "dismissed" -> vacancy.status == "dismissed"
                "complete" -> vacancy.isComplete
                "incomplete" -> !vacancy.isComplete
                "email_valid" -> vacancy.emailValid
                "email_missing" -> !vacancy.emailValid
                else -> true
            }
        }
        .let { filtered ->
            when (sortMode) {
                "published_oldest" -> filtered.sortedBy { it.publishedAt.ifBlank { it.createdAt } }
                "created_newest" -> filtered.sortedByDescending(Vacancy::createdAt)
                "created_oldest" -> filtered.sortedBy(Vacancy::createdAt)
                else -> filtered.sortedByDescending { it.publishedAt.ifBlank { it.createdAt } }
            }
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
                    ScreenIntro(stringResource(R.string.home_subtitle))
                ScreenCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.home_capture_switch),
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                stringResource(
                                    if (captureEnabled) R.string.home_capture_on
                                    else R.string.home_capture_off,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = captureEnabled,
                            onCheckedChange = onCaptureToggle,
                        )
                    }
                }
                if (captureEnabled && !accessibilityEnabled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ScreenActionButton(
                            text = stringResource(R.string.home_enable_accessibility),
                            icon = Icons.Filled.Accessibility,
                            onClick = onEnableAccessibility,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { showCaptureInfoDialog = true }) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = stringResource(R.string.home_accessibility_info),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                if (captureEnabled && accessibilityEnabled) {
                    Text(
                        text = stringResource(R.string.capture_accessibility_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ScreenActionButton(
                    text = stringResource(R.string.nav_capture),
                    icon = Icons.Filled.Add,
                    onClick = onCapture,
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val filters = listOf(
                    Triple("all", R.string.home_filter_all, vacancies.size),
                    Triple(
                        "pending_review",
                        R.string.home_filter_pending,
                        vacancies.count { it.status == "pending_review" },
                    ),
                    Triple(
                        "applied",
                        R.string.home_filter_applied,
                        vacancies.count { it.status == "applied" },
                    ),
                    Triple(
                        "dismissed",
                        R.string.home_filter_dismissed,
                        vacancies.count { it.status == "dismissed" },
                    ),
                    Triple("complete", R.string.home_filter_complete, completeCount),
                    Triple(
                        "incomplete",
                        R.string.home_filter_incomplete,
                        vacancies.size - completeCount,
                    ),
                    Triple(
                        "email_valid",
                        R.string.home_filter_email_valid,
                        validEmailCount,
                    ),
                    Triple(
                        "email_missing",
                        R.string.home_filter_email_missing,
                        vacancies.size - validEmailCount,
                    ),
                )
                val filterOptions = filters.map { [key, labelResource, count] ->
                    key to "${stringResource(labelResource)} ($count)"
                }
                val selectedFilterLabel = filterOptions
                    .firstOrNull { it.first == filter }
                    ?.second
                    ?: filterOptions.first().second
                DropdownSelector(
                    label = stringResource(R.string.home_filter_label),
                    selectedValue = selectedFilterLabel,
                    options = filterOptions,
                    onOptionSelected = onFilterChange,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.FilterList,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = {
                        sortMode = when (sortMode) {
                            "published_newest" -> "published_oldest"
                            "published_oldest" -> "created_newest"
                            "created_newest" -> "created_oldest"
                            else -> "published_newest"
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapVert,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            when (sortMode) {
                                "published_oldest" -> R.string.home_sort_published_oldest
                                "created_newest" -> R.string.home_sort_created_newest
                                "created_oldest" -> R.string.home_sort_created_oldest
                                else -> R.string.home_sort_published_newest
                            },
                        ),
                    )
                }
            }
        }

        if (loading && vacancies.isEmpty()) {
            item {
                ScreenLoadingState()
            }
        } else if (error && vacancies.isEmpty()) {
            item {
                ScreenErrorWithRetry(
                    message = stringResource(R.string.home_error),
                    retryText = stringResource(R.string.home_retry),
                    loading = loading,
                    onRetry = onRefresh,
                )
            }
        } else if (vacancies.isEmpty()) {
            item {
                ScreenEmptyState(
                    title = stringResource(R.string.home_empty_title),
                    body = stringResource(R.string.home_empty_body),
                )
            }
        } else if (visibleVacancies.isEmpty()) {
            item {
                ScreenMessage(stringResource(R.string.home_empty_filter))
            }
            } else {
                items(visibleVacancies, key = Vacancy::id) { vacancy ->
                    VacancyCard(vacancy, onClick = { onVacancyClick(vacancy) })
                }
            }
        }
        if (showCaptureInfoDialog) {
            AppAlertDialog(
                onDismissRequest = { showCaptureInfoDialog = false },
                title = { Text(stringResource(R.string.capture_info_title)) },
                text = { Text(stringResource(R.string.home_accessibility_recovery_help)) },
                confirmButton = {
                    ScreenActionButton(
                        text = stringResource(R.string.capture_info_close),
                        icon = Icons.Filled.Check,
                        onClick = { showCaptureInfoDialog = false },
                        primary = true,
                    )
                },
            )
        }
    }
}

@Composable
private fun VacancyCard(vacancy: Vacancy, onClick: () -> Unit) {
    ScreenCard(
        modifier = Modifier.clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = vacancy.position.ifBlank { vacancy.company },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = vacancy.company,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ScreenStatusLine(
            text = stringResource(
                when (vacancy.status) {
                    "applied" -> R.string.home_applied
                    "dismissed" -> R.string.home_dismissed
                    else -> R.string.home_pending
                },
            ),
            dotColor = when (vacancy.status) {
                "applied" -> MaterialTheme.colorScheme.primary
                "dismissed" -> MaterialTheme.colorScheme.outline
                else -> PendingStatusColor
            },
        )
        if (vacancy.description.isNotBlank()) {
            Text(
                text = vacancy.description,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            stringResource(
                R.string.home_saved_at,
                vacancy.createdAt.take(19).replace('T', ' '),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (vacancy.publishedAt.isNotBlank()) {
            Text(
                stringResource(
                    R.string.home_published_at,
                    vacancy.publishedAt.take(19).replace('T', ' '),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        vacancy.email?.let { email ->
            Text(
                stringResource(R.string.home_contact, email),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        vacancy.extractionConfidence?.let { confidence ->
            Text(
                stringResource(
                    R.string.home_confidence,
                    (confidence * 100).toInt(),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            stringResource(
                R.string.home_completeness,
                (vacancy.completeness * 100).toInt(),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = if (vacancy.isComplete) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
        )
        val missingLabels = mutableListOf<String>()
        for (field in vacancy.missingFields) {
            missingLabels += when (field) {
                "role" -> stringResource(R.string.detail_role)
                "company" -> stringResource(R.string.detail_company)
                "position" -> stringResource(R.string.detail_position)
                "job_description" -> stringResource(R.string.detail_description)
                "email" -> stringResource(R.string.detail_contact)
                "language" -> stringResource(R.string.detail_language)
                else -> field
            }
        }
        if (missingLabels.isNotEmpty()) {
            Text(
                stringResource(
                    R.string.home_missing_fields,
                    missingLabels.joinToString(", "),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
