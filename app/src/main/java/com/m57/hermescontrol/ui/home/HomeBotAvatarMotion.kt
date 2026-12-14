package com.m57.hermescontrol.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.m57.hermescontrol.data.local.AuthManager
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.ProfileInfo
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
    profile: ProfileInfo,
    avatar: BotAvatarMeta?,
    mobileIcon: BotIcon?,
    motion: InfiniteTransition?,
) {
    val botId = profile.name
    val isDefaultBot = profile.is_default == true || botId.equals(AuthManager.DEFAULT_PROFILE_ID, ignoreCase = true)
    val rowMotion = motion.takeUnless { isDefaultBot }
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
    val tilt =
        rowMotion?.animateFloat(
            initialValue = 0f,
            targetValue = 0f,
            animationSpec = tiltSpec,
            label = "bot tilt",
        )
    val blink =
        if (rowMotion != null && mobileIcon?.hasBlinkingEyes() == true) {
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
            rowMotion.animateFloat(initialValue = 0f, targetValue = 0f, animationSpec = blinkSpec, label = "bot blink")
        } else {
            null
        }
    Box(modifier = Modifier.size(88.dp), contentAlignment = Alignment.Center) {
        BotAvatar(
            name = profile.effectiveTitle,
            // The home list always shows round avatars, whatever shape the bot editor stored.
            avatar = avatar?.copy(shape = "circle"),
            modifier = if (tilt == null) Modifier else Modifier.graphicsLayer { rotationZ = tilt.value },
            // Pack icons have transparent padding. Photos and placeholders fill their entire bounds.
            size = 52.dp,
            showPresence = false,
            mobileIcon = mobileIcon,
            eyeClosure = blink?.let { { it.value } },
            animateImage = !isDefaultBot,
            packIconSize = 88.dp,
        )
    }
}

private fun idleStartOffset(botId: String): StartOffset = StartOffset(Random(botId.hashCode()).nextInt(1800))
