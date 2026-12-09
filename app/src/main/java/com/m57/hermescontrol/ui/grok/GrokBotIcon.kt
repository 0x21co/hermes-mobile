package com.m57.hermescontrol.ui.grok

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.m57.hermescontrol.data.model.BotAvatarMeta
import com.m57.hermescontrol.ui.common.decodeDataUriBitmap

/**
 * Where a persona's silhouette comes from: a stock Material 3 Expressive
 * polygon (resolved to a `Shape` only inside a `@Composable`, since
 * `RoundedPolygon.toShape()` itself is `@Composable`), or a hand-authored
 * `Shape` that needs no such resolution.
 */
private sealed interface GrokIconShapeSource {
    data class MaterialPolygon(
        val polygon: RoundedPolygon,
    ) : GrokIconShapeSource

    data class Custom(
        val shape: Shape,
    ) : GrokIconShapeSource
}

/**
 * A rounder, "cuter" heart than Material's own `MaterialShapes.Heart` —
 * big puffy lobes and a blunt (not sharp) bottom tip — hand-authored because
 * no stock `MaterialShapes` entry is puffy enough on its own.
 */
private val PuffyHeartShape =
    GenericShape { size, _ ->
        val w = size.width
        val h = size.height
        moveTo(0.5f * w, 0.3f * h)
        cubicTo(0.5f * w, 0.15f * h, 0.35f * w, 0.05f * h, 0.22f * w, 0.05f * h)
        cubicTo(0.05f * w, 0.05f * h, 0f * w, 0.22f * h, 0f * w, 0.35f * h)
        cubicTo(0f * w, 0.55f * h, 0.2f * w, 0.68f * h, 0.5f * w, 0.92f * h)
        cubicTo(0.8f * w, 0.68f * h, 1f * w, 0.55f * h, 1f * w, 0.35f * h)
        cubicTo(1f * w, 0.22f * h, 0.95f * w, 0.05f * h, 0.78f * w, 0.05f * h)
        cubicTo(0.65f * w, 0.05f * h, 0.5f * w, 0.15f * h, 0.5f * w, 0.3f * h)
        close()
    }

/**
 * One free-floating silhouette + flat color + eye placement, for the
 * Grok-style home screen icon: distinct, non-circular blob/star/cookie
 * shapes (Material 3 Expressive's `MaterialShapes`, plus one hand-authored
 * puffy heart), not bound to a uniform circle — purely a client-side
 * rendering choice, never written back to the server so it never fights the
 * avatar the user already picked there. No two personas share a silhouette
 * family (no two "stars"), each is filled with a single flat color (no
 * gradient banding), and each has its own eye position so the face doesn't
 * sit in the same spot on every icon.
 */
private data class GrokIconPersona(
    val shapeSource: GrokIconShapeSource,
    val color: Color,
    val eyeOffsetXFraction: Float,
    val eyeOffsetYFraction: Float,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val GrokIconPersonas =
    listOf(
        GrokIconPersona(GrokIconShapeSource.MaterialPolygon(MaterialShapes.Cookie9Sided), Color(0xFFF2F2F2), -0.06f, 0.02f),
        GrokIconPersona(GrokIconShapeSource.MaterialPolygon(MaterialShapes.Flower), Color(0xFF10B981), 0f, -0.06f),
        GrokIconPersona(GrokIconShapeSource.MaterialPolygon(MaterialShapes.Bun), Color(0xFF3B82F6), 0.06f, 0.08f),
        GrokIconPersona(GrokIconShapeSource.MaterialPolygon(MaterialShapes.Gem), Color(0xFFA855F7), -0.08f, -0.1f),
        GrokIconPersona(GrokIconShapeSource.MaterialPolygon(MaterialShapes.Pill), Color(0xFFEC4899), 0f, 0f),
        GrokIconPersona(GrokIconShapeSource.MaterialPolygon(MaterialShapes.Ghostish), Color(0xFF06B6D4), 0.02f, -0.12f),
        GrokIconPersona(GrokIconShapeSource.Custom(PuffyHeartShape), Color(0xFFF59E0B), 0f, 0.05f),
        GrokIconPersona(GrokIconShapeSource.MaterialPolygon(MaterialShapes.Clover4Leaf), Color(0xFFFACC15), 0f, 0f),
    )

/**
 * Deterministic "random" pick keyed by the bot's own name: looks arbitrary
 * from bot to bot, but never reshuffles on recomposition or reload.
 */
private fun personaFor(seed: String): GrokIconPersona {
    val normalized = seed.trim().lowercase().ifBlank { "bot" }
    val index = (normalized.hashCode() and 0x7fffffff) % GrokIconPersonas.size
    return GrokIconPersonas[index]
}

/**
 * Collision-free persona assignment across a known set of bot names: starts
 * from each name's deterministic hash bucket, then linearly probes to the
 * next free bucket so no two bots visible at once share a persona (as long as
 * there are at least as many personas as bots). Input order doesn't matter —
 * names are sorted first so the result is stable regardless of list/sort
 * order elsewhere in the UI (recency, search, etc.).
 */
fun assignGrokPersonas(names: Collection<String>): Map<String, Int> {
    val used = BooleanArray(GrokIconPersonas.size)
    val assignment = linkedMapOf<String, Int>()
    for (name in names.distinct().sortedBy { it.trim().lowercase() }) {
        val normalized = name.trim().lowercase().ifBlank { "bot" }
        var index = (normalized.hashCode() and 0x7fffffff) % GrokIconPersonas.size
        var attempts = 0
        while (used[index] && attempts < GrokIconPersonas.size) {
            index = (index + 1) % GrokIconPersonas.size
            attempts++
        }
        used[index] = true
        assignment[name] = index
    }
    return assignment
}

/**
 * Grok Bot home screen avatar. The default/center bot keeps its own real
 * avatar image, circular. Every other bot (no `useCustomImage`) gets a
 * free-floating persona silhouette — not a circle — filled with one flat
 * color (a drop shadow gives it its only lift, no gradient banding) and a
 * simple two-dot face placed differently per persona.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GrokBotIcon(
    name: String,
    avatar: BotAvatarMeta?,
    size: Dp,
    modifier: Modifier = Modifier,
    useCustomImage: Boolean = true,
    personaIndex: Int? = null,
) {
    val imageUrl = if (useCustomImage) avatar?.image_url?.takeIf { it.isNotBlank() } else null

    if (imageUrl != null) {
        Box(
            modifier =
                modifier
                    .size(size)
                    .clip(CircleShape)
                    .testTag("grok_bot_icon_$name"),
            contentAlignment = Alignment.Center,
        ) {
            val inlineBitmap = remember(imageUrl) { decodeDataUriBitmap(imageUrl) }
            if (inlineBitmap != null) {
                Image(
                    bitmap = inlineBitmap,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AsyncImage(
                    model =
                        ImageRequest
                            .Builder(LocalContext.current)
                            .data(imageUrl)
                            .crossfade(true)
                            .build(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        return
    }

    val persona =
        remember(name, personaIndex) {
            personaIndex?.let { GrokIconPersonas[it.mod(GrokIconPersonas.size)] } ?: personaFor(name)
        }
    val shape: Shape =
        when (val source = persona.shapeSource) {
            is GrokIconShapeSource.MaterialPolygon -> source.polygon.toShape()
            is GrokIconShapeSource.Custom -> source.shape
        }

    Box(
        modifier =
            modifier
                .size(size)
                .shadow(elevation = size * 0.08f, shape = shape, clip = false)
                .clip(shape)
                .background(persona.color)
                .testTag("grok_bot_icon_$name"),
        contentAlignment = Alignment.Center,
    ) {
        val eyeGap = size * 0.14f
        val eyeWidth = size * 0.1f
        val eyeHeight = size * 0.17f
        Box(
            modifier =
                Modifier
                    .offset(
                        x = size * persona.eyeOffsetXFraction,
                        y = size * persona.eyeOffsetYFraction,
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .offset(x = -(eyeGap + eyeWidth) / 2)
                        .size(width = eyeWidth, height = eyeHeight)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF1A1A1A)),
            )
            Box(
                modifier =
                    Modifier
                        .offset(x = (eyeGap + eyeWidth) / 2)
                        .size(width = eyeWidth, height = eyeHeight)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF1A1A1A)),
            )
        }
    }
}
