package com.rich.chester_app.data


import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Validates that untrusted CV files are plain PDFs without active content.
 * Mirrors the backend PDF security checks so rejected files never reach
 * device storage, local database, or email delivery.
 */
object PdfSecurityValidator {
    const val MAX_PDF_BYTES = 10 * 1024 * 1024
    private const val EOF_SCAN_BYTES = 1024

    private val BLOCKED_NAMES = setOf(
        "JavaScript",
        "JS",
        "Launch",
        "AA",
        "OpenAction",
        "EmbeddedFile",
        "EmbeddedFiles",
        "Filespec",
        "XFA",
        "RichMedia",
        "SubmitForm",
        "ImportData",
        "GoToR",
        "GoToE",
        "Rendition",
        "Movie",
        "Sound",
        "3D",
        "Encrypt",
    )

    fun validate(content: ByteArray) {
        if (content.isEmpty()) {
            throw IllegalArgumentException("The selected file is empty.")
        }
        if (content.size > MAX_PDF_BYTES) {
            throw IllegalArgumentException("The PDF exceeds the maximum allowed size.")
        }
        if (!hasValidHeader(content)) {
            throw IllegalArgumentException("The selected file is not a valid PDF.")
        }
        if (!hasEndMarker(content)) {
            throw IllegalArgumentException("The PDF file is incomplete or invalid.")
        }
        val blocked = findBlockedName(content)
        if (blocked != null) {
            if (blocked == "Encrypt") {
                throw IllegalArgumentException("Encrypted PDFs are not supported.")
            }
            throw IllegalArgumentException(
                "The PDF contains active or embedded content that is not allowed.",
            )
        }
    }

    fun isValid(content: ByteArray): Boolean = try {
        validate(content)
        true
    } catch (_: IllegalArgumentException) {
        false
    }

    fun readLimited(stream: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_PDF_BYTES) {
                throw IllegalArgumentException("The PDF exceeds the maximum allowed size.")
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun hasValidHeader(content: ByteArray): Boolean {
        if (content.size < 8) return false
        if (!content.copyOfRange(0, 5).contentEquals("%PDF-".toByteArray())) {
            return false
        }
        val version = String(content, 5, 3, Charsets.ISO_8859_1)
        val supportedVersion = version == "2.0" ||
            (version.length == 3 &&
                version[0] == '1' &&
                version[1] == '.' &&
                version[2] in '0'..'7')
        if (!supportedVersion) return false
        if (content.size == 8) return true
        val next = content[8].toInt() and 0xFF
        return next == 9 ||
            next == 10 ||
            next == 12 ||
            next == 13 ||
            next == 32 ||
            next == 37
    }

    private fun hasEndMarker(content: ByteArray): Boolean {
        val marker = "%%EOF".toByteArray()
        val start = maxOf(0, content.size - EOF_SCAN_BYTES)
        var index = start
        while (index + marker.size <= content.size) {
            var matched = true
            for (offset in marker.indices) {
                if (content[index + offset] != marker[offset]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
            index++
        }
        return false
    }

    private fun findBlockedName(content: ByteArray): String? {
        var index = 0
        while (index < content.size) {
            if ((content[index].toInt() and 0xFF) != SLASH) {
                index++
                continue
            }
            index++
            val token = StringBuilder()
            var tooLong = false
            while (index < content.size) {
                val value = content[index].toInt() and 0xFF
                if (isDelimiter(value)) break
                if (value == HASH && index + 2 < content.size) {
                    val high = hexValue(content[index + 1].toInt() and 0xFF)
                    val low = hexValue(content[index + 2].toInt() and 0xFF)
                    if (high >= 0 && low >= 0) {
                        if (!tooLong) {
                            token.append(((high shl 4) or low).toChar())
                        }
                        index += 3
                        if (token.length > MAX_NAME_LENGTH) tooLong = true
                        continue
                    }
                }
                if (!tooLong) {
                    token.append(value.toChar())
                    if (token.length > MAX_NAME_LENGTH) tooLong = true
                }
                index++
            }
            if (!tooLong) {
                val name = token.toString()
                if (name in BLOCKED_NAMES) return name
            }
        }
        return null
    }

    private fun isDelimiter(value: Int): Boolean =
        value == 0 ||
            value == 9 ||
            value == 10 ||
            value == 12 ||
            value == 13 ||
            value == 32 ||
            value == 40 ||
            value == 41 ||
            value == 60 ||
            value == 62 ||
            value == 91 ||
            value == 93 ||
            value == 123 ||
            value == 125 ||
            value == 47 ||
            value == 37

    private fun hexValue(value: Int): Int = when (value) {
        in '0'.code..'9'.code -> value - '0'.code
        in 'a'.code..'f'.code -> value - 'a'.code + 10
        in 'A'.code..'F'.code -> value - 'A'.code + 10
        else -> -1
    }

    private const val SLASH = 47
    private const val HASH = 35
    private const val MAX_NAME_LENGTH = 64
}
