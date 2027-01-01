package com.rich.chester_app.backend

import com.rich.chester_app.data.CvLanguageDetector
import com.rich.chester_app.data.RoleDefinition

internal const val CV_LANGUAGE_SAMPLE_CHARS = 1200
internal const val CV_LANGUAGE_MAX_TOKENS = 64
internal const val CV_EXCERPT_MAX_CHARS = 2000
private val CV_SHA256_RE = Regex("^[a-fA-F0-9]{64}$")

data class CvAnalysisResult(
    val language: String,
    val tags: List<String>,
    val summary: String,
    val duplicate: Boolean = false,
    val duplicateReason: String = "",
)

/**
 * Detects the language of an imported CV from a short text excerpt and builds
 * the metadata stored by the backend. The excerpt is limited to the first page
 * so language detection stays small. Groq is used when configured; local
 * language signals remain as an offline fallback.
 */
class CvAnalysisService(
    private val roleRegistry: RoleRegistry,
    private val cvLibrary: CvLibraryService,
    private val settings: () -> BackendEnvironment,
    private val provider: () -> GroqProvider,
) {
    fun analyze(
        excerpt: String,
        filename: String,
        role: String,
        preferredLanguage: String,
        sha256: String,
    ): CvAnalysisResult {
        if (excerpt.length > CV_EXCERPT_MAX_CHARS) {
            throw IllegalArgumentException(
                "CV excerpt must be at most $CV_EXCERPT_MAX_CHARS characters.",
            )
        }
        if (filename.length > 255) {
            throw IllegalArgumentException("CV filename must be at most 255 characters.")
        }
        if (preferredLanguage !in setOf("es", "en")) {
            throw IllegalArgumentException("Preferred language must be 'es' or 'en'.")
        }
        val roleDefinition = roleRegistry.require(role)
        val checksum = sha256.trim().lowercase()
        if (checksum.isNotEmpty() && !CV_SHA256_RE.matches(checksum)) {
            throw IllegalArgumentException("CV checksum must be a SHA-256 hex digest.")
        }
        cvLibrary.findDuplicate(sha256 = checksum)?.let { existing ->
            return CvAnalysisResult(
                language = existing.language,
                tags = existing.tags,
                summary = existing.summary,
                duplicate = true,
                duplicateReason = "checksum",
            )
        }
        val sample = cvLanguageSample(excerpt)
        val language = detectLanguage(sample, filename, preferredLanguage)
        if (cvLibrary.findDuplicate(language = language, role = roleDefinition.id) != null) {
            return CvAnalysisResult(
                language = language,
                tags = emptyList(),
                summary = "",
                duplicate = true,
                duplicateReason = "language",
            )
        }
        val tags = buildTags(roleDefinition, excerpt)
        return CvAnalysisResult(
            language = language,
            tags = tags,
            summary = buildSummary(roleDefinition, language, tags.take(5)),
        )
    }

    private fun detectLanguage(
        sample: String,
        filename: String,
        preferredLanguage: String,
    ): String {
        val localFallback = CvLanguageDetector.detectFromText(sample)
            ?: CvLanguageDetector.detectFromFilename(filename)
            ?: preferredLanguage
        if (sample.isBlank() || settings().groqApiKey.isBlank()) {
            return localFallback
        }
        return try {
            provider().detectCvLanguage(sample, localFallback)
        } catch (_: GroqProviderError) {
            localFallback
        } catch (_: IllegalArgumentException) {
            localFallback
        }
    }

    private fun buildTags(role: RoleDefinition, excerpt: String): List<String> {
        val normalizedText = excerpt.lowercase()
        val roleLabel = role.label("en").ifBlank { role.profession }.ifBlank { role.id }
        val detectedSkills = if (normalizedText.isBlank()) {
            emptyList()
        } else {
            SKILL_RULES.mapNotNull { rule ->
                if (rule.terms.any { containsTerm(normalizedText, it) }) {
                    rule.label
                } else {
                    null
                }
            }
        }
        val tags = LinkedHashSet<String>()
        if (roleLabel.isNotBlank()) tags += toTag(roleLabel)
        tags += detectedSkills
        if (detectedSkills.isEmpty()) {
            role.keywords.take(4).forEach { keyword ->
                val tag = toTag(keyword)
                if (tag.isNotBlank()) tags += tag
            }
        }
        return tags.take(MAX_TAGS)
    }

    private fun containsTerm(textLower: String, term: String): Boolean {
        val pattern = Regex(
            "(?<![a-z0-9])${Regex.escape(term.lowercase())}(?![a-z0-9])",
        )
        return pattern.containsMatchIn(textLower)
    }

    private fun toTag(value: String): String {
        val clean = value.trim().replace(Regex("\\s+"), " ").take(40)
        if (clean.isBlank()) return ""
        return clean.replaceFirstChar { character ->
            if (character.isLowerCase()) {
                character.uppercaseChar().toString()
            } else {
                character.toString()
            }
        }
    }

    private fun buildSummary(
        role: RoleDefinition,
        language: String,
        skills: List<String>,
    ): String {
        val roleLabel = role.label(language).ifBlank {
            role.label("en").ifBlank { role.profession }.ifBlank { role.id }
        }
        return if (language == "en") {
            if (skills.isEmpty()) {
                "$roleLabel CV in English."
            } else {
                "$roleLabel CV in English highlighting ${joinEnglish(skills)}."
            }
        } else {
            if (skills.isEmpty()) {
                "CV de $roleLabel en español."
            } else {
                "CV de $roleLabel en español con enfoque en ${joinSpanish(skills)}."
            }
        }.take(500)
    }

    private fun joinEnglish(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        2 -> "${items[0]} and ${items[1]}"
        else -> "${items.dropLast(1).joinToString(", ")} and ${items.last()}"
    }

    private fun joinSpanish(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        2 -> "${items[0]} y ${items[1]}"
        else -> "${items.dropLast(1).joinToString(", ")} y ${items.last()}"
    }

    private data class SkillRule(val label: String, val terms: List<String>)

    private companion object {
        const val MAX_TAGS = 8
        val SKILL_RULES = listOf(
            SkillRule("Kotlin", listOf("kotlin")),
            SkillRule("Java", listOf("java")),
            SkillRule("Python", listOf("python")),
            SkillRule("JavaScript", listOf("javascript", "java script")),
            SkillRule("TypeScript", listOf("typescript", "type script")),
            SkillRule("React", listOf("react", "react.js", "reactjs")),
            SkillRule("React Native", listOf("react native")),
            SkillRule("Angular", listOf("angular")),
            SkillRule("Vue", listOf("vue", "vue.js", "vuejs")),
            SkillRule("Node.js", listOf("node.js", "nodejs", "node js")),
            SkillRule("Django", listOf("django")),
            SkillRule("FastAPI", listOf("fastapi", "fast api")),
            SkillRule("Spring", listOf("spring boot", "spring")),
            SkillRule("SQL", listOf("sql")),
            SkillRule("PostgreSQL", listOf("postgresql", "postgres")),
            SkillRule("MySQL", listOf("mysql")),
            SkillRule("MongoDB", listOf("mongodb", "mongo db")),
            SkillRule("Docker", listOf("docker")),
            SkillRule("Kubernetes", listOf("kubernetes", "k8s")),
            SkillRule("AWS", listOf("aws", "amazon web services")),
            SkillRule("Azure", listOf("azure")),
            SkillRule("Google Cloud", listOf("google cloud", "gcp")),
            SkillRule("Git", listOf("git", "github", "gitlab")),
            SkillRule("Linux", listOf("linux")),
            SkillRule("REST APIs", listOf("rest api", "rest apis", "restful")),
            SkillRule("GraphQL", listOf("graphql")),
            SkillRule("Flutter", listOf("flutter")),
            SkillRule("Swift", listOf("swift")),
            SkillRule("C#", listOf("c#", "c sharp")),
            SkillRule("C++", listOf("c++")),
            SkillRule("Machine Learning", listOf("machine learning", "deep learning")),
            SkillRule("Data Analysis", listOf("data analysis", "data analytics")),
            SkillRule("Power BI", listOf("power bi", "powerbi")),
            SkillRule("Tableau", listOf("tableau")),
            SkillRule("Excel", listOf("excel")),
            SkillRule("Figma", listOf("figma")),
            SkillRule("UI/UX", listOf("ui/ux", "ux/ui", "user experience")),
            SkillRule("Agile", listOf("agile", "scrum", "kanban")),
        )
    }
}

internal fun cvLanguageSample(excerpt: String): String =
    excerpt.trim().take(CV_LANGUAGE_SAMPLE_CHARS)
