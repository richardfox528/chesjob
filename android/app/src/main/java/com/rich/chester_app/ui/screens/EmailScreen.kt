package com.rich.chester_app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient.EmailDraft
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.hasUsableCvForVacancy
import com.rich.chester_app.ui.components.ScreenContentPadding
import com.rich.chester_app.ui.components.ScreenEmptyState
import com.rich.chester_app.ui.components.ScreenIntro
import com.rich.chester_app.ui.components.ScreenLoadingState
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.ScreenPullToRefresh

@Composable
fun EmailScreen(
    vacancies: List<EmailVacancy>,
    cvs: List<CvMetadata>,
    roles: List<RoleDefinition>,
    language: String,
    loading: Boolean,
    error: Boolean,
    draft: EmailDraft?,
    draftLoadingId: String?,
    focusedJobId: String?,
    selectingCvJobId: String?,
    sending: Boolean,
    sendError: Boolean,
    onRefresh: () -> Unit,
    onCreateDraft: (EmailVacancy) -> Unit,
    onSelectCv: (EmailDraft, CvMetadata) -> Unit,
    onSend: (EmailDraft, String, String) -> Unit,
    onCloseDraft: () -> Unit,
    onOpenCvLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val draftJobId = draft?.jobId
    val sentCount = vacancies.count { it.isSent || it.sendStatus == "sent" }
    val readyCount = vacancies.count { vacancy ->
        !vacancy.isSent &&
            vacancy.sendStatus != "sent" &&
            vacancy.hasContact &&
            cvs.hasUsableCvForVacancy(vacancy.role, vacancy.language)
    }
    val missingCvCount = vacancies.count { vacancy ->
        !vacancy.isSent &&
            vacancy.sendStatus != "sent" &&
            vacancy.hasContact &&
            !cvs.hasUsableCvForVacancy(vacancy.role, vacancy.language)
    }

    LaunchedEffect(draftJobId, focusedJobId, vacancies) {
        val targetId = draftJobId ?: focusedJobId
        if (targetId.isNullOrBlank() || vacancies.none { it.id == targetId }) {
            return@LaunchedEffect
        }
        val index = vacancies.indexOfFirst { it.id == targetId }
        if (index >= 0) {
            val itemIndex = if (draftJobId == targetId) index + 2 else index + 1
            listState.animateScrollToItem(itemIndex)
        }
    }

    ScreenPullToRefresh(
        refreshing = loading,
        onRefresh = onRefresh,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = ScreenContentPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScreenIntro(stringResource(R.string.email_intro))
                    if (vacancies.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.email_summary,
                                readyCount,
                                missingCvCount,
                                sentCount,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (loading) {
                        ScreenLoadingState()
                    }
                    if (error) {
                        ScreenMessage(
                            text = stringResource(R.string.email_error),
                            isError = true,
                        )
                    }
                }
            }
            if (!loading && !error && vacancies.isEmpty()) {
                item {
                    ScreenEmptyState(
                        title = stringResource(R.string.email_empty_title),
                        body = stringResource(R.string.email_empty),
                    )
                }
            }
            vacancies.forEach { vacancy ->
                val hasUsableCv = cvs.hasUsableCvForVacancy(vacancy.role, vacancy.language)
                val draftOpen = draftJobId == vacancy.id
                item(key = vacancy.id) {
                    val roleLabel = roles
                        .firstOrNull { it.id == vacancy.role }
                        ?.label(language)
                        ?: vacancy.role
                    val languageLabel = if (vacancy.language == "en") {
                        stringResource(R.string.capture_english)
                    } else {
                        stringResource(R.string.capture_spanish)
                    }
                    EmailVacancyCard(
                        vacancy = vacancy,
                        roleLabel = roleLabel,
                        languageLabel = languageLabel,
                        hasUsableCv = hasUsableCv,
                        draftOpen = draftOpen,
                        draftLoading = draftLoadingId == vacancy.id,
                        actionsEnabled = draftLoadingId == null,
                        onPrepareDraft = { onCreateDraft(vacancy) },
                        onOpenCvLibrary = onOpenCvLibrary,
                    )
                }
                if (draft != null && draft.jobId == vacancy.id) {
                    item(key = "email-draft-${vacancy.id}") {
                        EmailDraftEditor(
                            vacancy = vacancy,
                            draft = draft,
                            cvs = cvs,
                            roles = roles,
                            language = language,
                            selectionUpdating = selectingCvJobId == draft.jobId,
                            sending = sending,
                            sendError = sendError,
                            onSelectCv = onSelectCv,
                            onSend = { subject, body -> onSend(draft, subject, body) },
                            onClose = onCloseDraft,
                        )
                    }
                }
            }
        }
    }
}
