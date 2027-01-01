package com.rich.chester_app.backend

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class CredentialCheckOutcome {
    VALID,
    INVALID,
    UNREACHABLE,
}

/** Verifies provider credentials with read-only requests that never send email. */
class CredentialConnectionChecker(
    timeoutSeconds: Int = 15,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
        .readTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
        .writeTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
        .build()

    suspend fun checkGroq(apiKey: String): CredentialCheckOutcome =
        withContext(Dispatchers.IO) {
            val key = apiKey.trim()
            if (key.isEmpty()) return@withContext CredentialCheckOutcome.INVALID
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/models")
                .header("Authorization", "Bearer $key")
                .header("Accept", "application/json")
                .header("User-Agent", "ChesJob/1.0")
                .get()
                .build()
            execute(request)
        }

    suspend fun checkAdzuna(
        appId: String,
        appKey: String,
    ): CredentialCheckOutcome = withContext(Dispatchers.IO) {
        val id = appId.trim()
        val key = appKey.trim()
        if (id.isEmpty() || key.isEmpty()) {
            return@withContext CredentialCheckOutcome.INVALID
        }
        val url = "https://api.adzuna.com/v1/api/jobs/us/search/1"
            .toHttpUrlOrNull()
            ?.newBuilder()
            ?.addQueryParameter("app_id", id)
            ?.addQueryParameter("app_key", key)
            ?.addQueryParameter("results_per_page", "1")
            ?.addQueryParameter("what", "developer")
            ?.build()
            ?: return@withContext CredentialCheckOutcome.UNREACHABLE
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "ChesJob/1.0")
            .get()
            .build()
        execute(request, invalidCodes = setOf(400, 401, 403))
    }

    suspend fun checkGmail(
        user: String,
        appPassword: String,
        host: String,
        port: Int,
        timeoutSeconds: Int,
    ): CredentialCheckOutcome = withContext(Dispatchers.IO) {
        val trimmedUser = user.trim()
        val password = appPassword.replace(" ", "")
        if (trimmedUser.isEmpty() || password.isEmpty()) {
            return@withContext CredentialCheckOutcome.INVALID
        }
        try {
            SmtpEmailProvider(
                username = trimmedUser,
                appPassword = password,
                host = host.trim().ifEmpty { "smtp.gmail.com" },
                port = port,
                timeoutSeconds = timeoutSeconds.coerceIn(1, 60),
            ).verifyCredentials()
            CredentialCheckOutcome.VALID
        } catch (_: SmtpAuthException) {
            CredentialCheckOutcome.INVALID
        } catch (_: Exception) {
            CredentialCheckOutcome.UNREACHABLE
        }
    }

    private fun execute(
        request: Request,
        invalidCodes: Set<Int> = setOf(401, 403),
    ): CredentialCheckOutcome {
        return try {
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> CredentialCheckOutcome.VALID
                    response.code in invalidCodes -> CredentialCheckOutcome.INVALID
                    else -> CredentialCheckOutcome.UNREACHABLE
                }
            }
        } catch (_: IOException) {
            CredentialCheckOutcome.UNREACHABLE
        } catch (_: Exception) {
            CredentialCheckOutcome.UNREACHABLE
        }
    }
}
