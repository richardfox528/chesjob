package com.rich.chester_app.capture

import android.view.accessibility.AccessibilityEvent

/**
 * Decides which accessibility events are worth a full form-tree scan.
 * Text, description, and pane-title updates are emitted continuously by
 * typing, animations, and WebView content; scanning for all of them floods
 * the inspected app and the accessibility service with synchronous IPC work.
 */
internal object FormDetectionPolicy {
    private const val IGNORED_CONTENT_CHANGE_TYPES =
        AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT or
            AccessibilityEvent.CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION or
            AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_TITLE

    fun shouldScanForEvent(eventType: Int, contentChangeTypes: Int): Boolean = when (eventType) {
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> true
        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->
            contentChangeTypes == 0 ||
                (contentChangeTypes and IGNORED_CONTENT_CHANGE_TYPES.inv()) != 0
        else -> false
    }
}
