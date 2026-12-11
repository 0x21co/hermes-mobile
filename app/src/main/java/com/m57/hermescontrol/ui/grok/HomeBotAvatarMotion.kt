package com.m57.hermescontrol.ui.grok

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.theme.LocalHermesStatusColors
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.hasBlinkingEyes
import kotlin.random.Random

private const val IDLE_CYCLE_MS = 10_000

@Composable
internal fun rememberHomeBotAvatarMotion(): InfiniteTransition? {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return if (lifecycleState == Lifecycle.State.RESUMED && LocalWindowInfo.current.isWindowFocused) {
        rememberInfiniteTransition(label = "home bot avatars")
    } else {
        null
    }
}

@Composable
internal fun HomeBotAvatar(
    botId: String,
    name: String,
    avatar: BotAvatarMeta?,
    mobileIcon: BotIcon?,
    motion: InfiniteTransition?,
    modifier: Modifier = Modifier,
) {
    val tiltSpec =
        remember(botId) {
            val angle = if (botId.hashCode() and 1 == 0) 8f else -8f
            infiniteRepeatable(
                animation =
                    keyframes {
                        durationMillis = IDLE_CYCLE_MS
                        0f at 650 using FastOutSlowInEasing
                        angle at 1000 using FastOutSlowInEasing
                        0f at 1500
                        0f at 5400 using FastOutSlowInEasing
                        -angle at 5750 using FastOutSlowInEasing
                        0f at 6250
                    },
                initialStartOffset = idleStartOffset(botId),
            )
        }
    val tilt = motion?.animateFloat(initialValue = 0f, targetValue = 0f, animationSpec = tiltSpec, label = "bot tilt")
    val blink =
        if (motion != null && mobileIcon?.hasBlinkingEyes() == true) {
            val blinkSpec =
                remember(botId) {
                    infiniteRepeatable(
                        animation =
                            keyframes {
                                durationMillis = IDLE_CYCLE_MS
                                0f at 2600
                                1f at 2680
                                1f at 2760
                                0f at 2860
                            },
                        initialStartOffset = idleStartOffset(botId),
                    )
                }
            motion.animateFloat(initialValue = 0f, targetValue = 0f, animationSpec = blinkSpec, label = "bot blink")
        } else {
            null
        }
    BotAvatar(
        name = name,
        avatar = avatar,
        modifier = if (tilt == null) modifier else modifier.graphicsLayer { rotationZ = tilt.value },
        size = 80.dp,
        showPresence = false,
        mobileIcon = mobileIcon,
        eyeClosure = blink?.let { { it.value } },
    )
}

private fun idleStartOffset(botId: String): StartOffset = StartOffset(Random(botId.hashCode()).nextInt(1800))

@Composable
internal fun rememberHomeBotWorkPulse(
    motion: InfiniteTransition?,
    anyWorking: Boolean,
): State<Float>? =
    if (anyWorking) {
        motion?.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 1_500, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "bot work glow",
        )
    } else {
        null
    }

@Composable
internal fun Modifier.homeBotWorkGlow(
    isWorking: Boolean,
    pulse: State<Float>?,
): Modifier {
    if (!isWorking) return this
    val color = LocalHermesStatusColors.current.success
    return drawWithCache {
        val radius = size.minDimension * 0.65f
        val glow =
            Brush.radialGradient(
                0f to color.copy(alpha = 0.50f),
                0.54f to color.copy(alpha = 0.36f),
                0.77f to color.copy(alpha = 0.18f),
                1f to color.copy(alpha = 0f),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = radius,
            )
        onDrawBehind {
            drawCircle(glow, radius = radius, alpha = pulse?.value ?: 0.8f)
        }
    }
}
