package com.rich.chester_app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.ui.components.AdaptiveActionRow
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.PdfSource
import com.rich.chester_app.ui.components.PdfThumbnailCard
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenStatusLine

internal data class PdfViewerRequest(
    val title: String,
    val source: PdfSource,
)

@Composable
internal fun CvCard(
    cv: CvMetadata,
    roleLabel: String,
    syncing: Boolean,
    pdfSource: PdfSource?,
    thumbnailSource: PdfSource?,
    onOpenPdf: (PdfSource) -> Unit,
    onSync: () -> Unit,
    onDelete: () -> Unit,
) {
    ScreenCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (thumbnailSource != null) {
                PdfThumbnailCard(
                    source = thumbnailSource,
                    contentDescription = stringResource(
                        R.string.cv_preview_card,
                        cv.filename,
                    ),
                    onClick = { pdfSource?.let(onOpenPdf) },
                )
            } else {
                Card(
                    modifier = Modifier
                        .size(width = 84.dp, height = 112.dp)
                        .then(
                            if (pdfSource != null) {
                                Modifier.clickable { onOpenPdf(pdfSource) }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = if (pdfSource != null) {
                                stringResource(
                                    R.string.cv_preview_card,
                                    cv.filename,
                                )
                            } else {
                                null
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    cv.filename,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.cv_role_language,
                        roleLabel,
                        if (cv.language == "en") {
                            stringResource(R.string.capture_english)
                        } else {
                            stringResource(R.string.capture_spanish)
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ScreenStatusLine(
                        text = stringResource(
                            if (cv.availableOnDevice) R.string.cv_status_device
                            else R.string.cv_status_missing_device,
                        ),
                        dotColor = if (cv.availableOnDevice) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    ScreenStatusLine(
                        text = stringResource(
                            if (cv.metadataSynced) R.string.cv_status_synced
                            else R.string.cv_status_missing_sync,
                        ),
                        dotColor = if (cv.metadataSynced) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }
        }
        if (cv.tags.isNotEmpty()) {
            Text(
                stringResource(R.string.cv_tags_display, cv.tags.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (cv.summary.isNotBlank()) {
            Text(cv.summary, style = MaterialTheme.typography.bodyMedium)
        }
        if (cv.originalFilename.isNotBlank() && cv.originalFilename != cv.filename) {
            Text(
                stringResource(R.string.cv_original, cv.originalFilename),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (cv.devicePath.isNotBlank()) {
            Text(
                stringResource(R.string.cv_device_path, cv.devicePath),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AdaptiveActionRow(
            actions = buildList {
                if (pdfSource != null) {
                    add { actionModifier ->
                        ScreenActionButton(
                            text = stringResource(R.string.cv_view_pdf),
                            icon = Icons.Filled.Visibility,
                            onClick = { onOpenPdf(pdfSource) },
                            modifier = actionModifier,
                        )
                    }
                }
                if (!cv.metadataSynced && cv.availableOnDevice) {
                    add { actionModifier ->
                        ScreenActionButton(
                            text = stringResource(
                                if (syncing) R.string.cv_syncing else R.string.cv_sync,
                            ),
                            icon = Icons.Filled.Sync,
                            onClick = onSync,
                            enabled = !syncing,
                            loading = syncing,
                            primary = true,
                            modifier = actionModifier,
                        )
                    }
                }
                add { actionModifier ->
                    ScreenActionButton(
                        text = stringResource(R.string.cv_delete),
                        icon = Icons.Filled.Delete,
                        onClick = onDelete,
                        destructive = true,
                        modifier = actionModifier,
                    )
                }
            },
        )
    }
}

@Composable
internal fun DeleteCvConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cv_delete_title)) },
        text = { Text(stringResource(R.string.cv_delete_confirmation)) },
        confirmButton = {
            ScreenActionButton(
                text = stringResource(R.string.cv_delete),
                icon = Icons.Filled.Delete,
                onClick = onConfirm,
                primary = true,
                destructive = true,
            )
        },
        dismissButton = {
            ScreenActionButton(
                text = stringResource(R.string.cv_cancel),
                icon = Icons.Filled.Close,
                onClick = onDismiss,
            )
        },
    )
}
