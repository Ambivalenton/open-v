// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.JourneyWindow
import dev.ambivalenton.openv.ui.AppUiState
import dev.ambivalenton.openv.ui.LoadState
import dev.ambivalenton.openv.ui.components.*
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
 * Build 182 · the duration row close below the header in minimalist mode; start and destination of every connection as
 * larger, contoured accent digits without a frame; the times in between smaller and quiet.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
class Build182Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = System.currentTimeMillis() / 60_000 * 60_000
    private val a = Location("Bochum Hbf", "a", 51.47, 7.22, "VRR"); private val m = Location("Essen Hbf", "m", 51.45, 7.01, "VRR")
    private val n = Location("Gelsenkirchen Hbf", "n", 51.50, 7.10, "VRR"); private val b = Location("Dortmund Hbf", "b", 51.51, 7.45, "VRR")
    private fun seg(id: String, from: Location, to: Location, s: Long, minutes: Int, t: LineType, name: String) =
        TripSegment(id, from, to, s, s + minutes * 60_000L, t, name)
    private fun min(x: Int) = x * 60_000L

    /** Four kinds of connections: with walks at both ends, a short first and last ride, a short ride before a walk, one ride. */
    private fun trip(i: Int): Trip {
        val t0 = now - min(10) + i * min(13)
        val parts = when (i % 4) {
            0 -> listOf(seg("w$i", a, a, t0, 4, LineType.WALK, "Fußweg"), seg("s$i", a, m, t0 + min(4), 34, LineType.BUS, "SB20"),
                seg("r$i", m, n, t0 + min(42), 30, LineType.SUBURBAN, "S2"), seg("u$i", n, b, t0 + min(76), 7, LineType.SUBWAY, "U49"),
                seg("e$i", b, b, t0 + min(83), 5, LineType.WALK, "Fußweg"))
            1 -> listOf(seg("u$i", a, m, t0, 6, LineType.TRAM, "302"), seg("r$i", m, n, t0 + min(10), 38, LineType.REGIONAL, "RE3"),
                seg("t$i", n, b, t0 + min(52), 5, LineType.TRAM, "107"))
            2 -> listOf(seg("r$i", a, m, t0, 33, LineType.SUBURBAN, "S1"), seg("u$i", m, b, t0 + min(37), 6, LineType.SUBWAY, "U18"),
                seg("e$i", b, b, t0 + min(43), 6, LineType.WALK, "Fußweg"))
            else -> listOf(seg("x$i", a, b, t0, 41, LineType.REGIONAL, "RE1"))
        }
        return Trip("t$i", parts, "VRR", now)
    }
    private val trips = (0 until 8).map { trip(it) }

    private fun results(settings: AppSettings, futureLoading: Boolean = false) {
        val ui = AppUiState(ready = true, store = StoredState(settings = settings), query = JourneyQuery(a, b, now), trips = LoadState(trips),
            journeyWindow = JourneyWindow(trips, now, now + 3 * 3_600_000), futureLoading = futureLoading)
        compose.setContent { OpenVTheme(settings) { CompositionLocalProvider(LocalNavigationClearance provides 112.dp, LocalScreenTitleGap provides 20.dp) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { ResultsScreen(ui, {}, {}, {}, {}, {}, {}, {}) }
        } } }
        compose.waitForIdle()
    }
    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    /** A distance in root pixels as dp. */
    private fun dp(px: Float) = px / compose.density.density

    @Test fun theMinimalistDurationRowSitsCloseBelowTheHeader() {
        results(AppSettings(minimalistMode = true, quietMode = true, themeMode = ThemeMode.LIGHT))
        assertEquals(MINIMAL_CHART_TOP.value, dp(bounds("trip-duration-header").top - bounds("results-content").top), .5f)
        assertTrue(MINIMAL_CHART_TOP < 18.dp)
    }

    /** Without motion the wave cannot push the content down, so its band opens while it shows: it never covers the badges. */
    @Test fun aStillLoadingWaveKeepsItsRoomAboveTheDurationRow() {
        results(AppSettings(minimalistMode = true, quietMode = true, themeMode = ThemeMode.LIGHT), futureLoading = true)
        val top = bounds("results-content").top
        val wave = bounds("loading-wave")
        val header = bounds("trip-duration-header")
        assertTrue("wave $wave below the header at $top", wave.top >= top - .5f)
        assertTrue("wave $wave above the duration row $header", wave.bottom <= header.top + .5f)
        assertEquals((MINIMAL_CHART_TOP + LoadingWaveDrop).value, dp(header.top - top), .5f)
    }

    /** On dark and colourful bars the ends keep their hues (before, the 4.5:1 rule bleached both to near white). */
    @Test fun startAndDestinationStayApartOnEveryBar() {
        val ends = timelineEndAccents(Color(0xFF415F91), Color(0xFF565F71), Color(0xFF705575))
        for (bar in listOf(Color(0xFF5E6573), Color(0xFF14733B), Color(0xFF145AA8), Color(0xFF8646A1), Color(0xFFF5C542), Color(0xFFDDE3E3))) {
            val start = timelineEndInk(ends.start, bar)
            val destination = timelineEndInk(ends.destination, bar)
            assertTrue("start on $bar", contrastRatio(start, bar) >= TIMELINE_END_CONTRAST - .05)
            assertTrue("destination on $bar", contrastRatio(destination, bar) >= TIMELINE_END_CONTRAST - .05)
            val apart = abs(start.red - destination.red) + abs(start.green - destination.green) + abs(start.blue - destination.blue)
            assertTrue("start $start and destination $destination apart on $bar: $apart", apart > .2f)
        }
    }

    @Test fun startAndDestinationStandWithoutAFrameAndTimesBetweenAreSmaller() {
        assertTrue(TIMELINE_END_SCALE / TIMELINE_BETWEEN_SCALE >= 1.2f)
        results(AppSettings(minimalistMode = true, quietMode = true, themeMode = ThemeMode.LIGHT, appTheme = AppTheme.SEA_GLASS,
            timelineTheme = TimelineTheme.APP_THEME))
        val nodes = compose.onAllNodes(SemanticsMatcher("chart times") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("timeline-ride-") == true
        }, useUnmergedTree = true).fetchSemanticsNodes()
        val ends = nodes.filter { it.config.getOrNull(TimelineClockEndKey) != null }
        assertTrue("start and destination marked: ${ends.size}", ends.count { it.config[TimelineClockEndKey] == TimelineClockEnd.START } >= 3 &&
            ends.count { it.config[TimelineClockEndKey] == TimelineClockEnd.DESTINATION } >= 3)
        fun placed(form: TimelineClockPlacement) = { node: androidx.compose.ui.semantics.SemanticsNode -> node.config.getOrNull(TimelineClockForm) == form }
        val atBar = listOf(TimelineClockPlacement.ABOVE_BAR, TimelineClockPlacement.BELOW_BAR)
        // A journey end at a short bar stands there without a chip, as wide as the bar; the chips in between stay narrow.
        val endsAtBar = ends.filter { node -> atBar.any { placed(it)(node) } }
        val chips = nodes.filter { node -> node.config.getOrNull(TimelineClockEndKey) == null && atBar.any { placed(it)(node) } }
        assertTrue("ends at a short bar: ${endsAtBar.size}", endsAtBar.isNotEmpty())
        val bar = bounds("timeline-segment-t1-0").width
        endsAtBar.forEach { assertEquals("frameless end as wide as its bar", bar, it.boundsInRoot.width, 1.5f) }
        chips.forEach { assertTrue("chip ${it.boundsInRoot.width} narrower than the bar $bar", it.boundsInRoot.width < bar - 6f) }
        save("minimal-sea-glass")
    }

    @Test fun theNewTimesInTheDarkDesign() {
        results(AppSettings(minimalistMode = true, quietMode = true, themeMode = ThemeMode.DARK))
        save("minimal-dark")
    }

    @Test fun theNewTimesWithTheSearchDetails() {
        results(AppSettings(quietMode = true, themeMode = ThemeMode.LIGHT))
        save("default-light")
    }

    @Test fun theNewTimesInAPosterDesign() {
        results(AppSettings(minimalistMode = true, quietMode = true, themeMode = ThemeMode.LIGHT, appTheme = AppTheme.BRUTAL_POSTER,
            timelineTheme = TimelineTheme.APP_THEME))
        save("minimal-poster")
    }

    private fun save(name: String) = compose.runOnIdle {
        val v = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        val file = File("../audit/build182/$name.png"); file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }
}
