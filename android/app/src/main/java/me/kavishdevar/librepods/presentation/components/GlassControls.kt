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

package me.kavishdevar.librepods.presentation.components

import me.kavishdevar.librepods.presentation.theme.glassAvailable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.presentation.theme.GlassBackdrop
import me.kavishdevar.librepods.presentation.theme.GlassTint
import me.kavishdevar.librepods.presentation.theme.glassSource
import me.kavishdevar.librepods.presentation.theme.liquidGlass
import me.kavishdevar.librepods.presentation.theme.rememberGlassBackdrop
import kotlin.math.roundToInt

private const val DISABLED_ALPHA = 0.38f

/** How far a handle has lifted into glass: 0 at rest, 1 while it is held. */
@Composable
fun animateHandleLift(held: Boolean): State<Float> =
    animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 520f), label = "handleLift")

/** Records this element for a handle's glass, but only while a handle is lifted. At rest there's nothing to pay for. */
@Composable
fun Modifier.handleSource(backdrop: GlassBackdrop, lifted: Boolean): Modifier =
    if (lifted) this.glassSource(backdrop) else this

/**
 * A handle that is a solid pill at rest and turns into a glass lens over [backdrop] as [lift] grows.
 * It takes up [restSize] in the layout however large the lens gets. [under] is the colour around what
 * [backdrop] recorded.
 */
@Composable
fun GlassHandle(
    lift: () -> Float,
    backdrop: GlassBackdrop,
    under: Color,
    color: Color,
    restSize: DpSize,
    heldSize: DpSize,
    modifier: Modifier = Modifier,
    zoom: Float = 1f
) {
    val scheme = MaterialTheme.colorScheme
    // The lens only shows what's already on the screen, so it can stay nearly clear.
    val tint = GlassTint(scheme.surface, listOf(scheme.onSurface), target = 1.0, floor = 0.06f)
    // With high-contrast text on there's no glass, so the handle stays solid and only grows.
    val glass = glassAvailable()
    val showLens by remember(lift, glass) { derivedStateOf { glass && lift() > 0.01f } }
    Box(
        modifier
            .layout { measurable, _ ->
                fun grown(rest: Int, held: Int) = (rest + (held - rest) * lift()).roundToInt().coerceAtLeast(1)
                val width = restSize.width.roundToPx()
                val height = restSize.height.roundToPx()
                val placeable = measurable.measure(
                    Constraints.fixed(grown(width, heldSize.width.roundToPx()), grown(height, heldSize.height.roundToPx()))
                )
                layout(width, height) { placeable.place((width - placeable.width) / 2, (height - placeable.height) / 2) }
            }
            .shadow(3.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.3f))
    ) {
        if (showLens) {
            Box(
                Modifier
                    .matchParentSize()
                    .liquidGlass(
                        listOf(backdrop), tint, cornerRadius = 100.dp,
                        blur = 0.dp, bevel = 10.dp, refraction = 1.2f, dispersion = 0.25f, specular = 1.2f,
                        zoom = { 1f + (zoom - 1f) * lift().coerceIn(0f, 1f) }, under = under
                    )
            )
        }
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = if (glass) 1f - lift().coerceIn(0f, 1f) else 1f }
                .background(color, CircleShape)
        )
    }
}

/** The Material style's switch. */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val lift = animateHandleLift(pressed)
    val lifted by remember { derivedStateOf { lift.value > 0.01f } }
    val backdrop = rememberGlassBackdrop()
    val position by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "switch")
    val track by animateColorAsState(if (checked) scheme.primary else scheme.surfaceContainerHighest, label = "switchTrack")
    val handle by animateColorAsState(if (checked) scheme.onPrimary else scheme.outline, label = "switchHandle")

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .size(52.dp, 32.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .matchParentSize()
                .handleSource(backdrop, lifted)
                .background(track, CircleShape)
                .then(if (focused) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier)
        )
        GlassHandle(
            lift = { lift.value },
            backdrop = backdrop,
            under = track,
            color = handle,
            restSize = DpSize(24.dp, 24.dp),
            heldSize = DpSize(31.dp, 28.dp),
            modifier = Modifier.offset { IntOffset((4.dp.toPx() + 20.dp.toPx() * position).roundToInt(), 0) }
        )
    }
}

/** The Material style's slider. [containerColor] is the card it sits on, which its glass handle shows around the track. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surface
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val lift = animateHandleLift(pressed || dragged)
    val lifted by remember { derivedStateOf { lift.value > 0.01f } }
    val backdrop = rememberGlassBackdrop()

    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
        thumb = {
            GlassHandle(
                lift = { lift.value },
                backdrop = backdrop,
                under = containerColor,
                color = scheme.primary,
                restSize = DpSize(24.dp, 24.dp),
                heldSize = DpSize(42.dp, 30.dp),
                modifier = if (focused) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier
            )
        },
        track = { state ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .handleSource(backdrop, lifted)
                    .height(8.dp)
                    .drawBehind {
                        // The slider insets the track by half a handle on each side. Reach past it to the edges.
                        val reach = 12.dp.toPx()
                        val corner = CornerRadius(size.height / 2)
                        val range = state.valueRange
                        val fraction = ((state.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                        val active = size.width * fraction + reach
                        drawRoundRect(scheme.surfaceContainerHighest, Offset(-reach, 0f), Size(size.width + reach * 2, size.height), corner)
                        drawRoundRect(
                            scheme.primary,
                            Offset(if (layoutDirection == LayoutDirection.Rtl) size.width + reach - active else -reach, 0f),
                            Size(active, size.height),
                            corner
                        )
                    }
            )
        }
    )
}
