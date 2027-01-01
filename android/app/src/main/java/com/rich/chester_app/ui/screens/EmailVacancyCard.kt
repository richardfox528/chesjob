package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.ui.components.ActiveStatusColor
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenStatusLine

@Composable
internal fun EmailVacancyCard(
    vacancy: EmailVacancy,
    roleLabel: String,
    languageLabel: String,
    hasUsableCv: Boolean,
    draftOpen: Boolean,
    draftLoading: Boolean,
    actionsEnabled: Boolean,
    onPrepareDraft: () -> Unit,
    onOpenCvLibrary: () -> Unit,
) {
    val isSent = vacancy.isSent || vacancy.sendStatus == "sent"
    val canPrepare = !isSent && vacancy.hasContact
    ScreenCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = vacancy.position,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = vacancy.company,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(
                R.string.email_role_language,
                roleLabel,
                languageLabel,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (vacancy.email.isNotBlank()) {
            Text(
                text = stringResource(R.string.email_contact, vacancy.email),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (vacancy.selectedCvFilename.isNotBlank()) {
            Text(
                text = stringResource(
                    R.string.email_selected_cv,
                    vacancy.selectedCvFilename,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when {
            isSent -> ScreenStatusLine(
                text = stringResource(R.string.email_already_sent),
                dotColor = MaterialTheme.colorScheme.primary,
            )
            !vacancy.hasContact -> ScreenMessage(
                text = stringResource(R.string.email_missing_contact),
                isError = true,
            )
            !hasUsableCv -> {
                ScreenMessage(
                    text = stringResource(
                        R.string.email_cv_unavailable_for_role,
                        roleLabel,
                        languageLabel,
                    ),
                    isError = true,
                )
                ScreenActionButton(
                    text = stringResource(R.string.email_open_cv_library),
                    icon = Icons.Filled.Folder,
                    onClick = onOpenCvLibrary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            draftOpen -> ScreenStatusLine(
                text = stringResource(R.string.email_draft_open),
                dotColor = MaterialTheme.colorScheme.primary,
            )
            else -> ScreenStatusLine(
                text = stringResource(R.string.email_ready_to_prepare),
                dotColor = ActiveStatusColor,
            )
        }
        if (canPrepare && hasUsableCv && !draftOpen) {
            ScreenActionButton(
                text = stringResource(
                    if (draftLoading) R.string.email_preparing_draft
                    else R.string.email_prepare_draft,
                ),
                icon = Icons.Filled.Edit,
                onClick = onPrepareDraft,
                enabled = actionsEnabled && !draftLoading,
                loading = draftLoading,
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
