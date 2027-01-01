package com.rich.chester_app.capture

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.rich.chester_app.data.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccessibilityServiceRecoveryTest {
    @Test
    fun persistsServiceAuthorizationAndChecksEnabledServiceState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = AppPreferences(context)
        preferences.captureEnabled = false
        preferences.accessibilityServiceAuthorized = false
        preferences.lastAccessibilityRecoveryBuild = 0L

        assertFalse(AccessibilityServiceRecovery.shouldAutoRecover(context, preferences))
        AccessibilityServiceRecovery.onServiceConnected(context, preferences)
        assertTrue(preferences.accessibilityServiceAuthorized)
        assertEquals(
            AccessibilityServiceRecovery.packageUpdateStamp(context),
            preferences.lastAccessibilityRecoveryBuild,
        )

        val component = ComponentName(
            context,
            PostCaptureAccessibilityService::class.java,
        ).flattenToString()
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            component,
        )
        assertTrue(AccessibilityServiceRecovery.isServiceEnabled(context))

        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "",
        )
        assertFalse(AccessibilityServiceRecovery.isServiceEnabled(context))
    }

    @Test
    fun restoresServiceProgrammaticallyOnlyWithSecureSettingsPermission() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val application = context as Application
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "",
        )
        Settings.Secure.putInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0,
        )
        assertFalse(AccessibilityServiceRecovery.canRestoreProgrammatically(context))
        assertFalse(AccessibilityServiceRecovery.restoreProgrammatically(context))
        assertFalse(AccessibilityServiceRecovery.isServiceEnabled(context))

        shadowOf(application).grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        assertTrue(AccessibilityServiceRecovery.canRestoreProgrammatically(context))
        assertTrue(AccessibilityServiceRecovery.restoreProgrammatically(context))
        assertTrue(AccessibilityServiceRecovery.isServiceEnabled(context))
        assertEquals(
            1,
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
            ),
        )
    }
}
