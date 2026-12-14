// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.AppUiState
import dev.ambivalenton.openv.ui.LoadState
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.ResultsScreen
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], application=OpenVApp::class, qualifiers="de-rDE-w800dp-h360dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build179WindowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val settings = AppSettings(quietMode = true)
    private val now = System.currentTimeMillis()
    private val start = Location("Essen Hbf","a",51.45,7.01,"VRR")
    private val end = Location("Bochum Hbf","b",51.47,7.22,"VRR")
    private val trips = List(8) { i ->
        val departure = now + (i + 1) * 600000L
        Trip("trip$i", listOf(TripSegment("leg$i", start, end, departure,
            departure + 1200000, LineType.REGIONAL,"RE$i")), "VRR", now)
    }

    private fun host(content: @Composable () -> Unit) {
        compose.setContent {
            OpenVTheme(settings) {
                val overlays = remember { AppOverlayState() }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalAppOverlay provides overlays,
                        LocalWindowLayout provides windowLayout(maxWidth, maxHeight, false)) {
                        AppOverlayHost(overlays, Modifier.fillMaxSize(), modalBottomPadding=112.dp) { content() }
                    }
                }
            }
        }
    }

    private fun calendar() {
        var changed = false
        host { SplitDateTimePicker(now, { changed = true }) }
        compose.onNodeWithTag("roller-day",useUnmergedTree=true).performTouchInput { click() }
        // A button can still accept taps when its text has shrunk to zero (360 × 640).
        val label = compose.onNodeWithText("Übernehmen",useUnmergedTree=true)
        assertTrue(label.fetchSemanticsNode().boundsInRoot.height > 0)
        label.performTouchInput { click() }
        compose.waitForIdle()
        assertTrue(changed)
    }

    @Test fun landscapeCalendar() = calendar()
    @Test @Config(qualifiers="de-rDE-w320dp-h568dp-port-mdpi")
    fun smallCalendar() = calendar()
    @Test @Config(qualifiers="de-rDE-w360dp-h640dp-port-mdpi")
    fun calendarLabelRetainsHeight() = calendar()

    @Test fun alternativeActionsStayVisible() {
        val session = PinnedJourneySession(favorite=Favorite("test","Arbeit",end),
            query=JourneyQuery(start,end,now),initialTrip=trips.first(),routing=settings)
        host { AlternativeJourneyDialog(session,trips[1],{},{}) }
        compose.onNodeWithTag("accept-alternative").assertIsDisplayed()
        compose.onNodeWithTag("keep-current-journey").assertIsDisplayed()
    }

    @Test @Config(qualifiers="de-rDE-w1280dp-h800dp-land-mdpi")
    fun resizingRetainsTheSelectedTrip() {
        var wide by mutableStateOf(true)
        var selected by mutableStateOf<String?>("trip2")
        host {
            Box(Modifier.width(if (wide) 1210.dp else 410.dp).fillMaxHeight()) {
                ResultsScreen(AppUiState(ready=true, store=StoredState(settings=settings),
                    query=JourneyQuery(start,end,now),trips=LoadState(trips),selectedTripId=selected),
                    {},{},{},{},{selected=it},{},{selected=null})
            }
        }
        compose.onNodeWithTag("results-detail-pane").assertIsDisplayed()
        compose.onNodeWithTag("journey-details-scroll-trip2").assertIsDisplayed()
        compose.runOnIdle {selected="trip4"}
        compose.onNodeWithTag("journey-details-scroll-trip4").assertIsDisplayed()
        compose.runOnIdle {wide=false}
        compose.onNodeWithTag("results-detail-pane").assertDoesNotExist()
        compose.onNodeWithTag("journey-details-sheet").assertIsDisplayed()
        compose.runOnIdle {wide=true}
        compose.onNodeWithTag("journey-details-scroll-trip4").assertIsDisplayed()
        assertEquals("trip4",selected)
    }

    @Test fun navigationUsesTheAvailableWindow() {
        assertFalse(windowLayout(411.dp,891.dp,false).rail)
        assertTrue(windowLayout(568.dp,320.dp,false).rail)
        assertTrue(windowLayout(1280.dp,800.dp,true).rail)
        assertFalse(windowLayout(360.dp,600.dp,true).rail)
    }
}
