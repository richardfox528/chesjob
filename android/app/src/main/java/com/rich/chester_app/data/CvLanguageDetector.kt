package com.rich.chester_app.data

/**
 * Detects whether a CV is written in Spanish or English using local signals
 * such as the filename tokens and common words found by on-device OCR.
 */
object CvLanguageDetector {
    private val SPANISH_FILENAME_TOKENS = setOf(
        "es",
        "esp",
        "spa",
        "spanish",
        "espanol",
        "español",
        "castellano",
    )
    private val ENGLISH_FILENAME_TOKENS = setOf(
        "en",
        "eng",
        "english",
        "ingles",
        "inglés",
    )
    private val SPANISH_WORDS = setOf(
        "con",
        "para",
        "por",
        "una",
        "uno",
        "los",
        "las",
        "del",
        "que",
        "como",
        "más",
        "mas",
        "sobre",
        "experiencia",
        "formación",
        "formacion",
        "habilidades",
        "idiomas",
        "perfil",
        "trabajo",
        "desde",
        "años",
        "anos",
        "gestión",
        "gestion",
        "desarrollo",
        "análisis",
        "analisis",
        "ingeniero",
        "ingeniera",
        "curriculum",
    )
    private val ENGLISH_WORDS = setOf(
        "and",
        "for",
        "with",
        "the",
        "from",
        "that",
        "this",
        "over",
        "experience",
        "skills",
        "education",
        "languages",
        "profile",
        "summary",
        "work",
        "years",
        "management",
        "development",
        "analysis",
        "engineer",
        "resume",
        "about",
        "projects",
    )
    private val TOKEN_REGEX = Regex("[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+")

    fun detectFromFilename(filename: String?): String? {
        if (filename.isNullOrBlank()) return null
        val tokens = TOKEN_REGEX.findAll(filename.lowercase())
            .map { it.value }
            .toList()
        if (tokens.any { it in ENGLISH_FILENAME_TOKENS }) return "en"
        if (tokens.any { it in SPANISH_FILENAME_TOKENS }) return "es"
        return null
    }

    fun detectFromText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val normalized = text.lowercase()
        val tokens = TOKEN_REGEX.findAll(normalized).map { it.value }.toList()
        if (tokens.isEmpty()) return null
        var spanishScore = 0
        var englishScore = 0
        tokens.forEach { token ->
            if (token in SPANISH_WORDS) spanishScore += 1
            if (token in ENGLISH_WORDS) englishScore += 1
        }
        val accentedSpanish = normalized.any { it in "áéíóúñü¿¡" }
        if (accentedSpanish) spanishScore += 3
        val englishMarkers = Regex("\\b(the|and|with|for|experience|skills)\\b")
            .findAll(normalized)
            .count()
        englishScore += englishMarkers
        if (spanishScore == 0 && englishScore == 0) return null
        if (spanishScore == englishScore) return null
        return if (spanishScore > englishScore) "es" else "en"
    }
}
