package com.rich.chester_app.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.backend.AdzunaCountries
import com.rich.chester_app.ui.components.ActiveStatusColor
import com.rich.chester_app.ui.components.AppAlertDialog
import com.rich.chester_app.ui.components.ScreenActionButton
import java.util.Locale

internal data class ConfigHelp(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    @StringRes val openLabelRes: Int,
    val url: String,
    val showUrl: Boolean = true,
)

internal val GroqApiKeyHelp = ConfigHelp(
    titleRes = R.string.backend_config_help_groq_title,
    bodyRes = R.string.backend_config_help_groq_body,
    openLabelRes = R.string.backend_config_help_groq_open,
    url = "https://console.groq.com/keys",
    showUrl = false,
)

internal val GmailAppPasswordHelp = ConfigHelp(
    titleRes = R.string.backend_config_help_gmail_title,
    bodyRes = R.string.backend_config_help_gmail_body,
    openLabelRes = R.string.backend_config_help_gmail_open,
    url = "https://myaccount.google.com/apppasswords",
)

internal val AdzunaCredentialsHelp = ConfigHelp(
    titleRes = R.string.backend_config_help_adzuna_title,
    bodyRes = R.string.backend_config_help_adzuna_body,
    openLabelRes = R.string.backend_config_help_adzuna_open,
    url = "https://developer.adzuna.com/signup",
)

@Composable
internal fun DropdownSelectField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    options: List<String>,
    supporting: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            supportingText = supporting?.let { { Text(it) } },
            singleLine = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
internal fun ModelSelectField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
) {
    val randomModelLabel = stringResource(R.string.backend_config_model_random)
    val options = remember(randomModelLabel) {
        listOf(
            "qwen/qwen3.8-27b",
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "openai/gpt-oss-safeguard-20b",
            "allam-2-7b",
            "meta-llama/llama-prompt-guard-2-22m",
            "meta-llama/llama-prompt-guard-2-86m",
            randomModelLabel,
        )
    }
    DropdownSelectField(
        label = label,
        value = if (value.equals("random", ignoreCase = true) ||
            value.equals("Aleatorio", ignoreCase = true)
        ) {
            randomModelLabel
        } else {
            value
        },
        onChange = { selected ->
            onChange(if (selected == randomModelLabel) "random" else selected)
        },
        options = options,
    )
}

@Composable
internal fun AdzunaCountrySelectField(
    value: String,
    onChange: (String) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val allLabel = stringResource(R.string.backend_config_adzuna_country_all)
    val options = remember(locale, allLabel) {
        linkedMapOf(allLabel to AdzunaCountries.ALL).apply {
            AdzunaCountries.principalCountries
                .sortedBy { it.displayName(locale).lowercase(locale) }
                .forEach { put(it.displayLabel(locale), it.code) }
        }
    }
    val currentCode = when {
        AdzunaCountries.isAll(value) -> AdzunaCountries.ALL
        else -> AdzunaCountries.resolve(value)?.code
            ?: value.trim().lowercase(Locale.ROOT)
    }
    val selectedLabel = options.entries
        .firstOrNull { it.value == currentCode }
        ?.key
        ?: currentCode.uppercase(Locale.ROOT)
    DropdownSelectField(
        label = stringResource(R.string.backend_config_adzuna_country),
        value = selectedLabel,
        onChange = { label -> onChange(options[label] ?: label) },
        options = options.keys.toList(),
    )
}

@Composable
internal fun ConfigTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    secret: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    help: ConfigHelp? = null,
    checkStatus: ConfigCheckStatus = ConfigCheckStatus.IDLE,
    onBlur: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (secret) {
            SecretConfigTextField(
                label = label,
                value = value,
                onChange = onChange,
                help = help,
                onBlur = onBlur,
            )
        } else {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                trailingIcon = help?.let { helpItem ->
                    { ConfigHelpIconButton(label = label, help = helpItem) }
                },
                modifier = Modifier.onFocusLoss(onBlur).fillMaxWidth(),
            )
        }
        ConfigCheckStatusLine(status = checkStatus)
    }
}

@Composable
private fun Modifier.onFocusLoss(onBlur: (() -> Unit)?): Modifier {
    if (onBlur == null) return this
    val currentOnBlur by rememberUpdatedState(onBlur)
    var hadFocus by remember { mutableStateOf(false) }
    return this.onFocusChanged { state ->
        if (state.isFocused) {
            hadFocus = true
        } else if (hadFocus) {
            hadFocus = false
            currentOnBlur()
        }
    }
}

@Composable
internal fun ConfigCheckStatusLine(status: ConfigCheckStatus) {
    val textRes = when (status) {
        ConfigCheckStatus.CHECKING -> R.string.backend_config_check_checking
        ConfigCheckStatus.VALID -> R.string.backend_config_check_valid
        ConfigCheckStatus.INVALID -> R.string.backend_config_check_invalid
        ConfigCheckStatus.UNREACHABLE -> R.string.backend_config_check_unreachable
        ConfigCheckStatus.IDLE -> return
    }
    val color = when (status) {
        ConfigCheckStatus.VALID -> ActiveStatusColor
        ConfigCheckStatus.INVALID -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (status) {
            ConfigCheckStatus.CHECKING -> CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
            )
            ConfigCheckStatus.VALID -> Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp),
            )
            else -> Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}

@Composable
private fun SecretConfigTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    help: ConfigHelp?,
    onBlur: (() -> Unit)?,
) {
    val state = remember(label) { TextFieldState(value) }
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text != currentValue) currentOnChange(text)
        }
    }
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        textObfuscationMode = TextObfuscationMode.Hidden,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = help?.let { helpItem ->
            { ConfigHelpIconButton(label = label, help = helpItem) }
        },
        modifier = Modifier.onFocusLoss(onBlur).fillMaxWidth(),
    )
}

@Composable
private fun ConfigHelpIconButton(
    label: String,
    help: ConfigHelp,
) {
    var showDialog by remember { mutableStateOf(false) }
    IconButton(onClick = { showDialog = true }) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = stringResource(
                R.string.backend_config_help_content_description,
                label,
            ),
        )
    }
    if (showDialog) {
        ConfigHelpDialog(
            help = help,
            onDismiss = { showDialog = false },
        )
    }
}

@Composable
private fun ConfigHelpDialog(
    help: ConfigHelp,
    onDismiss: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(help.titleRes),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(
                            R.string.backend_config_help_close,
                        ),
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(help.bodyRes))
                if (help.showUrl) {
                    Text(
                        text = help.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            ScreenActionButton(
                text = stringResource(help.openLabelRes),
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = {
                    try {
                        uriHandler.openUri(help.url)
                    } catch (_: Exception) {
                        // No browser handler is available; close the dialog.
                    }
                    onDismiss()
                },
                primary = true,
            )
        },
    )
}
