package com.m57.hermescontrol.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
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
        BotIcon.SCULPTED_PAPER_FOLD -> R.string.bots_icon_sculpted_paper_fold
        BotIcon.SCULPTED_ORANGE_SPIRAL -> R.string.bots_icon_sculpted_orange_spiral
        BotIcon.SCULPTED_EMERALD_RIBBON -> R.string.bots_icon_sculpted_emerald_ribbon
        BotIcon.SCULPTED_YELLOW_STAR -> R.string.bots_icon_sculpted_yellow_star
        BotIcon.SCULPTED_BLUE_WAVE -> R.string.bots_icon_sculpted_blue_wave
        BotIcon.SCULPTED_ULTRAVIOLET_GEM -> R.string.bots_icon_sculpted_ultraviolet_gem
        BotIcon.MATTE_COBALT_SHIELD -> R.string.bots_icon_matte_cobalt_shield
        BotIcon.MATTE_CORAL_CAPSULE -> R.string.bots_icon_matte_coral_capsule
        BotIcon.MATTE_LIME_ARCH -> R.string.bots_icon_matte_lime_arch
        BotIcon.MATTE_AMBER_DIAMOND -> R.string.bots_icon_matte_amber_diamond
        BotIcon.MATTE_VIOLET_CUBE -> R.string.bots_icon_matte_violet_cube
        BotIcon.MATTE_TEAL_WAVE -> R.string.bots_icon_matte_teal_wave
    }

@Composable
internal fun MobileBotIcon(
    icon: BotIcon,
    modifier: Modifier,
    size: Dp,
    contentDescription: String? = null,
    eyeClosure: (() -> Float)? = null,
) {
    val resource =
        when (icon) {
            BotIcon.PAPER_FOLD -> R.drawable.bot_icon_paper_fold
            BotIcon.ORANGE_SPIRAL -> R.drawable.bot_icon_orange_spiral
            BotIcon.EMERALD_RIBBON -> R.drawable.bot_icon_emerald_ribbon
            BotIcon.YELLOW_STAR -> R.drawable.bot_icon_yellow_star
            BotIcon.BLUE_WAVE -> R.drawable.bot_icon_blue_wave
            BotIcon.ULTRAVIOLET_GEM -> R.drawable.bot_icon_ultraviolet_gem
            BotIcon.SCULPTED_PAPER_FOLD -> R.drawable.bot_icon_sculpted_paper_fold
            BotIcon.SCULPTED_ORANGE_SPIRAL -> R.drawable.bot_icon_sculpted_orange_spiral
            BotIcon.SCULPTED_EMERALD_RIBBON -> R.drawable.bot_icon_sculpted_emerald_ribbon
            BotIcon.SCULPTED_YELLOW_STAR -> R.drawable.bot_icon_sculpted_yellow_star
            BotIcon.SCULPTED_BLUE_WAVE -> R.drawable.bot_icon_sculpted_blue_wave
            BotIcon.SCULPTED_ULTRAVIOLET_GEM -> R.drawable.bot_icon_sculpted_ultraviolet_gem
            BotIcon.MATTE_COBALT_SHIELD -> R.drawable.bot_icon_matte_paper_fold
            BotIcon.MATTE_CORAL_CAPSULE -> R.drawable.bot_icon_matte_orange_spiral
            BotIcon.MATTE_LIME_ARCH -> R.drawable.bot_icon_matte_emerald_ribbon
            BotIcon.MATTE_AMBER_DIAMOND -> R.drawable.bot_icon_matte_yellow_star
            BotIcon.MATTE_VIOLET_CUBE -> R.drawable.bot_icon_matte_ultraviolet_gem
            BotIcon.MATTE_TEAL_WAVE -> R.drawable.bot_icon_matte_blue_wave
        }
    val eyes = icon.blinkEyes()
    if (eyeClosure != null && eyes != null) {
        val bitmap = ImageBitmap.imageResource(resource)
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier =
                modifier.size(size).drawWithContent {
                    drawContent()
                    drawBotIconBlink(bitmap, eyes, eyeClosure())
                },
        )
    } else {
        Image(
            painter = painterResource(resource),
            contentDescription = contentDescription,
            modifier = modifier.size(size),
        )
    }
}

@Composable
internal fun HoodieBotLogo(
    modifier: Modifier = Modifier,
    size: Dp,
    contentDescription: String,
) {
    Image(
        painter = painterResource(R.drawable.hoodie_bot_logo),
        contentDescription = contentDescription,
        modifier =
            modifier
                .size(size)
                .clip(CircleShape),
    )
}
