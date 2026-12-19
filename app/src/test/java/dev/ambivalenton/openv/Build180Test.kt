// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.JourneyWindow
import dev.ambivalenton.openv.ui.AppUiState
import dev.ambivalenton.openv.ui.LoadState
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.network.NetworkEditBarGeometry
import dev.ambivalenton.openv.ui.network.cornerClearance
import dev.ambivalenton.openv.ui.screens.ResultsScreen
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import dev.ambivalenton.openv.ui.theme.contrastRatio
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * Build 180 · the navigation capsule as one physical body, the lit swap arrow, the journey's ends in the chart,
 * the check of the network plan's bar inside round corners, quiet left-aligned headings and five bars at least.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
class Build180Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    // ---- the capsule ----

    private class Frame(val t: Float, val x: Float, val v: Float, val width: Float, val height: Float, val bulge: Float, val stretch: Float, val squash: Float)

    /** Runs a body from tab 0 to [target] at [fps] and records the drawn capsule each frame. */
    private fun run(target: Float, fps: Int = 60, seconds: Float = 1.6f, held: Boolean = false, ramp: Float = 0f): List<Frame> {
        val body = PillBody(0f)
        val dt = 1f / fps
        val rest = elasticCapsuleRect(400f, 70f, 4, 7f, 0f, 0f, 0f)
        return (1..(seconds * fps).toInt()).map { i ->
            val t = i * dt
            val aim = if (ramp > 0f) target * (t / ramp).coerceAtMost(1f) else target
            body.step(dt, aim, held)
            val r = elasticCapsuleRect(400f, 70f, 4, 7f, body.head, body.tail, body.squash)
            Frame(t, body.position, body.velocity, r.width / rest.width, r.height / rest.height, body.bulge, abs(body.head - body.tail), body.squash)
        }
    }

    /** No stage and no pause: while the capsule travels, its shape and the bar's bulge keep changing. */
    @Test fun theCapsuleMovesInOneFlowWithoutPauses() {
        for (target in listOf(1f, 2f, 3f)) {
            val frames = run(target)
            var still = 0
            for (i in 1 until frames.size) {
                val a = frames[i - 1]; val b = frames[i]
                if (abs(b.v) < .6f) { still = 0; continue }
                val calm = abs(b.width - a.width) < .0015f && abs(b.bulge - a.bulge) < .0015f && abs(b.height - a.height) < .0015f
                still = if (calm) still + 1 else 0
                assertTrue("target $target: shape stood still for $still frames at ${b.t}s", still < 3)
                // Smooth: no frame jumps, and the rate of change itself changes gently (no jolt).
                assertTrue("width step ${b.width - a.width} at ${b.t}", abs(b.width - a.width) < .13f)
                // Build 181: the pill swings further (swells, then is pressed in): about 2 dp per frame at most,
                // and its speed changes gently from frame to frame.
                assertTrue("bulge step ${b.bulge - a.bulge} at ${b.t}", abs(b.bulge - a.bulge) < .26f)
                if (i >= 2) {
                    val jolt = (b.width - a.width) - (a.width - frames[i - 2].width)
                    assertTrue("target $target: width jolt $jolt at ${b.t}", abs(jolt) < .05f)
                    val swellJolt = (b.bulge - a.bulge) - (a.bulge - frames[i - 2].bulge)
                    assertTrue("target $target: bulge jolt $swellJolt at ${b.t}", abs(swellJolt) < .07f)
                }
            }
            // The start grows in instead of jumping with the first frame.
            assertTrue("eased start: ${frames[0].width}", frames[0].width - 1f < .03f)
        }
    }

    @Test fun theCapsuleStretchesTravelsCompressesOnArrivalAndRests() {
        val frames = run(1f)
        val widest = frames.maxBy { it.width }
        val arrival = frames.first { it.x > .97f }
        assertTrue("stretches while it travels: ${widest.width}", widest.width > 1.2f)
        assertTrue("stretched early, not at the end: ${widest.t}", widest.t < arrival.t)
        assertTrue("never at the soft ceiling: ${frames.maxOf { it.stretch } * .72f}", frames.maxOf { it.stretch } * .72f < .7f)
        val after = frames.filter { it.t > arrival.t && it.t < arrival.t + .3f }
        // Braking presses the body together (its squash turns negative) while the length still flows back.
        assertTrue("compressed after braking: ${after.minOf { it.squash }}", after.minOf { it.squash } < -.02f)
        assertTrue("bar bulges with the motion: ${frames.maxOf { it.bulge }}", frames.maxOf { it.bulge } in .6f..1.3f)
        // The bulge follows the capsule a little later, like a real shell, then fades.
        assertTrue(frames.maxBy { it.bulge }.t > widest.t)
        val last = frames.last()
        assertEquals(1f, last.x, .002f); assertEquals(1f, last.width, .01f); assertEquals(0f, last.bulge, .01f)
        // Reaches rest in well over half a second, below one and a half.
        val body = PillBody(0f); var t = 0f
        while (!body.resting(1f, false) && t < 2f) { body.step(1f / 60f, 1f, false); t += 1f / 60f }
        assertTrue("rests after $t s", t < 1.4f)
        body.settle(1f, false)
        assertEquals(1f, body.position, 0f); assertEquals(0f, body.squash, 0f); assertEquals(0f, body.bulge, 0f)
    }

    /**
     * Build 181 · the liquid sequence for near and far jumps alike: the body stretches (and the bar bulges) on the way,
     * is visibly compressed – shorter and taller – as it arrives, shoots a little past its place and springs back past its
     * rest length once before it settles. The phases follow each other in this order and overlap (no frame stands still).
     */
    @Test fun theCapsuleBehavesLikeALiquidInOneMotion() {
        for (target in listOf(1f, 2f, 3f)) {
            val frames = run(target, seconds = 1.6f)
            val widest = frames.maxBy { it.width }
            val arrival = frames.indexOfFirst { it.x > target * .97f }
            val pressed = frames.drop(arrival).minBy { it.width }
            val rebound = frames.filter { it.t > pressed.t }.maxBy { it.width }
            val overshoot = frames.maxOf { it.x } - target
            assertTrue("$target: stretched ${widest.width}", widest.width > 1.2f)
            assertTrue("$target: compressed ${pressed.width}", pressed.width in .8f..0.93f)
            assertTrue("$target: taller while compressed ${pressed.height}", pressed.height > 1.025f)
            assertTrue("$target: springs back past rest ${rebound.width}", rebound.width in 1.015f..1.1f)
            assertTrue("$target: overshoots a little $overshoot", overshoot in .02f..0.08f)
            assertTrue("$target: in order", widest.t < pressed.t && pressed.t < rebound.t)
            // The overshoot of the position and the compression belong to the same moment (one motion, no stages).
            val furthest = frames.maxBy { it.x }
            assertTrue("$target: overshoot ${furthest.t} near the compression ${pressed.t}", abs(furthest.t - pressed.t) < .12f)
            // The pill itself too: it swells on the way, is pressed in as the capsule is compressed, swings back a little past rest.
            val swelling = frames.maxBy { it.bulge }
            val dent = frames.filter { it.t > swelling.t }.minBy { it.bulge }
            val swingBack = frames.filter { it.t > dent.t }.maxBy { it.bulge }
            assertTrue("$target: pill swells ${swelling.bulge}", swelling.bulge > .8f)
            assertTrue("$target: pill pressed in ${dent.bulge}", dent.bulge in -.8f..-.25f)
            assertTrue("$target: pill swings back ${swingBack.bulge}", swingBack.bulge in .05f..0.35f)
            assertTrue("$target: pill follows the capsule a moment later", swelling.t < pressed.t && dent.t > pressed.t && dent.t - pressed.t < .15f)
            assertTrue("$target: at rest ${frames.last().bulge}", abs(frames.last().bulge) < .01f)
        }
    }

    @Test fun theMotionDoesNotDependOnTheFrameRate() {
        val slow = run(2f, fps = 60, seconds = .3f).last()
        val fast = run(2f, fps = 120, seconds = .3f).last()
        assertEquals(slow.x, fast.x, .01f)
        assertEquals(slow.width, fast.width, .01f)
        assertEquals(slow.bulge, fast.bulge, .01f)
    }

    @Test fun aFingerOnThePagesKeepsTheBarBulgedAndAnImpactWakesTheBody() {
        val held = run(0f, held = true, seconds = 1f).last()
        assertEquals(PILL_HELD_BULGE, held.bulge, .01f)
        val body = PillBody(2f)
        assertTrue(body.resting(2f, false))
        body.kick()
        assertFalse("an impact wakes the resting body", body.resting(2f, false))
        var lowest = 0f
        repeat(30) { body.step(1f / 60f, 2f, false); lowest = minOf(lowest, body.squash) }
        assertTrue("pressed flat by the impact: $lowest", lowest < -.05f)
        // Following a finger (a ramp), the capsule stays close behind it without overshooting far.
        // The finger's target is not eased again; the body trails it like a liquid by well under a quarter tab.
        val follow = run(1f, ramp = .4f, seconds = 1f, held = true)
        assertTrue(follow.maxOf { it.x } < 1.03f)
        val lag = .75f - follow.first { it.t >= .3f }.x
        assertTrue("trails the finger by $lag", lag in 0f..0.2f)
    }

    @Test fun softLimitsBendInsteadOfStopping() {
        assertEquals(0f, smoothAbs(0f), 0f)
        assertEquals(smoothAbs(.3f), smoothAbs(-.3f), 0f)
        assertTrue(softCeiling(2f, .78f) < .78f)
        assertTrue(softCeiling(.9f, .78f) > softCeiling(.8f, .78f))
        assertEquals(.01f, softRange(.01f, -.22f, .14f), .0005f)
        assertTrue(softRange(-1f, -.22f, .14f) > -.22f)
        assertTrue(softRange(1f, -.22f, .14f) < .14f)
    }

    // ---- the swap arrow ----

    @Test fun theSwapArrowIsLitWithTheLocationAsStart() {
        assertTrue(swapArrowReady(destinationChosen = true, startKnown = false, locationStart = true))
        assertTrue(swapArrowReady(destinationChosen = true, startKnown = true, locationStart = false))
        assertFalse(swapArrowReady(destinationChosen = false, startKnown = true, locationStart = true))
        assertFalse(swapArrowReady(destinationChosen = true, startKnown = false, locationStart = false))
    }

    // ---- the chart ----

    private val now = System.currentTimeMillis() / 60_000 * 60_000
    private val a = Location("Bochum Hbf", "a", 51.47, 7.22, "VRR"); private val m = Location("Essen Hbf", "m", 51.45, 7.01, "VRR")
    private val b = Location("Dortmund Hbf", "b", 51.51, 7.45, "VRR")
    private fun seg(id: String, from: Location, to: Location, s: Long, e: Long, t: LineType, n: String) = TripSegment(id, from, to, s, e, t, n)
    private fun trip(i: Int, t0: Long = now - 20 * 60_000 + i * 11 * 60_000L): Trip {
        val ride1 = listOf(8, 12, 6, 15, 9, 20)[i % 6] * 60_000L; val ride2 = listOf(22, 18, 35, 25, 40, 16)[i % 6] * 60_000L
        return Trip("t$i", listOf(seg("w$i", a, a, t0, t0 + 4 * 60_000, LineType.WALK, "Fußweg"),
            seg("u$i", a, m, t0 + 4 * 60_000, t0 + 4 * 60_000 + ride1, LineType.SUBWAY, "U49"),
            seg("r$i", m, b, t0 + 9 * 60_000 + ride1, t0 + 9 * 60_000 + ride1 + ride2, LineType.REGIONAL, "RE3"),
            seg("e$i", b, b, t0 + 9 * 60_000 + ride1 + ride2, t0 + 15 * 60_000 + ride1 + ride2, LineType.WALK, "Fußweg")), "VRR", now)
    }

    @Test fun theEndsAreTheFirstDepartureAndTheLastArrivalWithoutWalks() {
        val t = trip(0)
        assertEquals(TimelineClockEnd.START, timelineClockEnd(t, "ride-start-1"))
        assertEquals(TimelineClockEnd.DESTINATION, timelineClockEnd(t, "ride-end-2"))
        assertNull(timelineClockEnd(t, "ride-end-1"))
        assertNull(timelineClockEnd(t, "ride-start-2"))
        assertNull(timelineClockEnd(t, "walk-start"))
        assertNull(timelineClockEnd(t, "walk-end"))
        val direct = Trip("d", listOf(seg("x", a, b, now, now + 600_000, LineType.REGIONAL, "RE1")), "VRR", now)
        assertEquals(TimelineClockEnd.START, timelineClockEnd(direct, "ride-start-0"))
        assertEquals(TimelineClockEnd.DESTINATION, timelineClockEnd(direct, "ride-end-0"))
        assertNull(timelineClockEnd(Trip("w", listOf(seg("w", a, b, now, now + 600_000, LineType.WALK, "Fußweg")), "VRR", now), "ride-start-0"))
    }

    @Test fun journeyEndsShareThePrimaryAccentWhileDelayedTimesTakeTheWarningInk() {
        val schemes = listOf(
            lightColorScheme(primary = Color(0xFF1565C0), tertiary = Color(0xFFC2185B), background = Color.White),
            darkColorScheme(primary = Color(0xFFFF8FA3), error = Color(0xFFFFB4AB), background = Color(0xFF1D1B20)),
        )
        for (scheme in schemes) {
            val background = scheme.background
            val normal = scheme.onSurface
            assertEquals(scheme.primary, timelineClockInk(scheme, background, normal, TimelineClockEnd.START))
            assertEquals(scheme.primary, timelineClockInk(scheme, background, normal, TimelineClockEnd.DESTINATION))
            assertEquals(normal, timelineClockInk(scheme, background, normal))
            assertEquals(scheme.error, timelineClockInk(scheme, background, normal, delayed = true))
            for (surface in listOf(background, Color(0xFF1565C0), Color(0xFF5E6573))) {
                for (end in listOf(null, TimelineClockEnd.START, TimelineClockEnd.DESTINATION)) {
                    if (end != null) {
                        assertTrue(contrastRatio(timelineClockInk(scheme, surface, normal, end), surface) >= TIMELINE_END_CONTRAST)
                    }
                    val warning = timelineClockInk(scheme, surface, normal, delayed = true)
                    assertEquals(warning, timelineClockInk(scheme, surface, normal, end, delayed = true))
                    assertTrue(contrastRatio(warning, surface) >= 4.5)
                }
            }
        }
    }

    @Test fun delaysUseEachClockEventIndependently() {
        val ride = trip(0).segments[1]
        fun departure(segment: TripSegment) = TimelineClockLabel("ride-start-1", 1, segment.startTime, 0f)
        fun arrival(segment: TripSegment) = TimelineClockLabel("ride-end-1", 1, segment.endTime, 0f)

        assertFalse(departure(ride).isDelayed(ride))
        assertFalse(arrival(ride).isDelayed(ride))
        val lateStart = ride.copy(startTime = ride.startTime + 120_000L, delay = DelayInfo(departureSeconds = 120))
        assertTrue(departure(lateStart).isDelayed(lateStart))
        assertFalse(arrival(lateStart).isDelayed(lateStart))
        val lateFinish = ride.copy(endTime = ride.endTime + 180_000L)
        assertFalse(departure(lateFinish).isDelayed(lateFinish))
        assertTrue(arrival(lateFinish).isDelayed(lateFinish))
        val reportedOnly = ride.copy(delay = DelayInfo(arrivalSeconds = 120))
        assertFalse(departure(reportedOnly).isDelayed(reportedOnly))
        assertTrue(arrival(reportedOnly).isDelayed(reportedOnly))
        val early = ride.copy(endTime = ride.endTime - 60_000L, delay = DelayInfo(arrivalSeconds = -60))
        assertFalse(arrival(early).isDelayed(early))
        val cancelled = lateStart.copy(delay = lateStart.delay.copy(cancelled = true))
        assertFalse(departure(cancelled).isDelayed(cancelled))
        val walk = lateStart.copy(lineType = LineType.WALK)
        assertFalse(departure(walk).copy(walking = true).isDelayed(walk))
    }

    @Test fun theChartMarksStartAndDestinationTimes() {
        val trips = (0 until 8).map { trip(it) }
        val settings = AppSettings(quietMode = true, themeMode = ThemeMode.LIGHT)
        val ui = AppUiState(ready = true, store = StoredState(settings = settings), query = JourneyQuery(a, b, now), trips = LoadState(trips),
            journeyWindow = JourneyWindow(trips, now, now + 3 * 3_600_000))
        compose.setContent { OpenVTheme(settings) { CompositionLocalProvider(LocalNavigationClearance provides 112.dp, LocalScreenTitleGap provides 14.dp) {
            ResultsScreen(ui, {}, {}, {}, {}, {}, {}, {})
        } } }
        compose.waitForIdle()
        val starts = compose.onAllNodes(SemanticsMatcher.expectValue(TimelineClockEndKey, TimelineClockEnd.START), useUnmergedTree = true).fetchSemanticsNodes()
        val ends = compose.onAllNodes(SemanticsMatcher.expectValue(TimelineClockEndKey, TimelineClockEnd.DESTINATION), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("start times marked: ${starts.size}", starts.isNotEmpty())
        assertTrue("destination times marked: ${ends.size}", ends.isNotEmpty())
        // Only the first departure and last arrival of a column: never a transfer time.
        for (node in starts + ends) {
            val tag = node.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
            assertTrue(tag, tag.startsWith("timeline-ride-start-1-") || tag.startsWith("timeline-ride-end-2-"))
        }
        // At least five bars side by side.
        val shown = trips.count { compose.onAllNodesWithTag("duration-${it.id}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("bars in view: $shown", shown >= 5)
        save("chart-ends")
    }

    @Test fun fiveBarsAtLeastAlsoWithLargeTypeOrANarrowWindow() {
        assertTrue(chartColumns(280 * 3, timelineColumnWidth(1.6f).value * 3).count >= 5)
        assertTrue(chartColumns(300, 200f).count >= 5)
        assertEquals(5, CHART_MIN_COLUMNS)
    }

    // ---- the network plan's bar ----

    @Test fun theCheckStaysInsideRoundCorners() {
        val density = Density(2f)
        val width = 380f * 2; val height = 120f * 2
        val square = NetworkEditBarGeometry.endInsets(RoundedCornerShape(0.dp), width, height, density)
        assertEquals(NetworkEditBarGeometry.INSET, square.check)
        assertEquals(NetworkEditBarGeometry.INSET, square.box)
        val usual = NetworkEditBarGeometry.endInsets(RoundedCornerShape(30.dp), width, height, density)
        assertEquals("the usual corner keeps the old place", NetworkEditBarGeometry.INSET.value, usual.check.value, .5f)
        // Very round (corner setting turned up): the check moves inward until its circle lies inside the corner.
        val round = NetworkEditBarGeometry.endInsets(RoundedCornerShape(60.dp), width, height, density)
        assertTrue("check moved in: ${round.check}", round.check > NetworkEditBarGeometry.INSET + 6.dp)
        val r = 60f * 2; val radius = (NetworkEditBarGeometry.BUTTON.value / 2 + 2) * 2
        val cx = (round.check.value + NetworkEditBarGeometry.BUTTON.value / 2) * 2; val cy = 30f * 2
        // Distance from the corner arc's centre plus the circle's radius stays within the corner radius.
        assertTrue(kotlin.math.hypot(r - cx, r - cy) + radius <= r + 1f)
        assertTrue(round.checkArea > round.check + NetworkEditBarGeometry.BUTTON)
        // Cut corners recede in a straight line; the check keeps clear of the cut too.
        val cut = cornerClearance(CutCornerShape(50.dp), width, height, density, 60f, 44f)
        assertTrue(cut > 44f)
    }

    // ---- headings ----

    @Test fun groupHeadingsOfTheSettingsStayCentred() {
        compose.setContent {
            OpenVTheme(AppSettings(themeMode = ThemeMode.LIGHT, quietMode = true)) {
                Surface(Modifier.fillMaxSize()) { Column(Modifier.padding(top = 40.dp)) {
                    GroupHeading("Deine Daten & Hilfe")
                    SectionHeading("Favoriten")
                } }
            }
        }
        compose.waitForIdle()
        val group = compose.onNodeWithTag("group-heading", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val groupText = compose.onNodeWithTag("group-heading-text", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals(group.center.x, groupText.center.x, 1.5f)
        val section = compose.onNodeWithTag("section-heading", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val sectionText = compose.onNodeWithTag("section-heading-text", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals(section.left, sectionText.left, 1.5f)
        assertTrue(sectionText.center.x < section.center.x - 40f)
        save("headings")
    }

    private fun save(name: String) = compose.runOnIdle {
        val v = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        val file = File("../audit/build180/$name.png"); file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }
}
