// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.AppBackupCodec
import dev.ambivalenton.openv.ui.OverviewUiState
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.JourneySettings
import dev.ambivalenton.openv.ui.screens.OverviewScreen
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** "Treppen merken": what is remembered on its own, when it applies, and the one question after a ride. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlatformExitsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val now = System.currentTimeMillis() / 60_000 * 60_000
    private val min = 60_000L
    private fun stop(name: String, n: Int) = Location(name, "de:05911:$n", 51.4 + n / 1000.0, 7.2, "VRR", LocationKind.STOP)
    private val dortmund = stop("Dortmund Hbf", 1); private val bochum = stop("Bochum Hbf", 2)
    private val essen = stop("Essen Hbf", 3); private val muelheim = stop("Mülheim Hbf", 4); private val duisburg = stop("Duisburg Hbf", 5)

    private fun ride(from: Location, via: Location, to: Location, platform: String? = "2", line: String = "RE1", direction: String = "Aachen Hbf",
        type: LineType = LineType.REGIONAL, start: Long = now - 20 * min, end: Long = now - min) =
        TripSegment("$line-${from.name}", from, to, start, end, type, line, direction = direction, departurePlatform = "10", arrivalPlatform = platform,
            stops = listOf(from, via, to).distinct().map { Stopover(it) })
    private val west = ride(dortmund, bochum, essen)
    private fun report(ride: TripSegment, zone: TrainZone, distance: StairsDistance, way: StairsDirection? = null, side: ExitSide = ExitSide.LEFT) =
        ExitReport(ride.exitPlace(now)!!, zone, side, distance, way)

    @Test fun theBestPartOfTheTrainFollowsFromOneAnswer() {
        // "Vorn links ausgestiegen, die Treppe war sehr weit weg": the stairs are at the rear.
        assertEquals(TrainZone.REAR, report(west, TrainZone.FRONT, StairsDistance.FAR).bestZone)
        assertEquals(TrainZone.MIDDLE, report(west, TrainZone.FRONT, StairsDistance.SOME).bestZone)
        assertEquals(TrainZone.FRONT, report(west, TrainZone.REAR, StairsDistance.FAR).bestZone)
        assertEquals(TrainZone.MIDDLE, report(west, TrainZone.MIDDLE, StairsDistance.HERE).bestZone)
        assertEquals(TrainZone.FRONT, report(west, TrainZone.MIDDLE, StairsDistance.FAR, StairsDirection.AHEAD).bestZone)
        assertEquals(TrainZone.REAR, report(west, TrainZone.MIDDLE, StairsDistance.SOME, StairsDirection.BEHIND).bestZone)
    }

    @Test fun aReportHoldsOnlyForTheSamePlatformAndTheSameApproach() {
        val memory = PlatformExitMemory().answered(report(west, TrainZone.FRONT, StairsDistance.FAR))
        assertNotNull(memory.reportFor(west))
        // Boarded one station later, and another line on the same tracks: the train still comes in the same way.
        assertNotNull(memory.reportFor(ride(bochum, bochum, essen)))
        assertNotNull(memory.reportFor(ride(dortmund, bochum, essen, line = "RE11", direction = "Düsseldorf Hbf")))
        // From the other side the front is the other end of the platform.
        assertNull(memory.reportFor(ride(duisburg, muelheim, essen, direction = "Hamm")))
        assertNull(memory.reportFor(ride(dortmund, bochum, essen, platform = "7")))
        assertNull(memory.reportFor(ride(dortmund, bochum, essen, platform = null)))
        assertNull(memory.reportFor(ride(dortmund, bochum, essen, type = LineType.SUBURBAN, line = "S1")))
        assertNull(memory.reportFor(ride(dortmund, essen, bochum)))
        // Without a stop list only the same line in the same direction counts.
        assertNotNull(memory.reportFor(west.copy(stops = emptyList())))
        assertNull(memory.reportFor(west.copy(stops = emptyList(), direction = "Hamm")))
        // Neither buses nor cancelled rides are remembered.
        assertNull(west.copy(lineType = LineType.BUS).exitPlace(now))
        assertNull(west.copy(delay = DelayInfo(cancelled = true)).exitPlace(now))
    }

    @Test fun aChangedPlatformSaysSoInsteadOfGivingAWrongTip() {
        val memory = PlatformExitMemory().answered(report(west, TrainZone.FRONT, StairsDistance.HERE))
        val moved = west.copy(arrivalPlatform = "7", plannedArrivalPlatform = "2")
        assertNull(exitTip(memory, moved, boarding = true))
        assertTrue(memory.movedAway(moved))
        assertFalse(memory.movedAway(west))
        assertFalse(PlatformExitMemory().movedAway(moved))
    }

    @Test fun oneAnswerPerPlaceAndNoSecondQuestion() {
        val place = west.exitPlace(now)!!
        val asked = PlatformExitMemory().alighted(place)
        assertEquals(place, asked.question(now))
        assertNull(asked.question(now + 7 * 3_600_000L))
        val known = asked.answered(report(west, TrainZone.FRONT, StairsDistance.FAR))
        assertNull(known.question(now))
        assertNull(known.alighted(place.copy(rideKey = "tomorrow")).question(now))
        // A correction replaces the first answer.
        val corrected = known.answered(report(west, TrainZone.MIDDLE, StairsDistance.HERE))
        assertEquals(1, corrected.reports.size); assertEquals(TrainZone.MIDDLE, corrected.reportFor(west)!!.bestZone)
        // Closed twice: not asked again.
        val twice = asked.skip(place).alighted(place).skip(place)
        assertNull(twice.alighted(place).question(now))
        // "Ich bin noch im Fahrzeug" takes the question back.
        assertNull(asked.stillAboard(setOf(place.rideKey)).question(now))
        var many = PlatformExitMemory()
        repeat(300) { i -> many = many.answered(ExitReport(place.copy(stationKey = "s$i"), TrainZone.FRONT, ExitSide.LEFT, StairsDistance.HERE)) }
        assertEquals(PlatformExitMemory.MAX_REPORTS, many.reports.size); assertEquals("s299", many.reports.first().place.stationKey)
    }

    private fun session(vararg rides: TripSegment, completed: Set<String> = emptySet(), saving: Boolean = false) = PinnedJourneySession(id = "j",
        favorite = Favorite("f", "Arbeit", rides.last().destination), query = JourneyQuery(rides.first().origin, rides.last().destination, now),
        initialTrip = Trip("t", rides.toList(), "VRR", now), routing = AppSettings(powerSaving = saving), completedRideKeys = completed)

    @Test fun finishedRidesAreNoticedFromTheCompanionAlone() {
        val second = ride(essen, muelheim, duisburg, line = "S1", type = LineType.SUBURBAN, start = now + 5 * min, end = now + 25 * min)
        val observer = AlightingObserver()
        val riding = session(west, second)
        assertEquals(AlightingObserver.Change(), observer.onState(PinnedJourneyState(riding), now))
        val key = stationRideKey(west)
        val done = observer.onState(PinnedJourneyState(riding.copy(completedRideKeys = setOf(key))), now)
        assertEquals(listOf("Essen Hbf"), done.alighted.map { it.station })
        assertEquals("2", done.alighted.single().platform); assertEquals("10", done.alighted.single().boardPlatform)
        assertEquals("Bochum Hbf", done.alighted.single().approach)
        // Withdrawn, then finished again.
        assertEquals(setOf(key), observer.onState(PinnedJourneyState(riding), now).stillAboard)
        observer.onState(PinnedJourneyState(riding.copy(completedRideKeys = setOf(key))), now)
        // Arrived at the destination: only the last ride is new.
        val arrived = observer.onState(PinnedJourneyState(arrival = JourneyArrival("j", "", now)), now)
        assertEquals(listOf("Duisburg Hbf"), arrived.alighted.map { it.station })
        // A journey given up long before its end asks nothing.
        observer.onState(PinnedJourneyState(riding), now)
        assertEquals(AlightingObserver.Change(), observer.onState(PinnedJourneyState(), now))
        // Without location the timetable ends the ride.
        val timetable = AlightingObserver()
        timetable.onState(PinnedJourneyState(session(west, second, saving = true)), now - 5 * min)
        assertEquals(1, timetable.onState(PinnedJourneyState(session(west, second, saving = true)), now).alighted.size)
    }

    @Test fun notificationsNameTheTrainPartBeforeBoardingAndTheSideBeforeAlighting() {
        val memory = PlatformExitMemory().answered(report(west, TrainZone.FRONT, StairsDistance.FAR))
        val s = session(west)
        val board = JourneyAlert("j:0:x:board", JourneyAlertKind.BOARD, AlertEvidence.TIMETABLE, "", "Gleich einsteigen")
        assertEquals("Gleich einsteigen · Hinten einsteigen", board.withExit(s, memory).message)
        val exit = JourneyAlert("j:0:x:exit", JourneyAlertKind.EXIT, AlertEvidence.TIMETABLE, "", "Zielhalt: Essen Hbf")
        assertEquals("Zielhalt: Essen Hbf · Ausstieg links", exit.withExit(s, memory).message)
        assertEquals(board, board.withExit(s, PlatformExitMemory()))
    }

    @Test fun rememberedStairsStayOnTheDeviceAndSwitchOff() {
        val state = StoredState(platformExits = PlatformExitMemory().answered(report(west, TrainZone.FRONT, StairsDistance.FAR)))
        val file = AppBackupCodec.encode(state, AppLogo.ORIGINAL, emptyList(), now).decodeToString()
        assertFalse(file.contains("Essen Hbf"))
        assertEquals(1, state.activeExits.reports.size)
        assertTrue(state.copy(settings = AppSettings(rememberExits = false)).activeExits.reports.isEmpty())
    }

    @Test fun threeTapsAfterTheArrival() {
        var memory by mutableStateOf(PlatformExitMemory().alighted(west.exitPlace(now)!!))
        show { OverviewScreen(OverviewUiState(ready = true), OverviewSettings(showQuotes = false), {}, {}, {}, pinnedState = PinnedJourneyState()) } provides
            { PlatformExitActions(memory, { memory = memory.answered(it) }, { memory = memory.skip(it) }) }
        compose.onNodeWithText("Wo war die Treppe in Essen Hbf?").assertExists()
        save("question")
        compose.onNodeWithTag("exit-answer").performClick()
        compose.onNodeWithTag("exit-save").assertIsNotEnabled()
        compose.onNodeWithText("Vorn").performClick()
        compose.onNodeWithText("Links").performClick()
        compose.onNodeWithText("Sehr weit").performClick()
        compose.waitForIdle(); save("dialog")
        compose.onNodeWithTag("exit-save").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(TrainZone.REAR, memory.reports.single().bestZone)
        compose.onNodeWithTag("exit-question").assertDoesNotExist()
    }

    @Test fun fromTheMiddleTheWayIsAsked() {
        val saved = mutableListOf<ExitReport>()
        show { ExitReportDialog(west.exitPlace(now)!!, null, { saved += it }, {}) } provides { null }
        compose.onNodeWithText("Mitte").performClick(); compose.onNodeWithText("Rechts").performClick()
        compose.onNodeWithText("Ein Stück").performScrollTo().performClick()
        compose.onNodeWithTag("exit-save").assertIsNotEnabled()
        compose.onNodeWithText("Weiter vorn").performScrollTo().performClick()
        compose.waitForIdle(); save("dialog-middle")
        compose.onNodeWithTag("exit-save").performClick()
        assertEquals(TrainZone.FRONT, saved.single().bestZone)
    }

    @Test fun theTipStandsBeforeBoardingInTheCardAndInTheConnection() {
        val ahead = ride(dortmund, bochum, essen, start = now + 6 * min, end = now + 28 * min)
        val memory = PlatformExitMemory().answered(report(west, TrainZone.FRONT, StairsDistance.FAR))
        val state = stabilizedAssistantState(PinnedJourneyState(), PinnedJourneyState(session(ahead), PinnedTrackingStatus.RUNNING), now)
        show { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            PinnedJourneyCard(state, {}, {}); ModernRouteTimeline(Trip("t", listOf(ahead), "VRR", now)) } } provides
            { PlatformExitActions(memory, {}, {}) }
        compose.onAllNodesWithText("Hinten einsteigen", useUnmergedTree = true).assertCountEquals(2)
        save("tip")
    }

    @Test fun settingsListCorrectAndDelete() {
        var memory by mutableStateOf(PlatformExitMemory().answered(report(west, TrainZone.FRONT, StairsDistance.FAR)))
        show { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            JourneySettings(AppSettings(), {}, exits = memory.reports, onAnswerExit = { memory = memory.answered(it) },
                onRemoveExit = { memory = memory.without(it) }, onClearExits = { memory = PlatformExitMemory() }) } } provides { null }
        compose.onNodeWithTag("exit-row").performScrollTo(); save("settings")
        compose.onNodeWithTag("exit-edit").performClick()
        compose.onNodeWithText("Direkt da").performScrollTo().performClick()
        compose.onNodeWithTag("exit-save").performClick(); compose.waitForIdle()
        assertEquals(TrainZone.FRONT, memory.reports.single().bestZone)
        compose.onNodeWithTag("exit-remove").performScrollTo().performClick(); compose.waitForIdle()
        assertTrue(memory.reports.isEmpty())
        compose.onNodeWithTag("exit-row").assertDoesNotExist()
    }

    @Test fun largeTypeKeepsEveryAnswerReachable() {
        // A dialog window takes its type size from the system, not from the page.
        org.robolectric.RuntimeEnvironment.setFontScale(1.8f)
        compose.activityRule.scenario.recreate()
        show(dark = true) { ExitReportDialog(west.exitPlace(now)!!, null, {}, {}) } provides { null }
        for (label in listOf("Hinten", "Links", "Sehr weit")) compose.onNodeWithText(label).performScrollTo().performClick()
        compose.waitForIdle(); save("dialog-large")
        compose.onNodeWithTag("exit-save").assertIsEnabled()
    }

    private inner class Shown(val dark: Boolean, val content: @Composable () -> Unit) {
        infix fun provides(actions: () -> PlatformExitActions?) {
            compose.setContent { OpenVTheme(AppSettings(quietMode = true, themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT)) {
                CompositionLocalProvider(LocalPlatformExits provides actions()) {
                    Surface(Modifier.fillMaxSize()) { content() } } } }
            compose.waitForIdle()
        }
    }
    private fun show(dark: Boolean = false, content: @Composable () -> Unit) = Shown(dark, content)

    private fun save(name: String) = compose.runOnIdle {
        val views = android.view.inspector.WindowInspector.getGlobalWindowViews()
        val v = views.last()
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        val file = File("../audit/exits/$name.png"); file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }
}
