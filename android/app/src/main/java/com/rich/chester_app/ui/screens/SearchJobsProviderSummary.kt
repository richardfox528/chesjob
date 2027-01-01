package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.SearchProviderStatus
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard

@Composable
internal fun SearchProviderSummaryCard(
    result: JobSearchResponse,
    resultCount: Int,
    providersExpanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    val refreshedCount = result.providerStatus.count { it.status == "updated" }
    val cachedCount = result.providerStatus.count {
        it.status == "cached" || it.status == "cached_error"
    }
    val issueCount = result.providerStatus.count {
        it.status in setOf("error", "cached_error", "disabled")
    }
    val sourceCount = result.providerStatus.size
    val sourcesSummary = listOf(
        pluralStringResource(R.plurals.search_sources_count, sourceCount, sourceCount),
        pluralStringResource(R.plurals.search_sources_refreshed, refreshedCount, refreshedCount),
        pluralStringResource(R.plurals.search_sources_cached, cachedCount, cachedCount),
        pluralStringResource(R.plurals.search_sources_issues, issueCount, issueCount),
    ).joinToString(" · ")
    Text(
        pluralStringResource(R.plurals.search_result_count, resultCount, resultCount),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
    )
    ScreenCard(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            sourcesSummary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(R.string.search_sources_filter_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ScreenActionButton(
            text = stringResource(
                if (providersExpanded) R.string.search_sources_hide
                else R.string.search_sources_show,
            ),
            icon = if (providersExpanded) {
                Icons.Filled.KeyboardArrowUp
            } else {
                Icons.Filled.KeyboardArrowDown
            },
            onClick = onToggleExpanded,
        )
        if (providersExpanded) {
            result.providerStatus.forEach { provider ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        searchProviderDisplayName(provider.provider),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        providerStatusLabel(provider),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (
                            provider.status == "error" ||
                            provider.status == "cached_error"
                        ) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun providerStatusLabel(provider: SearchProviderStatus): String =
    when (provider.status) {
        "updated" -> {
            val received = provider.received ?: 0
            val newCount = provider.new ?: 0
            listOf(
                stringResource(R.string.search_provider_updated),
                pluralStringResource(R.plurals.search_provider_received, received, received),
                pluralStringResource(R.plurals.search_provider_new, newCount, newCount),
            ).joinToString(" · ")
        }
        "cached" -> stringResource(R.string.search_provider_cached)
        "cached_error" -> stringResource(
            R.string.search_provider_cached_error,
            provider.message ?: stringResource(R.string.search_provider_no_details),
        )
        "error" -> stringResource(
            R.string.search_provider_error,
            provider.message ?: stringResource(R.string.search_provider_no_details),
        )
        "disabled" -> stringResource(
            R.string.search_provider_disabled,
            provider.message ?: stringResource(R.string.search_provider_no_details),
        )
        else -> provider.status
    }
