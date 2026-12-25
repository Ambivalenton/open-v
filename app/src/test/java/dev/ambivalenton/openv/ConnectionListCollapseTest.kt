// SPDX-FileCopyrightText: 2026 Ambivalenton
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
import dev.ambivalenton.openv.ui.selectConnection
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The arrow in an open connection leads to the list, also while the details are still fading out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], application=OpenVApp::class, qualifiers="de-rDE-w411dp-h891dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConnectionListCollapseTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val now = System.currentTimeMillis()
    private val start = Location("Essen Hbf","a",51.45,7.01,"VRR")
    private val end = Location("Bochum Hbf","b",51.47,7.22,"VRR")
    private val trips = List(4) { i ->
        val departure = now + (i + 1) * 600000L
        Trip("trip$i", listOf(TripSegment("leg$i", start, end, departure,
            departure + 1200000, LineType.REGIONAL,"RE$i")), "VRR", now)
    }
    private lateinit var ui: MutableState<AppUiState>

    private fun show(settings: AppSettings) {
        ui = mutableStateOf(AppUiState(ready=true, store=StoredState(settings=settings),
            query=JourneyQuery(start,end,now), trips=LoadState(trips), selectedTripId="trip1"))
        compose.setContent {
            OpenVTheme(settings) {
                val overlays = remember { AppOverlayState() }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalAppOverlay provides overlays,
                        LocalWindowLayout provides windowLayout(maxWidth, maxHeight, false)) {
                        AppOverlayHost(overlays, Modifier.fillMaxSize(), modalBottomPadding=112.dp) {
                            ResultsScreen(ui.value, {}, {}, {}, {},
                                { ui.value = ui.value.selectConnection(it) },
                                { ui.value = ui.value.copy(isListViewVisible=true, selectedTripId=null) },
                                { ui.value = ui.value.copy(isListViewVisible=false, selectedTripId=null) })
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun collapse() = compose.onNode(hasTestTag("collapse-connection-details") and
        hasAnyAncestor(hasTestTag("journey-details-scroll-trip1"))).performClick()

    private fun arrowOpensTheList(settings: AppSettings) {
        show(settings)
        collapse()
        compose.waitForIdle()
        assertTrue(ui.value.isListViewVisible)
        assertNull(ui.value.selectedTripId)
        compose.onNodeWithTag("connection-list").assertIsDisplayed()
        compose.onNodeWithTag("journey-details-pager").assertDoesNotExist()
    }

    @Test fun arrowOpensTheListWithAnimation() = arrowOpensTheList(AppSettings())
    @Test fun arrowOpensTheListInQuietMode() = arrowOpensTheList(AppSettings(quietMode=true))
    @Test @Config(qualifiers="de-rDE-w1280dp-h800dp-land-mdpi")
    fun arrowOpensTheListBesideTheChart() = arrowOpensTheList(AppSettings())

    /** The details still fade out when another connection is chosen: that one opens, not the old one. */
    @Test fun choosingDuringTheTransitionOpensThatConnection() {
        show(AppSettings())
        compose.mainClock.autoAdvance = false
        collapse()
        compose.mainClock.advanceTimeBy(200)
        assertTrue(ui.value.isListViewVisible)
        compose.runOnUiThread { ui.value = ui.value.selectConnection("trip3") }
        compose.mainClock.advanceTimeBy(200)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals("trip3", ui.value.selectedTripId)
        compose.onNodeWithTag("journey-details-scroll-trip3").assertIsDisplayed()
    }
}
