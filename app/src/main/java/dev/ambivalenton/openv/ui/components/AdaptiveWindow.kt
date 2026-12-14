// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings

/** Classify the app window before IME padding. The keyboard must never move a tab to another edge. */
internal data class WindowLayout(val band: Int, val short: Boolean, val landscape: Boolean,
    val floating: Boolean, val rail: Boolean)

internal fun windowLayout(width: Dp, height: Dp, multiWindow: Boolean): WindowLayout {
    val band = when {
        width >= 1200.dp -> 3
        width >= 840.dp -> 2
        width >= 600.dp -> 1
        else -> 0
    }
    val short = height < 480.dp
    return WindowLayout(band, short, width > height, multiWindow,
        band >= 2 || (short && width >= 440.dp))
}

internal val LocalWindowLayout = compositionLocalOf { windowLayout(360.dp, 800.dp, false) }

/** Use a single live tree. A new resize interrupts the spring without starting a second pager or map. */
@Composable
internal fun Modifier.windowMotion(side: Float = 0f, layoutKey: Any = LocalWindowLayout.current,
    enter: Boolean = false): Modifier {
    val quiet = LocalAppSettings.current.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val pulse = remember { Animatable(if (enter && !quiet) 1f else 0f) }
    var previous by remember { mutableStateOf(layoutKey) }
    LaunchedEffect(layoutKey, quiet) {
        val changed = previous != layoutKey
        previous = layoutKey
        if (quiet) pulse.snapTo(0f)
        else if (changed || pulse.value != 0f) {
            if (changed) pulse.snapTo(1f)
            pulse.animateTo(0f, spring(dampingRatio = .82f, stiffness = if (side > 0) 230f else 305f))
        }
    }
    return graphicsLayer {
        val t = if (quiet) 0f else pulse.value
        translationX = side * t * 22.dp.toPx()
        translationY = t * (if (side == 0f) 12.dp else 5.dp).toPx()
        scaleX = 1f - .018f * t
        scaleY = scaleX
        alpha = (1f - .16f * t).coerceIn(0f, 1f)
    }
}

/** Limits the reading width while leaving wallpaper and edge gestures at full width. */
@Composable
internal fun ReadingPane(max: Dp, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = max).fillMaxSize(), content = content)
    }
}

internal val SidePillWidth = 94.dp

@Composable
internal fun SidePill(tabs: List<PillDestination>, selected: Int, onSelect: (Int) -> Unit) {
    val quiet = LocalAppSettings.current.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val step = if (LocalWindowLayout.current.short) 64.dp else 78.dp
    val position by animateDpAsState(step * selected, if (quiet) snap() else
        spring(dampingRatio = .76f, stiffness = 330f), label = "rail-selection")
    val scheme = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(selected, scroll.maxValue) {
        if (scroll.maxValue > 0) scroll.scrollTo(scroll.maxValue * selected / (tabs.size - 1).coerceAtLeast(1))
    }
    Surface(Modifier.width(SidePillWidth).padding(horizontal = 5.dp)
        .testTag("side-pill"), shape = RoundedCornerShape(34.dp),
        color = scheme.surfaceContainer, shadowElevation = 4.dp) {
        Box(Modifier.verticalScroll(scroll).padding(5.dp)) {
            Box(Modifier.offset(y = position).fillMaxWidth().height(step).padding(vertical = 2.dp)
                .background(scheme.secondaryContainer, CircleShape))
            Column(Modifier.selectableGroup()) {
                tabs.forEachIndexed { index, tab ->
                    val active = index == selected
                    val ink = if (active) scheme.onSecondaryContainer else scheme.onSurfaceVariant
                    Column(Modifier.fillMaxWidth().height(step).clip(CircleShape)
                        .selectable(active, role = Role.Tab, onClick = { onSelect(index) }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        PillDestinationIcon(tab, ink, Modifier.size(24.dp), selected = active)
                        FittedText(tab.label, Modifier.padding(horizontal = 3.dp),
                            color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}
