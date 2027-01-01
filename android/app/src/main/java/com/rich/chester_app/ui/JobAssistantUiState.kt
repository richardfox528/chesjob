package com.rich.chester_app.ui

import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchRun
import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.JobApiClient.ApplicationQueueEntry
import com.rich.chester_app.data.JobApiClient.EmailDraft
import com.rich.chester_app.data.JobApiClient.EmailVacancy
import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.Vacancy
import com.rich.chester_app.ui.screens.BackendConnectionStatus

data class JobAssistantUiState(
    val vacancies: List<Vacancy> = emptyList(),
    val loadingVacancies: Boolean = false,
    val vacanciesError: Boolean = false,
    val selectedVacancy: Vacancy? = null,
    val savingVacancy: Boolean = false,
    val publicSearchResponse: JobSearchResponse? = null,
    val searchingPublicJobs: Boolean = false,
    val publicSearchError: Boolean = false,
    val hasSearchedPublicJobs: Boolean = false,
    val queuedJobIds: Set<String> = emptySet(),
    val queueingJobId: String? = null,
    val applicationQueue: List<ApplicationQueueEntry> = emptyList(),
    val loadingApplicationQueue: Boolean = false,
    val applicationQueueError: Boolean = false,
    val emailVacancies: List<EmailVacancy> = emptyList(),
    val loadingEmailVacancies: Boolean = false,
    val emailVacanciesError: Boolean = false,
    val emailDraft: EmailDraft? = null,
    val emailDraftLoadingId: String? = null,
    val focusedEmailJobId: String? = null,
    val preparingCapturedEmailId: String? = null,
    val selectingCvJobId: String? = null,
    val sendingEmail: Boolean = false,
    val emailSendError: Boolean = false,
    val roles: List<RoleDefinition> = emptyList(),
    val rolesLoadFailed: Boolean = false,
    val cvs: List<CvMetadata> = emptyList(),
    val loadingCvs: Boolean = false,
    val cvsError: Boolean = false,
    val savingCv: Boolean = false,
    val syncingCvId: String? = null,
    val savingCapture: Boolean = false,
    val recognizingImage: Boolean = false,
    val offlineMode: Boolean = false,
    val pendingSyncCount: Int = 0,
    val syncRequired: Boolean = false,
    val lastSyncAt: String = "",
    val cacheSizeBytes: Long = 0L,
    val appDataSizeBytes: Long = 0L,
    val syncing: Boolean = false,
    val clearingLocalCache: Boolean = false,
    val clearingLocalData: Boolean = false,
    val customSearches: List<CustomSearch> = emptyList(),
    val loadingCustomSearches: Boolean = false,
    val customSearchesError: Boolean = false,
    val runningCustomSearchId: String? = null,
    val customSearchRuns: Map<String, List<CustomSearchRun>> = emptyMap(),
    val loadingCustomSearchRunsId: String? = null,
    val customSearchRunsErrorId: String? = null,
    val backendConnectionStatus: BackendConnectionStatus = BackendConnectionStatus.NOT_CHECKED,
    val backendConnectionError: String? = null,
    val connectionSaved: Boolean = false,
    val backendConfigured: Boolean = false,
    val savingBackendConfig: Boolean = false,
    val backendConfigError: Boolean = false,
)

sealed interface JobAssistantNavEvent {
    data object OpenDetail : JobAssistantNavEvent
    data object OpenHomeClearingStack : JobAssistantNavEvent
    data object OpenManageQueue : JobAssistantNavEvent
    data object OpenManageEmail : JobAssistantNavEvent
    data class CapturedTextReady(val text: String) : JobAssistantNavEvent
}
