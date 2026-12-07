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

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val ColorScheme.sectionHeader: Color
    get() = onBackground.copy(alpha = 0.6f)

private val AppleDarkColorScheme = darkColorScheme(
    surfaceContainer = Color(0xFF000000), // for some reason background is not used as the background in gmail and settings app, but surfacecontainer, so using that
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFFFFFFF),
    surfaceDim = Color(0x40888888),
    primary = Color(0xFF0091FF),
    secondaryContainer = Color(0xFF366AA8),
    onSecondaryContainer = Color(0xFF0091FF),
    onPrimary = Color(0xFFFFFFFF)
)

private val AppleLightColorScheme = lightColorScheme(
    surfaceContainer = Color(0xFFF2F2F7),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceDim = Color(0x40D9D9D9),
    secondaryContainer = Color(0xFF6BC0FF),
    onSecondaryContainer = Color(0xFF0088FF),
    primary = Color(0xFF0088FF),
    onPrimary = Color(0xFFFFFFFF)
)

// The Material style's own palette, the same on every phone: cool neutrals and one blue accent.
// Screens use surfaceContainer for the page and surface for the cards on it.
private val MaterialLightColorScheme = lightColorScheme(
    primary = Color(0xFF2B5BD0), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE6FC), onPrimaryContainer = Color(0xFF0B2A6E),
    inversePrimary = Color(0xFF9DB8FF),
    secondary = Color(0xFF505661), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E7EE), onSecondaryContainer = Color(0xFF1B1F27),
    tertiary = Color(0xFF6A4FB3), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE9E1FB), onTertiaryContainer = Color(0xFF2A1463),
    background = Color.White, onBackground = Color(0xFF121316),
    surface = Color.White, onSurface = Color(0xFF121316),
    surfaceVariant = Color(0xFFE6E9EE), onSurfaceVariant = Color(0xFF5A5F69),
    surfaceTint = Color(0xFF2B5BD0),
    surfaceBright = Color.White, surfaceDim = Color(0xFFDADDE3),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F9FB),
    surfaceContainer = Color(0xFFF2F3F6), surfaceContainerHigh = Color(0xFFEBEDF1),
    surfaceContainerHighest = Color(0xFFE1E4EA),
    outline = Color(0xFF7C828D), outlineVariant = Color(0xFFD5D9E0),
    inverseSurface = Color(0xFF2B2E34), inverseOnSurface = Color(0xFFEFF1F5),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFF9DEDC), onErrorContainer = Color(0xFF410E0B)
)

private val MaterialDarkColorScheme = darkColorScheme(
    primary = Color(0xFF9DB8FF), onPrimary = Color(0xFF0A2866),
    primaryContainer = Color(0xFF1F2F57), onPrimaryContainer = Color(0xFFD3DFFF),
    inversePrimary = Color(0xFF2B5BD0),
    secondary = Color(0xFFB9C0CC), onSecondary = Color(0xFF242932),
    secondaryContainer = Color(0xFF2B3038), onSecondaryContainer = Color(0xFFDCE1EA),
    tertiary = Color(0xFFCDBDFF), onTertiary = Color(0xFF341D7A),
    tertiaryContainer = Color(0xFF392C63), onTertiaryContainer = Color(0xFFE8DEFF),
    background = Color(0xFF17191D), onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF17191D), onSurface = Color(0xFFECEEF2),
    surfaceVariant = Color(0xFF2A2E35), onSurfaceVariant = Color(0xFF9BA1AC),
    surfaceTint = Color(0xFF9DB8FF),
    surfaceBright = Color(0xFF2C3037), surfaceDim = Color(0xFF0B0C0E),
    surfaceContainerLowest = Color(0xFF060708), surfaceContainerLow = Color(0xFF121417),
    surfaceContainer = Color(0xFF0B0C0E), surfaceContainerHigh = Color(0xFF202329),
    surfaceContainerHighest = Color(0xFF2C3037),
    outline = Color(0xFF747B87), outlineVariant = Color(0xFF30343C),
    inverseSurface = Color(0xFFE2E5EA), inverseOnSurface = Color(0xFF2B2E34),
    error = Color(0xFFF2B8B5), onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18), onErrorContainer = Color(0xFFF9DEDC)
)

/** True when the user turned animations off (Accessibility, "Remove animations"). */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
fun LibrePodsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    m3eEnabled: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        m3eEnabled -> if (darkTheme) MaterialDarkColorScheme else MaterialLightColorScheme
        darkTheme -> AppleDarkColorScheme
        else -> AppleLightColorScheme
    }

    val context = LocalContext.current
    val reduceMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    CompositionLocalProvider(
        LocalReduceMotion provides reduceMotion,
        LocalDesignSystem provides
            if (m3eEnabled) DesignSystem.Material
            else DesignSystem.Apple
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = if (m3eEnabled) MaterialTypography else AppleTypography,
            content = content
        )
    }
}
