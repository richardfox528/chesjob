package com.rich.chester_app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** Maximum width for content dialogs on tablets and wide screens. */
internal val DIALOG_MAX_WIDTH: Dp = 560.dp

/**
 * Standard Material 3 alert dialog that uses the available screen width instead of
 * shrinking to the narrow platform default width. On phones, it fills the screen
 * minus horizontal margins; on larger screens it stays centered up to [maxWidth].
 */
@Composable
internal fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    maxWidth: Dp = DIALOG_MAX_WIDTH,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .then(modifier),
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    )
}
