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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.presentation.theme.GlassTouch
import me.kavishdevar.librepods.presentation.theme.LocalReduceMotion
import me.kavishdevar.librepods.presentation.theme.liquidGlass
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The springy press of a glass button: swell, a glow under the finger and the gel pull. */
@Stable
class GlassPress internal constructor(private val scope: CoroutineScope) {
    internal val scale = Animatable(1f)
    internal val glow = Animatable(0f)
    internal val pull = Animatable(Offset.Zero, Offset.VectorConverter)
    internal var touchAt by mutableStateOf(Offset.Zero)

    /** The glow for [me.kavishdevar.librepods.presentation.theme.liquidGlass]'s `touch`. */
    val touch: () -> GlassTouch? = { if (glow.value > 0f) GlassTouch(touchAt, glow.value) else null }

    internal fun down(at: Offset) {
        touchAt = at
        scope.launch { scale.animateTo(1.06f, spring(dampingRatio = 0.5f, stiffness = 520f)) }
        scope.launch { glow.animateTo(1f, tween(140)) }
    }

    internal fun move(at: Offset, toCentre: Offset, max: Float) {
        touchAt = at
        // A rubber band: easy at first, harder the further it goes, never past [max].
        val len = sqrt(toCentre.x * toCentre.x + toCentre.y * toCentre.y)
        val pulled = if (len < 0.01f) Offset.Zero else toCentre * (max * (1f - 1f / (1f + len / (max * 3f))) / len)
        scope.launch { pull.snapTo(pulled) }
    }

    internal fun up() {
        scope.launch { pull.animateTo(Offset.Zero, spring(dampingRatio = 0.4f, stiffness = 300f)) }
        scope.launch { scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 320f)) }
        scope.launch { glow.animateTo(0f, tween(280)) }
    }
}

@Composable
fun rememberGlassPress(): GlassPress {
    val scope = rememberCoroutineScope()
    return remember(scope) { GlassPress(scope) }
}

/** Applies [press] to this element: it swells and stretches with the finger. Never takes the touch from its click. */
fun Modifier.glassPress(press: GlassPress, pull: Boolean = true): Modifier = composed {
    if (LocalReduceMotion.current) return@composed Modifier
    val maxPull = 10.dp
    this
        .graphicsLayer {
            val s = press.scale.value
            val p = press.pull.value
            // Stretch along the pull, thin across it, keeping the area about the same.
            val sx = 1f + abs(p.x) / size.width.coerceAtLeast(1f) * 0.5f - abs(p.y) / size.height.coerceAtLeast(1f) * 0.15f
            val sy = 1f + abs(p.y) / size.height.coerceAtLeast(1f) * 0.5f - abs(p.x) / size.width.coerceAtLeast(1f) * 0.15f
            scaleX = s * sx
            scaleY = s * sy
            translationX = p.x
            translationY = p.y
        }
        .pointerInput(press, pull) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                press.down(down.position)
                val start = down.position
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    if (pull) {
                        press.move(ch.position, ch.position - start, maxPull.toPx())
                    } else {
                        press.touchAt = ch.position
                    }
                }
                press.up()
            }
        }
}
