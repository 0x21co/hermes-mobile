package com.m57.hermescontrol.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.m57.hermescontrol.data.model.BotIcon
import kotlin.math.roundToInt

private const val MATTE_ICON_PIXELS = 320

internal data class BotIconEyes(
    val leftEyeX: Int,
    val rightEyeX: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

// Pixel bounds in the built-in 320px matte artwork, including the antialiased edge.
private val matteEyes =
    mapOf(
        BotIcon.MATTE_COBALT_SHIELD to BotIconEyes(127, 176, 137, 17, 26),
        BotIcon.MATTE_CORAL_CAPSULE to BotIconEyes(132, 175, 147, 15, 23),
        BotIcon.MATTE_LIME_ARCH to BotIconEyes(130, 175, 130, 16, 24),
        BotIcon.MATTE_AMBER_DIAMOND to BotIconEyes(130, 176, 144, 17, 25),
        BotIcon.MATTE_VIOLET_CUBE to BotIconEyes(110, 150, 169, 16, 24),
        BotIcon.MATTE_TEAL_WAVE to BotIconEyes(127, 176, 148, 17, 25),
    )

internal fun BotIcon.hasBlinkingEyes(): Boolean = this in matteEyes

internal fun BotIcon.blinkEyes(): BotIconEyes? = matteEyes[this]

internal fun DrawScope.drawBotIconBlink(
    bitmap: ImageBitmap,
    eyes: BotIconEyes,
    closure: Float,
) {
    if (bitmap.width != MATTE_ICON_PIXELS || bitmap.height != MATTE_ICON_PIXELS) return
    val lidHeight = (eyes.height * 0.42f * closure.coerceIn(0f, 1f)).roundToInt()
    if (lidHeight == 0) return

    // Extend the texture immediately above and below each eye over the pupil.
    // A small exposed stripe through the center reads as a closed eye.
    val stripHeight = eyes.height / 4
    val bottom = eyes.top + eyes.height
    val stripSize = IntSize(eyes.width, stripHeight)
    val lidSize = IntSize(eyes.width, lidHeight)
    scale(size.width / bitmap.width, size.height / bitmap.height, pivot = Offset.Zero) {
        fun drawLids(x: Int) {
            drawImage(bitmap, IntOffset(x, eyes.top - stripHeight), stripSize, IntOffset(x, eyes.top), lidSize)
            drawImage(bitmap, IntOffset(x, bottom), stripSize, IntOffset(x, bottom - lidHeight), lidSize)
        }
        drawLids(eyes.leftEyeX)
        drawLids(eyes.rightEyeX)
    }
}
