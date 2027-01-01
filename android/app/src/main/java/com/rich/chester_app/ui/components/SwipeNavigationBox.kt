package com.rich.chester_app.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
internal fun SwipeNavigationBox(
    onSwipeLeft: (() -> Unit)?,
    onSwipeRight: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val thresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
    val currentSwipeLeft by rememberUpdatedState(onSwipeLeft)
    val currentSwipeRight by rememberUpdatedState(onSwipeRight)

    Box(
        modifier = modifier.pointerInput(thresholdPx) {
            var totalDrag = 0f
            detectHorizontalDragGestures(
                onDragStart = { totalDrag = 0f },
                onDragCancel = { totalDrag = 0f },
                onDragEnd = {
                    if (totalDrag <= -thresholdPx) {
                        currentSwipeLeft?.invoke()
                    } else if (totalDrag >= thresholdPx) {
                        currentSwipeRight?.invoke()
                    }
                    totalDrag = 0f
                },
                onHorizontalDrag = { change, dragAmount ->
                    totalDrag += dragAmount
                    change.consume()
                },
            )
        },
    ) {
        content()
    }
}
