package com.rich.chester_app.data

/**
 * Removes common social-feed chrome from accessibility and OCR text while keeping
 * the published job post content, paragraphs, and bullet structure.
 */
object CaptureTextExtractor {
    private val CHROME_LINE = Regex(
        """^(?:menu button\b.*|access my profile\b.*|my profile and communities|search for people.*|""" +
            """mi perfil y comunidades|buscar personas.*|bot[oó]n de men[uú].*|""" +
            """reaction button state:.*|view \d+ (?:reactions?|comments?|reposts?|likes?).*|""" +
            """see translation|ver traducci[oó]n|promoted|publicidad|""" +
            """[^@\n]{1,80}\s+(?:likes this|le gusta esto))$""",
        RegexOption.IGNORE_CASE,
    )
    private val CHROME_NAVIGATION = Regex(
        """^(?:home|jobs|network|notifications?|more|search|post|messaging|close|back|""" +
            """comment|comments?|repost|send|like|reply|share|save|follow|following|connect|""" +
            """message|menu|see more|see less|show more|ver m[aá]s|ver menos|comentar|""" +
            """compartir|enviar|me gusta|responder|seguir|conectarse|mensaje|cerrar|""" +
            """atr[aá]s|publicar|inicio|empleos|red|notificaciones|m[aá]s|reactions?|""" +
            """reacciones|comentarios|publicaci[oó]n|mensajer[ií]a|buscar|reacci[oó]n|""" +
            """republicar)$""",
        RegexOption.IGNORE_CASE,
    )
    private val NAVIGATION_COUNTER = Regex(
        """^(?:home|jobs|network|notifications?|more|inicio|empleos|red|notificaciones|m[aá]s)\s+\d+\s+(?:of|de)\s+\d+.*$|""" +
            """^\d+\s+new notifications?.*$|^\d+\s+notificaciones nuevas.*$|""" +
            """^\d+\s+(?:reactions?|comments?|reposts?|likes?|reacciones|comentarios)$|""" +
            """^\d{1,3}$""",
        RegexOption.IGNORE_CASE,
    )
    private val JOB_SIGNAL = Regex(
        """\b(?:vacante|cargo|puesto|posici[oó]n|empleo|oferta|oportunidad|buscamos|""" +
            """estamos buscando|buscando talento|se busca|se solicita|se requiere|""" +
            """requisitos|funciones|responsabilidades|salario|sueldo|contrato|jornada|""" +
            """horario|ubicaci[oó]n|lugar de trabajo|formaci[oó]n|experiencia|env[ií]a|""" +
            """post[uú]late|aplica|hiring|looking for|we are hiring|job|vacancy|role|""" +
            """position|requirements|responsibilities|salary|location|apply|send your|""" +
            """resume|hoja de vida|desarrollador|developer|ingeniero|engineer|analista|""" +
            """analyst|auxiliar|t[eé]cnico|tecnico|coordinador|especialista|asistente|""" +
            """assistant|gerente|manager|dise[nñ]ador|designer|contador|accountant)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val EMAIL_LIKE = Regex("""[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val SPACED_EMAIL = Regex(
        """([A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+)""" +
            """\s*(?:[@＠©]|\(\s*at\s*\)|\[\s*at\s*]|\{\s*at\s*\})\s*""" +
            """([A-Za-z0-9-]+(?:\s*\.\s*[A-Za-z0-9-]+)*\s*\.\s*[A-Za-z]{2,})""",
        RegexOption.IGNORE_CASE,
    )
    private val INVISIBLE = Regex("""[\u200B-\u200D\uFEFF]""")
    private val UNICODE_SPACES = Regex("""[\u00A0\u1680\u2000-\u200A\u202F\u205F\u3000]""")
    private val INLINE_SPACES = Regex("""[ \t\f\u000B]+""")
    private val HASHTAG = Regex("""(?:^|\s)#[\p{L}\p{N}_]+""")
    private val EMOJI_START = Regex(
        """^[\p{So}\p{Sk}\uD83C-\uDBFF\uDC00-\uDFFF]""",
    )
    private val BULLET_START = Regex(
        """^(?:[-*•▪▫◦‣⁃·–—]\s*|\d{1,2}[.)]\s+)""",
    )
    private val URL_START = Regex("""^(?:https?://|www\.)""", RegexOption.IGNORE_CASE)
    private val ORPHAN_PUNCTUATION = Regex("""^[.,;:!?…)\]}"'»”’]+$""")
    private val WHITESPACE = Regex("""\s+""")
    private val SENTENCE_OPENERS = setOf('¡', '¿')
    private val ABBREVIATION_END = Regex(
        """(?:\b(?:sr|sra|sres|dr|dra|lic|ing|prof|etc|av|avda|n[uú]m|num|p[aá]g|pag|ej|vs|ud|uds|a|p)\.\s*|""" +
            """\b(?:[A-Za-z]\.\s*){1,3})$""",
        RegexOption.IGNORE_CASE,
    )
    private val CONNECTOR_WORDS = setOf(
        "a", "al", "an", "and", "are", "as", "at", "busca", "buscamos", "buscando", "by",
        "como", "con", "contrata", "contratamos", "contratando", "de", "del", "desde", "el",
        "en", "entre", "es", "esta", "este", "estas", "estos", "for", "from", "hasta",
        "hiring", "in", "including", "incorpora", "incorporamos", "into", "is", "la", "las",
        "le", "les", "lo", "looking", "los", "mediante", "necesita", "necesitamos",
        "necesitando", "o", "of", "ofrece", "ofrecemos", "on", "or", "our", "para", "per",
        "por", "que", "recruiting", "requiere", "requerimos", "requiriendo", "se", "seeking",
        "según", "segun", "selecciona", "seleccionamos", "sin", "sobre", "solicita",
        "solicitamos", "solicitando", "su", "such", "sus", "the", "through", "to", "un",
        "una", "unos", "unas", "we", "with", "y", "your",
    )
    private val TERMINAL_PUNCTUATION = setOf('.', '!', '?', '…', ':')
    private val TRAILING_CLOSERS = charArrayOf('"', '\'', ')', ']', '}', '»', '”', '’')
    private val OPENING_OR_JOINING_CHARS = charArrayOf('(', '[', '{', '"', '\'', '«', '“', '—', '-')

    fun extractPostText(raw: String): String {
        val sourceLines = collectSourceLines(raw)
        if (sourceLines.isEmpty()) return ""

        val rebuilt = mutableListOf<RebuiltLine>()
        for ((text, paragraphBreak) in sourceLines) {
            val previous = rebuilt.lastOrNull()
            if (
                previous != null &&
                !paragraphBreak &&
                shouldJoin(previous.text, text, previous.joinedFragments)
            ) {
                rebuilt[rebuilt.lastIndex] = previous.copy(
                    text = joinLines(previous.text, text),
                    joinedFragments = true,
                )
            } else {
                rebuilt.add(RebuiltLine(text, joinedFragments = false))
            }
        }
        if (rebuilt.isEmpty()) return ""

        val firstContentIndex = rebuilt.indexOfFirst { isLikelyContent(it.text) }
        if (firstContentIndex < 0) return rebuilt.joinToString("\n") { it.text }.trim()
        val content = rebuilt.subList(firstContentIndex, rebuilt.size)
        var endIndex = content.size
        while (endIndex > 1 && !isLikelyContent(content[endIndex - 1].text)) {
            endIndex -= 1
        }
        return content.subList(0, endIndex).joinToString("\n") { it.text }.trim()
    }

    fun extractPublishedEmail(text: String): String? {
        val direct = EMAIL_LIKE.findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ':') }
            .firstOrNull(::isValidEmail)
        if (direct != null) return direct
        return SPACED_EMAIL.findAll(text)
            .map { match ->
                val localPart = match.groupValues[1]
                val domain = INLINE_SPACES.replace(match.groupValues[2], "")
                "$localPart@$domain".trimEnd('.', ',', ';', ':')
            }
            .firstOrNull(::isValidEmail)
    }

    private fun collectSourceLines(raw: String): List<SourceLine> {
        val lines = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
        val sourceLines = mutableListOf<SourceLine>()
        var pendingParagraphBreak = false
        for (line in lines) {
            val normalized = normalizeLine(line)
            if (normalized.isEmpty()) {
                pendingParagraphBreak = true
                continue
            }
            // Feed chrome can sit between wrapped fragments of the same post, so skipping it
            // must not invent a paragraph break; only real blank lines break paragraphs.
            if (isChrome(normalized)) continue
            if (sourceLines.lastOrNull()?.text == normalized) continue
            sourceLines.add(SourceLine(normalized, pendingParagraphBreak))
            pendingParagraphBreak = false
        }
        return sourceLines
    }

    private fun normalizeLine(line: String): String {
        val withoutInvisible = INVISIBLE.replace(line, "")
        val spaced = UNICODE_SPACES.replace(withoutInvisible, " ")
        return INLINE_SPACES.replace(spaced, " ").trim()
    }

    private fun shouldJoin(
        previous: String,
        next: String,
        previousJoinedFragments: Boolean,
    ): Boolean {
        if (ORPHAN_PUNCTUATION.matches(next)) return true
        if (
            BULLET_START.containsMatchIn(next) ||
            EMOJI_START.containsMatchIn(next) ||
            next.startsWith("#") ||
            URL_START.containsMatchIn(next)
        ) {
            return false
        }
        val nextFirst = next.firstOrNull() ?: return false
        if (nextFirst in SENTENCE_OPENERS) return false
        if (isHeadingLine(next)) return false
        val previousEndsWithTerminal = endsWithTerminalPunctuation(previous)
        if (previousEndsWithTerminal) {
            return nextFirst.isLowerCase() && ABBREVIATION_END.containsMatchIn(previous)
        }
        if (previous.endsWith(",") || previous.endsWith(";")) return true
        if (nextFirst.isLowerCase() || nextFirst.isDigit()) return true
        if (endsWithConnector(previous)) return true
        val previousLast = previous.lastOrNull()
        if (previousLast != null && previousLast in OPENING_OR_JOINING_CHARS) {
            return previous.length > 1 || previousLast != '-'
        }
        if (isHeadingLine(previous)) return false
        if (previousJoinedFragments) return true
        return looksLikeWrappedFragment(previous)
    }

    private fun isHeadingLine(line: String): Boolean {
        val trimmed = line.trimEnd(*TRAILING_CLOSERS)
        if (trimmed.endsWith(":")) return true
        if (EMOJI_START.containsMatchIn(line)) return wordCount(line) <= 6
        val letters = line.filter(Char::isLetter)
        return letters.length >= 3 &&
            letters.all(Char::isUpperCase) &&
            wordCount(line) <= 5
    }

    private fun looksLikeWrappedFragment(line: String): Boolean {
        val words = wordCount(line)
        if (words < 3) return false
        val alphanumeric = line.count(Char::isLetterOrDigit)
        return alphanumeric >= 20
    }

    private fun wordCount(line: String): Int =
        line.trim().split(WHITESPACE).count { it.isNotEmpty() }

    private fun joinLines(previous: String, next: String): String = when {
        ORPHAN_PUNCTUATION.matches(next) -> previous + next
        previous.length > 1 &&
            previous.endsWith("-") &&
            !previous.endsWith(" -") &&
            next.firstOrNull()?.isLetter() == true -> previous + next
        else -> "$previous $next"
    }

    private fun endsWithTerminalPunctuation(line: String): Boolean {
        val trimmed = line.trimEnd(*TRAILING_CLOSERS)
        return trimmed.lastOrNull() in TERMINAL_PUNCTUATION
    }

    private fun endsWithConnector(line: String): Boolean {
        val lastWord = line
            .substringAfterLast(' ')
            .trimEnd('.', ',', ';', ':', '!', '?')
            .lowercase()
        return lastWord in CONNECTOR_WORDS
    }

    private fun isValidEmail(value: String): Boolean =
        value.length <= 254 && EMAIL_LIKE.matchEntire(value) != null

    private fun isChrome(line: String): Boolean =
        CHROME_LINE.matches(line) ||
            CHROME_NAVIGATION.matches(line) ||
            NAVIGATION_COUNTER.matches(line)

    private fun isLikelyContent(line: String): Boolean {
        val normalized = line.lowercase()
        return JOB_SIGNAL.containsMatchIn(line) ||
            extractPublishedEmail(line) != null ||
            HASHTAG.containsMatchIn(line) ||
            EMOJI_START.containsMatchIn(line) ||
            line.startsWith("-") ||
            line.startsWith("•") ||
            line.startsWith("*") ||
            (line.length >= 40 && line.count { it == ' ' } >= 4) ||
            (line.endsWith(":") && normalized.length >= 8) ||
            (line.endsWith(".") && normalized.length >= 16)
    }

    private data class SourceLine(
        val text: String,
        val paragraphBreak: Boolean,
    )

    private data class RebuiltLine(
        val text: String,
        val joinedFragments: Boolean,
    )
}
