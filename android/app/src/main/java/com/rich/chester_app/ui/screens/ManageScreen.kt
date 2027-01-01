package com.rich.chester_app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.rich.chester_app.R
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient.ApplicationQueueEntry
import com.rich.chester_app.data.JobApiClient.EmailDraft
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.ui.components.SwipeNavigationBox

private const val QUEUE_SECTION = "queue"
private const val EMAIL_SECTION = "email"

@Composable
fun ManageScreen(
    queueItems: List<ApplicationQueueEntry>,
    queueLoading: Boolean,
    queueError: Boolean,
    statusFilter: String,
    onStatusFilterChange: (String) -> Unit,
    onRefreshQueue: () -> Unit,
    onUpdateApplicationStatus: (ApplicationQueueEntry, String) -> Unit,
    onOpenQueueItem: (ApplicationQueueEntry) -> Unit,
    emailVacancies: List<EmailVacancy>,
    cvs: List<CvMetadata>,
    roles: List<RoleDefinition>,
    language: String,
    emailLoading: Boolean,
    emailError: Boolean,
    emailDraft: EmailDraft?,
    emailDraftLoadingId: String?,
    focusedEmailJobId: String?,
    selectingCvJobId: String?,
    sendingEmail: Boolean,
    emailSendError: Boolean,
    onRefreshEmailVacancies: () -> Unit,
    onCreateEmailDraft: (EmailVacancy) -> Unit,
    onSelectCv: (EmailDraft, CvMetadata) -> Unit,
    onSendEmail: (EmailDraft, String, String) -> Unit,
    onCloseEmailDraft: () -> Unit,
    onOpenCvLibrary: () -> Unit,
    selectedSection: String,
    onSectionSelected: (String) -> Unit,
    onSwipeToPreviousTopLevel: () -> Unit,
    onSwipeToNextTopLevel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = if (selectedSection == EMAIL_SECTION) 1 else 0
    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedIndex) {
            Tab(
                selected = selectedIndex == 0,
                onClick = { onSectionSelected(QUEUE_SECTION) },
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Assignment,
                        contentDescription = null,
                    )
                },
                text = { Text(stringResource(R.string.manage_queue_tab)) },
            )
            Tab(
                selected = selectedIndex == 1,
                onClick = { onSectionSelected(EMAIL_SECTION) },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = null,
                    )
                },
                text = { Text(stringResource(R.string.manage_email_tab)) },
            )
        }
        SwipeNavigationBox(
            onSwipeLeft = {
                if (selectedIndex == 0) {
                    onSectionSelected(EMAIL_SECTION)
                } else {
                    onSwipeToNextTopLevel()
                }
            },
            onSwipeRight = {
                if (selectedIndex == 1) {
                    onSectionSelected(QUEUE_SECTION)
                } else {
                    onSwipeToPreviousTopLevel()
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = selectedIndex,
                transitionSpec = {
                    if (targetState > initialState) {
                        slideInHorizontally { it } togetherWith
                            slideOutHorizontally { -it }
                    } else {
                        slideInHorizontally { -it } togetherWith
                            slideOutHorizontally { it }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "manage_sections",
            ) { page ->
                if (page == 0) {
                    ApplicationsScreen(
                        items = queueItems,
                        loading = queueLoading,
                        error = queueError,
                        statusFilter = statusFilter,
                        onStatusFilterChange = onStatusFilterChange,
                        onRefresh = onRefreshQueue,
                        onUpdateStatus = onUpdateApplicationStatus,
                        onOpenLink = onOpenQueueItem,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    EmailScreen(
                        vacancies = emailVacancies,
                        cvs = cvs,
                        roles = roles,
                        language = language,
                        loading = emailLoading,
                        error = emailError,
                        draft = emailDraft,
                        draftLoadingId = emailDraftLoadingId,
                        focusedJobId = focusedEmailJobId,
                        selectingCvJobId = selectingCvJobId,
                        sending = sendingEmail,
                        sendError = emailSendError,
                        onRefresh = onRefreshEmailVacancies,
                        onCreateDraft = onCreateEmailDraft,
                        onSelectCv = onSelectCv,
                        onSend = onSendEmail,
                        onCloseDraft = onCloseEmailDraft,
                        onOpenCvLibrary = onOpenCvLibrary,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
