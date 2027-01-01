package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.RoleDefinition.Companion.fallbackRoles
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.data.VacancyEdit
import com.rich.chester_app.data.usableCvsForVacancy
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenPagePadding
import com.rich.chester_app.ui.components.WrappingChipRow

@Composable
fun VacancyDetailScreen(
    vacancy: Vacancy,
    roles: List<RoleDefinition>,
    cvs: List<CvMetadata>,
    language: String,
    saving: Boolean,
    preparingEmail: Boolean,
    onOpenLink: (String) -> Unit,
    onPrepareEmail: () -> Unit,
    onStatusChange: (String) -> Unit,
    onSave: (VacancyEdit) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDeleteConfirmation by remember(vacancy.id) { mutableStateOf(false) }
    var editing by rememberSaveable(vacancy.id) { mutableStateOf(false) }
    val availableRoles = roles.ifEmpty { fallbackRoles() }
    var roleId by rememberSaveable(vacancy.id) { mutableStateOf(vacancy.role) }
    var company by rememberSaveable(vacancy.id) { mutableStateOf(vacancy.company) }
    var position by rememberSaveable(vacancy.id) { mutableStateOf(vacancy.position) }
    var description by rememberSaveable(vacancy.id) { mutableStateOf(vacancy.description) }
    var email by rememberSaveable(vacancy.id) { mutableStateOf(vacancy.email.orEmpty()) }
    var subject by rememberSaveable(vacancy.id) { mutableStateOf(vacancy.subject) }
    var jobUrl by rememberSaveable(vacancy.id) { mutableStateOf(vacancy.jobUrl) }
    var applicationUrl by rememberSaveable(vacancy.id) {
        mutableStateOf(vacancy.applicationUrl)
    }
    var editLanguage by rememberSaveable(vacancy.id) { mutableStateOf(vacancy.language) }

    fun resetFields() {
        roleId = vacancy.role
        company = vacancy.company
        position = vacancy.position
        description = vacancy.description
        email = vacancy.email.orEmpty()
        subject = vacancy.subject
        jobUrl = vacancy.jobUrl
        applicationUrl = vacancy.applicationUrl
        editLanguage = vacancy.language
    }

    val roleLabel = availableRoles
        .firstOrNull { it.id == vacancy.role }
        ?.label(language)
        ?: vacancy.role
    val usableCvs = cvs.usableCvsForVacancy(vacancy.role, vacancy.language)
    val hasUsableCv = usableCvs.isNotEmpty()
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ScreenPagePadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!editing) {
            DetailField(stringResource(R.string.detail_company), vacancy.company)
            DetailField(stringResource(R.string.detail_position), vacancy.position)
            DetailField(stringResource(R.string.detail_role), roleLabel)
            DetailField(stringResource(R.string.detail_language), vacancy.language)
            DetailField(stringResource(R.string.detail_source), vacancy.sourceApp)
            DetailField(
                stringResource(R.string.detail_origin),
                stringResource(
                    if (vacancy.origin == "captured") R.string.detail_origin_captured
                    else R.string.detail_origin_other,
                ),
            )
            DetailField(stringResource(R.string.detail_saved_at), vacancy.createdAt)
            if (vacancy.publishedAt.isNotBlank()) {
                DetailField(stringResource(R.string.detail_published_at), vacancy.publishedAt.take(19).replace('T', ' '))
            }
            vacancy.extractionConfidence?.let { confidence ->
                DetailField(
                    stringResource(R.string.detail_confidence),
                    "${(confidence * 100).toInt()}%",
                )
            }
            DetailField(
                stringResource(R.string.detail_completeness),
                stringResource(
                    if (vacancy.isComplete) R.string.detail_complete
                    else R.string.detail_incomplete,
                ) + " · " + "${(vacancy.completeness * 100).toInt()}%",
            )
            DetailField(
                stringResource(R.string.detail_missing_fields),
                if (missingLabels.isEmpty()) {
                    stringResource(R.string.detail_no_missing_fields)
                } else {
                    missingLabels.joinToString(", ")
                },
            )
            DetailField(
                stringResource(R.string.detail_contact),
                vacancy.email ?: stringResource(R.string.detail_no_contact),
            )
            DetailField(
                stringResource(R.string.detail_email_valid),
                if (vacancy.emailValid) {
                    stringResource(R.string.detail_email_valid)
                } else {
                    stringResource(R.string.detail_email_invalid)
                },
            )
            DetailField(
                stringResource(R.string.detail_sent),
                stringResource(
                    if (vacancy.isSent) R.string.detail_sent
                    else R.string.detail_not_sent,
                ),
            )
            if (vacancy.selectedCvFilename.isNotBlank()) {
                DetailField(
                    stringResource(R.string.detail_selected_cv),
                    vacancy.selectedCvFilename,
                )
            }
            if (vacancy.selectedCvReason.isNotBlank()) {
                DetailField(
                    stringResource(R.string.detail_selected_cv_reason),
                    vacancy.selectedCvReason,
                )
            }
            if (usableCvs.isNotEmpty()) {
                DetailField(
                    stringResource(R.string.detail_available_cvs),
                    usableCvs.joinToString(", ") { it.filename },
                )
            }
            if (vacancy.description.isNotBlank()) {
                Text(
                    stringResource(R.string.detail_description),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(vacancy.description)
            }
            val applicationUrlValue = vacancy.applicationUrl.ifBlank { vacancy.jobUrl }
            if (
                applicationUrlValue.startsWith("https://") ||
                applicationUrlValue.startsWith("http://")
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    IconButton(onClick = { onOpenLink(applicationUrlValue) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(R.string.detail_open_link),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (
                vacancy.origin == "captured" &&
                !vacancy.isSent &&
                vacancy.status == "pending_review" &&
                vacancy.emailValid &&
                !vacancy.email.isNullOrBlank()
            ) {
                if (!hasUsableCv) {
                    ScreenMessage(
                        text = stringResource(
                            R.string.detail_no_cv_for_email,
                            roleLabel,
                            vacancy.language,
                        ),
                        isError = true,
                    )
                }
                ScreenActionButton(
                    text = stringResource(
                        if (preparingEmail) R.string.detail_preparing_email
                        else R.string.detail_send_cv_email,
                    ),
                    icon = Icons.AutoMirrored.Filled.Send,
                    onClick = onPrepareEmail,
                    enabled = !preparingEmail && !saving && hasUsableCv,
                    loading = preparingEmail,
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (vacancy.origin == "captured" && !vacancy.isSent) {
                ScreenActionButton(
                    text = stringResource(R.string.detail_edit),
                    icon = Icons.Filled.Edit,
                    onClick = { editing = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (vacancy.origin == "captured") {
                ScreenMessage(stringResource(R.string.detail_readonly_sent))
            }
            if (vacancy.status == "pending_review") {
                ScreenActionButton(
                    text = stringResource(R.string.detail_mark_applied),
                    icon = Icons.Filled.Check,
                    onClick = { onStatusChange("applied") },
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ScreenActionButton(
                    text = stringResource(R.string.detail_dismiss),
                    icon = Icons.Filled.Close,
                    onClick = { onStatusChange("dismissed") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (vacancy.origin == "captured") {
                ScreenActionButton(
                    text = stringResource(R.string.detail_delete),
                    icon = Icons.Filled.Delete,
                    onClick = { showDeleteConfirmation = true },
                    destructive = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Text(
                stringResource(R.string.detail_edit),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            DropdownSelector(
                label = stringResource(R.string.detail_role),
                selectedValue = availableRoles
                    .firstOrNull { it.id == roleId }
                    ?.label(language)
                    ?: roleId.ifBlank { stringResource(R.string.cv_role_label) },
                options = availableRoles.map { role ->
                    role.id to role.label(language)
                },
                onOptionSelected = { roleId = it },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Work,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = company,
                onValueChange = { company = it.take(160) },
                label = { Text(stringResource(R.string.detail_company)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = position,
                onValueChange = { position = it.take(160) },
                label = { Text(stringResource(R.string.detail_position)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.take(254) },
                label = { Text(stringResource(R.string.detail_contact)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it.take(180) },
                label = { Text(stringResource(R.string.detail_subject)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = jobUrl,
                onValueChange = { jobUrl = it.take(2000) },
                label = { Text(stringResource(R.string.detail_job_url)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = applicationUrl,
                onValueChange = { applicationUrl = it.take(2000) },
                label = { Text(stringResource(R.string.detail_application_url)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(12000) },
                label = { Text(stringResource(R.string.detail_description)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
            )
            Text(
                stringResource(R.string.detail_language),
                style = MaterialTheme.typography.labelLarge,
            )
            WrappingChipRow {
                FilterChip(
                    selected = editLanguage == "es",
                    onClick = { editLanguage = "es" },
                    label = { Text(stringResource(R.string.capture_spanish)) },
                )
                FilterChip(
                    selected = editLanguage == "en",
                    onClick = { editLanguage = "en" },
                    label = { Text(stringResource(R.string.capture_english)) },
                )
            }
            ScreenActionButton(
                text = stringResource(
                    if (saving) R.string.detail_saving else R.string.detail_save,
                ),
                icon = Icons.Filled.Save,
                onClick = {
                    onSave(
                        VacancyEdit(
                            role = roleId,
                            company = company.trim(),
                            position = position.trim(),
                            description = description.trim(),
                            language = editLanguage,
                            email = email.trim(),
                            subject = subject.trim(),
                            jobUrl = jobUrl.trim(),
                            applicationUrl = applicationUrl.trim(),
                        ),
                    )
                },
                enabled = !saving && roleId.isNotBlank(),
                loading = saving,
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ScreenActionButton(
                text = stringResource(R.string.detail_cancel),
                icon = Icons.Filled.Close,
                onClick = {
                    resetFields()
                    editing = false
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }


    if (showDeleteConfirmation) {
        DeleteVacancyConfirmDialog(
            onDismiss = { showDeleteConfirmation = false },
            onConfirm = {
                showDeleteConfirmation = false
                onDelete()
            },
        )
    }
}
