package com.m57.hermescontrol.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.decode.BitmapFactoryDecoder
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.data.model.BotIcon
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.theme.StatusGreen
import com.m57.hermescontrol.theme.parseHexColor
import com.m57.hermescontrol.ui.pet.create.decodeDataUriBitmap

/**
 * Reusable Material3 avatar component for Bot Mode agents.
 *
 * Renders geometric shapes (circle, square, rounded, hexagon), custom hex colors,
 * Material symbol icons, external image URLs via Coil, or initials fallback, with
 * an optional active presence dot.
 */
@Composable
fun BotAvatar(
    name: String,
    avatar: BotAvatarMeta?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    isActive: Boolean = false,
    showPresence: Boolean = true,
    mobileIcon: BotIcon? = null,
    mobileIconDescription: String? = null,
    eyeClosure: (() -> Float)? = null,
    animateImage: Boolean = true,
    packIconSize: Dp = size,
    contentDescription: String? = name,
) {
    val fallbackColor = MaterialTheme.colorScheme.primaryContainer
    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    val bgColor =
        remember(avatar?.color, fallbackColor) {
            parseHexColor(avatar?.color, fallbackColor)
        }

    val iconVector = remember(avatar?.icon) { resolveAvatarIcon(avatar?.icon) }
    val imageUrl = avatar?.image_url?.takeIf { it.isNotBlank() }
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }
    val showImage = imageUrl != null && !imageFailed
    val displaySize = if (mobileIcon != null && !showImage) packIconSize else size
    val shape = remember(avatar?.shape, displaySize) { resolveAvatarShape(avatar?.shape, displaySize) }

    Box(
        modifier =
            modifier
                .size(displaySize)
                .testTag("bot_avatar_$name"),
        contentAlignment = Alignment.Center,
    ) {
        if (mobileIcon != null && !showImage) {
            MobileBotIcon(
                icon = mobileIcon,
                modifier = Modifier.clip(shape),
                size = displaySize,
                contentDescription = mobileIconDescription,
                eyeClosure = eyeClosure,
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(bgColor),
                contentAlignment = Alignment.Center,
            ) {
                // Gateway-stored avatars arrive as data URLs (#2040); decode them inline.
                val inlineBitmap =
                    remember(imageUrl) {
                        if (imageUrl != null && imageUrl.startsWith("data:")) decodeDataUriBitmap(imageUrl) else null
                    }
                if (showImage && inlineBitmap != null) {
                    Image(
                        bitmap = inlineBitmap,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (showImage) {
                    AsyncImage(
                        model =
                            ImageRequest
                                .Builder(LocalContext.current)
                                .data(imageUrl)
                                .crossfade(animateImage)
                                .apply {
                                    if (!animateImage) {
                                        decoderFactory(BitmapFactoryDecoder.Factory())
                                        memoryCacheKey("static-avatar:$imageUrl")
                                    }
                                }.build(),
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (iconVector != null) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = contentDescription,
                        tint = contentColor,
                        modifier = Modifier.size(size * 0.55f),
                    )
                } else {
                    val initials = remember(name) { extractInitials(name) }
                    Text(
                        text = initials,
                        color = contentColor,
                        fontSize = (size.value * 0.4f).sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (isActive && showPresence) {
            val badgeSize = (size * 0.3f).coerceIn(8.dp, 14.dp)
            val borderSize = (size * 0.05f).coerceIn(1.5.dp, 2.5.dp)
            Box(
                modifier =
                    Modifier
                        .size(badgeSize)
                        .align(Alignment.BottomEnd)
                        .offset(x = 1.dp, y = 1.dp)
                        .border(borderSize, MaterialTheme.colorScheme.surface, CircleShape)
                        .clip(CircleShape)
                        .background(StatusGreen)
                        .testTag("bot_avatar_presence_$name"),
            )
        }
    }
}

object HexagonShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) / 2f
        val path =
            Path().apply {
                for (i in 0 until 6) {
                    val angle = Math.toRadians(60.0 * i - 90.0)
                    val x = cx + r * Math.cos(angle).toFloat()
                    val y = cy + r * Math.sin(angle).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
        return Outline.Generic(path)
    }
}

/**
 * Maps shape name to Compose [Shape].
 */
fun resolveAvatarShape(
    shapeKey: String?,
    size: Dp,
): Shape =
    when (shapeKey?.lowercase()?.trim()) {
        "square", "box", "boxy" -> RoundedCornerShape(size * 0.15f)
        "rounded", "nub", "organic" -> RoundedCornerShape(size * 0.32f)
        "hexagon" -> HexagonShape
        "cut", "diamond", "cloud", "sun" -> CutCornerShape(size * 0.25f)
        "circle", "round" -> CircleShape
        else -> CircleShape
    }

/**
 * Maps known icon keys to Material [ImageVector] icons.
 */
fun resolveAvatarIcon(iconKey: String?): ImageVector? =
    when (iconKey?.lowercase()?.trim()) {
        "code", "dev", "terminal" -> Icons.Filled.Code
        "build", "tool", "tools" -> Icons.Filled.Build
        "psychology", "brain", "ai", "research", "intel" -> Icons.Filled.Psychology
        "science", "lab" -> Icons.Filled.Science
        "bolt", "zap", "action" -> Icons.Filled.Bolt
        "sensors", "sensor", "monitor", "watchdog" -> Icons.Filled.Sensors
        "extension", "plugin" -> Icons.Filled.Extension
        "robot", "bot", "smart_toy" -> Icons.Filled.SmartToy
        else -> null
    }

/**
 * Extract 1-2 uppercase letters from name for initials fallback.
 */
fun extractInitials(name: String): String {
    val clean = name.trim().removePrefix("@")
    if (clean.isBlank()) return "?"
    val parts = clean.split(Regex("[_\\-\\s]+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        clean.length >= 2 -> clean.take(2).uppercase()
        else -> clean.take(1).uppercase()
    }
}

internal fun ProfileInfo.resolvedBotAvatar(urls: Map<String, String>): BotAvatarMeta? {
    val fetched = urls[name]?.takeIf { it.isNotBlank() }
    val meta = botMeta()?.avatar
    return if (fetched != null) (meta ?: BotAvatarMeta()).copy(image_url = fetched) else meta
}

internal data class BotRecentSession(
    val id: String,
    val preview: String?,
    val lastActivity: Double,
)

/** Prefer the newest activity so an older pinned chat cannot supply the home preview. */
internal fun ProfileInfo.mostRecentBotSession(): BotRecentSession? {
    val canonical =
        canonical_session?.let {
            BotRecentSession(it.resolved_id ?: it.id, it.preview, it.last_active ?: it.started_at ?: 0.0)
        }
    val recent =
        last_session?.let {
            BotRecentSession(it.id, it.preview, it.last_active ?: it.started_at ?: 0.0)
        }

    return if (recent != null && (canonical == null || recent.lastActivity >= canonical.lastActivity)) {
        recent
    } else {
        canonical
    }
}

internal fun ProfileInfo.resolvedOpenSessionId(): String? = mostRecentBotSession()?.id
