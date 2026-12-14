package com.m57.hermescontrol.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Color picked in the bot profile; the user's own chat bubbles use it as their background. Null = theme default. */
val LocalBotBubbleColor = compositionLocalOf<Color?> { null }

/** The bot shell theme. [userBubbleColor] is the color picked in the bot profile, if any. */
@Composable
fun HomeBotTheme(
    canvas: Color = HomeCanvas,
    userBubbleColor: Color? = null,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.homeBot(canvas),
        shapes = MaterialTheme.shapes.homeBot(),
    ) {
        CompositionLocalProvider(LocalBotBubbleColor provides userBubbleColor, content = content)
    }
}

/** Menus and pickers on the bot shell: large rounded corners instead of the 4 dp default. */
fun Shapes.homeBot(): Shapes = copy(extraSmall = RoundedCornerShape(HomeMenuCorner))

private val HomeMenuCorner = 24.dp

/** Dark home palette. Light mode keeps the resolved light colors. */
fun ColorScheme.homeBot(canvas: Color = HomeCanvas): ColorScheme {
    if (background.luminance() >= 0.5f) return this
    return copy(
        background = canvas,
        surface = canvas,
        surfaceDim = canvas,
        surfaceBright = HomeChip,
        surfaceContainerLowest = canvas,
        surfaceContainerLow = canvas,
        surfaceContainer = HomeField,
        surfaceContainerHigh = HomeBubble,
        surfaceContainerHighest = HomeBubble,
        surfaceVariant = HomeChip,
        onBackground = HomeInk,
        onSurface = HomeInk,
        onSurfaceVariant = HomeMuted,
        outline = HomeHairline,
        outlineVariant = HomeHairline,
        primary = HomeInk,
        onPrimary = HomeCanvas,
        primaryContainer = HomeBubble,
        onPrimaryContainer = HomeInk,
        secondary = HomeMuted,
        onSecondary = HomeCanvas,
        inverseSurface = HomeInk,
        inverseOnSurface = HomeCanvas,
    )
}
