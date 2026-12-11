package com.m57.hermescontrol.ui.grok

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.ui.common.BotAvatar
import com.m57.hermescontrol.ui.common.hasBlinkingEyes
import kotlin.random.Random

private const val IDLE_CYCLE_MS = 14_000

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
) {
    val tiltSpec =
        remember(botId) {
            val angle = if (botId.hashCode() and 1 == 0) 5f else -5f
            infiniteRepeatable(
                animation =
                    keyframes {
                        durationMillis = IDLE_CYCLE_MS
                        0f at 2400 using FastOutSlowInEasing
                        angle at 2720 using FastOutSlowInEasing
                        0f at 3160
                        0f at 9400 using FastOutSlowInEasing
                        -angle at 9720 using FastOutSlowInEasing
                        0f at 10_160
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
                                0f at 5700
                                1f at 5770
                                1f at 5820
                                0f at 5930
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
        modifier = if (tilt == null) Modifier else Modifier.graphicsLayer { rotationZ = tilt.value },
        size = 80.dp,
        showPresence = false,
        mobileIcon = mobileIcon,
        eyeClosure = blink?.let { { it.value } },
    )
}

private fun idleStartOffset(botId: String): StartOffset = StartOffset(Random(botId.hashCode()).nextInt(7000))
