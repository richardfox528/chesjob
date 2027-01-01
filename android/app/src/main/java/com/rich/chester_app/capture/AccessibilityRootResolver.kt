package com.rich.chester_app.capture

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Resolves the accessibility root of the app being filled even while an
 * accessibility overlay, dialog, or the soft keyboard holds another window.
 */
internal fun AccessibilityService.findRootForPackage(
    packageName: String,
): AccessibilityNodeInfo? {
    if (packageName.isBlank()) return null
    val active = rootInActiveWindow
    if (active != null && active.packageName?.toString() == packageName) return active
    val interactiveWindows = runCatching { windows }.getOrNull().orEmpty()
    for (window in interactiveWindows.asReversed()) {
        val root = runCatching { window.root }.getOrNull() ?: continue
        if (root.packageName?.toString() == packageName) return root
    }
    return null
}

internal fun AccessibilityService.findForegroundAppRoot(
    excludingPackage: String,
): AccessibilityNodeInfo? {
    val interactiveWindows = runCatching { windows }.getOrNull().orEmpty()
    val appWindows = interactiveWindows.asReversed()
        .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
    val orderedWindows = appWindows.filter { it.isActive } + appWindows
    for (window in orderedWindows) {
        val root = runCatching { window.root }.getOrNull() ?: continue
        val packageName = root.packageName?.toString().orEmpty()
        if (packageName.isNotBlank() && packageName != excludingPackage) return root
    }
    val active = rootInActiveWindow
    val activePackage = active?.packageName?.toString().orEmpty()
    if (active != null && activePackage.isNotBlank() && activePackage != excludingPackage) {
        return active
    }
    return null
}
