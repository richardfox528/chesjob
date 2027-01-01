package com.rich.chester_app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Default minimum available width before action buttons are placed side by side. */
internal val ACTION_ROW_BREAKPOINT: Dp = 360.dp

@Composable
internal fun AdaptiveActionRow(
    actions: List<@Composable (Modifier) -> Unit>,
    modifier: Modifier = Modifier,
    breakpoint: Dp? = null,
    spacing: Dp = 8.dp,
) {
    val effectiveBreakpoint = breakpoint ?: when {
        actions.size <= 2 -> 260.dp
        actions.size <= 3 -> 360.dp
        else -> ACTION_ROW_BREAKPOINT
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (maxWidth < effectiveBreakpoint) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                actions.forEach { action ->
                    action(Modifier.fillMaxWidth())
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions.forEach { action ->
                    Box(Modifier.weight(1f)) {
                        action(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
internal fun WrappingChipRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(4.dp),
    content: @Composable FlowRowScope.() -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = horizontalArrangement,
        verticalArrangement = verticalArrangement,
        content = content,
    )
}
