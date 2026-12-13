package com.m57.hermescontrol.ui.home

import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.m57.hermescontrol.theme.HomeHairline
import com.m57.hermescontrol.theme.HomeInk
import com.m57.hermescontrol.theme.HomeMuted
import kotlin.math.abs

private const val DOT_COUNT = 3

@Composable
internal fun rememberHomeBotWorkPhase(
    motion: InfiniteTransition?,
    anyWorking: Boolean,
): State<Float>? =
    if (anyWorking) {
        motion?.animateFloat(
            initialValue = 0f,
            targetValue = DOT_COUNT.toFloat(),
            animationSpec = infiniteRepeatable(tween(durationMillis = 1_350, easing = LinearEasing)),
            label = "bot work dots",
        )
    } else {
        null
    }

@Composable
internal fun HomeBotWorkDots(phase: State<Float>?) {
    Canvas(Modifier.size(width = 20.dp, height = 6.dp)) {
        val radius = 2.dp.toPx()
        val step = (size.width - radius * 2f) / (DOT_COUNT - 1)
        val position = phase?.value ?: 0.5f
        repeat(DOT_COUNT) { index ->
            // The brightness peak moves left to right, then wraps back to the first dot.
            val offset = (position - index + DOT_COUNT + 1f) % DOT_COUNT
            val brightness = (1f - abs(offset - 1f)).coerceAtLeast(0f)
            val color =
                if (brightness <= 0.5f) {
                    lerp(HomeHairline, HomeMuted, brightness * 2f)
                } else {
                    lerp(HomeMuted, HomeInk, (brightness - 0.5f) * 2f)
                }
            drawCircle(color, radius, center = Offset(radius + index * step, center.y))
        }
    }
}
