/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.theme

import androidx.compose.ui.graphics.isSpecified
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Liquid glass for the Material style's floating controls. Cards and lists stay solid: glass on every
 * row needs an offscreen layer per row and makes scrolling choppy.
 *
 * The shader (GlassLens.kt) does, per pixel:
 *  1. Refraction: inside a bevel along the edge, the backdrop is sampled from further in, so content
 *     bends at the rim like a thick lens, with red and blue pulled slightly apart.
 *  2. Adaptive tint: only as much tint as that pixel needs for what sits on the glass to stay readable.
 *  3. Specular rim: a thin bright edge lit from a direction that follows how the phone is tilted.
 *  4. A soft glow under the finger while the glass is pressed.
 *
 * High-contrast text, or no backdrop, gives a solid surface with the same rim.
 */

/**
 * The glass's tint and the content colours that must stay readable on it.
 * [floor] is the least tint, which gives the glass its body even over an empty backdrop.
 */
@Immutable
data class GlassTint(
    val color: Color,
    val texts: List<Color>,
    val target: Double = Contrast.TEXT,
    val floor: Float = 0.12f
)

/** Where a press on the glass is, in the glass's own pixels, and how strongly it glows (0 to 1). */
@Immutable
data class GlassTouch(val position: Offset, val strength: Float)

@Composable
internal fun glassAvailable(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 0
    }
}

/**
 * Draws liquid glass behind this element's content. [backdrops] are drawn in order to make what the
 * glass sees, over [under] where they leave gaps. A glass element must never be inside a backdrop it samples.
 */
fun Modifier.liquidGlass(
    backdrops: List<GlassBackdrop>,
    tint: GlassTint,
    cornerRadius: Dp,
    blur: Dp = 3.dp,
    bevel: Dp = 18.dp,
    refraction: Float = 1f,
    dispersion: Float = 0.12f,
    specular: Float = 1f,
    zoom: () -> Float = { 1f },
    touch: () -> GlassTouch? = { null },
    under: Color = Color.Unspecified
): Modifier = composed {
    val dark = isSystemInDarkTheme()
    val real = glassAvailable() && backdrops.isNotEmpty()
    val light = LocalGlassLight.current
    val texts = remember(tint) { tint.texts.map { it.toArgb() } }
    // Fixed tint for when the shader can't run: enough over pure black or pure white.
    val worstAlpha = remember(tint) {
        Contrast.minTintAlpha(texts, tint.color.toArgb(), tint.target)
            .coerceAtLeast(tint.floor.toDouble()).toFloat()
    }
    val bound = remember(tint) { Contrast.bound(texts, tint.color.toArgb(), tint.target) }
    val own = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    val cache = remember { GlassEffectCache() }
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    this
        .onGloballyPositioned { position = it.positionInRoot() }
        .drawBehind {
            val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
            val radius = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
            val sources = backdrops.mapNotNull { b -> b.layer?.let { b to it } }
            if (!real || sources.isEmpty()) {
                drawPath(path, tint.color.copy(alpha = 1f))
                if (specular > 0f) drawRim(path, radius, dark)
                return@drawBehind
            }
            val bevelPx = bevel.toPx().coerceAtMost(size.minDimension / 2f)
            own.renderEffect = cache.get(
                GlassParams(
                    size = size,
                    radius = radius,
                    blur = blur.toPx(),
                    bevel = bevelPx,
                    strength = bevelPx * 0.55f * refraction,
                    zoom = zoom(),
                    dispersion = dispersion,
                    tint = tint.color,
                    floor = tint.floor,
                    needLight = bound.needLight,
                    // A little margin, since the shader's luminance is an approximation.
                    bound = (if (bound.needLight) bound.luminance * 1.06 + 0.005 else bound.luminance * 0.94 - 0.003).toFloat(),
                    clearBand = 4.dp.toPx(),
                    rim = 1.4.dp.toPx(),
                    light = light.value,
                    specular = specular * if (dark) 0.55f else 1f,
                    touch = touch(),
                    touchRadius = 36.dp.toPx()
                )
            )
            own.record {
                if (under.isSpecified) drawRect(under)
                sources.forEach { (b, layer) ->
                    translate(b.origin.x - position.x, b.origin.y - position.y) { drawLayer(layer) }
                }
            }
            clipPath(path) { drawLayer(own) }
            if (!cache.usedShader) {
                drawPath(path, tint.color.copy(alpha = worstAlpha))
                if (specular > 0f) drawRim(path, radius, dark)
            }
        }
}

/** The rim without the shader: bright at the top left, faint at the bottom right. */
private fun DrawScope.drawRim(path: Path, radius: Float, dark: Boolean) {
    val strong = if (dark) 0.34f else 0.75f
    val weak = if (dark) 0.10f else 0.30f
    val rim = Brush.linearGradient(
        0f to Color.White.copy(alpha = strong),
        0.35f to Color.White.copy(alpha = weak * 0.4f),
        0.65f to Color.White.copy(alpha = weak * 0.4f),
        1f to Color.White.copy(alpha = weak),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )
    val w = 1.dp.toPx()
    clipPath(path) {
        drawRoundRect(
            rim,
            topLeft = Offset(w / 2, w / 2),
            size = Size(size.width - w, size.height - w),
            cornerRadius = CornerRadius((radius - w / 2).coerceAtLeast(0f)),
            style = Stroke(w * 1.2f)
        )
    }
}
