package com.rich.chester_app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.extractPublishedEmail
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.CaptureVortexIndicator
import com.rich.chester_app.ui.components.ScreenActionButton
import com.rich.chester_app.ui.components.ScreenCard
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenPagePadding

@Composable
fun CaptureScreen(
    initialText: String,
    sourceApp: String,
    loading: Boolean,
    recognizingImage: Boolean,
    onCaptureTextChange: (String) -> Unit,
    onImageSelected: (Uri) -> Unit,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showInfoDialog by rememberSaveable { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        uri?.let(onImageSelected)
    }
    val displayedSource = when (sourceApp) {
        "shared-text" -> stringResource(R.string.capture_source_share)
        "shared-image", "image-picker" -> stringResource(R.string.capture_source_image)
        "screen-image" -> stringResource(R.string.capture_source_screen_image)
        else -> sourceApp
    }
    val hasEnoughText = initialText.trim().length >= 30
    val publishedEmail = extractPublishedEmail(initialText)
    val canSubmit = !loading && !recognizingImage && hasEnoughText && publishedEmail != null
    val showMissingEmail = initialText.isNotBlank() && publishedEmail == null

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ScreenPagePadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScreenIntro(
                text = stringResource(R.string.capture_intro),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showInfoDialog = true }) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = stringResource(R.string.capture_info_open),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (sourceApp.isNotBlank()) {
            Text(
                text = "${stringResource(R.string.detail_source)}: $displayedSource",
                style = MaterialTheme.typography.labelMedium,
            )
        }
        if (recognizingImage) {
            CaptureVortexIndicator(imagePost = true)
        }
        ScreenActionButton(
            text = stringResource(
                if (recognizingImage) R.string.capture_ocr_processing
                else R.string.capture_select_image,
            ),
            icon = Icons.Filled.Image,
            onClick = { imagePicker.launch("image/*") },
            enabled = !loading && !recognizingImage,
            loading = recognizingImage,
            modifier = Modifier.fillMaxWidth(),
        )
        ScreenCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val emailState = when {
                publishedEmail != null -> CaptureEmailState.Detected
                showMissingEmail -> CaptureEmailState.Missing
                else -> CaptureEmailState.NoText
            }
            CaptureTextEditor(
                value = initialText,
                onValueChange = onCaptureTextChange,
                title = stringResource(R.string.capture_text_label),
                reviewHint = stringResource(R.string.capture_text_review_hint),
                placeholder = stringResource(R.string.capture_text_hint),
                characterCount = pluralStringResource(
                    R.plurals.capture_text_count,
                    initialText.length,
                    initialText.length,
                ),
                emailMessage = when (emailState) {
                    CaptureEmailState.Detected -> stringResource(
                        R.string.capture_email_detected,
                        publishedEmail.orEmpty(),
                    )
                    CaptureEmailState.Missing -> stringResource(R.string.capture_email_missing)
                    CaptureEmailState.NoText -> stringResource(
                        R.string.capture_email_required_hint,
                    )
                },
                emailState = emailState,
            )
        }
        ScreenActionButton(
            text = stringResource(
                if (loading) R.string.capture_processing else R.string.capture_save,
            ),
            icon = Icons.Filled.Save,
            onClick = { onSubmit(initialText) },
            enabled = canSubmit,
            loading = loading,
            primary = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (showInfoDialog) {
        AppAlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text(stringResource(R.string.capture_info_title)) },
            text = { Text(stringResource(R.string.capture_warning)) },
            confirmButton = {
                ScreenActionButton(
                    text = stringResource(R.string.capture_info_close),
                    icon = Icons.Filled.Check,
                    onClick = { showInfoDialog = false },
                    primary = true,
                )
            },
        )
    }
}
