// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.ThemeShape
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.AppVisuals
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.LocalAppVisuals

/**
 * Chip shape: the side touching the bar is almost straight, so the chip reads as part of the bar;
 * the free side is fully rounded. Walking times are free-floating pills. The theme's corner scale
 * and cut-corner styles apply, square themes get square chips.
 * [tucked] (build 74): the contact side lies under a filled bar and is not seen, so all corners are
 * the free kind; where a strongly rounded bar curves away, the chip's sides run on underneath it.
 */
internal fun timelineClockChipShape(visuals: AppVisuals, placement: TimelineClockPlacement, tucked: Boolean = false): CornerBasedShape {
    val scale = visuals.radiusScale
    val outer = (10f * scale).dp
    val contact = if (tucked) outer else (3f * scale).dp
    val (top, bottom) = when (placement) {
        TimelineClockPlacement.ABOVE_BAR -> outer to contact
        TimelineClockPlacement.BELOW_BAR -> contact to outer
        else -> outer to outer
    }
    return if (visuals.theme?.shapeStyle == ThemeShape.CUT) CutCornerShape(top * .55f, top * .55f, bottom * .55f, bottom * .55f)
    else RoundedCornerShape(top, top, bottom, bottom)
}

/** Cut out the live ride silhouettes once for the whole column of time frames. */
internal fun Modifier.excludeTimelineBars(shape: Shape, bounds: () -> List<Rect>): Modifier = drawWithCache {
    val bars = Path()
    for (bar in bounds()) {
        val outline = Path().apply { addOutline(shape.createOutline(bar.size, layoutDirection, this@drawWithCache)) }
        bars.addPath(outline, bar.topLeft)
    }
    onDrawWithContent {
        if (bars.isEmpty) drawContent()
        else clipPath(bars, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
    }
}

/** Surface, contour, ink and border width shared by time chips and walk frames. */
internal data class TimelineChipColors(val container: Color, val contour: Color, val ink: Color, val border: Dp)

/** A stable width based on the original clock and insets, even as the digits change. */
@Composable internal fun rememberTimelineClockWidth(barWidth: Dp, padding: Dp): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
    val density = LocalDensity.current
    return remember(measurer, style, density, barWidth, padding) {
        val textWidth = measurer.measure("88:88", style, maxLines = 1, softWrap = false).size.width
        with(density) { (textWidth.toDp() + padding * 2).coerceAtMost(barWidth) * .75f }
    }
}

@Composable internal fun timelineClockStyle(vehicle: Boolean): TextStyle {
    val base = MaterialTheme.typography.labelMedium
    return base.copy(
        fontSize = base.fontSize * .9f,
        fontWeight = if (vehicle) FontWeight.Bold else FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )
}

/**
 * The contour speaks the app theme's border language: the bar's line colour at the bars' 60 % (as the
 * App-Theme bars draw it) when [accent] names a bar, the theme's ink outline in graphic designs, the
 * theme's border width. Without a bar the contour and ink are the quieter variants.
 */
@Composable internal fun timelineChipColors(accent: Color?): TimelineChipColors {
    val scheme = MaterialTheme.colorScheme
    val visuals = LocalAppVisuals.current
    val opaque = scheme.background.copy(alpha = 1f)
    val raised = if (scheme.background.luminance() > .5f) scheme.surfaceContainerLowest else scheme.surfaceContainerHighest
    val container = raised.compositeOver(opaque)
    val contour = when {
        visuals.theme.chartGraphicBorder() -> scheme.outline
        accent != null -> accent.copy(alpha = .6f)
        else -> scheme.outlineVariant
    }.compositeOver(container)
    return TimelineChipColors(container, contour, if (accent == null) scheme.onSurfaceVariant else scheme.onSurface,
        visuals.theme.chartBorderWidth().coerceAtMost(2.dp))
}

/** Build 180 · the two ends of a journey in the chart: the first vehicle's departure and the last vehicle's arrival. */
enum class TimelineClockEnd { START, DESTINATION }

/** Which end of [trip] the time with [key] marks (walks before and after do not count), or null. */
fun timelineClockEnd(trip: dev.ambivalenton.openv.data.model.Trip, key: String): TimelineClockEnd? {
    val first = trip.segments.indexOfFirst { !it.isWalk }
    if (first < 0) return null
    val last = trip.segments.indexOfLast { !it.isWalk }
    return when (key) {
        "ride-start-$first" -> TimelineClockEnd.START
        "ride-end-$last" -> TimelineClockEnd.DESTINATION
        else -> null
    }
}

/** The two accent colours of the journey's ends. */
internal data class TimelineEndAccents(val start: Color, val destination: Color) {
    fun of(end: TimelineClockEnd?) = when (end) { TimelineClockEnd.START -> start; TimelineClockEnd.DESTINATION -> destination; null -> null }
}

/**
 * Build 180 · start and destination take two accents of the theme instead of a bar's line colour, so they stand
 * apart from every bar design (filled, outlined, striped, …) and line colour: the start the primary colour, the
 * destination the tertiary one. Where a palette has no second hue (tertiary and secondary as close to the primary
 * as in many single-colour themes), the destination turns the primary's hue by 150°; greys stay grey.
 */
internal fun timelineEndAccents(primary: Color, secondary: Color, tertiary: Color): TimelineEndAccents {
    fun far(a: Color, b: Color): Boolean {
        val dr = a.red - b.red; val dg = a.green - b.green; val db = a.blue - b.blue
        return kotlin.math.sqrt(dr * dr + dg * dg + db * db) > .22f
    }
    val destination = when {
        far(tertiary, primary) -> tertiary
        far(secondary, primary) -> secondary
        else -> {
            val hct = dev.ambivalenton.openv.color.utilities.Hct.fromInt(primary.toArgb())
            if (hct.chroma < 12.0) primary
            else Color(dev.ambivalenton.openv.color.utilities.Hct.from((hct.hue + 150.0) % 360.0, hct.chroma, hct.tone).toInt())
        }
    }
    return TimelineEndAccents(primary, destination)
}

@Composable internal fun rememberTimelineEndAccents(): TimelineEndAccents {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme.primary, scheme.secondary, scheme.tertiary) { timelineEndAccents(scheme.primary, scheme.secondary, scheme.tertiary) }
}

/**
 * Build 180 · a chip of an end time, lightly raised: its surface takes a faint tint of [accent], the contour the
 * accent itself (graphic designs keep their ink outline), the digits the accent at a readable tone (AA on the chip).
 */
internal fun TimelineChipColors.emphasised(accent: Color, graphicBorder: Boolean): TimelineChipColors {
    val tinted = androidx.compose.ui.graphics.lerp(container, accent.copy(alpha = 1f), TIMELINE_END_TINT).compositeOver(container)
    return TimelineChipColors(tinted, if (graphicBorder) contour else accent.copy(alpha = 1f).compositeOver(tinted),
        timelineEndInk(accent, tinted), maxOf(border, 1.5.dp))
}

/** The accent as a readable ink on [background] (contrast at least 4.5:1). */
internal fun timelineEndInk(accent: Color, background: Color): Color =
    Color(dev.ambivalenton.openv.ui.theme.readableForeground(accent.copy(alpha = 1f).toArgb().toLong() and 0xffffffffL,
        background.copy(alpha = 1f).toArgb().toLong() and 0xffffffffL).toInt())

/** How strongly an end chip's surface takes its accent. */
internal const val TIMELINE_END_TINT = .16f

/**
 * The digits of a chart time. An actually changed time rolls in with a short spring (new delay or
 * caught-up delay); "Bewegung reduzieren" swaps it without motion. [vehicle] times are bold.
 */
@Composable internal fun TimelineClockText(text: String, ink: Color, vehicle: Boolean, modifier: Modifier = Modifier) {
    val quiet = LocalAppSettings.current.reduceMotion
    @Composable
    fun Clock(value: String) = FittedText(
        value,
        style = timelineClockStyle(vehicle),
        color = ink,
        maxLines = 1,
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        if (quiet) Clock(text)
        else AnimatedContent(
            text,
            transitionSpec = {
                // Later time: the new value comes from below; earlier: from above.
                val later = targetState > initialState
                (slideInVertically(spring(dampingRatio = .62f, stiffness = 520f)) { if (later) it else -it } + fadeIn())
                    .togetherWith(slideOutVertically(spring(dampingRatio = .9f, stiffness = 700f)) { if (later) -it else it } + fadeOut())
            },
            contentAlignment = Alignment.Center,
            label = "timeline-clock",
        ) { Clock(it) }
    }
}

/**
 * One vehicle time of the comparison chart as a chip (build 73), flush on its bar edge.
 *
 * No drop shadow of its own. The chip's surface continues [tuck] under its filled bar, which
 * is drawn on top and casts the shadow, so the contour ends under the bar instead of meeting a rounded
 * bar end with square corners. The layout box is unchanged (it still ends exactly at the bar edge).
 *
 * [modifier] gives the visible label box. The tuck extends its surface under the adjoining ride.
 */
@Composable
internal fun TimelineClockChip(
    text: String,
    placement: TimelineClockPlacement,
    accent: Color?,
    modifier: Modifier,
    tuckPx: (() -> Float)? = null,
    /** Build 180: the accent of a journey end (start or destination), which raises the chip lightly. */
    emphasis: Color? = null,
) {
    val visuals = LocalAppVisuals.current
    val plain = timelineChipColors(accent)
    val colors = if (emphasis == null) plain else plain.emphasised(emphasis, visuals.theme.chartGraphicBorder())
    val shape = remember(visuals, placement, tuckPx != null) { timelineClockChipShape(visuals, placement, tuckPx != null) }
    Box(
        modifier.drawWithCache {
            val under = tuckPx?.invoke() ?: 0f
            val stroke = colors.border.toPx()
            val full = Size(size.width, size.height + under)
            val surface = shape.createOutline(full, layoutDirection, this)
            val border = shape.createOutline(
                Size((full.width - stroke).coerceAtLeast(0f), (full.height - stroke).coerceAtLeast(0f)),
                layoutDirection,
                this,
            )
            onDrawBehind {
                translate(0f, if (placement == TimelineClockPlacement.BELOW_BAR) -under else 0f) {
                    drawOutline(surface, colors.container)
                    translate(stroke / 2f, stroke / 2f) {
                        drawOutline(border, colors.contour, style = Stroke(stroke))
                    }
                }
            }
        }.clipToBounds().padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        TimelineClockText(text, colors.ink, vehicle = accent != null)
    }
}
