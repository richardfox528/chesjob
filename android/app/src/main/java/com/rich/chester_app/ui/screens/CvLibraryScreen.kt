package com.rich.chester_app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CvImportRequest
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.RoleDefinition.Companion.fallbackRoles
import com.rich.chester_app.ui.components.PdfViewerDialog
import com.rich.chester_app.ui.components.ScreenContentPadding
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenLoadingState
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenPullToRefresh
import com.rich.chester_app.ui.components.ScreenSectionTitle
import java.io.File

@Composable
fun CvLibraryScreen(
    cvs: List<CvMetadata>,
    roles: List<RoleDefinition>,
    language: String,
    loading: Boolean,
    error: Boolean,
    saving: Boolean,
    syncingCvId: String?,
    onImport: (List<CvImportRequest>) -> Unit,
    onSync: (CvMetadata) -> Unit,
    onDelete: (CvMetadata) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    localCvFile: (CvMetadata) -> File? = { null },
) {
    val context = LocalContext.current
    val availableRoles = remember(roles) { roles.ifEmpty { fallbackRoles() } }
    var drafts by remember { mutableStateOf<List<CvImportDraft>>(emptyList()) }
    var selectedRoleId by rememberSaveable { mutableStateOf("") }
    var openedRoleId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<CvMetadata?>(null) }
    var viewerRequest by remember { mutableStateOf<PdfViewerRequest?>(null) }

    LaunchedEffect(availableRoles) {
        if (
            selectedRoleId.isBlank() ||
            availableRoles.none { it.id == selectedRoleId }
        ) {
            selectedRoleId = availableRoles.firstOrNull()?.id.orEmpty()
        }
    }

    val currentRole = availableRoles.firstOrNull { it.id == selectedRoleId }
        ?: availableRoles.firstOrNull()
    val syncedCount = cvs.count { it.metadataSynced }
    val roleGroups = remember(cvs, availableRoles) {
        groupCvsByRoleAndLanguage(cvs, availableRoles)
    }
    val openedRoleGroup = openedRoleId?.let { roleId ->
        roleGroups.firstOrNull { it.role == roleId }
    }
    val openedRoleLabel = openedRoleGroup?.let { roleGroup ->
        availableRoles.firstOrNull { it.id == roleGroup.role }?.label(language)
            ?: roleGroup.role
    }

    BackHandler(enabled = openedRoleGroup != null) {
        openedRoleId = null
    }

    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        uris.forEach { uri ->
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: Exception) {
                // The file is copied into device storage as soon as it is saved.
            }
        }
        val knownIds = drafts.mapTo(mutableSetOf()) { it.id }
        val added = uris.mapNotNull { uri ->
            val id = uri.toString()
            if (!knownIds.add(id)) return@mapNotNull null
            val fileName = resolveCvFileName(context, uri)
            CvImportDraft(
                id = id,
                uri = uri,
                fileName = fileName,
            )
        }
        drafts = drafts + added
    }

    if (openedRoleGroup != null) {
        CvRoleDetailScreen(
            roleGroup = openedRoleGroup,
            roleLabel = openedRoleLabel ?: openedRoleGroup.role,
            syncingCvId = syncingCvId,
            localCvFile = localCvFile,
            onBack = { openedRoleId = null },
            onOpenPdf = { title, source ->
                viewerRequest = PdfViewerRequest(title = title, source = source)
            },
            onSync = onSync,
            onDelete = { pendingDelete = it },
            modifier = modifier,
        )
    } else {
        ScreenPullToRefresh(
            refreshing = loading,
            onRefresh = onRefresh,
            modifier = modifier,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = ScreenContentPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ScreenIntro(stringResource(R.string.cv_intro))
                        if (error) {
                            ScreenMessage(
                                text = stringResource(R.string.cv_error),
                                isError = true,
                            )
                        }
                    }
                }

                item {
                    CvImportCard(
                        drafts = drafts,
                        availableRoles = availableRoles,
                        currentRole = currentRole,
                        selectedRoleId = selectedRoleId,
                        language = language,
                        saving = saving,
                        onPickPdfs = { pdfPicker.launch(arrayOf("application/pdf")) },
                        onPreviewPdf = { viewerRequest = it },
                        onRoleSelected = { selectedRoleId = it },
                        onRemoveDraft = { id ->
                            drafts = drafts.filterNot { it.id == id }
                        },
                        onSave = {
                            if (drafts.isEmpty() || selectedRoleId.isBlank()) {
                                return@CvImportCard
                            }
                            val requests = drafts.map { it.toRequest(selectedRoleId) }
                            drafts = emptyList()
                            onImport(requests)
                        },
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScreenSectionTitle(
                            stringResource(R.string.cv_saved_section, cvs.size),
                        )
                        if (cvs.isNotEmpty()) {
                            Text(
                                stringResource(
                                    R.string.cv_synced_count,
                                    syncedCount,
                                    cvs.size,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (loading && cvs.isEmpty()) {
                    item {
                        ScreenLoadingState()
                    }
                } else if (!error && cvs.isEmpty()) {
                    item {
                        ScreenMessage(stringResource(R.string.cv_empty))
                    }
                } else {
                    roleGroups.forEach { roleGroup ->
                        val roleLabel = availableRoles
                            .firstOrNull { it.id == roleGroup.role }
                            ?.label(language)
                            ?: roleGroup.role
                        item(key = "role-folder:${roleGroup.role}") {
                            CvRoleFolderButton(
                                roleGroup = roleGroup,
                                roleLabel = roleLabel,
                                onClick = { openedRoleId = roleGroup.role },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { cv ->
        DeleteCvConfirmDialog(
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                onDelete(cv)
            },
        )
    }

    viewerRequest?.let { request ->
        PdfViewerDialog(
            title = request.title,
            source = request.source,
            onDismiss = { viewerRequest = null },
        )
    }
}
