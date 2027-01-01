package com.rich.chester_app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Card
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
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.ui.components.PdfSource
import java.io.File

@Composable
internal fun CvLibraryItem(
    cv: CvMetadata,
    roleLabel: String,
    syncing: Boolean,
    localCvFile: (CvMetadata) -> File?,
    onOpenPdf: (PdfSource) -> Unit,
    onSync: () -> Unit,
    onDelete: () -> Unit,
) {
    val localFile = localCvFile(cv)
    val pdfSource = localFile?.let { PdfSource.LocalFile(it) }
    CvCard(
        cv = cv,
        roleLabel = roleLabel,
        syncing = syncing,
        pdfSource = pdfSource,
        thumbnailSource = pdfSource,
        onOpenPdf = onOpenPdf,
        onSync = onSync,
        onDelete = onDelete,
    )
}

@Composable
internal fun CvRoleFolderButton(
    roleGroup: CvLibraryRoleGroup,
    roleLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = roleLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(
                        R.string.cv_files_count,
                        roleGroup.totalCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
