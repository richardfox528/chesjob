package com.rich.chester_app.data

import android.content.Context
import com.rich.chester_app.backend.ApplicationDraftResult
import com.rich.chester_app.backend.ApplicationQueueResult
import com.rich.chester_app.backend.CvAnalysisResult
import com.rich.chester_app.backend.BackendApiException
import com.rich.chester_app.backend.BackendEnvironment
import com.rich.chester_app.backend.EmailDraftResult
import com.rich.chester_app.backend.EmailVacancySummary
import com.rich.chester_app.backend.FormAnswerResult
import com.rich.chester_app.backend.GroqProviderError
import com.rich.chester_app.backend.LocalBackendRuntime
import com.rich.chester_app.backend.QueueItem
import com.rich.chester_app.backend.addToApplicationQueue
import com.rich.chester_app.backend.analyzeCv
import com.rich.chester_app.backend.answerFormQuestion
import com.rich.chester_app.backend.capturePost
import com.rich.chester_app.backend.createApplicationDraft
import com.rich.chester_app.backend.createCustomRole
import com.rich.chester_app.backend.createCustomSearch
import com.rich.chester_app.backend.createEmailDraft
import com.rich.chester_app.backend.deleteCapturedVacancy
import com.rich.chester_app.backend.deleteCustomSearch
import com.rich.chester_app.backend.deleteCv
import com.rich.chester_app.backend.listApplicationQueue
import com.rich.chester_app.backend.listCapturedVacancies
import com.rich.chester_app.backend.listCustomSearchRuns
import com.rich.chester_app.backend.listCustomSearches
import com.rich.chester_app.backend.listCvs
import com.rich.chester_app.backend.listEmailVacancies
import com.rich.chester_app.backend.listRoles
import com.rich.chester_app.backend.runCustomSearch
import com.rich.chester_app.backend.saveApplicationDraft
import com.rich.chester_app.backend.searchJobs
import com.rich.chester_app.backend.sendEmail
import com.rich.chester_app.backend.updateApplicationStatus
import com.rich.chester_app.backend.updateCapturedVacancy
import com.rich.chester_app.backend.updateCustomSearch
import com.rich.chester_app.backend.updateCvSelection
import com.rich.chester_app.backend.updateVacancyStatus
import com.rich.chester_app.backend.upsertCv
import com.rich.chester_app.backend.upsertEmailVacancy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URLEncoder

/**
 * Local adapter used by the Android UI. It executes operations against the
 * embedded Kotlin backend, encrypted SQLite stores, and the device filesystem.
 */
class JobApiClient(context: Context) {
    private val runtime = LocalBackendRuntime.get(context.applicationContext)
    val engine get() = runtime.engine

    fun currentConfig(): BackendEnvironment = runtime.configStore.load()

    fun saveBackendConfig(config: BackendEnvironment) {
        runtime.saveConfiguration(config)
    }

    suspend fun probeConnection() {
        localCall { engine.checkConnection() }
    }

    suspend fun clearLocalBackendData() {
        localCall { engine.clearAllData() }
    }

    suspend fun checkConnection() {
        localCall { engine.checkConnection() }
    }

    suspend fun listEmailVacancies(
        limit: Int? = null,
        offset: Int = 0,
    ): List<EmailVacancy> = localCall {
        engine.listEmailVacancies(limit = limit, offset = offset)
            .map { it.toEmailVacancy() }
    }

    suspend fun createEmailDraft(jobId: String): EmailDraft = localCall {
        engine.createEmailDraft(jobId).toEmailDraft()
    }

    suspend fun upsertEmailVacancy(vacancy: Vacancy) {
        localCall { engine.upsertEmailVacancy(vacancy) }
    }

    suspend fun sendEmail(
        jobId: String,
        subject: String,
        body: String,
        cvId: String? = null,
        cvFilename: String? = null,
        cvPdf: ByteArray? = null,
    ) {
        localCall {
            engine.sendEmail(
                jobId = jobId,
                confirmation = "SEND $jobId",
                subject = subject,
                body = body,
                cvId = cvId?.trim()?.takeIf(String::isNotEmpty),
                cvFilename = cvFilename?.trim().orEmpty(),
                cvPdf = cvPdf ?: ByteArray(0),
            )
        }
    }

    suspend fun updateCvSelection(jobId: String, cvId: String): CvSelectionResult = localCall {
        engine.updateCvSelection(jobId, cvId)
    }

    suspend fun listApplicationQueue(
        status: String? = null,
        limit: Int? = null,
        offset: Int = 0,
    ): ApplicationQueueResponse = localCall {
        engine.listApplicationQueue(status, limit = limit, offset = offset).toDomain()
    }

    suspend fun addToApplicationQueue(
        jobId: String,
        role: String,
        query: String,
        language: String,
        workplace: String,
        location: String,
        employmentType: String,
        excludeEnglish: Boolean,
        maxItems: Int = 1,
        matchScore: Int = 0,
    ): ApplicationQueueResponse = localCall {
        engine.addToApplicationQueue(
            role = role,
            query = query.trim().takeIf(String::isNotEmpty),
            language = language,
            workplace = workplace,
            location = location.trim().takeIf(String::isNotEmpty),
            employmentType = employmentType.trim().takeIf(String::isNotEmpty),
            excludeEnglish = excludeEnglish,
            jobId = jobId,
            maxItems = maxItems,
            matchScore = matchScore,
        ).toDomain()
    }

    suspend fun createApplicationDraft(jobId: String): ApplicationDraft = localCall {
        engine.createApplicationDraft(jobId).toApplicationDraft()
    }

    suspend fun saveApplicationDraft(
        jobId: String,
        subject: String,
        body: String,
    ): ApplicationDraft = localCall {
        engine.saveApplicationDraft(jobId, subject, body).toApplicationDraft()
    }

    suspend fun updateApplicationStatus(jobId: String, status: String): ApplicationQueueEntry =
        localCall { engine.updateApplicationStatus(jobId, status).toQueueEntry() }

    suspend fun listRoles(): List<RoleDefinition> = localCall { engine.listRoles() }

    suspend fun createCustomRole(draft: CustomRoleDraft): RoleDefinition = localCall {
        engine.createCustomRole(draft)
    }

    suspend fun listCvs(): List<CvMetadata> = localCall { engine.listCvs() }

    suspend fun analyzeCv(
        excerpt: String,
        filename: String,
        role: String,
        preferredLanguage: String,
        sha256: String,
    ): CvAnalysisResult = localCall {
        engine.analyzeCv(
            excerpt = excerpt,
            filename = filename,
            role = role,
            preferredLanguage = preferredLanguage,
            sha256 = sha256,
        )
    }

    suspend fun answerFormQuestion(
        question: String,
        options: List<String>,
        cvText: String,
        jobTitle: String,
        company: String,
        numeric: Boolean,
        multiSelect: Boolean = false,
    ): FormAnswerResult = localCall {
        engine.answerFormQuestion(
            question = question,
            options = options,
            cvText = cvText,
            jobTitle = jobTitle,
            company = company,
            numeric = numeric,
            multiSelect = multiSelect,
        )
    }

    suspend fun upsertCv(metadata: CvMetadata): CvMetadata = localCall {
        engine.upsertCv(metadata)
    }

    suspend fun deleteCv(cvId: String) {
        localCall { engine.deleteCv(cvId) }
    }

    suspend fun listVacancies(
        complete: Boolean? = null,
        hasEmail: Boolean? = null,
        role: String? = null,
        status: String? = null,
        limit: Int? = null,
        offset: Int = 0,
    ): List<Vacancy> = localCall {
        engine.listCapturedVacancies(
            complete = complete,
            hasEmail = hasEmail,
            role = role?.trim()?.takeIf(String::isNotEmpty),
            status = status,
            limit = limit,
            offset = offset,
        )
    }

    suspend fun capturePost(
        capturedText: String,
        sourceApp: String,
        language: String,
    ): Vacancy = localCall {
        engine.capturePost(capturedText, sourceApp, language)
    }

    suspend fun updateCapturedVacancy(vacancyId: String, edit: VacancyEdit): Vacancy =
        localCall { engine.updateCapturedVacancy(vacancyId, edit) }

    suspend fun updateStatus(
        vacancy: Vacancy,
        status: String,
        isSent: Boolean? = null,
    ): Vacancy = updateVacancyStatus(vacancy.id, status, isSent)

    suspend fun updateVacancyStatus(
        vacancyId: String,
        status: String,
        isSent: Boolean? = null,
    ): Vacancy = localCall { engine.updateVacancyStatus(vacancyId, status, isSent) }

    suspend fun deleteCapturedVacancy(vacancyId: String) {
        localCall { engine.deleteCapturedVacancy(vacancyId) }
    }

    suspend fun searchJobs(
        role: String,
        query: String,
        workplace: String,
        location: String,
        employmentType: String,
        excludeEnglish: Boolean,
    ): JobSearchResponse = localCall {
        engine.searchJobs(
            role = role,
            query = query.trim().takeIf(String::isNotEmpty),
            workplace = workplace,
            location = location.trim().takeIf(String::isNotEmpty),
            employmentType = employmentType.trim().takeIf(String::isNotEmpty),
            excludeEnglish = excludeEnglish,
        )
    }

    suspend fun listCustomSearches(): List<CustomSearch> = localCall {
        engine.listCustomSearches()
    }

    suspend fun createCustomSearch(search: CustomSearch): CustomSearch = localCall {
        engine.createCustomSearch(search)
    }

    suspend fun updateCustomSearch(search: CustomSearch): CustomSearch = localCall {
        engine.updateCustomSearch(search)
    }

    suspend fun deleteCustomSearch(searchId: String) {
        localCall { engine.deleteCustomSearch(searchId) }
    }

    suspend fun runCustomSearch(searchId: String): CustomSearchRun = localCall {
        engine.runCustomSearch(searchId)
    }

    suspend fun listCustomSearchRuns(
        searchId: String,
        limit: Int = 20,
    ): List<CustomSearchRun> = localCall {
        engine.listCustomSearchRuns(searchId, limit = limit)
    }

    internal suspend fun pushCustomSearchCreate(search: CustomSearch): CustomSearch =
        createCustomSearch(search)

    internal suspend fun pushCustomSearchUpdate(search: CustomSearch): CustomSearch =
        updateCustomSearch(search)

    internal suspend fun pushCustomSearchDelete(searchId: String) {
        deleteCustomSearch(searchId)
    }

    private suspend fun <T> localCall(block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: BackendApiException) {
            throw IOException(
                "Local backend error HTTP ${exception.statusCode}: ${exception.message}",
                exception,
            )
        } catch (exception: GroqProviderError) {
            throw IOException(
                "Local backend error HTTP 502: ${exception.message}",
                exception,
            )
        } catch (exception: IllegalArgumentException) {
            val statusCode = if (exception.message.orEmpty().contains("GROQ_API_KEY")) {
                503
            } else {
                422
            }
            throw IOException(
                "Local backend error HTTP $statusCode: ${exception.message}",
                exception,
            )
        } catch (exception: NoSuchElementException) {
            throw IOException(
                "Local backend error HTTP 404: ${exception.message}",
                exception,
            )
        } catch (exception: IOException) {
            throw exception
        } catch (exception: RuntimeException) {
            throw IOException(
                "Local backend error HTTP 503: ${exception.message}",
                exception,
            )
        } catch (exception: Exception) {
            throw IOException(
                exception.message ?: "Local backend operation failed.",
                exception,
            )
        }
    }

    private fun EmailVacancySummary.toEmailVacancy() = EmailVacancy(
        id = id,
        role = role,
        company = company,
        position = position,
        language = language,
        email = email,
        origin = origin,
        hasContact = hasContact,
        isSent = isSent,
        sendStatus = sendStatus,
        status = status,
        selectedCvFilename = selectedCvFilename,
        selectedCvReason = selectedCvReason,
    )

    private fun EmailDraftResult.toEmailDraft() = EmailDraft(
        jobId = jobId,
        recipient = recipient,
        cvFilename = cvFilename,
        subject = subject,
        body = body,
        cvId = cvId,
        selectedCvReason = selectedCvReason,
        selectedCvConfidence = selectedCvConfidence,
    )

    private fun ApplicationDraftResult.toApplicationDraft() = ApplicationDraft(
        jobId = jobId,
        cvFilename = cvFilename,
        subject = subject,
        body = body,
    )

    private fun QueueItem.toQueueEntry() = ApplicationQueueEntry(
        jobId = jobId,
        role = role,
        language = language,
        status = status,
        matchScore = matchScore,
        source = source,
        title = title,
        company = company,
        location = location,
        description = description,
        url = url,
        applicationUrl = applicationUrl,
        applicationRoute = applicationRoute,
        cvFilename = cvFilename,
        remote = remote,
        employmentType = employmentType,
        draftSubject = draftSubject,
        draftBody = draftBody,
        publishedAt = publishedAt,
    )

    private fun ApplicationQueueResult.toDomain() = ApplicationQueueResponse(
        total = total,
        items = items.map { it.toQueueEntry() },
    )

    data class EmailVacancy(
        val id: String,
        val role: String,
        val company: String,
        val position: String,
        val language: String,
        val email: String = "",
        val origin: String,
        val hasContact: Boolean,
        val isSent: Boolean,
        val sendStatus: String?,
        val status: String = "pending_review",
        val selectedCvFilename: String = "",
        val selectedCvReason: String = "",
    )

    data class EmailDraft(
        val jobId: String,
        val recipient: String,
        val cvFilename: String,
        val subject: String,
        val body: String,
        val cvId: String = "",
        val selectedCvReason: String = "",
        val selectedCvConfidence: Double? = null,
    )

    data class ApplicationDraft(
        val jobId: String,
        val cvFilename: String,
        val subject: String,
        val body: String,
    )

    data class ApplicationQueueEntry(
        val jobId: String,
        val role: String,
        val language: String,
        val status: String,
        val matchScore: Int,
        val source: String,
        val title: String,
        val company: String,
        val location: String,
        val description: String,
        val url: String,
        val applicationUrl: String,
        val applicationRoute: String,
        val cvFilename: String,
        val remote: Boolean,
        val employmentType: String,
        val draftSubject: String?,
        val draftBody: String?,
        val publishedAt: String,
    )

    data class ApplicationQueueResponse(
        val total: Int,
        val items: List<ApplicationQueueEntry>,
    )

    companion object {
        internal val json: Json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            explicitNulls = false
        }

        internal fun encodeQuery(value: String): String =
            URLEncoder.encode(value, "UTF-8")

        internal fun encodePathSegment(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
