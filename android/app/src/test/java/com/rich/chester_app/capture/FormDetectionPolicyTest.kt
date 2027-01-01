package com.rich.chester_app.capture

import android.view.accessibility.AccessibilityEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormDetectionPolicyTest {
    @Test
    fun scansOnWindowStateChanges() {
        assertTrue(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                0,
            ),
        )
    }

    @Test
    fun scansOnStructuralContentChanges() {
        assertTrue(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                0,
            ),
        )
        assertTrue(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE,
            ),
        )
        assertTrue(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE or
                    AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT,
            ),
        )
        assertTrue(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED,
            ),
        )
        assertTrue(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED,
            ),
        )
    }

    @Test
    fun ignoresTextOnlyAndNonWindowEvents() {
        assertFalse(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT,
            ),
        )
        assertFalse(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION,
            ),
        )
        assertFalse(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_TITLE,
            ),
        )
        assertFalse(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT or
                    AccessibilityEvent.CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION or
                    AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_TITLE,
            ),
        )
        assertFalse(
            FormDetectionPolicy.shouldScanForEvent(
                AccessibilityEvent.TYPE_VIEW_CLICKED,
                0,
            ),
        )
    }
}
