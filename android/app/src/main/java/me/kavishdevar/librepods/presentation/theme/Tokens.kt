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

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Gaps and padding for the Material style. Use these before a raw dp value. */
object Spacing {
    /** Between the rows of a group. */
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

/** Corner radii for the Material style. */
object Radius {
    /** Corners between neighbours in a group of rows. */
    val inner = 6.dp

    /** Outer corners of a group of rows. */
    val group = 24.dp
    val card = 28.dp
}

/** The outline of one row in a group, so the rows read as one segmented card. */
fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) Radius.group else Radius.inner
    val bottom = if (index == count - 1) Radius.group else Radius.inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}
