package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.ui.components.PdfSource
import com.rich.chester_app.ui.components.PdfThumbnailCard

@Composable
internal fun CvImportDraftItem(
    draft: CvImportDraft,
    saving: Boolean,
    onPreviewPdf: (PdfViewerRequest) -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PdfThumbnailCard(
                source = PdfSource.ContentUri(draft.uri),
                contentDescription = stringResource(
                    R.string.cv_preview_card,
                    draft.fileName,
                ),
                onClick = {
                    onPreviewPdf(
                        PdfViewerRequest(
                            title = draft.fileName,
                            source = PdfSource.ContentUri(draft.uri),
                        ),
                    )
                },
                width = 68.dp,
                height = 90.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.cv_import_ready,
                        draft.fileName,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = {
                    onPreviewPdf(
                        PdfViewerRequest(
                            title = draft.fileName,
                            source = PdfSource.ContentUri(draft.uri),
                        ),
                    )
                },
            ) {
                Icon(
                    imageVector = Icons.Filled.Visibility,
                    contentDescription = stringResource(
                        R.string.cv_preview_pdf,
                        draft.fileName,
                    ),
                )
            }
            IconButton(onClick = onRemove, enabled = !saving) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(
                        R.string.cv_remove_pdf,
                        draft.fileName,
                    ),
                )
            }
        }
    }
}
