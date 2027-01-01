package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard

@Composable
internal fun CvImportCard(
    drafts: List<CvImportDraft>,
    availableRoles: List<RoleDefinition>,
    currentRole: RoleDefinition?,
    selectedRoleId: String,
    language: String,
    saving: Boolean,
    onPickPdfs: () -> Unit,
    onPreviewPdf: (PdfViewerRequest) -> Unit,
    onRoleSelected: (String) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onSave: () -> Unit,
) {
    ScreenCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.cv_import_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        ScreenActionButton(
            text = stringResource(
                if (drafts.isEmpty()) R.string.cv_pick_pdf
                else R.string.cv_add_more_pdfs,
            ),
            icon = Icons.Filled.AttachFile,
            onClick = onPickPdfs,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.cv_import_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DropdownSelector(
                label = stringResource(
                    if (drafts.size > 1) R.string.cv_role_multi_label
                    else R.string.cv_role_label,
                ),
                selectedValue = currentRole?.label(language)
                    ?: stringResource(R.string.cv_role_label),
                options = availableRoles.map { role ->
                    role.id to role.label(language)
                },
                onOptionSelected = onRoleSelected,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Work,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (drafts.size > 1) {
            Text(
                stringResource(R.string.cv_selected_count, drafts.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        drafts.forEach { draft ->
            CvImportDraftItem(
                draft = draft,
                saving = saving,
                onPreviewPdf = onPreviewPdf,
                onRemove = { onRemoveDraft(draft.id) },
            )
        }
        ScreenActionButton(
            text = when {
                saving -> stringResource(R.string.cv_saving)
                drafts.size > 1 -> stringResource(R.string.cv_save_many, drafts.size)
                else -> stringResource(R.string.cv_save)
            },
            icon = Icons.Filled.Save,
            onClick = onSave,
            enabled = !saving &&
                drafts.isNotEmpty() &&
                selectedRoleId.isNotBlank(),
            loading = saving,
            primary = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
