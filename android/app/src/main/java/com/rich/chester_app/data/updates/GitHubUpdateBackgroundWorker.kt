package com.rich.chester_app.data.updates

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rich.chester_app.BuildConfig
import com.rich.chester_app.MainActivity
import com.rich.chester_app.R
import com.rich.chester_app.data.AppPreferences
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

internal class GitHubUpdateBackgroundWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        if (!AppPreferences(applicationContext).automaticGithubUpdateChecks) {
            return Result.success()
        }
        return try {
            val result = GitHubReleaseUpdateRepository(applicationContext)
                .checkForUpdate(
                    installedVersion = BuildConfig.VERSION_NAME,
                    supportedAbis = Build.SUPPORTED_ABIS.toList(),
                )
            if (result is GitHubUpdateCheck.Available) {
                notifyAboutUpdate(result.apk)
            }
            Result.success()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.w(TAG, "Background GitHub update check failed; WorkManager will retry.", exception)
            Result.retry()
        }
    }

    private fun notifyAboutUpdate(apk: GitHubUpdateApk) {
        val preferences = AppPreferences(applicationContext)
        if (!preferences.automaticGithubUpdateChecks) return
        if (preferences.lastNotifiedGithubUpdateVersion == apk.version) return

        val notifications = NotificationManagerCompat.from(applicationContext)
        if (!notifications.areNotificationsEnabled()) {
            Log.i(TAG, "Update is available, but app notifications are disabled.")
            return
        }

        val localizedContext = getLocalizedContext()
        val nativeManager = applicationContext.getSystemService(NotificationManager::class.java)
        nativeManager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                localizedContext.getString(R.string.settings_updates_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )

        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            applicationContext,
            CONTENT_REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_capture_notification)
            .setContentTitle(localizedContext.getString(R.string.settings_updates_notification_title))
            .setContentText(
                localizedContext.getString(
                    R.string.settings_updates_notification_body,
                    apk.version,
                    apk.abi,
                ),
            )
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            notifications.notify(NOTIFICATION_ID, notification)
            preferences.lastNotifiedGithubUpdateVersion = apk.version
        } catch (exception: SecurityException) {
            Log.w(TAG, "Android rejected the app update notification.", exception)
        }
    }

    private fun getLocalizedContext(): Context =
        ContextCompat.getContextForLanguage(applicationContext)

    companion object {
        private const val TAG = "GitHubUpdateWorker"
        private const val CHANNEL_ID = "github_app_updates"
        private const val NOTIFICATION_ID = 1005
        private const val CONTENT_REQUEST_CODE = 1020
    }
}

internal object GitHubUpdateScheduler {
    private const val PERIODIC_WORK_NAME = "github_release_update_check"
    private const val CHECK_INTERVAL_HOURS = 24L

    fun ensureScheduled(context: Context) {
        val appContext = context.applicationContext
        if (!AppPreferences(appContext).automaticGithubUpdateChecks) {
            WorkManager.getInstance(appContext).cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<GitHubUpdateBackgroundWorker>(
            CHECK_INTERVAL_HOURS,
            TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(appContext)
            .enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
    }

    fun setAutomaticChecksEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        AppPreferences(appContext).automaticGithubUpdateChecks = enabled
        if (enabled) ensureScheduled(appContext)
        else WorkManager.getInstance(appContext).cancelUniqueWork(PERIODIC_WORK_NAME)
    }
}
