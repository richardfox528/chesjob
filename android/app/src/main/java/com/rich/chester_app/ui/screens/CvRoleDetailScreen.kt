package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.rich.chester_app.ui.components.ScreenContentPadding
import com.rich.chester_app.ui.components.ScreenSectionTitle
import java.io.File

@Composable
internal fun CvRoleDetailScreen(
    roleGroup: CvLibraryRoleGroup,
    roleLabel: String,
    syncingCvId: String?,
    localCvFile: (CvMetadata) -> File?,
    onBack: () -> Unit,
    onOpenPdf: (String, PdfSource) -> Unit,
    onSync: (CvMetadata) -> Unit,
    onDelete: (CvMetadata) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cv_back_to_library),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ScreenSectionTitle(roleLabel)
                    Text(
                        text = stringResource(
                            R.string.cv_files_count,
                            roleGroup.totalCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        roleGroup.languageGroups.forEach { languageGroup ->
            item(key = "lang:${roleGroup.role}:${languageGroup.language}") {
                Text(
                    text = stringResource(
                        R.string.cv_group_count,
                        if (languageGroup.language == "en") {
                            stringResource(R.string.capture_english)
                        } else {
                            stringResource(R.string.capture_spanish)
                        },
                        languageGroup.cvs.size,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items(languageGroup.cvs, key = CvMetadata::cvId) { cv ->
                CvLibraryItem(
                    cv = cv,
                    roleLabel = roleLabel,
                    syncing = syncingCvId == cv.cvId,
                    localCvFile = localCvFile,
                    onOpenPdf = { source -> onOpenPdf(cv.filename, source) },
                    onSync = { onSync(cv) },
                    onDelete = { onDelete(cv) },
                )
            }
        }
    }
}
