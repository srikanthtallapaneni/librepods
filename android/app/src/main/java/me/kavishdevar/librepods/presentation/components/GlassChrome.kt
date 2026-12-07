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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.presentation.theme.Contrast
import me.kavishdevar.librepods.presentation.theme.DesignSystem
import me.kavishdevar.librepods.presentation.theme.GlassBackdrop
import me.kavishdevar.librepods.presentation.theme.GlassTint
import me.kavishdevar.librepods.presentation.theme.LocalChromeBackdrop
import me.kavishdevar.librepods.presentation.theme.LocalDesignSystem
import me.kavishdevar.librepods.presentation.theme.liquidGlass

/** Height of the Material style's floating top bar, below the status bar. */
val GlassTopBarHeight = 64.dp

/** Space a screen leaves at the top of its scrolling content, so it starts below the floating top bar. */
@Composable
fun screenTopPadding(): Dp {
    val barHeight = if (LocalDesignSystem.current == DesignSystem.Material) GlassTopBarHeight + 8.dp else 84.dp
    return WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + barHeight
}

/** Space a screen leaves below its scrolling content, so it ends above the navigation bar. */
@Composable
fun screenBottomPadding(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp

/** Blurs what scrolls under the top bar and fades out downward. Invisible while nothing is under it. */
@Composable
fun GlassTopEdge(backdrop: GlassBackdrop, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val tint = GlassTint(scheme.surfaceContainer, listOf(scheme.onSurface), floor = 0.55f)
    Box(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Black, 0.75f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn
                )
            }
            .liquidGlass(
                listOf(backdrop), tint, cornerRadius = 0.dp,
                blur = 18.dp, bevel = 0.dp, refraction = 0f, dispersion = 0f, specular = 0f
            )
    )
}

/** A round glass button for the top bar, such as Back. [active] fills it with the accent. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (active) scheme.primary else scheme.surface
    val content = if (active) scheme.onPrimary else scheme.onSurface
    val tint = GlassTint(container, listOf(content), target = Contrast.NON_TEXT, floor = if (active) 0.8f else 0.35f)
    val press = rememberGlassPress()
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .size(48.dp)
            .glassPress(press)
            .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.14f), spotColor = Color.Black.copy(alpha = 0.2f))
            .liquidGlass(listOfNotNull(LocalChromeBackdrop.current), tint, cornerRadius = 24.dp, bevel = 12.dp, touch = press.touch)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = content)
    }
}
