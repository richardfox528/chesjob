package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.backend.BackendEnvironment
import com.rich.chester_app.backend.CredentialConnectionChecker
import com.rich.chester_app.ui.components.AdaptiveActionRow
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenPagePadding
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun BackendConfigScreen(
    initialConfig: BackendEnvironment,
    saving: Boolean,
    saveFailed: Boolean,
    isOnboarding: Boolean,
    onSave: (BackendEnvironment) -> Unit,
    onCancel: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var draft by remember(initialConfig) {
        mutableStateOf(BackendConfigDraft.fromEnvironment(initialConfig))
    }
    var adzunaExpanded by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val checks = remember(scope) {
        BackendConfigCheckState(scope, CredentialConnectionChecker())
    }

    LaunchedEffect(draft.groqApiKey) {
        delay(CREDENTIAL_CHECK_DEBOUNCE_MS.milliseconds)
        checks.checkGroq(draft.groqApiKey)
    }
    LaunchedEffect(
        draft.gmailUser,
        draft.gmailAppPassword,
        draft.smtpHost,
        draft.smtpPort,
        draft.smtpTimeoutSeconds,
    ) {
        delay(CREDENTIAL_CHECK_DEBOUNCE_MS.milliseconds)
        checks.checkGmail(draft)
    }
    LaunchedEffect(draft.adzunaAppId, draft.adzunaAppKey) {
        delay(CREDENTIAL_CHECK_DEBOUNCE_MS.milliseconds)
        checks.checkAdzuna(draft)
    }

    val outerModifier = if (isOnboarding) {
        modifier.fillMaxSize().systemBarsPadding()
    } else {
        modifier.fillMaxSize()
    }

    Column(
        modifier = outerModifier
            .verticalScroll(rememberScrollState())
            .padding(ScreenPagePadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isOnboarding) {
            Text(
                text = stringResource(R.string.backend_config_onboarding_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            ScreenIntro(stringResource(R.string.backend_config_onboarding_description))
        } else {
            ScreenIntro(stringResource(R.string.backend_config_settings_description))
        }

        BackendConfigForm(
            draft = draft,
            onDraftChange = {
                checks.onDraftChanged(draft, it)
                draft = it
                validationError = null
            },
            adzunaExpanded = adzunaExpanded,
            onAdzunaExpandedChange = { adzunaExpanded = it },
            checks = checks,
        )

        val errorText = validationError ?: if (saveFailed) {
            stringResource(R.string.backend_config_save_failed)
        } else {
            null
        }
        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        AdaptiveActionRow(
            modifier = Modifier.fillMaxWidth(),
            actions = buildList {
                if (onCancel != null) {
                    add { buttonModifier ->
                        ScreenActionButton(
                            text = stringResource(R.string.backend_config_cancel),
                            icon = Icons.Filled.Close,
                            onClick = onCancel,
                            enabled = !saving,
                            modifier = buttonModifier,
                        )
                    }
                }
                add { buttonModifier ->
                    ScreenActionButton(
                        text = stringResource(
                            if (saving) R.string.backend_config_saving
                            else R.string.backend_config_save,
                        ),
                        icon = Icons.Filled.Save,
                        onClick = {
                            if (checks.canSave(draft)) {
                                try {
                                    val environment = draft.toEnvironment()
                                    validationError = null
                                    onSave(environment)
                                } catch (exception: IllegalArgumentException) {
                                    validationError = exception.message
                                        ?: "Invalid configuration."
                                }
                            }
                        },
                        enabled = !saving && checks.canSave(draft),
                        loading = saving,
                        primary = true,
                        modifier = buttonModifier,
                    )
                }
            },
        )
    }
}

private const val CREDENTIAL_CHECK_DEBOUNCE_MS = 500L
