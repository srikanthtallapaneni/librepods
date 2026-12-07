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

import androidx.compose.ui.text.font.FontWeight
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.data.NoiseControlMode
import me.kavishdevar.librepods.presentation.theme.GlassBackdrop
import me.kavishdevar.librepods.presentation.theme.GlassTint
import me.kavishdevar.librepods.presentation.theme.LocalReduceMotion
import me.kavishdevar.librepods.presentation.theme.Spacing
import me.kavishdevar.librepods.presentation.theme.glassSource
import me.kavishdevar.librepods.presentation.theme.liquidGlass
import me.kavishdevar.librepods.presentation.theme.rememberGlassBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt

private val Pill = RoundedCornerShape(percent = 50)
// White in dark mode too, so the selected mode stands out without a colour.
private val PillColor = Color.White
private val OnPillColor = Color(0xFF121316)
private val LabelSize = 12.sp
private val LabelLine = 14.sp

private class GlassMode(val mode: NoiseControlMode, val label: String, @param:DrawableRes val icon: Int)

/** Height of [GlassModeBar]. Grows with the system font size so two-line labels always fit. */
@Composable
fun glassModeBarHeight(): Dp = 48.dp + with(LocalDensity.current) { (LabelLine * 2).toDp() }

/**
 * The listening modes as a floating glass capsule. The selected mode sits on a white glass pill.
 * Touch the bar and the pill lifts into a clear magnifying lens that follows the finger: slide
 * across and let go to land on the mode under it.
 *
 * [modeValue] is the device's value, 1 to 4. Off has no place on the bar, so nothing is selected then.
 */
@Composable
fun GlassModeBar(
    backdrop: GlassBackdrop,
    modeValue: Int,
    onModeChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val modes = listOf(
        GlassMode(NoiseControlMode.TRANSPARENCY, stringResource(R.string.transparency), R.drawable.transparency),
        GlassMode(NoiseControlMode.ADAPTIVE, stringResource(R.string.adaptive), R.drawable.adaptive),
        GlassMode(NoiseControlMode.NOISE_CANCELLATION, stringResource(R.string.noise_cancellation), R.drawable.noise_cancellation)
    )
    val selected = modes.indexOfFirst { it.mode.ordinal + 1 == modeValue }

    val scheme = MaterialTheme.colorScheme
    val reduce = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val barTint = GlassTint(scheme.surface, listOf(scheme.onSurface, scheme.onSurfaceVariant), floor = 0.35f)
    val pillTint = GlassTint(PillColor, listOf(OnPillColor), floor = 0.9f)
    val barBase = rememberGlassBackdrop()
    val barFull = rememberGlassBackdrop()
    val currentSelected by rememberUpdatedState(selected)
    val select by rememberUpdatedState { index: Int ->
        if (index != currentSelected) onModeChanged(modes[index].mode.ordinal + 1)
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(glassModeBarHeight())) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val inset = with(LocalDensity.current) { 6.dp.toPx() }
        val size = ModeBarSize(modes.size, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), inset, rtl)
        val lens = remember { ModeLens(size.centerOf(selected), selected) }
        LaunchedEffect(selected, size.slot, rtl, lens.dragging, lens.releases) {
            if (lens.dragging) return@LaunchedEffect
            suspend fun settle(index: Int) {
                if (reduce) {
                    lens.center.snapTo(size.centerOf(index))
                } else {
                    lens.center.animateTo(size.centerOf(index), spring(dampingRatio = 0.68f, stiffness = 380f))
                }
            }
            // The AirPods can refuse a change. Give the new mode a moment to arrive, then go back.
            if (lens.landed && lens.hover != selected) {
                settle(lens.hover)
                delay(100)
            }
            lens.landed = false
            lens.hover = selected
            settle(selected)
        }

        Box(
            Modifier
                .fillMaxSize()
                .shadow(16.dp, Pill, ambientColor = Color.Black.copy(alpha = 0.16f), spotColor = Color.Black.copy(alpha = 0.22f))
                .systemGestureExclusion()
                .pointerInput(size.slots, size.slot, rtl, reduce) {
                    followFinger(lens, size, reduce, scope, haptics) { select(it) }
                }
        ) {
            // Everything on the bar is recorded so the lens can magnify it.
            Box(Modifier.fillMaxSize().glassSource(barFull)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .glassSource(barBase)
                        .liquidGlass(listOf(backdrop), barTint, 100.dp, blur = 4.dp, bevel = 22.dp)
                )
                if (selected >= 0) {
                    Box(
                        Modifier
                            .placeCentered({ lens.center.value }, { size.pillWidth }, { size.pillHeight })
                            .shadow(6.dp, Pill, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.3f))
                            .liquidGlass(listOf(barBase), pillTint, 100.dp, blur = 0.dp, bevel = 10.dp, refraction = 0.7f)
                    )
                }
                ModeLabels(modes, selected, lens) { select(it) }
            }
        }
        val showLens by remember { derivedStateOf { lens.lift.value > 0.002f } }
        if (showLens) LiftedLens(lens, size, backdrop, barFull)
    }
}

@Composable
private fun ModeLabels(modes: List<GlassMode>, selected: Int, lens: ModeLens, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxSize().selectableGroup()) {
        modes.forEachIndexed { index, mode ->
            val highlighted = if (lens.dragging) index == lens.hover && selected >= 0 else index == selected
            val color by animateColorAsState(
                if (highlighted) OnPillColor else scheme.onSurfaceVariant,
                label = "modeColor"
            )
            var focused by remember { mutableStateOf(false) }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onFocusChanged { focused = it.isFocused }
                    .onKeyEvent {
                        val activate = it.key == Key.Enter || it.key == Key.DirectionCenter || it.key == Key.Spacebar
                        if (activate && it.type == KeyEventType.KeyUp) onSelect(index)
                        activate
                    }
                    .focusable()
                    .then(if (focused) Modifier.border(2.dp, scheme.outline, Pill) else Modifier)
                    .padding(horizontal = Spacing.m)
                    .semantics(mergeDescendants = true) {
                        role = Role.RadioButton
                        this.selected = index == selected
                        onClick {
                            onSelect(index)
                            true
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    bitmap = ImageBitmap.imageResource(mode.icon),
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    tint = color
                )
                Text(
                    text = mode.label,
                    color = color,
                    fontWeight = if (highlighted) FontWeight.SemiBold else null,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = LabelSize, lineHeight = LabelLine),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Sizes on the bar, in pixels. */
private class ModeBarSize(val slots: Int, val width: Float, val height: Float, val inset: Float, private val rtl: Boolean) {
    val slot = width / slots
    val pillWidth = slot - inset * 2
    val pillHeight = height - inset * 2

    /** The labels mirror in right-to-left layouts, while touches and the pill use physical x. */
    private fun mirrored(index: Int) = if (rtl) slots - 1 - index else index
    fun centerOf(index: Int) = slot * (mirrored(index.coerceIn(0, slots - 1)) + 0.5f)
    fun slotAt(x: Float) = mirrored((x / slot).toInt().coerceIn(0, slots - 1))
}

/** The pill under the selected mode, which lifts into a lens while the bar is touched. */
private class ModeLens(start: Float, selected: Int) {
    val center = Animatable(start)
    val lift = Animatable(0f)
    val stretch = Animatable(0f)
    var dragging by mutableStateOf(false)
    var hover by mutableIntStateOf(selected)

    /** Whether the last touch chose a mode, rather than being cancelled. */
    var landed = false

    /** Counts touches that ended, so the pill is checked against the real mode after each one. */
    var releases by mutableIntStateOf(0)
}

/** Places a child of size [w] x [h] centred on x = [cx] and vertically centred, without clipping it. */
private fun Modifier.placeCentered(cx: () -> Float, w: () -> Float, h: () -> Float): Modifier =
    layout { measurable, constraints ->
        val width = w().roundToInt().coerceAtLeast(1)
        val height = h().roundToInt().coerceAtLeast(1)
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place((cx() - width / 2f).roundToInt(), ((constraints.maxHeight - height) / 2f).roundToInt())
        }
    }

/**
 * Moves the lens with the finger. [onLand] gets the mode it was let go over. A touch the system takes
 * over (such as a back swipe), a vertical swipe, or letting go away from the bar changes nothing.
 */
private suspend fun PointerInputScope.followFinger(
    lens: ModeLens,
    size: ModeBarSize,
    reduce: Boolean,
    scope: CoroutineScope,
    haptics: HapticFeedback,
    onLand: (Int) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
        val minX = size.pillWidth / 2 + size.inset
        val maxX = size.width - minX
        lens.hover = size.slotAt(down.position.x)
        lens.dragging = true
        lens.landed = false
        try {
            if (reduce) {
                scope.launch { lens.center.snapTo(size.centerOf(lens.hover)) }
            } else {
                scope.launch { lens.lift.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 520f)) }
                scope.launch { lens.center.animateTo(down.position.x.coerceIn(minX, maxX), spring(dampingRatio = 0.8f, stiffness = 900f)) }
            }
            var moved = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    // A cancelled touch arrives as a release that is already consumed.
                    lens.landed = !change.isConsumed && change.position.y in -size.height..size.height * 2
                    break
                }
                velocity.addPosition(change.uptimeMillis, change.position)
                val travel = change.position - down.position
                if (!moved && abs(travel.y) > viewConfiguration.touchSlop && abs(travel.y) > abs(travel.x)) break
                if (abs(travel.x) > viewConfiguration.touchSlop) moved = true
                if (moved) {
                    val hover = size.slotAt(change.position.x)
                    val x = if (reduce) size.centerOf(hover) else change.position.x.coerceIn(minX, maxX)
                    val speed = if (reduce) 0f else (velocity.calculateVelocity().x / 2500f).coerceIn(-1f, 1f)
                    scope.launch {
                        lens.center.snapTo(x)
                        lens.stretch.snapTo(lens.stretch.value + (speed - lens.stretch.value) * 0.35f)
                    }
                    if (hover != lens.hover) {
                        lens.hover = hover
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    change.consume()
                }
            }
        } finally {
            // Without a landing, the effect in GlassModeBar takes the pill back to the real mode.
            lens.dragging = false
            lens.releases++
            scope.launch { lens.stretch.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
            scope.launch { lens.lift.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 360f)) }
        }
        if (lens.landed) {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            onLand(lens.hover)
        }
    }
}

/** The lens: lifted out of the bar, a little larger, magnifying, and stretched by speed. */
@Composable
private fun LiftedLens(lens: ModeLens, size: ModeBarSize, backdrop: GlassBackdrop, bar: GlassBackdrop) {
    val scheme = MaterialTheme.colorScheme
    // The lens only magnifies what's already readable on the bar, so it can stay nearly clear.
    val tint = GlassTint(scheme.surface, listOf(scheme.onSurface), target = 1.0, floor = 0.06f)
    Box(
        Modifier
            .placeCentered(
                { lens.center.value },
                { size.pillWidth * (1f + 0.10f * lens.lift.value) * (1f + 0.22f * abs(lens.stretch.value)) },
                { size.pillHeight * (1f + 0.28f * lens.lift.value) * (1f - 0.12f * abs(lens.stretch.value)) }
            )
            .graphicsLayer { alpha = lens.lift.value.coerceIn(0f, 1f) }
            .shadow(10.dp, Pill, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.18f))
            .liquidGlass(
                listOf(backdrop, bar), tint, 100.dp,
                blur = 0.dp, bevel = 16.dp, refraction = 1.4f, dispersion = 0.3f, specular = 1.2f,
                zoom = { 1f + 0.12f * lens.lift.value }
            )
    )
}
