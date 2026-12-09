package com.m57.hermescontrol.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.model.BotIcon

@StringRes
internal fun botIconLabel(icon: BotIcon): Int =
    when (icon) {
        BotIcon.PAPER_FOLD -> R.string.bots_icon_paper_fold
        BotIcon.ORANGE_SPIRAL -> R.string.bots_icon_orange_spiral
        BotIcon.EMERALD_RIBBON -> R.string.bots_icon_emerald_ribbon
        BotIcon.YELLOW_STAR -> R.string.bots_icon_yellow_star
        BotIcon.BLUE_WAVE -> R.string.bots_icon_blue_wave
        BotIcon.ULTRAVIOLET_GEM -> R.string.bots_icon_ultraviolet_gem
    }

@Composable
internal fun MobileBotIcon(
    icon: BotIcon,
    modifier: Modifier,
    size: Dp,
    contentDescription: String? = null,
) {
    val resource =
        when (icon) {
            BotIcon.PAPER_FOLD -> R.drawable.bot_icon_paper_fold
            BotIcon.ORANGE_SPIRAL -> R.drawable.bot_icon_orange_spiral
            BotIcon.EMERALD_RIBBON -> R.drawable.bot_icon_emerald_ribbon
            BotIcon.YELLOW_STAR -> R.drawable.bot_icon_yellow_star
            BotIcon.BLUE_WAVE -> R.drawable.bot_icon_blue_wave
            BotIcon.ULTRAVIOLET_GEM -> R.drawable.bot_icon_ultraviolet_gem
        }
    Image(
        painter = painterResource(resource),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
    )
}

@Composable
internal fun HoodieBotLogo(
    modifier: Modifier = Modifier,
    size: Dp,
    contentDescription: String,
) {
    Image(
        painter = painterResource(R.mipmap.ic_launcher_foreground),
        contentDescription = contentDescription,
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .graphicsLayer {
                    scaleX = 1.28f
                    scaleY = 1.28f
                },
    )
}
