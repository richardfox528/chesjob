package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient.EmailDraft
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.RoleDefinition.Companion.fallbackRoles
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenStatusLine

@Composable
internal fun EmailDraftEditor(
    vacancy: EmailVacancy,
    draft: EmailDraft,
    cvs: List<CvMetadata>,
    roles: List<RoleDefinition>,
    language: String,
    selectionUpdating: Boolean,
    sending: Boolean,
    sendError: Boolean,
    onSelectCv: (EmailDraft, CvMetadata) -> Unit,
    onSend: (String, String) -> Unit,
    onClose: () -> Unit,
) {
    var subject by rememberSaveable(draft.jobId, draft.subject) { mutableStateOf(draft.subject) }
    var body by rememberSaveable(draft.jobId, draft.body) { mutableStateOf(draft.body) }
    var showCvPicker by rememberSaveable(draft.jobId) { mutableStateOf(value = false) }
    val availableRoles = roles.ifEmpty { fallbackRoles() }
    val selectedCv = cvs.firstOrNull { it.cvId == draft.cvId }
        ?: cvs.firstOrNull { it.filename == draft.cvFilename }
    val cvReadyForSend = selectedCv?.availableOnDevice == true
    val isSent = vacancy.isSent || vacancy.sendStatus == "sent"

    ScreenCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Email,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                stringResource(R.string.email_draft_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose, enabled = !sending) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.email_close_draft),
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.email_recipient, draft.recipient),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.email_cv_filename, draft.cvFilename),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (draft.selectedCvReason.isNotBlank()) {
                    Text(
                        text = stringResource(
                            R.string.email_selected_reason,
                            draft.selectedCvReason,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                draft.selectedCvConfidence?.let { confidence ->
                    Text(
                        text = stringResource(
                            R.string.email_selected_confidence,
                            (confidence * 100).toInt(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (draft.cvId.isNotBlank() || draft.cvFilename.isNotBlank()) {
                    ScreenStatusLine(
                        text = stringResource(
                            if (cvReadyForSend) R.string.email_cv_available
                            else R.string.email_cv_missing_device,
                        ),
                        dotColor = if (cvReadyForSend) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    ScreenActionButton(
                        text = stringResource(
                            if (selectionUpdating) {
                                R.string.email_cv_selection_pending
                            } else {
                                R.string.email_change_cv
                            },
                        ),
                        icon = Icons.Filled.SwapHoriz,
                        onClick = { showCvPicker = true },
                        enabled = !selectionUpdating && !sending,
                        loading = selectionUpdating,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        OutlinedTextField(
            value = subject,
            onValueChange = { subject = it.take(180) },
            label = { Text(stringResource(R.string.email_subject)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !sending,
        )
        OutlinedTextField(
            value = body,
            onValueChange = { body = it.take(12000) },
            label = { Text(stringResource(R.string.email_body)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 6,
            enabled = !sending,
        )
        if (sendError) {
            ScreenMessage(
                text = stringResource(R.string.email_send_error),
                isError = true,
            )
        }
        Text(
            stringResource(R.string.email_manual_confirmation_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ScreenActionButton(
            text = stringResource(
                if (sending) R.string.email_sending
                else R.string.email_send_reviewed,
            ),
            icon = Icons.AutoMirrored.Filled.Send,
            onClick = { onSend(subject, body) },
            enabled = subject.isNotBlank() &&
                body.isNotBlank() &&
                vacancy.hasContact &&
                !isSent &&
                cvReadyForSend &&
                !sending,
            loading = sending,
            primary = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (showCvPicker) {
        val sortedCvs = remember(cvs) {
            cvs.sortedWith(
                compareBy(
                    { it.role.lowercase() },
                    { it.language },
                    { it.filename.lowercase() },
                ),
            )
        }
        AppAlertDialog(
            onDismissRequest = { showCvPicker = false },
            title = { Text(stringResource(R.string.email_choose_cv_title)) },
            text = {
                if (sortedCvs.isEmpty()) {
                    Text(stringResource(R.string.email_choose_cv_empty))
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sortedCvs.forEach { cv ->
                            val roleLabel = availableRoles
                                .firstOrNull { it.id == cv.role }
                                ?.label(language)
                                ?: cv.role
                            val cvLanguageLabel = if (cv.language == "en") {
                                stringResource(R.string.capture_english)
                            } else {
                                stringResource(R.string.capture_spanish)
                            }
                            val option = stringResource(
                                R.string.email_cv_option,
                                cv.filename,
                                roleLabel,
                                cvLanguageLabel,
                            ) + if (!cv.availableOnDevice) {
                                " · " + stringResource(R.string.email_cv_device_missing)
                            } else {
                                ""
                            }
                            ScreenActionButton(
                                text = option,
                                icon = Icons.Filled.AttachFile,
                                onClick = {
                                    showCvPicker = false
                                    onSelectCv(draft, cv)
                                },
                                enabled = cv.availableOnDevice,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                ScreenActionButton(
                    text = stringResource(R.string.email_cancel),
                    icon = Icons.Filled.Close,
                    onClick = { showCvPicker = false },
                )
            },
        )
    }
}
