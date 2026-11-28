// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.model.SearchResultGroup.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Build 132 · places searched before come first among the suggestions as soon as the input fits them – right after
 * the favourites, by closeness of the match and then by use – and wear a small clock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build132SearchedPlacesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val herdeckeBf = Location("Herdecke Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP, city = "Herdecke")
    private val herdeckeMitte = Location("Herdecke Mitte", "de:05916:7600", 51.5390, 7.2200, "VRR", LocationKind.STOP, city = "Herdecke")
    private val herdeckeReck = Location("Herdecke Reck", "de:05916:7700", 51.5500, 7.2100, "VRR", LocationKind.STOP, city = "Herdecke")
    private val methler = Location("Methler Hbf", "de:05916:7590", 51.5317, 7.1659, "VRR", LocationKind.STOP, city = "Herdecke")
    private val street = Location("Hermannstraße 12, Herdecke", latitude = 51.54000, longitude = 7.21000, provider = "OSM", kind = LocationKind.ADDRESS)
    private val gps = Location("Aktueller Standort", latitude = 51.5470, longitude = 7.2150, isDevicePosition = true)
    private val pin = Location("Kartenpunkt bei Herdecke Bf", latitude = 51.5440, longitude = 7.2180, kind = LocationKind.COORDINATE)

    private fun state(vararg entries: SearchHistory, order: List<SearchResultGroup> = defaultSearchResultOrder) =
        StoredState(history = entries.toList(), settings = AppSettings(searchResultOrder = order))

    @Test fun theNewGroupSitsRightAfterTheFavouritesAlsoInOrdersSavedBefore() {
        assertEquals(SearchResultGroup.SEARCHED, defaultSearchResultOrder[1])
        // Saved before Build 132 (five groups) and before favourites existed (four groups).
        assertEquals(listOf(FAVORITES, SEARCHED, LOCAL_STOPS, EXACT_PLACES, MORE_PLACES, REMOTE_STOPS),
            normalizedSearchOrder(listOf(FAVORITES, LOCAL_STOPS, EXACT_PLACES, MORE_PLACES, REMOTE_STOPS)))
        assertEquals(listOf(FAVORITES, SEARCHED, REMOTE_STOPS, LOCAL_STOPS, EXACT_PLACES, MORE_PLACES),
            normalizedSearchOrder(listOf(REMOTE_STOPS, LOCAL_STOPS, EXACT_PLACES, MORE_PLACES)))
        // A custom place of the favourites is kept; the new group follows them.
        assertEquals(listOf(LOCAL_STOPS, FAVORITES, SEARCHED, EXACT_PLACES, MORE_PLACES, REMOTE_STOPS),
            normalizedSearchOrder(listOf(LOCAL_STOPS, FAVORITES, EXACT_PLACES, MORE_PLACES, REMOTE_STOPS)))
        // Once moved by the person, it stays where it was put.
        val moved = listOf(FAVORITES, LOCAL_STOPS, EXACT_PLACES, MORE_PLACES, REMOTE_STOPS, SEARCHED)
        assertEquals(moved, normalizedSearchOrder(moved))
    }

    @Test fun earlierPlacesAreCountedByUseAndPositionsAreNeverOfferedAgain() {
        val now = 1_800_000_000_000L
        val places = searchedPlaces(state(
            SearchHistory(JourneyQuery(gps, herdeckeMitte), now - 1_000, count = 3),
            SearchHistory(JourneyQuery(herdeckeBf, methler, waypoints = listOf(herdeckeReck)), now, count = 1),
            SearchHistory(JourneyQuery(herdeckeBf, herdeckeMitte), now - 5_000, count = 2),
            SearchHistory(JourneyQuery(gps, pin), now - 9_000, count = 9),
        ))
        // Herdecke Mitte 5×, Herdecke Bf 3×, then the newest of the once-searched; no GPS fix and no map point.
        assertEquals(listOf(herdeckeMitte, herdeckeBf, methler, herdeckeReck), places)
    }

    @Test fun aSearchedPlaceComesFirstAtOnceAndStaysThereWhenTheOnlineAnswerArrives() = runBlocking {
        val now = System.currentTimeMillis()
        val saved = state(SearchHistory(JourneyQuery(gps, herdeckeMitte), now - 60_000, count = 3),
            SearchHistory(JourneyQuery(herdeckeBf, methler), now, count = 1))
        val search = FastPlaceSearch({ _, _ -> listOf(herdeckeReck, herdeckeBf.copy(), herdeckeMitte.copy()) },
            { _, _, _ -> listOf(street.copy(name = "Herdecker Straße 1, Bochum", latitude = 51.49, longitude = 7.22)) })
        // The instant local answer (before any request) already has them on top …
        assertEquals(listOf(herdeckeMitte, herdeckeBf), search.local("Her", saved).take(2))
        val updates = search.suggestions("Her", saved, null)
        assertEquals(listOf(herdeckeMitte, herdeckeBf), updates.first().take(2))
        // … and the complete answer keeps that order (nothing jumps), the other matches follow.
        val complete = updates.last()
        assertEquals(listOf(herdeckeMitte, herdeckeBf), complete.take(2))
        assertTrue(herdeckeReck in complete)
        // Methler Hbf (searched as well, in Herdecke) fits "Her" only by its town: after the names that fit.
        assertEquals(2, complete.indexOf(methler))
        // A stale GPS fix of an earlier search is not a place: "Aktueller Standort" is never suggested from history.
        val nothing = FastPlaceSearch({ _, _ -> emptyList() }, { _, _, _ -> emptyList() }).suggestions("Aktuell", saved, null).last()
        assertTrue(nothing.none { it.name == "Aktueller Standort" })
    }

    @Test fun onlyAFittingInputPromotesAndTheSamePlaceIsShownOnce() {
        val hermes = Location("Hermesplatz", "de:05916:7800", 51.5600, 7.2300, "VRR", LocationKind.STOP, city = "Herdecke")
        assertEquals(listOf(herdeckeBf, hermes), rankSearchedPlaces("Her", listOf(hermes, herdeckeBf), searched = listOf(herdeckeBf)))
        // "Hermanstraße" is the street in Bochum; the searched Hermannstraße fits only with a typo – a guess is not promoted.
        val bochum = Location("Hermanstraße 3, Bochum", latitude = 51.4800, longitude = 7.2100, provider = "OSM", kind = LocationKind.ADDRESS)
        assertEquals(listOf(bochum, street), rankSearchedPlaces("Hermanstraße", listOf(street, bochum), searched = listOf(street)))
        // The searched address and the same address from the address service four metres away: one row.
        val again = street.copy(latitude = 51.54003, longitude = 7.21002)
        val other = Location("Hermannstraße 40, Herdecke", latitude = 51.5410, longitude = 7.2120, provider = "OSM", kind = LocationKind.ADDRESS)
        assertEquals(listOf(street, other), rankSearchedPlaces("Hermannstr", listOf(street, again, other), searched = listOf(street)))
        // A favourite stays a favourite (and first); a group moved down by the person stays down.
        val favourite = herdeckeBf.copy(favoriteLabel = "Arbeit")
        assertEquals(favourite, rankSearchedPlaces("Her", listOf(herdeckeMitte, favourite), searched = listOf(herdeckeMitte, herdeckeBf)).first())
        val down = listOf(FAVORITES, REMOTE_STOPS, LOCAL_STOPS, EXACT_PLACES, MORE_PLACES, SEARCHED)
        assertEquals(listOf(hermes, herdeckeBf), rankSearchedPlaces("Her", listOf(herdeckeBf, hermes), searched = listOf(herdeckeBf), order = down))
    }

    @Test fun theSuggestionWearsAClockAndSaysSo() {
        val gateway = PlaceSearchGateway({ listOf(herdeckeBf, herdeckeMitte) }, { flowOf(listOf(herdeckeBf, herdeckeMitte)) }, true,
            searched = { it == herdeckeBf })
        compose.setContent { OpenVTheme(AppSettings(quietMode = true)) {
            PlaceSearchField("Ziel", null, "test", { emptyList() }, {}, fastSearch = gateway)
        } }
        compose.onNode(hasSetTextAction()).performTextInput("Her")
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("place-searched-before", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithTag("place-searched-before", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithContentDescription("Bahnhof, bereits gesucht: Herdecke Bf").assertExists()
        compose.onNodeWithContentDescription("Haltestelle: Herdecke Mitte").assertExists()
    }

    @Test fun theSettingsListTheNewGroup() {
        compose.setContent { OpenVTheme(AppSettings(quietMode = true)) { SearchOrderSetting(AppSettings()) {} } }
        compose.onNodeWithTag("search-order-SEARCHED").assertExists()
        compose.onNodeWithText("Bereits gesucht").assertExists()
    }
}
