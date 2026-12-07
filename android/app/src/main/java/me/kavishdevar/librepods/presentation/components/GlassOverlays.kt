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

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.presentation.theme.GlassTint
import me.kavishdevar.librepods.presentation.theme.LocalChromeBackdrop
import me.kavishdevar.librepods.presentation.theme.Radius
import me.kavishdevar.librepods.presentation.theme.Spacing
import me.kavishdevar.librepods.presentation.theme.liquidGlass
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Where [StyledScaffold] draws the Material style's dialogs and sheets. Their glass shows the screen,
 * so they can't be drawn inside it, nor in a window of their own as Material's are.
 */
@Stable
class GlassOverlayHost {
    internal val overlays = mutableStateListOf<GlassOverlay>()

    /** Whether something covers the screen, which then has to be hidden from TalkBack. */
    val isOpen: Boolean get() = overlays.any { it.visible }

    internal val focusRequester = FocusRequester()
}

@Stable
internal class GlassOverlay {
    var visible by mutableStateOf(false)
    var onDismiss by mutableStateOf({})
    var content by mutableStateOf<@Composable BoxScope.(visible: Boolean) -> Unit>({})
}

/** Null outside a [StyledScaffold] in the Material style, where dialogs and sheets aren't shown. */
val LocalGlassOverlayHost = staticCompositionLocalOf<GlassOverlayHost?> { null }

/** Keeps TalkBack and keyboard focus out of this element while a dialog or sheet covers it. */
fun Modifier.hiddenBehind(host: GlassOverlayHost): Modifier = this
    .focusProperties { onEnter = { if (host.isOpen) host.focusRequester.requestFocus() } }
    .focusGroup()
    .then(if (host.isOpen) Modifier.clearAndSetSemantics { } else Modifier)

@Composable
private fun RegisterOverlay(visible: Boolean, onDismiss: () -> Unit, content: @Composable BoxScope.(visible: Boolean) -> Unit) {
    val host = LocalGlassOverlayHost.current ?: return
    val overlay = remember { GlassOverlay() }
    SideEffect {
        overlay.visible = visible
        overlay.onDismiss = onDismiss
        overlay.content = content
    }
    DisposableEffect(host) {
        host.overlays += overlay
        onDispose { host.overlays -= overlay }
    }
}

@Composable
fun GlassOverlays(host: GlassOverlayHost) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(host.isOpen) {
        if (host.isOpen) focusManager.clearFocus()
    }
    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(host.focusRequester)
            .focusProperties { onExit = { if (host.isOpen) cancelFocusChange() } }
            .focusGroup()
    ) {
        host.overlays.forEach { overlay ->
            key(overlay) { Overlay(overlay) }
        }
    }
}

@Composable
private fun Overlay(overlay: GlassOverlay) {
    // Added only while visible, so it comes before the navigation's own back handler.
    if (overlay.visible) BackHandler { overlay.onDismiss() }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(overlay.visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .pointerInput(overlay) { detectTapGestures { if (overlay.visible) overlay.onDismiss() } }
            )
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            overlay.content(this, overlay.visible)
        }
    }
}

/** The frosted body of a dialog or sheet: heavy blur and enough tint for paragraphs of text. */
@Composable
private fun Modifier.overlayGlass(cornerRadius: Dp): Modifier {
    val scheme = MaterialTheme.colorScheme
    val tint = GlassTint(scheme.surfaceContainerHigh, listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.error), floor = 0.6f)
    return this
        .shadow(24.dp, RoundedCornerShape(cornerRadius))
        .liquidGlass(listOfNotNull(LocalChromeBackdrop.current), tint, cornerRadius, blur = 20.dp, bevel = 20.dp)
        // Taps on the body must not reach the scrim.
        .pointerInput(Unit) { detectTapGestures { } }
}

/** A question with two answers. [destructive] marks the confirming one as deleting something. */
@Composable
fun GlassDialog(
    visible: Boolean,
    title: String,
    message: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false
) {
    RegisterOverlay(visible, onDismiss) { shown ->
        // It can still be tapped while it fades out.
        val dismiss = { if (shown) onDismiss() }
        AnimatedVisibility(
            visible = shown,
            modifier = Modifier
                .align(Alignment.Center)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(Spacing.xl),
            enter = scaleIn(initialScale = 0.92f) + fadeIn(),
            exit = scaleOut(targetScale = 0.96f) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .semantics {
                        paneTitle = title
                        dismiss {
                            onDismiss()
                            true
                        }
                    }
                    .overlayGlass(Radius.card)
                    .padding(Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.l)
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                )
                Row(modifier = Modifier.align(Alignment.End)) {
                    TextButton(onClick = dismiss) {
                        Text(dismissText, style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = { if (shown) onConfirm() }) {
                        Text(
                            text = confirmText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified
                        )
                    }
                }
            }
        }
    }
}

/** A sheet that floats above the bottom edge. Drag its handle down, tap outside or go back to close it. */
@Composable
fun GlassSheet(
    visible: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    RegisterOverlay(visible, onDismiss) { shown ->
        // It can still be tapped while it fades out.
        val dismiss = { if (shown) onDismiss() }
        AnimatedVisibility(
            visible = shown,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(Spacing.s),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            val scope = rememberCoroutineScope()
            val drag = remember { Animatable(0f) }
            val closeDistance = with(LocalDensity.current) { 96.dp.toPx() }
            val closeLabel = stringResource(R.string.close)
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    .semantics {
                        paneTitle = title
                        dismiss(closeLabel) {
                            onDismiss()
                            true
                        }
                    }
                    .overlayGlass(Radius.card)
                    .padding(horizontal = Spacing.l)
                    .padding(bottom = Spacing.l)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
                            },
                            onDragStopped = { velocity ->
                                if (drag.value > closeDistance || velocity > 1200f) dismiss() else drag.animateTo(0f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(32.dp, 4.dp)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), CircleShape)
                    )
                }
                content()
            }
        }
    }
}
