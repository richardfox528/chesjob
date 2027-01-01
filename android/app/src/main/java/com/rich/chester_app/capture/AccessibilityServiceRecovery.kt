package com.rich.chester_app.capture

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.rich.chester_app.data.AppPreferences

/**
 * Persists the user's capture-service authorization and detects when Android
 * has disabled the accessibility service after an app update or force stop.
 * Android does not allow apps to re-enable accessibility services silently,
 * except when WRITE_SECURE_SETTINGS was explicitly granted (for example via
 * adb in a debug build). Otherwise, recovery routes the user to system
 * accessibility settings once per updated build.
 */
object AccessibilityServiceRecovery {
    fun isServiceEnabled(context: Context): Boolean {
        val expected = expectedComponent(context)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        if (matchesExpected(enabledServices.split(':'), expected)) return true
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        return manager?.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
        )?.any { info ->
            val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
            serviceInfo.packageName == expected.packageName &&
                (serviceInfo.name == expected.className ||
                    serviceInfo.name == expected.shortClassName)
        } == true
    }

    fun canRestoreProgrammatically(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS,
        ) == PackageManager.PERMISSION_GRANTED

    fun restoreProgrammatically(context: Context): Boolean {
        if (!canRestoreProgrammatically(context)) return false
        val expected = expectedComponent(context)
        val current = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        val entries = current.split(':')
            .filter { it.isNotBlank() }
            .toMutableList()
        if (!matchesExpected(entries, expected)) {
            entries.add(expected.flattenToString())
        }
        return runCatching {
            Settings.Secure.putString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                entries.joinToString(":"),
            )
            Settings.Secure.putInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                1,
            )
        }.isSuccess && isServiceEnabled(context)
    }

    fun onServiceConnected(context: Context, preferences: AppPreferences) {
        preferences.accessibilityServiceAuthorized = true
        preferences.lastAccessibilityRecoveryBuild = packageUpdateStamp(context)
    }

    fun shouldAutoRecover(context: Context, preferences: AppPreferences): Boolean {
        if (!preferences.captureEnabled || !preferences.accessibilityServiceAuthorized) {
            return false
        }
        if (isServiceEnabled(context)) return false
        val currentBuild = packageUpdateStamp(context)
        return currentBuild != 0L && preferences.lastAccessibilityRecoveryBuild != currentBuild
    }

    fun markRecoveryAttempted(context: Context, preferences: AppPreferences) {
        preferences.lastAccessibilityRecoveryBuild = packageUpdateStamp(context)
    }

    fun packageUpdateStamp(context: Context): Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)

    private fun expectedComponent(context: Context): ComponentName = ComponentName(
        context,
        PostCaptureAccessibilityService::class.java,
    )

    private fun matchesExpected(entries: List<String>, expected: ComponentName): Boolean {
        val expectedNames = setOf(
            expected.flattenToString(),
            expected.flattenToShortString(),
        )
        return entries.any { name ->
            expectedNames.any { it.equals(name, ignoreCase = true) }
        }
    }
}
