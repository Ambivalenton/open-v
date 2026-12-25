// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.components.AppText as Text
import dev.ambivalenton.openv.ui.theme.appCorner

/** The remembered stairs and the one answer after a ride. Null in the floating bubble and in previews. */
class PlatformExitActions(val memory: PlatformExitMemory, val onAnswer: (ExitReport) -> Unit, val onSkip: (ExitPlace) -> Unit)

val LocalPlatformExits = staticCompositionLocalOf<PlatformExitActions?> { null }

/** "Vorn einsteigen" with the reason, or why the remembered stairs do not help today. Nothing without a report. */
@Composable fun ExitTipLine(ride: TripSegment, boarding: Boolean, modifier: Modifier = Modifier) {
    val memory = LocalPlatformExits.current?.memory ?: return
    val scheme = MaterialTheme.colorScheme; val type = MaterialTheme.typography
    val tip = remember(memory, ride, boarding) { exitTip(memory, ride, boarding) }
    if (tip == null) {
        if (remember(memory, ride) { memory.movedAway(ride) })
            Text(tr("Anderes Ankunftsgleis: Die gemerkte Treppe gilt heute nicht."), modifier.testTag("exit-moved"),
                style = type.bodySmall, color = scheme.onSurfaceVariant)
        return
    }
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("exit-tip"), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AppIcon(R.drawable.ic_stairs, null, Modifier.size(20.dp), tint = scheme.primary)
        Column(Modifier.weight(1f)) {
            Text(tip.title, style = type.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(tip.detail, style = type.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

/** The tip for the step in focus: the ride to board next, or the ride the person sits in. */
@Composable fun JourneyExitHint(session: PinnedJourneySession, focus: JourneyFocus) {
    val index = focus.legIndex ?: -1
    val leg = session.trip.segments.getOrNull(index)
    val riding = leg != null && !leg.isWalk && !focus.boarding
    val ride = if (leg != null && !leg.isWalk) leg else session.trip.segments.drop(index + 1).firstOrNull {
        !it.isWalk && !it.delay.cancelled && stationRideKey(it) !in session.completedRideKeys }
    if (ride != null) ExitTipLine(ride, boarding = !riding)
}

/** After the arrival the question stands on the overview until it is answered, closed or a few hours old. */
fun exitQuestionItem(list: LazyListScope, actions: PlatformExitActions?) {
    if (actions == null || actions.memory.pending.isEmpty()) return
    list.item(key = "exit-question") { ExitQuestion(rememberJourneyNow(), null) }
}

/** One quiet question about the last ride. With [session] only for a ride of that journey (during a transfer). */
@Composable fun ExitQuestion(now: Long, session: PinnedJourneySession?) {
    val actions = LocalPlatformExits.current ?: return
    val place = actions.memory.question(now) ?: return
    if (session != null && session.trip.segments.none { !it.isWalk && stationRideKey(it) == place.rideKey }) return
    var open by rememberSaveable(place.rideKey) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().testTag("exit-question"), shape = appCorner(18.dp), color = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppIcon(R.drawable.ic_stairs, null, Modifier.size(20.dp))
                Text(tr("Wo war die Treppe in %1\$s?", place.station), Modifier.weight(1f).padding(end = 8.dp),
                    style = MaterialTheme.typography.titleSmall)
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                // The card's own ink: the accent is not readable on every design's container.
                val ink = ButtonDefaults.textButtonColors(contentColor = scheme.onSecondaryContainer)
                TextButton({ actions.onSkip(place) }, Modifier.testTag("exit-skip"), colors = ink) { Text(tr("Nicht jetzt")) }
                TextButton({ open = true }, Modifier.testTag("exit-answer"), colors = ink) { Text(tr("Kurz angeben")) }
            }
        }
    }
    if (open) ExitReportDialog(place, null, { open = false; actions.onAnswer(it) }, { open = false })
}

/**
 * Three taps: the part of the train, the side of the doors, how far the stairs were. Only from the middle of the train
 * the way to the stairs is not obvious and is asked as well. Train, station and platforms are already known.
 */
@Composable fun ExitReportDialog(place: ExitPlace, initial: ExitReport?, onSave: (ExitReport) -> Unit, onDismiss: () -> Unit) {
    var zone by rememberSaveable { mutableStateOf(initial?.zone) }
    var side by rememberSaveable { mutableStateOf(initial?.side) }
    var distance by rememberSaveable { mutableStateOf(initial?.distance) }
    var chosenWay by rememberSaveable { mutableStateOf(initial?.towards) }
    val away = distance != null && distance != StairsDistance.HERE
    val way = if (away) zone?.let(::impliedDirection) ?: chosenWay else null
    val scheme = MaterialTheme.colorScheme; val type = MaterialTheme.typography
    AppAlertDialog(onDismissRequest = onDismiss, modifier = Modifier.testTag("exit-dialog"),
        title = { FittedText(tr("Treppe merken"), style = type.headlineSmall, maxLines = 2) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(placeLine(place), style = type.bodyMedium, color = scheme.onSurfaceVariant)
                ExitPicture(zone, side, distance, way, Modifier.fillMaxWidth().height(92.dp).clearAndSetSemantics {})
                // In the order of the picture: the train drives to the right.
                ExitChoice(tr("Wo im Zug bist du ausgestiegen?"), listOf(TrainZone.REAR, TrainZone.MIDDLE, TrainZone.FRONT), zone, { it.title() }, "zone") { zone = it }
                ExitChoice(tr("Auf welcher Seite, in Fahrtrichtung?"), ExitSide.entries, side, { it.title() }, "side") { side = it }
                ExitChoice(tr("Wie weit war die Treppe?"), StairsDistance.entries, distance, { it.title() }, "distance") { distance = it }
                if (away && zone == TrainZone.MIDDLE) ExitChoice(tr("In welche Richtung?"), listOf(StairsDirection.BEHIND, StairsDirection.AHEAD),
                    chosenWay, { it.title() }, "way") { chosenWay = it }
            }
        },
        confirmButton = {
            val z = zone; val s = side; val d = distance
            TextButton({ if (z != null && s != null && d != null) onSave(ExitReport(place, z, s, d, way)) }, Modifier.testTag("exit-save"),
                enabled = z != null && s != null && d != null && (!away || way != null)) { Text(tr("Merken")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(tr("Abbrechen")) } })
}

/** "RE1 aus Bochum Hbf · Essen Hbf, Gleis 2" */
internal fun placeLine(place: ExitPlace): String {
    val from = tr("%1\$s aus %2\$s", place.line, place.approach ?: place.boardStation)
    return listOfNotNull(from, listOfNotNull(place.station, platformName(place.platform, place.lineType)).joinToString(", ")).joinToString(" · ")
}

@Composable private fun <T> ExitChoice(question: String, options: List<T>, selected: T?, label: (T) -> String, tag: String, onSelect: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme; val type = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(question, Modifier.semantics { heading() }, style = type.labelLarge)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, option ->
                val on = option == selected
                Surface(Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag("exit-$tag-$i")
                    .selectable(on, role = Role.RadioButton) { onSelect(option) }, shape = appCorner(14.dp),
                    color = if (on) scheme.primary else scheme.surfaceContainerHighest,
                    contentColor = if (on) scheme.onPrimary else scheme.onSurface,
                    border = if (on) null else BorderStroke(1.dp, scheme.outlineVariant)) {
                    Box(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                        FittedText(label(option), style = type.labelLarge, maxLines = 2)
                    }
                }
            }
        }
    }
}

/** The answer as a small plan from above: the train drives to the right, the platform lies on the chosen side. */
@Composable private fun ExitPicture(zone: TrainZone?, side: ExitSide?, distance: StairsDistance?, way: StairsDirection?, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val platform = scheme.surfaceContainerHighest; val body = scheme.outlineVariant; val accent = scheme.primary; val ink = scheme.onSurfaceVariant
    Canvas(modifier) {
        val gap = 4.dp.toPx(); val nose = 16.dp.toPx()
        val carWidth = (size.width - nose - gap * 2) / 3f
        val trackHeight = 26.dp.toPx(); val strip = (size.height - trackHeight) / 2f - 4.dp.toPx()
        val trainTop = (size.height - trackHeight) / 2f
        fun drawStrip(top: Float, on: Boolean) = drawRoundRect(if (on) platform else platform.copy(alpha = .35f), Offset(0f, top), Size(size.width, strip), CornerRadius(8.dp.toPx()))
        // Facing right, the left-hand side of the train is the upper one.
        drawStrip(0f, side == ExitSide.LEFT)
        drawStrip(size.height - strip, side == ExitSide.RIGHT)
        fun carLeft(z: TrainZone) = (2 - z.ordinal) * (carWidth + gap)
        for (z in TrainZone.entries) drawRoundRect(if (z == zone) accent else body, Offset(carLeft(z), trainTop), Size(carWidth, trackHeight), CornerRadius(6.dp.toPx()))
        // The direction of travel.
        val tip = size.width - 2.dp.toPx(); val mid = size.height / 2f; val arm = 6.dp.toPx()
        drawLine(ink, Offset(tip - arm, mid - arm), Offset(tip, mid), 2.5.dp.toPx(), StrokeCap.Round)
        drawLine(ink, Offset(tip - arm, mid + arm), Offset(tip, mid), 2.5.dp.toPx(), StrokeCap.Round)
        if (zone == null || side == null) return@Canvas
        val door = carLeft(zone) + carWidth / 2f
        val y = if (side == ExitSide.LEFT) strip / 2f else size.height - strip / 2f
        val steps = when (distance) { null -> null; StairsDistance.HERE -> 0f; StairsDistance.SOME -> 1f; StairsDistance.FAR -> 2f }
        val stairs = when {
            steps == null || (steps > 0f && way == null) -> null
            steps == 0f -> door + 16.dp.toPx()
            else -> (door + (if (way == StairsDirection.AHEAD) 1 else -1) * steps * (carWidth + gap)).coerceIn(14.dp.toPx(), size.width - 14.dp.toPx())
        }
        if (stairs != null) drawLine(ink, Offset(door, y), Offset(stairs, y), 2.dp.toPx(), StrokeCap.Round,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
        drawCircle(accent, 5.dp.toPx(), Offset(door, y))
        if (stairs != null) {
            drawCircle(platform, 13.dp.toPx(), Offset(stairs, y))
            drawStairs(ink, Offset(stairs, y), 16.dp.toPx())
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStairs(color: Color, center: Offset, side: Float) {
    val step = side / 3f
    repeat(3) { i ->
        drawRect(color, Offset(center.x - side / 2f + i * step, center.y + side / 2f - (i + 1) * step), Size(step, (i + 1) * step))
    }
}

/** "Treppen merken" in Einstellungen → Unterwegs: on or off, what is remembered, correct or delete it. */
@Composable internal fun PlatformExitSettings(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, exits: List<ExitReport>,
    onAnswer: (ExitReport) -> Unit, onRemove: (ExitPlace) -> Unit, onClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme; val type = MaterialTheme.typography
    var all by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf<ExitReport?>(null) }
    dev.ambivalenton.openv.ui.screens.SettingsFrame(tr("Treppen am Gleis"), "settings-platform-exits") {
        ToggleRow(tr("Treppen merken"),
            tr("Nach einer Bahnfahrt gibst du einmal an, wo du ausgestiegen bist und wie weit die Treppe war. Bei der nächsten Fahrt nennt der Reisebegleiter den besten Einstieg. Nur auf diesem Gerät."),
            settings.rememberExits) { on -> update { it.copy(rememberExits = on) } }
        if (exits.isEmpty()) return@SettingsFrame
        for (report in if (all) exits else exits.take(EXITS_SHOWN)) Row(Modifier.fillMaxWidth().testTag("exit-row"), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull(report.place.station, platformName(report.place.platform, report.place.lineType)).joinToString(" · "), style = type.bodyLarge)
                Text(tr("%1\$s aus %2\$s", report.place.line, listOfNotNull(report.place.boardStation,
                    platformName(report.place.boardPlatform, report.place.lineType)).joinToString(", ")), style = type.bodySmall, color = scheme.onSurfaceVariant)
                Text(report.bestZone.boardingText() + " · " + report.side.exitText(), style = type.bodySmall, color = scheme.onSurfaceVariant)
            }
            IconButton({ edited = report }, Modifier.testTag("exit-edit")) { AppIcon(R.drawable.ic_edit, tr("Treppe in %1\$s ändern", report.place.station)) }
            IconButton({ onRemove(report.place) }, Modifier.testTag("exit-remove")) { AppIcon(R.drawable.ic_delete, tr("Treppe in %1\$s löschen", report.place.station)) }
        }
        FlowRow {
            if (!all && exits.size > EXITS_SHOWN) TextButton({ all = true }) { Text(tr("Alle %1\$s anzeigen", exits.size)) }
            TextButton({ confirm = true }, Modifier.testTag("exit-clear")) { Text(tr("Alle Treppen löschen")) }
        }
    }
    edited?.let { report -> ExitReportDialog(report.place, report, { edited = null; onAnswer(it) }, { edited = null }) }
    if (confirm) AppAlertDialog(onDismissRequest = { confirm = false }, title = { Text(tr("Alle Treppen löschen?")) },
        text = { Text(tr("Der Reisebegleiter fragt dann nach der nächsten Fahrt wieder.")) },
        confirmButton = { TextButton({ confirm = false; onClear() }, Modifier.testTag("exit-clear-confirm")) { Text(tr("Löschen"), color = scheme.error) } },
        dismissButton = { TextButton({ confirm = false }) { Text(tr("Behalten")) } })
}

private const val EXITS_SHOWN = 5
