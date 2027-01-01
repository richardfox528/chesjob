package com.rich.chester_app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.os.LocaleListCompat
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.rich.chester_app.data.AppPreferences
import com.rich.chester_app.data.CapturedPost
import com.rich.chester_app.data.updates.GitHubUpdateScheduler
import com.rich.chester_app.ui.JobAssistantApp

class MainActivity : AppCompatActivity() {
    private var incomingCapture by mutableStateOf<CapturedPost?>(null)
    private var screenCaptureRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        GitHubUpdateScheduler.ensureScheduled(this)
        val preferences = AppPreferences(this)
        AppCompatDelegate.setDefaultNightMode(
            if (preferences.darkMode) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO,
        )
        AppCompatDelegate.setApplicationLocales(
            LocaleListCompat.forLanguageTags(preferences.language),
        )
        incomingCapture = captureFromIntent(intent)
        consumeScreenCaptureRequest(intent)
        setContent {
            JobAssistantApp(
                incomingCapture = incomingCapture,
                onCaptureConsumed = { incomingCapture = null },
                screenCaptureRequest = screenCaptureRequest,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingCapture = captureFromIntent(intent)
        consumeScreenCaptureRequest(intent)
    }

    private fun consumeScreenCaptureRequest(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_SCREEN_CAPTURE, false) != true) return
        screenCaptureRequest += 1
        intent.removeExtra(EXTRA_REQUEST_SCREEN_CAPTURE)
    }

    private fun captureFromIntent(intent: Intent?): CapturedPost? {
        val shareIntent = intent?.takeIf { it.action == Intent.ACTION_SEND }
        val sharedText = shareIntent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val sharedImage = shareIntent
            ?.takeIf { it.type?.startsWith("image/") == true }
            ?.let { sharedImageIntent ->
                IntentCompat.getParcelableExtra(
                    sharedImageIntent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java,
                ) ?: sharedImageIntent.clipData
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.uri
            }
        val capturedText = intent?.getStringExtra(EXTRA_CAPTURED_TEXT)
            ?.takeIf(String::isNotBlank)
            ?: sharedText
        if (capturedText.isNullOrBlank() && sharedImage == null) return null
        val sourceApp = intent?.getStringExtra(EXTRA_SOURCE_APP)
            ?: when {
                sharedImage != null -> "shared-image"
                sharedText != null -> "shared-text"
                else -> "unknown"
            }
        return CapturedPost(
            text = capturedText.orEmpty(),
            sourceApp = sourceApp,
            imageUri = sharedImage,
        )
    }

    companion object {
        const val EXTRA_CAPTURED_TEXT = "captured_visible_text"
        const val EXTRA_SOURCE_APP = "captured_source_app"
        const val EXTRA_REQUEST_SCREEN_CAPTURE = "request_screen_capture"
    }
}
