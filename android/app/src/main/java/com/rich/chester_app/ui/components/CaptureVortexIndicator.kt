package com.rich.chester_app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rich.chester_app.R
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun CaptureVortexIndicator(
    modifier: Modifier = Modifier,
    imagePost: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "capture_vortex")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "capture_vortex_phase",
    )
    val textMeasurer = rememberTextMeasurer()
    val primary = MaterialTheme.colorScheme.primary
    val glyphs = listOf("Aa", "@", "CV", "#", "≡")

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(modifier = Modifier.size(width = 180.dp, height = 126.dp)) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val maxRadius = size.minDimension * 0.44f
                for (ring in 0 until 4) {
                    val radius = maxRadius * (1f - ring * 0.18f)
                    drawArc(
                        color = primary.copy(alpha = 0.9f - ring * 0.14f),
                        startAngle = phase * 360f + ring * 82f,
                        sweepAngle = 175f - ring * 20f,
                        useCenter = false,
                        topLeft = Offset(centerX - radius, centerY - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(
                            width = (3.2f - ring * 0.35f).dp.toPx(),
                            cap = StrokeCap.Round,
                        ),
                    )
                }
                glyphs.forEachIndexed { index, glyph ->
                    val progress = (phase + index * 0.2f) % 1f
                    val angle = Math.toRadians((phase * 520f + index * 73f).toDouble())
                    val radius = maxRadius * (1.05f - progress * 0.86f)
                    val x = centerX + (cos(angle) * radius).toFloat()
                    val y = centerY + (sin(angle) * radius * 0.72f).toFloat()
                    val glyphLayout = textMeasurer.measure(
                        text = glyph,
                        style = TextStyle(
                            color = primary.copy(
                                alpha = (0.65f + progress * 0.35f).coerceIn(0f, 1f),
                            ),
                            fontSize = (13f + progress * 5f).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    drawText(
                        textLayoutResult = glyphLayout,
                        topLeft = Offset(
                            x - glyphLayout.size.width / 2f,
                            y - glyphLayout.size.height / 2f,
                        ),
                    )
                }
            }
            Text(
                text = stringResource(
                    if (imagePost) {
                        R.string.capture_vortex_reading_image
                    } else {
                        R.string.capture_vortex_extracting
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
