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

package me.kavishdevar.librepods.presentation.overlays

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.min

/** Whether the app uses the Material style. The overlays are plain views, so they can't ask LocalDesignSystem. */
internal fun usesMaterialStyle(context: Context): Boolean =
    context.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("m3e_enabled", true)

/**
 * The light on the edge of a glass overlay, drawn over its solid body. An app can't read the pixels of
 * the apps behind it, so these overlays can't bend them as the glass inside the app does.
 *
 * @param rim the colour of the edge, strongest at the top left
 * @param sheen the strength of the white light falling on the upper half
 */
internal class GlassRimDrawable(
    private val rim: Int,
    private val sheen: Float,
    private val density: Float
) : Drawable() {
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onBoundsChange(bounds: Rect) {
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val right = bounds.right.toFloat()
        val bottom = bounds.bottom.toFloat()
        rimPaint.shader = LinearGradient(
            left, top, right, bottom,
            intArrayOf(rim, rim.withAlpha(0.2f), rim.withAlpha(0.6f)), null, Shader.TileMode.CLAMP
        )
        sheenPaint.shader = LinearGradient(
            0f, top, 0f, (top + bottom) / 2,
            Color.WHITE.withAlpha(sheen), Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        val inset = rimPaint.strokeWidth / 2
        val left = bounds.left + inset
        val top = bounds.top + inset
        val right = bounds.right - inset
        val bottom = bounds.bottom - inset
        // Both overlays have 56dp corners, which become a half circle when they're less than 112dp tall.
        val radius = min(CORNER_RADIUS_DP * density, min(bounds.width(), bounds.height()) / 2f) - inset
        if (sheen > 0f) canvas.drawRoundRect(left, top, right, bottom, radius, radius, sheenPaint)
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, rimPaint)
    }

    override fun setAlpha(alpha: Int) {
        rimPaint.alpha = alpha
        sheenPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        rimPaint.colorFilter = colorFilter
        sheenPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    /** Scales the alpha this colour already has. */
    private fun Int.withAlpha(factor: Float): Int =
        Color.argb((Color.alpha(this) * factor).toInt(), Color.red(this), Color.green(this), Color.blue(this))

    companion object {
        private const val CORNER_RADIUS_DP = 56f

        /** For the connection popup, whose body is white or dark grey with the system theme. */
        fun forPopup(context: Context): GlassRimDrawable {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return GlassRimDrawable(
                rim = if (night) Color.argb(110, 255, 255, 255) else Color.argb(40, 0, 0, 0),
                sheen = if (night) 0.06f else 0f,
                density = context.resources.displayMetrics.density
            )
        }

        /** For the island, which is always black. */
        fun forIsland(context: Context): GlassRimDrawable =
            GlassRimDrawable(Color.argb(120, 255, 255, 255), sheen = 0.12f, density = context.resources.displayMetrics.density)
    }
}
