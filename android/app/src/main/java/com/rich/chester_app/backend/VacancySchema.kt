package com.rich.chester_app.backend

object VacancySchema {
    val vacancyColumns = listOf(
        "id", "origin", "source_app", "source_name", "role", "company",
        "position", "job_description", "language", "email", "subject",
        "job_url", "application_url", "is_sent", "status",
        "extraction_confidence", "contact_source", "selected_cv_id",
        "selected_cv_filename", "selected_cv_reason",
        "selected_cv_confidence", "draft_subject", "draft_body",
        "created_at", "updated_at",
    )

    val statements = listOf(
        """
        CREATE TABLE IF NOT EXISTS vacancies (
            id TEXT PRIMARY KEY,
            origin TEXT NOT NULL CHECK (origin IN ('manual', 'captured', 'provider')),
            source_app TEXT,
            source_name TEXT,
            role TEXT NOT NULL DEFAULT '',
            company TEXT NOT NULL DEFAULT '',
            position TEXT NOT NULL DEFAULT '',
            job_description TEXT NOT NULL DEFAULT '',
            language TEXT NOT NULL CHECK (language IN ('es', 'en')),
            email TEXT,
            subject TEXT NOT NULL DEFAULT '',
            job_url TEXT NOT NULL DEFAULT '',
            application_url TEXT NOT NULL DEFAULT '',
            is_sent INTEGER NOT NULL DEFAULT 0 CHECK (is_sent IN (0, 1)),
            status TEXT NOT NULL DEFAULT 'pending_review' CHECK (
                status IN ('pending_review', 'applied', 'dismissed')
            ),
            extraction_confidence REAL,
            contact_source TEXT NOT NULL DEFAULT '',
            selected_cv_id TEXT NOT NULL DEFAULT '',
            selected_cv_filename TEXT NOT NULL DEFAULT '',
            selected_cv_reason TEXT NOT NULL DEFAULT '',
            selected_cv_confidence REAL,
            draft_subject TEXT NOT NULL DEFAULT '',
            draft_body TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL
        )
        """,
        "CREATE INDEX IF NOT EXISTS idx_local_vacancies_created_at ON vacancies (created_at DESC)",
        "CREATE INDEX IF NOT EXISTS idx_local_vacancies_status ON vacancies (status, is_sent)",
        """
        CREATE TABLE IF NOT EXISTS custom_roles (
            id TEXT PRIMARY KEY,
            display_name_es TEXT NOT NULL,
            display_name_en TEXT NOT NULL,
            profession TEXT NOT NULL,
            category TEXT NOT NULL,
            search_query TEXT NOT NULL,
            keywords_json TEXT NOT NULL,
            aliases_json TEXT NOT NULL,
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL
        )
        """,
        """
        CREATE TABLE IF NOT EXISTS cvs (
            cv_id TEXT PRIMARY KEY,
            role TEXT NOT NULL DEFAULT '',
            language TEXT NOT NULL CHECK (language IN ('es', 'en')),
            filename TEXT NOT NULL DEFAULT '',
            original_filename TEXT NOT NULL DEFAULT '',
            device_path TEXT NOT NULL DEFAULT '',
            sha256 TEXT NOT NULL DEFAULT '',
            tags_json TEXT NOT NULL DEFAULT '[]',
            summary TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL
        )
        """,
        "CREATE INDEX IF NOT EXISTS idx_local_cvs_role_language ON cvs (role, language)",
    )
}
