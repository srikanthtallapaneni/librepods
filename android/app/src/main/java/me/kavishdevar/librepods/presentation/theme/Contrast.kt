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

import kotlin.math.pow

/**
 * Colour contrast maths (WCAG 2.x) on ARGB ints.
 *
 * The glass surfaces use it to pick a tint strong enough that text on them stays readable whatever
 * scrolls behind: the tint is checked over pure black and pure white, the two worst backdrops.
 */
object Contrast {
    /** WCAG AA for normal-size text. */
    const val TEXT = 4.5

    /** WCAG AA for icons and large text. */
    const val NON_TEXT = 3.0

    private fun channel(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    /** Relative luminance, 0 (black) to 1 (white). Alpha is ignored. */
    fun luminance(argb: Int): Double = 0.2126 * channel((argb shr 16) and 0xFF) + 0.7152 * channel((argb shr 8) and 0xFF) + 0.0722 * channel(argb and 0xFF)

    /** Contrast ratio between two opaque colours, 1 to 21. */
    fun ratio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** [top] at [alpha] laid over opaque [bottom], blended per channel the way the GPU does it. */
    fun over(top: Int, alpha: Double, bottom: Int): Int {
        val a = alpha.coerceIn(0.0, 1.0)
        fun mix(shift: Int): Int {
            val t = (top shr shift) and 0xFF
            val b = (bottom shr shift) and 0xFF
            return (t * a + b * (1 - a) + 0.5).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    /**
     * The least opacity for [tint] at which every colour in [texts] reaches [target] contrast, with the
     * tint laid over pure black and over pure white, and stays there at every higher opacity.
     * Returns 1.0 when even a solid tint can't reach it, so the caller ends up with a solid surface.
     */
    fun minTintAlpha(texts: List<Int>, tint: Int, target: Double = TEXT): Double {
        fun passes(a: Double) = listOf(BLACK, WHITE).all { bg ->
            val surface = over(tint, a, bg)
            texts.all { ratio(it, surface) >= target }
        }
        var best = 1.0
        for (step in 100 downTo 0) {
            val a = step / 100.0
            if (!passes(a)) break
            best = a
        }
        return best
    }

    /**
     * What the surface behind [texts] must reach for them to have [target] contrast: when [needLight] the
     * surface's luminance must be at least [luminance] (dark text), otherwise at most (light text).
     * The glass shader uses this to add only as much tint as each pixel needs.
     */
    data class Bound(val needLight: Boolean, val luminance: Double)

    fun bound(texts: List<Int>, tint: Int, target: Double = TEXT): Bound {
        val lums = texts.map { luminance(it) }
        val needLight = lums.average() < luminance(tint)
        val b = if (needLight) lums.maxOf { target * (it + 0.05) - 0.05 } else lums.minOf { (it + 0.05) / target - 0.05 }
        return Bound(needLight, b)
    }

    /** True when a surface of colour [surface] meets [bound]. */
    fun meets(surface: Int, bound: Bound): Boolean = if (bound.needLight) luminance(surface) >= bound.luminance else luminance(surface) <= bound.luminance
}
