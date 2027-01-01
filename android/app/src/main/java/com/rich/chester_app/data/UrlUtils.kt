package com.rich.chester_app.data

import java.net.URI
import java.net.URISyntaxException

private val ALLOWED_WEB_SCHEMES = setOf("http", "https")
private val ALLOWED_EXTERNAL_SCHEMES = setOf("mailto", "tel")

/**
 * Normalizes a user- or feed-provided web URL and returns null when empty,
 * malformed, or using an unsupported scheme.
 */
fun normalizeWebUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) return null
    val hasScheme = trimmed.contains("://")
    val candidate = when {
        hasScheme -> trimmed
        trimmed.startsWith("http:", ignoreCase = true) ||
            trimmed.startsWith("https:", ignoreCase = true) -> trimmed
        trimmed.contains(":") && !trimmed.substringBefore(":").contains("/") -> return null
        else -> "https://$trimmed"
    }
    val parsed = try {
        URI(candidate)
    } catch (_: URISyntaxException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    }
    val scheme = parsed.scheme?.lowercase() ?: return null
    if (scheme !in ALLOWED_WEB_SCHEMES || parsed.host.isNullOrBlank()) return null
    return parsed.toString()
}

fun isAllowedWebScheme(scheme: String?): Boolean =
    scheme?.lowercase() in ALLOWED_WEB_SCHEMES

fun isAllowedExternalScheme(scheme: String?): Boolean =
    scheme?.lowercase() in ALLOWED_EXTERNAL_SCHEMES
