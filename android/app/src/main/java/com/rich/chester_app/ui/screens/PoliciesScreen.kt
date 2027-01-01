package com.rich.chester_app.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenPagePadding
import com.rich.chester_app.ui.components.ScreenSectionTitle

private data class PolicySection(
    @StringRes val title: Int,
    @StringRes val paragraphs: List<Int>,
)

private val policySections = listOf(
    PolicySection(
        R.string.policies_privacy_title,
        listOf(
            R.string.policies_privacy_storage,
            R.string.policies_privacy_external,
            R.string.policies_privacy_no_tracking,
            R.string.policies_privacy_control,
        ),
    ),
    PolicySection(
        R.string.policies_terms_title,
        listOf(
            R.string.policies_terms_as_is,
            R.string.policies_terms_responsibility,
            R.string.policies_terms_limits,
            R.string.policies_terms_license,
        ),
    ),
    PolicySection(
        R.string.policies_cookies_title,
        listOf(
            R.string.policies_cookies_native,
            R.string.policies_cookies_browser,
        ),
    ),
    PolicySection(
        R.string.policies_permissions_title,
        listOf(
            R.string.policies_permissions_network,
            R.string.policies_permissions_install,
            R.string.policies_permissions_notifications,
            R.string.policies_permissions_accessibility,
            R.string.policies_permissions_files,
        ),
    ),
    PolicySection(
        R.string.policies_third_party_title,
        listOf(R.string.policies_third_party_body),
    ),
    PolicySection(
        R.string.policies_storage_title,
        listOf(R.string.policies_storage_body),
    ),
    PolicySection(
        R.string.policies_open_source_title,
        listOf(R.string.policies_open_source_body),
    ),
)

@Composable
fun PoliciesScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ScreenPagePadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        policySections.forEach { section ->
            ScreenCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ScreenSectionTitle(stringResource(section.title))
                section.paragraphs.forEach { paragraph ->
                    Text(
                        stringResource(paragraph),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
