package com.rich.chester_app.backend.search

import com.rich.chester_app.backend.SearchResultItem
import com.rich.chester_app.backend.Validator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

class SearchProviderError(message: String) : RuntimeException(message)

interface SearchProvider {
    val name: String
    fun cacheKey(query: String): String
    fun fetch(query: String = "", pageLimit: Int = 1): List<SearchResultItem>
}

object ProviderHttp {
    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    fun client(timeoutSeconds: Int): OkHttpClient =
        baseClient.newBuilder()
            .connectTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

    fun getText(
        provider: String,
        url: String,
        params: Map<String, String> = emptyMap(),
        timeoutSeconds: Int = 15,
        headers: Map<String, String> = emptyMap(),
    ): String {
        val base = url.toHttpUrlOrNull()
            ?: throw SearchProviderError("Could not connect to provider $provider.")
        val builder = base.newBuilder()
        params.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        val requestBuilder = Request.Builder()
            .url(builder.build())
            .header("User-Agent", "ChesJob/1.0")
        headers.forEach { (key, value) -> requestBuilder.header(key, value) }
        val response = try {
            client(timeoutSeconds).newCall(requestBuilder.build()).execute()
        } catch (_: IOException) {
            throw SearchProviderError("Could not connect to provider $provider.")
        }
        response.use {
            if (!it.isSuccessful) {
                throw SearchProviderError(
                    "Provider $provider returned HTTP ${it.code}.",
                )
            }
            return it.body.string()
        }
    }

    fun getJson(
        provider: String,
        url: String,
        params: Map<String, String> = emptyMap(),
        timeoutSeconds: Int = 15,
        headers: Map<String, String> = emptyMap(),
    ): JsonElement {
        val text = getText(provider, url, params, timeoutSeconds, headers)
        return try {
            json.parseToJsonElement(text)
        } catch (_: Exception) {
            throw SearchProviderError("Provider $provider returned invalid JSON.")
        }
    }
}

fun normalizeQuery(query: String): String =
    query.replace(Regex("\\s+"), " ").trim().take(120)

fun asTags(value: JsonElement?): List<String> {
    if (value !is JsonArray) return emptyList()
    return value.mapNotNull { item ->
        when (item) {
            is JsonPrimitive if !item.isString && item.booleanOrNull != null -> {
                null
            }

            is JsonPrimitive -> {
                item.content.trim().take(100).takeIf { it.isNotEmpty() }
            }

            else -> {
                null
            }
        }
    }.take(40)
}

fun validJobUrl(value: Any?): String {
    val text = when (value) {
        is String -> value
        is JsonPrimitive -> if (value.isString) value.content else ""
        else -> return ""
    }
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ""
    return if (Validator.isValidJobUrl(trimmed)) trimmed.take(2000) else ""
}

fun resultIsValid(result: SearchResultItem): Boolean =
    result.title.isNotEmpty() &&
        result.company.isNotEmpty() &&
        result.sourceId.isNotEmpty() &&
        validJobUrl(result.url) == result.url

private val ignoredTags = setOf("script", "style")
private val spacingTags = setOf("p", "br", "li", "div", "h1", "h2", "h3")

fun cleanText(value: Any?, maxLength: Int = 12000): String {
    val text = when (value) {
        is String -> value
        is JsonPrimitive -> if (value.isString) value.content else ""
        else -> ""
    }
    if (text.isEmpty()) return ""
    val output = StringBuilder(text.length)
    var index = 0
    var ignored: String? = null
    while (index < text.length) {
        val char = text[index]
        if (char != '<') {
            if (ignored == null) output.append(decodeEntities(char.toString()))
            index++
            continue
        }
        val end = text.indexOf('>', index + 1)
        if (end < 0) {
            if (ignored == null) output.append('<')
            index++
            continue
        }
        val rawTag = text.substring(index + 1, end).trim()
        index = end + 1
        if (rawTag.startsWith("!")) continue
        val closing = rawTag.startsWith("/")
        val tagName = rawTag.removePrefix("/")
            .substringBefore(' ')
            .substringBefore('\t')
            .substringBefore('\n')
            .lowercase(Locale.ROOT)
        if (tagName in ignoredTags) {
            if (closing) {
                if (ignored == tagName) ignored = null
            } else if (ignored == null) {
                ignored = tagName
            }
        } else if (tagName in spacingTags) {
            if (ignored == null) output.append(' ')
        } else if (!closing && rawTag.endsWith("/") && tagName in spacingTags) {
            if (ignored == null) output.append(' ')
        }
    }
    val entityDecoded = decodeEntities(output.toString())
    val normalized = entityDecoded.replace(Regex("\\s+"), " ").trim()
    return normalized.take(maxLength)
}

private val entityRegex = Regex("&(#x?[0-9A-Fa-f]+|[A-Za-z]+);")

private fun decodeEntities(value: String): String {
    if ('&' !in value) return value
    return entityRegex.replace(value) { match ->
        val entity = match.groupValues[1]
        when {
            entity.startsWith("#x", ignoreCase = true) -> {
                entity.drop(2).toIntOrNull(16)?.let { codePoint(it) } ?: match.value
            }
            entity.startsWith("#") -> {
                entity.drop(1).toIntOrNull()?.let { codePoint(it) } ?: match.value
            }
            else -> when (entity.lowercase(Locale.ROOT)) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos", "#39" -> "'"
                "nbsp" -> " "
                else -> match.value
            }
        }
    }
}

private fun codePoint(value: Int): String = try {
    Character.toChars(value).concatToString()
} catch (_: Exception) {
    " "
}

fun JsonObject.string(key: String): String? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    if (element !is JsonPrimitive || !element.isString) return null
    return element.content
}

fun JsonObject.primitiveText(key: String): String {
    val element = this[key] ?: return ""
    if (element is JsonNull) return ""
    if (element is JsonPrimitive) return element.content
    return ""
}

fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray

fun JsonObject.int(key: String): Int? {
    val element = this[key] ?: return null
    if (element is JsonPrimitive) return element.intOrNull
    return null
}

fun JsonObject.hasJsonNull(key: String): Boolean {
    val element = this[key] ?: return true
    return element is JsonNull
}

fun JsonObject.isFalse(key: String): Boolean {
    val element = this[key] ?: return false
    return element is JsonPrimitive && element.booleanOrNull == false && !element.isString
}
