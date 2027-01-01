package com.rich.chester_app.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import java.util.Locale

class AppPreferences(context: Context) {
    private val preferences = context.getSharedPreferences(
        "job_assistant_settings",
        Context.MODE_PRIVATE,
    )

    var captureEnabled: Boolean
        get() = preferences.getBoolean(KEY_CAPTURE_ENABLED, false)
        set(value) {
            preferences.edit { putBoolean(KEY_CAPTURE_ENABLED, value) }
        }

    var accessibilityServiceAuthorized: Boolean
        get() = preferences.getBoolean(KEY_ACCESSIBILITY_SERVICE_AUTHORIZED, false)
        set(value) {
            preferences.edit { putBoolean(KEY_ACCESSIBILITY_SERVICE_AUTHORIZED, value) }
        }

    var lastAccessibilityRecoveryBuild: Long
        get() = preferences.getLong(KEY_LAST_ACCESSIBILITY_RECOVERY_BUILD, 0L)
        set(value) {
            preferences.edit { putLong(KEY_LAST_ACCESSIBILITY_RECOVERY_BUILD, value) }
        }

    var captureFabXFraction: Float
        get() = preferences.getFloat(KEY_CAPTURE_FAB_X_FRACTION, DEFAULT_CAPTURE_FAB_X)
            .coerceIn(0f, 1f)
        set(value) {
            preferences.edit {
                putFloat(KEY_CAPTURE_FAB_X_FRACTION, value.coerceIn(0f, 1f))
            }
        }

    var captureFabYFraction: Float
        get() = preferences.getFloat(KEY_CAPTURE_FAB_Y_FRACTION, DEFAULT_CAPTURE_FAB_Y)
            .coerceIn(0f, 1f)
        set(value) {
            preferences.edit {
                putFloat(KEY_CAPTURE_FAB_Y_FRACTION, value.coerceIn(0f, 1f))
            }
        }

    var darkMode: Boolean
        get() = preferences.getBoolean(KEY_DARK_MODE, false)
        set(value) {
            preferences.edit { putBoolean(KEY_DARK_MODE, value) }
            AppCompatDelegate.setDefaultNightMode(
                if (value) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO,
            )
        }

    var language: String
        get() = preferences.getString(
            KEY_LANGUAGE,
            Locale.getDefault().language.takeIf { it == "en" } ?: "es",
        ) ?: "es"
        set(value) {
            val languageTag = if (value == "en") "en" else "es"
            preferences.edit { putString(KEY_LANGUAGE, languageTag) }
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(languageTag),
            )
        }

    var lastNotifiedGithubUpdateVersion: String?
        get() = preferences.getString(KEY_LAST_NOTIFIED_GITHUB_UPDATE_VERSION, null)
        set(value) {
            preferences.edit {
                if (value == null) remove(KEY_LAST_NOTIFIED_GITHUB_UPDATE_VERSION)
                else putString(KEY_LAST_NOTIFIED_GITHUB_UPDATE_VERSION, value)
            }
        }

    var automaticGithubUpdateChecks: Boolean
        get() = preferences.getBoolean(KEY_AUTOMATIC_GITHUB_UPDATE_CHECKS, true)
        set(value) {
            preferences.edit { putBoolean(KEY_AUTOMATIC_GITHUB_UPDATE_CHECKS, value) }
        }

    companion object {
        const val PREFERENCES_NAME = "job_assistant_settings"
        const val KEY_CAPTURE_ENABLED = "capture_enabled"
        private const val KEY_ACCESSIBILITY_SERVICE_AUTHORIZED =
            "accessibility_service_authorized"
        private const val KEY_LAST_ACCESSIBILITY_RECOVERY_BUILD =
            "last_accessibility_recovery_build"
        private const val KEY_CAPTURE_FAB_X_FRACTION = "capture_fab_x_fraction"
        private const val KEY_CAPTURE_FAB_Y_FRACTION = "capture_fab_y_fraction"
        private const val DEFAULT_CAPTURE_FAB_X = 1f
        private const val DEFAULT_CAPTURE_FAB_Y = 0.84f
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_LAST_NOTIFIED_GITHUB_UPDATE_VERSION =
            "last_notified_github_update_version"
        private const val KEY_AUTOMATIC_GITHUB_UPDATE_CHECKS =
            "automatic_github_update_checks"
    }
}
