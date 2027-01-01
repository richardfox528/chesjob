package com.rich.chester_app.backend

import android.content.Context
import android.util.Log
import com.rich.chester_app.data.Vacancy
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class BackendApiException(val statusCode: Int, message: String) : RuntimeException(message)

class LocalBackendEngine(
    context: Context,
    initialSettings: BackendEnvironment,
) {
    val filesDir: File = context.applicationContext.filesDir
    private val keyManager = DatabaseKeyManager(context)
    val cipher: FieldCipher = RotationAwareFieldCipher(keyManager)
    val vacancyRepository = VacancyRepository(BackendFiles.vacancies(filesDir), cipher)
    val searchRepository = SearchRepository(BackendFiles.searchResults(filesDir), cipher)
    val customSearchRepository = CustomSearchRepository(
        BackendFiles.searchResults(filesDir),
        cipher,
    )
    val roleRegistry = RoleRegistry(vacancyRepository)
    val cvLibrary = CvLibraryService(vacancyRepository, roleRegistry)
    val cvSelection = CvSelectionService(cvLibrary, vacancyRepository)
    val cvAnalysis = CvAnalysisService(
        roleRegistry = roleRegistry,
        cvLibrary = cvLibrary,
        settings = { this@LocalBackendEngine.settings },
        provider = { this@LocalBackendEngine.provider() },
    )
    val formAnswer = FormAnswerService(
        settings = { this@LocalBackendEngine.settings },
        provider = { this@LocalBackendEngine.provider() },
    )

    @Volatile
    var settings: BackendEnvironment = initialSettings.normalized()
        private set

    data class Components(
        val searchService: SearchService,
        val customSearchService: CustomSearchService,
        val applicationQueue: ApplicationQueueService,
        val scheduler: BackendScheduler,
    )

    @Volatile
    private var components: Components = createComponents(settings)
    private val rotationExecutor: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "local-backend-key-rotation").apply { isDaemon = true }
        }

    init {
        initializeStorage()
        components.scheduler.start()
        rotationExecutor.scheduleWithFixedDelay(
            {
                try {
                    rotateKeysIfNeeded()
                } catch (exception: Exception) {
                    Log.e(TAG, "Automatic encryption key rotation failed.", exception)
                }
            },
            1,
            1,
            TimeUnit.HOURS,
        )
    }

    private fun initializeStorage() {
        vacancyRepository.initialize()
        searchRepository.connect().use { database ->
            database.rawQuery("SELECT 1", null).use { it.moveToFirst() }
        }
        customSearchRepository.connect().close()
        SQLiteSendGuard(
            BackendFiles.applications(filesDir),
            settings.maxEmailsPerDay,
            settings.maxEmailsPerMinute,
        ).ensureSchema()
        rotateKeysIfNeeded()
        roleRegistry.reload()
    }

    private fun createComponents(environment: BackendEnvironment): Components {
        val searchService = SearchService(
            settings = environment,
            repository = searchRepository,
            roleRegistry = roleRegistry,
        )
        val customSearchService = CustomSearchService(
            repository = customSearchRepository,
            searchService = searchService,
            jobRepository = searchRepository,
        )
        val applicationQueue = ApplicationQueueService(
            repository = searchRepository,
            cvLibrary = cvLibrary,
            roleRegistry = roleRegistry,
        )
        val scheduler = BackendScheduler(
            searchService = searchService,
            settings = environment,
            customSearchService = customSearchService,
        )
        return Components(
            searchService = searchService,
            customSearchService = customSearchService,
            applicationQueue = applicationQueue,
            scheduler = scheduler,
        )
    }

    fun components(): Components = components

    @Synchronized
    fun reconfigure(environment: BackendEnvironment) {
        val normalized = environment.normalized()
        val old = components
        old.scheduler.stop()
        settings = normalized
        val fresh = createComponents(normalized)
        components = fresh
        fresh.scheduler.start()
    }

    @Synchronized
    fun rotateKeysIfNeeded(force: Boolean = false): Boolean =
        keyManager.rotateIfNeeded(
            BackendFiles.encryptedSpecs(filesDir),
            force = force,
        )

    @Volatile
    private var cachedProvider: GroqProvider? = null

    @Volatile
    private var cachedProviderSettings: BackendEnvironment? = null

    @Synchronized
    fun provider(): GroqProvider {
        val current = settings
        current.requireGroqCredentials()
        cachedProvider?.takeIf { cachedProviderSettings == current }?.let { return it }
        val fresh = GroqProvider(
            apiKey = current.groqApiKey,
            primaryModel = current.groqModelPrimary,
            fallbackModel = current.groqModelFallback,
            maxTokens = current.aiMaxTokens,
            temperature = current.aiTemperature,
            timeoutSeconds = current.groqTimeoutSeconds,
        )
        cachedProvider = fresh
        cachedProviderSettings = current
        return fresh
    }

    fun sendGuard(): SQLiteSendGuard = SQLiteSendGuard(
        BackendFiles.applications(filesDir),
        settings.maxEmailsPerDay,
        settings.maxEmailsPerMinute,
    )

    fun getEmailVacancy(jobId: String): Pair<Vacancy, VacancyRepository> {
        val repository = vacancyRepository
        val vacancy = repository.getVacancy(jobId)
            ?: throw BackendApiException(404, "Vacancy was not found.")
        if (repository.isSent(jobId)) {
            throw BackendApiException(409, "This vacancy has already been sent.")
        }
        val record = repository.getRecord(jobId)
        if (record != null) {
            val status = record.status.ifBlank { "pending_review" }
            if (status != "pending_review") {
                throw BackendApiException(
                    409,
                    "Only vacancies pending review can be emailed.",
                )
            }
        } else {
            val pendingIds = repository.listVacancies("pending_review").map { it.id }.toSet()
            if (jobId !in pendingIds) {
                throw BackendApiException(
                    409,
                    "Only vacancies pending review can be emailed.",
                )
            }
        }
        return vacancy to repository
    }

    fun checkConnection() {
        vacancyRepository.checkConnection()
        searchRepository.connect().use { database ->
            database.rawQuery("SELECT 1", null).use { it.moveToFirst() }
        }
        customSearchRepository.connect().close()
        SQLiteSendGuard(
            BackendFiles.applications(filesDir),
            settings.maxEmailsPerDay,
            settings.maxEmailsPerMinute,
        ).ensureSchema()
        rotateKeysIfNeeded()
    }

    @Synchronized
    fun clearAllData() {
        val vacancyDatabase = vacancyRepository.connect()
        vacancyDatabase.use { vacancyDatabase ->
            BackendDatabase.transaction(vacancyDatabase) {
                vacancyDatabase.execSQL("DELETE FROM vacancies")
                vacancyDatabase.execSQL("DELETE FROM custom_roles")
                vacancyDatabase.execSQL("DELETE FROM cvs")
            }
            compact(vacancyDatabase)
        }
        val searchDatabase = searchRepository.connect()
        searchDatabase.use { searchDatabase ->
            BackendDatabase.transaction(searchDatabase) {
                searchDatabase.execSQL("DELETE FROM application_queue")
                searchDatabase.execSQL("DELETE FROM search_jobs")
                searchDatabase.execSQL("DELETE FROM provider_runs")
                searchDatabase.execSQL("DELETE FROM custom_search_runs")
                searchDatabase.execSQL("DELETE FROM custom_searches")
            }
            compact(searchDatabase)
        }
        sendGuard().clear()
        roleRegistry.reload()
        val old = components
        old.scheduler.stop()
        val fresh = createComponents(settings)
        components = fresh
        fresh.scheduler.start()
    }

    private fun compact(database: android.database.sqlite.SQLiteDatabase) {
        try {
            database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            database.execSQL("VACUUM")
        } catch (_: Exception) {
            // Compaction is best-effort after the logical delete succeeds.
        }
    }

    fun close() {
        components.scheduler.stop()
        rotationExecutor.shutdownNow()
    }

    companion object {
        private const val TAG = "LocalBackendEngine"
    }
}
