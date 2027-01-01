package com.rich.chester_app.backend

import java.io.File

object EncryptedColumns {
    val vacancy = listOf(
        "source_app",
        "source_name",
        "company",
        "position",
        "job_description",
        "email",
        "subject",
        "job_url",
        "application_url",
        "contact_source",
        "selected_cv_filename",
        "selected_cv_reason",
        "draft_subject",
        "draft_body",
    )
    val customRole = listOf(
        "display_name_es",
        "display_name_en",
        "profession",
        "search_query",
        "keywords_json",
        "aliases_json",
    )
    val cv = listOf(
        "filename",
        "original_filename",
        "device_path",
        "sha256",
        "tags_json",
        "summary",
    )
    val searchJob = listOf(
        "title",
        "company",
        "location",
        "description",
        "url",
        "tags_json",
        "sources_json",
    )
    val applicationQueue = listOf("draft_subject", "draft_body")
    val customSearch = listOf("name", "query", "location", "employment_type")
    val customSearchRun = listOf("error", "results_json")
}

object BackendFiles {
    const val VACANCIES = "vacancies.sqlite3"
    const val SEARCH_RESULTS = "search_results.sqlite3"
    const val APPLICATIONS = "applications.sqlite3"
    const val DATA_DIR = "backend_data"
    const val LOCAL_CACHE = "job_assistant_local.db"

    fun directory(filesDir: File): File = File(filesDir, DATA_DIR).apply { mkdirs() }
    fun vacancies(filesDir: File) = File(directory(filesDir), VACANCIES)
    fun searchResults(filesDir: File) = File(directory(filesDir), SEARCH_RESULTS)
    fun applications(filesDir: File) = File(directory(filesDir), APPLICATIONS)
    fun localCacheDatabase(filesDir: File): File =
        File(File(filesDir.parentFile, "databases"), LOCAL_CACHE)

    fun encryptedSpecs(filesDir: File): List<EncryptedDatabaseSpec> = listOf(
        EncryptedDatabaseSpec(
            file = vacancies(filesDir),
            tables = listOf(
                EncryptedTableSpec("vacancies", "id", EncryptedColumns.vacancy),
                EncryptedTableSpec("custom_roles", "id", EncryptedColumns.customRole),
                EncryptedTableSpec("cvs", "cv_id", EncryptedColumns.cv),
            ),
        ),
        EncryptedDatabaseSpec(
            file = searchResults(filesDir),
            tables = listOf(
                EncryptedTableSpec("search_jobs", "id", EncryptedColumns.searchJob),
                EncryptedTableSpec(
                    "application_queue",
                    "job_id",
                    EncryptedColumns.applicationQueue,
                ),
                EncryptedTableSpec("custom_searches", "id", EncryptedColumns.customSearch),
                EncryptedTableSpec(
                    "custom_search_runs",
                    "id",
                    EncryptedColumns.customSearchRun,
                ),
            ),
        ),
        EncryptedDatabaseSpec(file = applications(filesDir), tables = emptyList()),
        EncryptedDatabaseSpec(
            file = localCacheDatabase(filesDir),
            tables = listOf(
                EncryptedTableSpec("entities", "entity_id", listOf("payload"), useRowid = true),
                EncryptedTableSpec("pending_ops", "id", listOf("payload"), useRowid = true),
            ),
        ),
    )
}

fun seal(value: String, cipher: FieldCipher): String =
    if (value.isEmpty()) value else cipher.encrypt(value)

fun open(value: String?, cipher: FieldCipher): String? =
    if (value.isNullOrEmpty()) value else cipher.decrypt(value)

fun sealFields(
    values: Map<String, Any?>,
    columns: List<String>,
    cipher: FieldCipher,
): Map<String, Any?> {
    val protected = columns.toSet()
    return values.mapValues { (key, value) ->
        if (key in protected && value is String && value.isNotEmpty()) cipher.encrypt(value)
        else value
    }
}
