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

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.data.Battery
import me.kavishdevar.librepods.data.BatteryComponent
import me.kavishdevar.librepods.data.BatteryStatus
import me.kavishdevar.librepods.presentation.MaterialIcons
import me.kavishdevar.librepods.presentation.theme.LibrePodsTheme
import me.kavishdevar.librepods.presentation.theme.Radius
import me.kavishdevar.librepods.presentation.theme.Spacing
import me.kavishdevar.librepods.presentation.theme.batteryLevelColor

/**
 * Soft light on the Material home screen, behind the AirPods. Kept faint enough for text on top of it,
 * and away from the mode bar, whose glass stays white.
 */
@Composable
fun Modifier.homeGlow(): Modifier {
    val scheme = MaterialTheme.colorScheme
    val strength = if (isSystemInDarkTheme()) 0.20f else 0.14f
    return drawBehind {
        fun glow(color: Color, x: Float, y: Float, radius: Float) {
            val center = Offset(size.width * x, size.height * y)
            val r = size.width * radius
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = strength), color.copy(alpha = 0f)), center, r), r, center)
        }
        clipRect {
            glow(scheme.primary, x = 0.25f, y = 0.2f, radius = 0.75f)
            glow(scheme.tertiary, x = 0.85f, y = 0.28f, radius = 0.6f)
        }
    }
}

/** The top of the Material home screen: the AirPods and their case, with each battery level as a headline. */
@Composable
fun BatteryHero(
    batteryList: List<Battery>,
    budsRes: Int,
    caseRes: Int,
    modifier: Modifier = Modifier,
    engraving: String = ""
) {
    fun shown(component: Int): Battery? =
        batteryList.find { it.component == component }
            ?.takeIf { it.level > 0 || it.status != BatteryStatus.DISCONNECTED }

    val left = shown(BatteryComponent.LEFT)
    val right = shown(BatteryComponent.RIGHT)
    val case = shown(BatteryComponent.CASE)
    // The buds drain together, so near-equal levels read as one number.
    val together = left != null && right != null && left.status == right.status && (left.level - right.level) in -3..3

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.s, vertical = Spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.widthIn(max = 380.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.l),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                bitmap = ImageBitmap.imageResource(budsRes),
                contentDescription = stringResource(R.string.buds),
                modifier = Modifier.weight(1f)
            )
            CaseImage(caseRes, engraving, Modifier.weight(1f))
        }
        Spacer(Modifier.height(Spacing.xl))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
            if (together) {
                BatteryLevel(stringResource(R.string.buds), minOf(left.level, right.level), left.status, Modifier.weight(1f))
            } else {
                left?.let { BatteryLevel(stringResource(R.string.left), it.level, it.status, Modifier.weight(1f)) }
                right?.let { BatteryLevel(stringResource(R.string.right), it.level, it.status, Modifier.weight(1f)) }
            }
            case?.let { BatteryLevel(stringResource(R.string.case_alt), it.level, it.status, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun BatteryLevel(label: String, level: Int, status: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val charging = status == BatteryStatus.CHARGING || status == BatteryStatus.OPTIMIZED_CHARGING
    val color = batteryLevelColor(level)
    val fraction by animateFloatAsState((level / 100f).coerceIn(0f, 1f), label = "batteryLevel")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (charging) {
                Icon(
                    imageVector = MaterialIcons.bolt,
                    contentDescription = stringResource(R.string.charging),
                    modifier = Modifier.size(16.dp),
                    tint = color
                )
            }
        }
        Text(
            text = stringResource(R.string.battery_percentage, level),
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            color = scheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(Spacing.s))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .drawBehind {
                    val corner = CornerRadius(size.height / 2)
                    drawRoundRect(scheme.surfaceContainerHighest, cornerRadius = corner)
                    val width = (size.width * fraction).coerceAtLeast(size.height)
                    drawRoundRect(
                        color,
                        topLeft = Offset(if (rtl) size.width - width else 0f, 0f),
                        size = Size(width, size.height),
                        cornerRadius = corner
                    )
                }
        )
    }
}

@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview
@Composable
private fun BatteryHeroPreview() {
    LibrePodsTheme(m3eEnabled = true) {
        BatteryHero(
            batteryList = listOf(
                Battery(BatteryComponent.LEFT, 85, BatteryStatus.CHARGING),
                Battery(BatteryComponent.RIGHT, 18, BatteryStatus.NOT_CHARGING),
                Battery(BatteryComponent.CASE, 60, BatteryStatus.NOT_CHARGING)
            ),
            budsRes = R.drawable.airpods_pro_2_buds,
            caseRes = R.drawable.airpods_pro_2_case
        )
    }
}
