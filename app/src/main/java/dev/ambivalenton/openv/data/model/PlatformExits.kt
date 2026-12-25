// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import dev.ambivalenton.openv.data.repository.learnedStationKey
import dev.ambivalenton.openv.localization.tr
import kotlinx.serialization.Serializable

/*
 * "Treppen merken": after a ride the person says once where they got off (front, middle or rear of the train, left or
 * right) and how far the stairs were. Everything else – train, station, platforms, the side the train came from – is
 * taken from the journey itself. The next time the companion names the part of the train that stops near the stairs.
 *
 * Front and rear only mean something in the direction of travel, and stairs belong to one platform. So a report counts
 * only for the same station, the same arrival platform, the same kind of train and the same approach (the stop before).
 */

/** The part of the train, in the direction of travel. The order is the order along the train. */
@Serializable enum class TrainZone { FRONT, MIDDLE, REAR }
/** The side of the doors, in the direction of travel. */
@Serializable enum class ExitSide { LEFT, RIGHT }
@Serializable enum class StairsDistance { HERE, SOME, FAR }
/** Which way the stairs were from the door, in the direction of travel. */
@Serializable enum class StairsDirection { AHEAD, BEHIND }

/** One alighting, as the companion knows it without asking. */
@Serializable data class ExitPlace(
    val stationKey: String,
    val station: String,
    val platform: String?,
    val lineType: LineType,
    val line: String,
    val direction: String?,
    /** The stop before the station: it tells which end of the train is the front on this platform. */
    val approachKey: String?,
    val approach: String?,
    val boardStation: String,
    val boardPlatform: String?,
    val rideKey: String,
    val at: Long,
) {
    /** The part of the identity every ride has; the approach is compared by [arrivesLike]. */
    private val stop get() = Triple(stationKey, platform?.let(::platformKey), lineType)
    private val service get() = boardLineKey(line) to direction?.trim()?.lowercase()

    /** The same train end stops at the same place of the platform: same platform, kind of train and approach. */
    fun arrivesLike(other: ExitPlace): Boolean {
        if (stop != other.stop) return false
        val sameService = service == other.service && direction != null
        // Without a platform only the same service may be compared, never another line of the station.
        if (platform == null && !sameService) return false
        return if (approachKey != null && other.approachKey != null) approachKey == other.approachKey else sameService
    }
}

private fun boardLineKey(line: String) = line.filterNot { it.isWhitespace() }.lowercase()
/** "Gleis 3 A-C" and "3" are the same platform; "3 (U)" stays another one. */
private fun platformKey(raw: String): String =
    platformValue(raw).lowercase().replace(Regex("^(\\d+)\\s*[a-h](\\s*-\\s*[a-h])?$"), "$1")

private fun placeKey(location: Location) = learnedStationKey(location) ?: location.name.trim().lowercase()

/** Trains long enough that the choice of the door matters and whose platforms have stairs. */
private val exitTypes = setOf(LineType.SUBURBAN, LineType.SUBWAY, LineType.REGIONAL, LineType.ICE)

/** What is worth remembering about getting off [this] ride; null for buses, trams, walks and cancelled rides. */
fun TripSegment.exitPlace(at: Long): ExitPlace? {
    if (lineType !in exitTypes || delay.cancelled) return null
    val station = placeKey(destination)
    // The last stop before the station. Without a stop list the approach stays unknown rather than guessed.
    val before = stops.map { it.location }.dropLastWhile { placeKey(it) == station }.lastOrNull()
    return ExitPlace(station, displayStopName(destination, lineType), arrivalPlatform?.trim()?.takeIf { it.isNotEmpty() }, lineType,
        lineName, direction?.takeIf { it.isNotBlank() }, before?.let(::placeKey), before?.let { displayStopName(it, lineType) },
        displayStopName(origin, lineType), departurePlatform?.trim()?.takeIf { it.isNotEmpty() }, stationRideKey(this), at)
}

@Serializable data class ExitReport(
    val place: ExitPlace,
    val zone: TrainZone,
    val side: ExitSide,
    val distance: StairsDistance,
    val towards: StairsDirection? = null,
) {
    /**
     * The part of the train that stops nearest to the stairs. "Some way" is one part of the train, "far" is two;
     * the train ends at its ends, so stairs beyond the front still mean "front".
     */
    val bestZone: TrainZone get() {
        val steps = when (distance) { StairsDistance.HERE -> 0; StairsDistance.SOME -> 1; StairsDistance.FAR -> 2 }
        val towards = towards ?: impliedDirection(zone) ?: return zone
        val index = zone.ordinal + if (towards == StairsDirection.AHEAD) -steps else steps
        return TrainZone.entries[index.coerceIn(0, TrainZone.entries.lastIndex)]
    }
    /** Seen at the door itself, not concluded from a distance. */
    val certain: Boolean get() = distance == StairsDistance.HERE
}

/** From the front the way to distant stairs leads back, from the rear forward; from the middle it has to be asked. */
fun impliedDirection(zone: TrainZone): StairsDirection? = when (zone) {
    TrainZone.FRONT -> StairsDirection.BEHIND
    TrainZone.REAR -> StairsDirection.AHEAD
    TrainZone.MIDDLE -> null
}

/** Local only, bounded, never in backups. */
@Serializable data class PlatformExitMemory(
    /** Newest first, one per place. */
    val reports: List<ExitReport> = emptyList(),
    /** Rides just finished whose question is still open, newest first. */
    val pending: List<ExitPlace> = emptyList(),
    /** Places whose question was closed without an answer, with one entry per time. */
    val skipped: List<ExitPlace> = emptyList(),
) {
    fun reportFor(place: ExitPlace): ExitReport? = reports.firstOrNull { it.place.arrivesLike(place) }
    fun reportFor(ride: TripSegment): ExitReport? = if (reports.isEmpty()) null else ride.exitPlace(0)?.let(::reportFor)

    /** The remembered stairs belong to the platform of the timetable, but today the train uses another one. */
    fun movedAway(ride: TripSegment): Boolean = reports.isNotEmpty() && ride.arrivalPlatformChange(0) != null &&
        reportFor(ride) == null && reportFor(ride.copy(arrivalPlatform = ride.plannedArrivalPlatform)) != null

    /** The newest open question, for some hours after the ride. */
    fun question(now: Long): ExitPlace? = pending.firstOrNull { now - it.at in -60_000L..QUESTION_MILLIS }

    /** A finished ride asks only where nothing is known yet and the question was not closed twice before. */
    fun alighted(place: ExitPlace): PlatformExitMemory = when {
        reportFor(place) != null || skipped.count { it.arrivesLike(place) } >= MAX_SKIPS -> this
        pending.any { it.rideKey == place.rideKey && it.arrivesLike(place) } -> this
        else -> copy(pending = (listOf(place) + pending.filterNot { it.arrivesLike(place) }).take(MAX_PENDING))
    }
    /** "Ich bin noch im Fahrzeug": the ride goes on, its question goes away. */
    fun stillAboard(rideKeys: Set<String>): PlatformExitMemory =
        if (pending.none { it.rideKey in rideKeys }) this else copy(pending = pending.filterNot { it.rideKey in rideKeys })

    fun answered(report: ExitReport): PlatformExitMemory = PlatformExitMemory(
        (listOf(report) + reports.filterNot { it.place.arrivesLike(report.place) }).take(MAX_REPORTS),
        pending.filterNot { it.arrivesLike(report.place) }, skipped.filterNot { it.arrivesLike(report.place) })

    fun skip(place: ExitPlace): PlatformExitMemory = copy(pending = pending.filterNot { it.arrivesLike(place) },
        skipped = (listOf(place) + skipped).take(MAX_SKIPPED))

    fun without(place: ExitPlace): PlatformExitMemory = copy(reports = reports.filterNot { it.place.arrivesLike(place) })

    companion object {
        const val MAX_REPORTS = 200
        const val MAX_PENDING = 3
        const val MAX_SKIPPED = 60
        const val MAX_SKIPS = 2
        const val QUESTION_MILLIS = 6 * 3_600_000L
    }
}

/** What applies right now: nothing while the function is switched off. */
val StoredState.activeExits: PlatformExitMemory get() = if (settings.rememberExits) platformExits else PlatformExitMemory()

/**
 * Follows the companion's own state and reports finished rides. It never measures or decides anything itself: a ride is
 * finished when the companion says so, when the timetable says so without location, or when the journey ends there.
 */
class AlightingObserver {
    data class Change(val alighted: List<ExitPlace> = emptyList(), val stillAboard: Set<String> = emptySet())

    private var session: PinnedJourneySession? = null
    private var ended: Set<String> = emptySet()

    private fun endedRides(session: PinnedJourneySession, now: Long): Set<String> = session.trip.segments.filter {
        !it.isWalk && !it.delay.cancelled && (stationRideKey(it) in session.completedRideKeys ||
            (session.usesServerProgress && it.effectiveArrival() <= now))
    }.map(::stationRideKey).toSet()

    fun onState(state: PinnedJourneyState, now: Long): Change {
        val before = session
        val after = state.session
        val known = ended
        session = after
        if (after != null) {
            val rides = endedRides(after, now)
            ended = rides
            // A journey seen for the first time starts from where it stands; its earlier rides are not asked about.
            if (before?.id != after.id) return Change()
            return Change(places(after, rides - known, now), known - rides)
        }
        ended = emptySet()
        if (before == null) return Change()
        // The journey is over: arrived at the destination, or closed at the end of its last ride.
        val last = before.trip.segments.lastOrNull { !it.isWalk } ?: return Change()
        val over = state.arrival?.sessionId == before.id || last.effectiveArrival() <= now + 60_000L
        val key = stationRideKey(last)
        return if (over && key !in known) Change(places(before, setOf(key), now)) else Change()
    }

    private fun places(session: PinnedJourneySession, keys: Set<String>, now: Long) =
        session.trip.segments.filter { !it.isWalk && stationRideKey(it) in keys }.mapNotNull { it.exitPlace(now) }
}

/** "Vorn einsteigen" */
fun TrainZone.boardingText(): String = when (this) {
    TrainZone.FRONT -> tr("Vorn einsteigen")
    TrainZone.MIDDLE -> tr("In der Mitte einsteigen")
    TrainZone.REAR -> tr("Hinten einsteigen")
}
/** "Zum Aussteigen nach vorn" */
fun TrainZone.alightingText(): String = when (this) {
    TrainZone.FRONT -> tr("Am besten vorn aussteigen")
    TrainZone.MIDDLE -> tr("Am besten in der Mitte aussteigen")
    TrainZone.REAR -> tr("Am besten hinten aussteigen")
}
fun TrainZone.title(): String = when (this) { TrainZone.FRONT -> tr("Vorn"); TrainZone.MIDDLE -> tr("Mitte"); TrainZone.REAR -> tr("Hinten") }
fun ExitSide.title(): String = when (this) { ExitSide.LEFT -> tr("Links"); ExitSide.RIGHT -> tr("Rechts") }
fun ExitSide.exitText(): String = when (this) { ExitSide.LEFT -> tr("Ausstieg links"); ExitSide.RIGHT -> tr("Ausstieg rechts") }
fun StairsDistance.title(): String = when (this) {
    StairsDistance.HERE -> tr("Direkt da"); StairsDistance.SOME -> tr("Ein Stück"); StairsDistance.FAR -> tr("Sehr weit")
}
fun StairsDirection.title(): String = when (this) { StairsDirection.AHEAD -> tr("Weiter vorn"); StairsDirection.BEHIND -> tr("Weiter hinten") }

/** Where the train part leads, for the step before boarding ([boarding]) or on the ride. */
data class ExitTip(val title: String, val detail: String)

fun exitTip(memory: PlatformExitMemory, ride: TripSegment, boarding: Boolean): ExitTip? {
    val report = memory.reportFor(ride) ?: return null
    val station = displayStopName(ride.destination, ride.lineType)
    val near = if (report.certain) tr("Dort ist in %1\$s die Treppe", station) else tr("Dort ist in %1\$s die Treppe voraussichtlich näher", station)
    return ExitTip(if (boarding) report.bestZone.boardingText() else report.bestZone.alightingText(), "$near · ${report.side.exitText()}")
}

/** The ride the person boards next (or rides now), for the notifications. */
private fun PinnedJourneySession.rideAhead(): TripSegment? =
    trip.segments.firstOrNull { !it.isWalk && !it.delay.cancelled && stationRideKey(it) !in completedRideKeys }

/** The alert with the train part before boarding and the door side before alighting. The key stays, so it never sounds twice. */
fun JourneyAlert.withExit(session: PinnedJourneySession, memory: PlatformExitMemory): JourneyAlert {
    val ride = session.rideAhead() ?: return this
    val report = memory.reportFor(ride) ?: return this
    val addition = when {
        key.endsWith(":board") -> report.bestZone.boardingText()
        key.endsWith(":exit") && message.contains(ride.destination.name) -> report.side.exitText()
        else -> return this
    }
    return copy(message = "$message · $addition")
}

/** The line of the ongoing notification while the person waits for [focus]'s ride; null otherwise. */
fun notificationExit(session: PinnedJourneySession, focus: JourneyFocus?, memory: PlatformExitMemory): String? {
    val leg = focus?.legIndex?.let { session.trip.segments.getOrNull(it) }
    if (leg != null && !leg.isWalk && !focus.boarding) return null
    val ride = (if (leg != null && !leg.isWalk) leg else session.rideAhead()) ?: return null
    return memory.reportFor(ride)?.bestZone?.boardingText()
}
