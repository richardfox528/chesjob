package com.rich.chester_app.ui.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rich.chester_app.backend.CredentialCheckOutcome
import com.rich.chester_app.backend.CredentialConnectionChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal enum class ConfigCheckStatus {
    IDLE,
    CHECKING,
    VALID,
    INVALID,
    UNREACHABLE,
}

@Stable
internal class BackendConfigCheckState(
    private val scope: CoroutineScope,
    private val checker: CredentialConnectionChecker,
) {
    var groqStatus by mutableStateOf(ConfigCheckStatus.IDLE)
        private set
    var gmailStatus by mutableStateOf(ConfigCheckStatus.IDLE)
        private set
    var adzunaStatus by mutableStateOf(ConfigCheckStatus.IDLE)
        private set

    private var groqKey: String? = null
    private var gmailMarker: String? = null
    private var adzunaMarker: String? = null
    private var groqJob: Job? = null
    private var gmailJob: Job? = null
    private var adzunaJob: Job? = null

    fun onDraftChanged(previous: BackendConfigDraft, current: BackendConfigDraft) {
        if (previous.groqApiKey != current.groqApiKey) resetGroq()
        if (
            previous.gmailUser != current.gmailUser ||
            previous.gmailAppPassword != current.gmailAppPassword ||
            previous.smtpHost != current.smtpHost ||
            previous.smtpPort != current.smtpPort ||
            previous.smtpTimeoutSeconds != current.smtpTimeoutSeconds
        ) {
            resetGmail()
        }
        if (
            previous.adzunaAppId != current.adzunaAppId ||
            previous.adzunaAppKey != current.adzunaAppKey
        ) {
            resetAdzuna()
        }
    }

    fun checkGroq(apiKey: String) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            resetGroq()
            return
        }
        if (key == groqKey && groqStatus == ConfigCheckStatus.VALID) return
        groqKey = key
        groqJob?.cancel()
        groqStatus = ConfigCheckStatus.CHECKING
        groqJob = scope.launch {
            val outcome = checker.checkGroq(key)
            if (groqKey == key) groqStatus = outcome.toStatus()
        }
    }

    fun checkGmail(draft: BackendConfigDraft) {
        val user = draft.gmailUser.trim()
        val password = draft.gmailAppPassword.replace(" ", "")
        if (user.isEmpty() || password.isEmpty()) {
            resetGmail()
            return
        }
        val host = draft.smtpHost.trim().ifEmpty { "smtp.gmail.com" }
        val port = draft.smtpPort.trim().toIntOrNull() ?: 465
        val timeout = draft.smtpTimeoutSeconds.trim().toIntOrNull() ?: 20
        val marker = "$user|$password|$host|$port|$timeout"
        if (marker == gmailMarker && gmailStatus == ConfigCheckStatus.VALID) return
        gmailMarker = marker
        gmailJob?.cancel()
        gmailStatus = ConfigCheckStatus.CHECKING
        gmailJob = scope.launch {
            val outcome = checker.checkGmail(user, password, host, port, timeout)
            if (gmailMarker == marker) gmailStatus = outcome.toStatus()
        }
    }

    fun checkAdzuna(draft: BackendConfigDraft) {
        val id = draft.adzunaAppId.trim()
        val key = draft.adzunaAppKey.trim()
        if (id.isEmpty() || key.isEmpty()) {
            resetAdzuna()
            return
        }
        val marker = "$id|$key"
        if (marker == adzunaMarker && adzunaStatus == ConfigCheckStatus.VALID) return
        adzunaMarker = marker
        adzunaJob?.cancel()
        adzunaStatus = ConfigCheckStatus.CHECKING
        adzunaJob = scope.launch {
            val outcome = checker.checkAdzuna(id, key)
            if (adzunaMarker == marker) adzunaStatus = outcome.toStatus()
        }
    }

    private fun resetGroq() {
        groqJob?.cancel()
        groqJob = null
        groqKey = null
        groqStatus = ConfigCheckStatus.IDLE
    }

    private fun resetGmail() {
        gmailJob?.cancel()
        gmailJob = null
        gmailMarker = null
        gmailStatus = ConfigCheckStatus.IDLE
    }

    private fun resetAdzuna() {
        adzunaJob?.cancel()
        adzunaJob = null
        adzunaMarker = null
        adzunaStatus = ConfigCheckStatus.IDLE
    }

    fun canSave(draft: BackendConfigDraft): Boolean = canSaveBackendConfig(
        draft = draft,
        groqStatus = groqStatus,
        gmailStatus = gmailStatus,
        adzunaStatus = adzunaStatus,
    )

    private fun CredentialCheckOutcome.toStatus(): ConfigCheckStatus = when (this) {
        CredentialCheckOutcome.VALID -> ConfigCheckStatus.VALID
        CredentialCheckOutcome.INVALID -> ConfigCheckStatus.INVALID
        CredentialCheckOutcome.UNREACHABLE -> ConfigCheckStatus.UNREACHABLE
    }
}

internal fun canSaveBackendConfig(
    draft: BackendConfigDraft,
    groqStatus: ConfigCheckStatus,
    gmailStatus: ConfigCheckStatus,
    adzunaStatus: ConfigCheckStatus,
): Boolean {
    if (!draft.hasRequiredCredentials) return false
    if (groqStatus != ConfigCheckStatus.VALID) return false
    if (gmailStatus != ConfigCheckStatus.VALID) return false
    if (draft.hasAnyAdzunaCredentials) {
        if (!draft.hasCompleteAdzunaCredentials) return false
        if (adzunaStatus != ConfigCheckStatus.VALID) return false
    }
    return true
}
