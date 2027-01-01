package com.rich.chester_app.backend

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import org.json.JSONObject

/**
 * Persists the backend environment values encrypted with an Android Keystore
 * AES-GCM key. Nothing sensitive is stored in plain SharedPreferences.
 */
class SecureBackendConfigStore internal constructor(
    context: Context,
    private val masterKeyCipher: MasterKeyCipher,
) {
    constructor(context: Context) : this(context, KeystoreMasterKeyCipher(KEY_ALIAS))

    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun isConfigured(): Boolean = runCatching {
        val encoded = preferences.getString(KEY_CONFIG, null) ?: return false
        decodeEnvironment(encoded)
        true
    }.getOrDefault(false)

    fun load(): BackendEnvironment {
        val encoded = preferences.getString(KEY_CONFIG, null) ?: return BackendEnvironment()
        return runCatching { decodeEnvironment(encoded) }
            .getOrElse {
                Log.w(TAG, "Stored backend configuration could not be read.", it)
                BackendEnvironment()
            }
    }

    fun save(environment: BackendEnvironment) {
        val normalized = environment.normalized()
        val encoded = encodeEnvironment(normalized)
        val saved = preferences.edit().putString(KEY_CONFIG, encoded).commit()
        if (!saved) {
            throw IllegalStateException("The backend configuration could not be saved.")
        }
    }

    fun clear() {
        preferences.edit { remove(KEY_CONFIG) }
    }

    private fun encodeEnvironment(environment: BackendEnvironment): String {
        val json = JSONObject()
            .put("groq_api_key", environment.groqApiKey)
            .put("groq_model_primary", environment.groqModelPrimary)
            .put("groq_model_fallback", environment.groqModelFallback)
            .put("ai_max_tokens", environment.aiMaxTokens)
            .put("ai_temperature", environment.aiTemperature)
            .put("gmail_user", environment.gmailUser)
            .put("gmail_app_password", environment.gmailAppPassword)
            .put("smtp_host", environment.smtpHost)
            .put("smtp_port", environment.smtpPort)
            .put("smtp_timeout_seconds", environment.smtpTimeoutSeconds)
            .put("max_emails_per_day", environment.maxEmailsPerDay)
            .put("max_emails_per_minute", environment.maxEmailsPerMinute)
            .put("groq_timeout_seconds", environment.groqTimeoutSeconds)
            .put("adzuna_app_id", environment.adzunaAppId)
            .put("adzuna_app_key", environment.adzunaAppKey)
            .put("adzuna_country", environment.adzunaCountry)
            .put("job_search_remote_only", environment.jobSearchRemoteOnly)
            .put("job_search_exclude_english", environment.jobSearchExcludeExplicitEnglish)
            .put("job_search_scheduler_enabled", environment.jobSearchSchedulerEnabled)
            .toString()
        return Base64.encodeToString(encrypt(json.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun decodeEnvironment(encoded: String): BackendEnvironment {
        val encrypted = Base64.decode(encoded, Base64.NO_WRAP)
        val json = JSONObject(String(decrypt(encrypted), Charsets.UTF_8))
        return BackendEnvironment(
            groqApiKey = json.optString("groq_api_key", ""),
            groqModelPrimary = json.optString("groq_model_primary", "qwen/qwen3.8-27b"),
            groqModelFallback = json.optString("groq_model_fallback", "openai/gpt-oss-20b"),
            aiMaxTokens = json.optInt("ai_max_tokens", 800),
            aiTemperature = json.optDouble("ai_temperature", 0.3),
            gmailUser = json.optString("gmail_user", ""),
            gmailAppPassword = json.optString("gmail_app_password", ""),
            smtpHost = json.optString("smtp_host", "smtp.gmail.com"),
            smtpPort = json.optInt("smtp_port", 465),
            smtpTimeoutSeconds = json.optInt("smtp_timeout_seconds", 20),
            maxEmailsPerDay = json.optInt("max_emails_per_day", 50),
            maxEmailsPerMinute = json.optInt("max_emails_per_minute", 2),
            groqTimeoutSeconds = json.optInt("groq_timeout_seconds", 30),
            adzunaAppId = json.optString("adzuna_app_id", ""),
            adzunaAppKey = json.optString("adzuna_app_key", ""),
            adzunaCountry = json.optString("adzuna_country", AdzunaCountries.ALL),
            jobSearchRemoteOnly = json.optBoolean("job_search_remote_only", true),
            jobSearchExcludeExplicitEnglish = json.optBoolean(
                "job_search_exclude_english",
                true,
            ),
            jobSearchSchedulerEnabled = json.optBoolean(
                "job_search_scheduler_enabled",
                false,
            ),
        )
    }

    private fun encrypt(value: ByteArray): ByteArray = masterKeyCipher.encrypt(value)

    private fun decrypt(value: ByteArray): ByteArray = masterKeyCipher.decrypt(value)

    companion object {
        private const val TAG = "SecureBackendConfig"
        private const val PREFERENCES_NAME = "local_backend_config"
        private const val KEY_CONFIG = "encrypted_environment"
        private const val KEY_ALIAS = "local-backend-config-key"
    }
}
