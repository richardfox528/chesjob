package com.rich.chester_app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenSectionTitle

@Composable
internal fun BackendConfigForm(
    draft: BackendConfigDraft,
    onDraftChange: (BackendConfigDraft) -> Unit,
    adzunaExpanded: Boolean,
    onAdzunaExpandedChange: (Boolean) -> Unit,
    checks: BackendConfigCheckState,
) {
    var aiLimitsExpanded by remember { mutableStateOf(false) }
    var emailLimitsExpanded by remember { mutableStateOf(false) }
    val emailsPerDayOptions = remember { listOf("50", "150", "250") }
    val emailsPerMinuteOptions = remember { (2..10).map { it.toString() } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenSectionTitle(stringResource(R.string.backend_config_ai_section))
        ScreenCard {
            ConfigTextField(
                label = stringResource(R.string.backend_config_ai_api_key),
                value = draft.groqApiKey,
                onChange = { onDraftChange(draft.copy(groqApiKey = it)) },
                secret = true,
                help = GroqApiKeyHelp,
                checkStatus = checks.groqStatus,
                onBlur = { checks.checkGroq(draft.groqApiKey) },
            )
            ModelSelectField(
                label = stringResource(R.string.backend_config_ai_model_primary),
                value = draft.groqModelPrimary,
                onChange = { onDraftChange(draft.copy(groqModelPrimary = it)) },
            )
            ModelSelectField(
                label = stringResource(R.string.backend_config_ai_model_fallback),
                value = draft.groqModelFallback,
                onChange = { onDraftChange(draft.copy(groqModelFallback = it)) },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { aiLimitsExpanded = !aiLimitsExpanded }
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.backend_config_ai_limits_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.backend_config_ai_limits_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (aiLimitsExpanded) {
                        Icons.Filled.ExpandLess
                    } else {
                        Icons.Filled.ExpandMore
                    },
                    contentDescription = stringResource(R.string.backend_config_ai_limits_section),
                )
            }
            if (aiLimitsExpanded) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DropdownSelectField(
                        label = stringResource(R.string.backend_config_ai_max_tokens),
                        value = draft.aiMaxTokens,
                        onChange = { onDraftChange(draft.copy(aiMaxTokens = it)) },
                        options = listOf("250", "500", "800", "1000", "1500", "2000", "4000"),
                    )
                    DropdownSelectField(
                        label = stringResource(R.string.backend_config_ai_temperature),
                        value = draft.aiTemperature,
                        onChange = { onDraftChange(draft.copy(aiTemperature = it)) },
                        options = listOf("0.0", "0.1", "0.2", "0.3", "0.5", "0.7", "1.0"),
                    )
                }
            }
        }

        ScreenSectionTitle(stringResource(R.string.backend_config_email_section))
        ScreenCard {
            ConfigTextField(
                label = stringResource(R.string.backend_config_gmail_user),
                value = draft.gmailUser,
                onChange = { onDraftChange(draft.copy(gmailUser = it)) },
                keyboardType = KeyboardType.Email,
                onBlur = { checks.checkGmail(draft) },
            )
            ConfigTextField(
                label = stringResource(R.string.backend_config_gmail_password),
                value = draft.gmailAppPassword,
                onChange = { onDraftChange(draft.copy(gmailAppPassword = it)) },
                secret = true,
                help = GmailAppPasswordHelp,
                checkStatus = checks.gmailStatus,
                onBlur = { checks.checkGmail(draft) },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { emailLimitsExpanded = !emailLimitsExpanded }
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.backend_config_email_limits_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.backend_config_email_limits_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (emailLimitsExpanded) {
                        Icons.Filled.ExpandLess
                    } else {
                        Icons.Filled.ExpandMore
                    },
                    contentDescription = stringResource(R.string.backend_config_email_limits_section),
                )
            }
            if (emailLimitsExpanded) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DropdownSelectField(
                        label = stringResource(R.string.backend_config_email_daily_limit),
                        value = draft.maxEmailsPerDay,
                        onChange = { onDraftChange(draft.copy(maxEmailsPerDay = it)) },
                        options = emailsPerDayOptions,
                        supporting = stringResource(R.string.backend_config_email_daily_limit_help),
                    )
                    DropdownSelectField(
                        label = stringResource(R.string.backend_config_email_minute_limit),
                        value = draft.maxEmailsPerMinute,
                        onChange = { onDraftChange(draft.copy(maxEmailsPerMinute = it)) },
                        options = emailsPerMinuteOptions,
                        supporting = stringResource(R.string.backend_config_email_minute_limit_help),
                    )
                }
            }
        }

        ScreenCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAdzunaExpandedChange(!adzunaExpanded) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.backend_config_adzuna_section),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.backend_config_adzuna_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (adzunaExpanded) {
                        Icons.Filled.ExpandLess
                    } else {
                        Icons.Filled.ExpandMore
                    },
                    contentDescription = stringResource(R.string.backend_config_adzuna_section),
                )
            }
            if (adzunaExpanded) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ConfigTextField(
                        label = stringResource(R.string.backend_config_adzuna_app_id),
                        value = draft.adzunaAppId,
                        onChange = { value ->
                            onDraftChange(
                                draft.copy(
                                    adzunaAppId = value.filter { it.isDigit() },
                                ),
                            )
                        },
                        keyboardType = KeyboardType.Number,
                        help = AdzunaCredentialsHelp,
                        onBlur = { checks.checkAdzuna(draft) },
                    )
                    ConfigTextField(
                        label = stringResource(R.string.backend_config_adzuna_app_key),
                        value = draft.adzunaAppKey,
                        onChange = { onDraftChange(draft.copy(adzunaAppKey = it)) },
                        secret = true,
                        help = AdzunaCredentialsHelp,
                        checkStatus = checks.adzunaStatus,
                        onBlur = { checks.checkAdzuna(draft) },
                    )
                    AdzunaCountrySelectField(
                        value = draft.adzunaCountry,
                        onChange = { onDraftChange(draft.copy(adzunaCountry = it)) },
                    )
                }
            }
        }
    }
}

