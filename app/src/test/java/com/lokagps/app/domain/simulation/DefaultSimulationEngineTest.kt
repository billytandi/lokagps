package com.lokagps.app.domain.simulation

import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.GeoFix
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.RouteLeg
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import com.lokagps.app.core.util.Geo
import com.lokagps.app.core.util.PolylineCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class DefaultSimulationEngineTest {

    private val a = LatLng(-6.200000, 106.816666)
    private val mid = LatLng(-6.195000, 106.821000)
    private val b = LatLng(-6.190000, 106.816000)

    private val longPoints = listOf(
        LatLng(-6.200000, 106.800000),
        LatLng(-6.150000, 106.850000),
        LatLng(-6.100000, 106.900000),
        LatLng(-6.050000, 106.850000),
    )

    private val decodedShort = roundTripPoints(listOf(a, mid, b))
    private val shortPath = PolylineCodec.encode(listOf(a, mid, b), 5)
    private val shortLength = Geo.pathLengthMeters(decodedShort)

    private val longPath = PolylineCodec.encode(longPoints, 5)
    private val longLength = Geo.pathLengthMeters(roundTripPoints(longPoints))

    private fun roundTripPoints(points: List<LatLng>): List<LatLng> =
        PolylineCodec.decode(PolylineCodec.encode(points, 5), 5)

    private fun routeConfig(
        path: String = shortPath,
        tripMode: TripMode = TripMode.ONE_TRIP,
        roundCount: Int = 1,
        targetSpeedKmh: Double = 36.0,
        enhanceRealism: Boolean = false,
        holdAtEnd: Boolean = false,
        waypoints: List<RouteWaypoint> = emptyList(),
        routeDistanceMeters: Double = 0.0,
        accuracyMeters: Double = 5.0,
    ) = SessionConfig(
        sessionId = "session-1",
        mode = SessionMode.ROUTE,
        origin = a,
        destination = b,
        waypoints = waypoints,
        travelProfile = TravelProfile.VEHICLE,
        encodedOutboundPath = path,
        polylinePrecision = 5,
        routeDistanceMeters = routeDistanceMeters,
        tripMode = tripMode,
        roundCount = roundCount,
        targetSpeedKmh = targetSpeedKmh,
        enhanceRealism = enhanceRealism,
        holdAtEnd = holdAtEnd,
        accuracyMeters = accuracyMeters,
        createdAtMillis = 1000L,
    )

    private fun normalConfig(
        point: LatLng? = a,
        targetSpeedKmh: Double = 0.0,
        accuracyMeters: Double = 7.5,
        holdAtEnd: Boolean = true,
        enhanceRealism: Boolean = false,
    ) = SessionConfig(
        sessionId = "normal-1",
        mode = SessionMode.NORMAL,
        normalPoint = point,
        travelProfile = TravelProfile.VEHICLE,
        tripMode = TripMode.ROUNDTRIP,
        roundCount = 5,
        targetSpeedKmh = targetSpeedKmh,
        enhanceRealism = enhanceRealism,
        holdAtEnd = holdAtEnd,
        accuracyMeters = accuracyMeters,
        createdAtMillis = 1000L,
    )

    /** Independent reference implementation of position + bearing along a polyline. */
    private fun locate(points: List<LatLng>, distance: Double): Pair<LatLng, Double> {
        var accum = 0.0
        for (i in 1 until points.size) {
            val from = points[i - 1]
            val to = points[i]
            val segLen = Geo.haversineMeters(from, to)
            if (segLen <= 0.0) continue
            if (distance <= accum + segLen + 1e-9) {
                val fraction = ((distance - accum) / segLen).coerceIn(0.0, 1.0)
                return Geo.interpolate(from, to, fraction) to Geo.bearingDegrees(from, to)
            }
            accum += segLen
        }
        val last = points.last()
        return last to Geo.bearingDegrees(points[points.size - 2], last)
    }

    private fun assertLatLng(expected: LatLng, actual: LatLng?, tolerance: Double = 1e-6) {
        assertNotNull(actual)
        assertEquals(expected.lat, actual!!.lat, tolerance)
        assertEquals(expected.lng, actual.lng, tolerance)
    }

    private fun assertLatLng(expected: LatLng, actual: GeoFix?, tolerance: Double = 1e-6) {
        assertNotNull(actual)
        assertEquals(expected.lat, actual!!.lat, tolerance)
        assertEquals(expected.lng, actual.lng, tolerance)
    }

    private fun assertAngle(expected: Double, actual: Double, tolerance: Double = 1e-4) {
        val diff = abs(((expected - actual + 540.0) % 360.0) - 180.0)
        assertTrue("Bearing expected $expected but was $actual", diff <= tolerance)
    }

    private fun legIndex(state: com.lokagps.app.core.model.EngineState): Int =
        (state.currentRound - 1) * 2 + if (state.leg == RouteLeg.OUTBOUND) 0 else 1

    private fun legPoints(index: Int): List<LatLng> =
        if (index % 2 == 0) decodedShort else decodedShort.reversed()

    @Test
    fun initialStateIsIdleAndHasNoCheckpoint() {
        val engine = DefaultSimulationEngine(Random(1))
        val state = engine.state()
        assertEquals(SimulationStatus.IDLE, state.status)
        assertNull(state.fix)
        assertNull(engine.checkpoint())
    }

    @Test
    fun normalSessionStaysStationaryAndIgnoresTicks() {
        val engine = DefaultSimulationEngine(Random(1))
        val state = engine.startNew(normalConfig(targetSpeedKmh = 45.0), nowNanos = 0L)

        assertEquals(SimulationStatus.RUNNING, state.status)
        assertLatLng(a, state.fix)
        assertEquals(7.5, state.fix!!.accuracyMeters, 0.0)
        assertEquals(0.0, state.fix.speedMps, 0.0)
        assertEquals(0.0, state.actualSpeedKmh, 0.0)
        assertEquals(0.0, state.totalDistanceMeters, 0.0)
        assertEquals(0.0, state.completedDistanceMeters, 0.0)
        assertEquals(1, state.currentRound)
        assertEquals(1, state.roundCount)
        assertEquals(RouteLeg.NONE, state.leg)
        assertEquals(TripMode.ONE_TRIP, state.tripMode)
        assertTrue(state.updatedAtMillis > 0L)

        var ticked = engine.tick(1_000_000_000L)
        ticked = engine.tick(60_000_000_000L)
        assertEquals(SimulationStatus.RUNNING, ticked.status)
        assertLatLng(a, ticked.fix)
        assertEquals(0.0, ticked.fix!!.speedMps, 0.0)
        assertEquals(0.0, ticked.actualSpeedKmh, 0.0)
        assertEquals(0.0, ticked.completedDistanceMeters, 0.0)
        assertEquals(RouteLeg.NONE, ticked.leg)

        val paused = engine.pause(61_000_000_000L)
        assertEquals(SimulationStatus.PAUSED, paused.status)
        assertEquals(SimulationStatus.PAUSED, engine.tick(62_000_000_000L).status)

        val resumed = engine.resume(63_000_000_000L)
        assertEquals(SimulationStatus.RUNNING, resumed.status)
        assertLatLng(a, resumed.fix)

        engine.updateTargetSpeed(90.0, 64_000_000_000L)
        val moved = engine.tick(70_000_000_000L)
        assertLatLng(a, moved.fix)
        assertEquals(0.0, moved.actualSpeedKmh, 0.0)
        assertEquals(0.0, moved.completedDistanceMeters, 0.0)
        assertEquals(SimulationStatus.RUNNING, moved.status)

        val stopped = engine.stop(71_000_000_000L)
        assertEquals(SimulationStatus.IDLE, stopped.status)
        assertNull(stopped.fix)
        assertNull(engine.checkpoint())
    }

    @Test
    fun normalSessionRequiresNormalPoint() {
        val engine = DefaultSimulationEngine(Random(1))
        assertThrows(IllegalArgumentException::class.java) {
            engine.startNew(normalConfig(point = null), 0L)
        }
        assertNull(engine.checkpoint())
    }

    @Test
    fun routeSessionValidatesEncodedPath() {
        val engine = DefaultSimulationEngine(Random(1))
        assertThrows(IllegalArgumentException::class.java) {
            engine.startNew(routeConfig(path = ""), 0L)
        }
        val single = PolylineCodec.encode(listOf(a), 5)
        assertThrows(IllegalArgumentException::class.java) {
            engine.startNew(routeConfig(path = single), 0L)
        }
        val zeroLength = PolylineCodec.encode(listOf(a, a), 5)
        assertThrows(IllegalArgumentException::class.java) {
            engine.startNew(routeConfig(path = zeroLength), 0L)
        }
        assertNull(engine.checkpoint())
    }

    @Test
    fun oneTripStartsAtOriginWithInitialBearingAndMatchesEncodedLength() {
        val engine = DefaultSimulationEngine(Random(1))
        val state = engine.startNew(
            routeConfig(routeDistanceMeters = 999_999.0),
            nowNanos = 0L,
        )

        assertEquals(SimulationStatus.RUNNING, state.status)
        assertEquals(RouteLeg.OUTBOUND, state.leg)
        assertEquals(1, state.currentRound)
        assertEquals(1, state.roundCount)
        assertEquals(TripMode.ONE_TRIP, state.tripMode)
        assertLatLng(decodedShort.first(), state.fix)
        assertEquals(36.0, state.targetSpeedKmh, 0.0)
        assertEquals(36.0, state.actualSpeedKmh, 0.0)
        assertEquals(0.0, state.fix!!.speedMps, 0.0)
        assertEquals(5.0, state.fix.accuracyMeters, 0.0)
        assertAngle(Geo.bearingDegrees(decodedShort[0], decodedShort[1]), state.fix.bearingDegrees)
        assertEquals(shortLength, state.totalDistanceMeters, 1e-6)
        assertEquals(0.0, state.completedDistanceMeters, 0.0)
    }

    @Test
    fun oneTripMovesInterpolatesAlongPolylineThenCompletesAtDestination() {
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(routeConfig(holdAtEnd = false), nowNanos = 0L)

        // 36 km/h = 10 m/s, one second -> 10 m along the first segment.
        var state = engine.tick(1_000_000_000L)
        val expected = locate(decodedShort, 10.0)
        assertEquals(SimulationStatus.RUNNING, state.status)
        assertEquals(10.0, state.completedDistanceMeters, 1e-6)
        assertLatLng(expected.first, state.fix)
        assertAngle(expected.second, state.fix!!.bearingDegrees)
        assertEquals(10.0, state.fix.speedMps, 1e-6)
        assertEquals(36.0, state.actualSpeedKmh, 0.0)

        // A long stall is capped at 3 seconds (30 m at 10 m/s).
        val beforeStall = state.completedDistanceMeters
        state = engine.tick(1_000_000_000L + 600_000_000_000L)
        assertEquals(beforeStall + 30.0, state.completedDistanceMeters, 1e-6)

        // Walk to the middle vertex.
        var now = 1_000_000_000L + 600_000_000_000L
        val firstSeg = Geo.haversineMeters(decodedShort[0], decodedShort[1])
        while (state.completedDistanceMeters + 10.0 < firstSeg) {
            now += 1_000_000_000L
            state = engine.tick(now)
        }
        val atVertexExpected = locate(decodedShort, state.completedDistanceMeters)
        assertLatLng(atVertexExpected.first, state.fix)

        // Finish the route.
        var guard = 0
        while (state.status == SimulationStatus.RUNNING && guard++ < 1000) {
            now += 1_000_000_000L
            state = engine.tick(now)
            if (state.status == SimulationStatus.RUNNING) {
                val exp = locate(decodedShort, state.completedDistanceMeters)
                assertLatLng(exp.first, state.fix)
            }
        }
        assertEquals(SimulationStatus.COMPLETED, state.status)
        assertEquals(shortLength, state.completedDistanceMeters, 1e-6)
        assertEquals(shortLength, state.totalDistanceMeters, 1e-6)
        assertLatLng(decodedShort.last(), state.fix)
        assertEquals(0.0, state.fix!!.speedMps, 0.0)
        assertEquals(0.0, state.actualSpeedKmh, 0.0)
        assertEquals(RouteLeg.OUTBOUND, state.leg)
        assertEquals(1, state.currentRound)

        // Later ticks on COMPLETED return unchanged state.
        val afterCompletion = engine.tick(now + 50_000_000_000L)
        assertEquals(state, afterCompletion)

        val checkpoint = engine.checkpoint()
        assertNotNull(checkpoint)
        assertEquals(SimulationStatus.COMPLETED, checkpoint!!.status)
        assertEquals(shortLength, checkpoint.completedDistanceMeters, 1e-6)
        assertLatLng(decodedShort.last(), checkpoint.fix)

        engine.stop(now + 60_000_000_000L)
        assertNull(engine.checkpoint())
    }

    @Test
    fun holdAtEndKeepsFinalFixUntilHoldIsDisabled() {
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(routeConfig(holdAtEnd = true), 0L)

        var now = 0L
        var state = engine.state()
        var guard = 0
        while (state.status == SimulationStatus.RUNNING && guard++ < 1000) {
            now += 1_000_000_000L
            state = engine.tick(now)
        }
        assertEquals(SimulationStatus.HOLDING, state.status)
        assertLatLng(decodedShort.last(), state.fix)
        assertEquals(0.0, state.fix!!.speedMps, 0.0)
        assertEquals(0.0, state.actualSpeedKmh, 0.0)
        assertEquals(shortLength, state.completedDistanceMeters, 1e-6)
        assertTrue(state.holdAtEnd)

        val held = engine.tick(now + 30_000_000_000L)
        assertEquals(state, held)
        assertEquals(SimulationStatus.HOLDING, engine.checkpoint()!!.status)

        val completed = engine.setHoldAtEnd(false, now + 31_000_000_000L)
        assertEquals(SimulationStatus.COMPLETED, completed.status)
        assertLatLng(decodedShort.last(), completed.fix)
        assertEquals(0.0, completed.fix!!.speedMps, 0.0)
        assertEquals(0.0, completed.actualSpeedKmh, 0.0)
        assertFalse(completed.holdAtEnd)
        assertEquals(SimulationStatus.COMPLETED, engine.checkpoint()!!.status)

        // Re-enabling hold after completion does not restart or change status.
        val stillCompleted = engine.setHoldAtEnd(true, now + 32_000_000_000L)
        assertEquals(SimulationStatus.COMPLETED, stillCompleted.status)
        assertTrue(stillCompleted.holdAtEnd)
    }

    @Test
    fun roundTripThreeTimesHasSixLegsAlternatingDirectionsAndReturnsToOrigin() {
        val engine = DefaultSimulationEngine(Random(1))
        val initial = engine.startNew(
            routeConfig(tripMode = TripMode.ROUNDTRIP, roundCount = 3),
            nowNanos = 0L,
        )
        val total = shortLength * 6.0
        assertEquals(TripMode.ROUNDTRIP, initial.tripMode)
        assertEquals(3, initial.roundCount)
        assertEquals(1, initial.currentRound)
        assertEquals(RouteLeg.OUTBOUND, initial.leg)
        assertEquals(total, initial.totalDistanceMeters, 1e-6)
        assertLatLng(decodedShort.first(), initial.fix)

        val transitions = ArrayList<Pair<RouteLeg, Int>>()
        transitions.add(initial.leg to initial.currentRound)
        var previousLeg = initial.leg
        var previousRound = initial.currentRound

        var state = initial
        var now = 0L
        var guard = 0
        while (state.status == SimulationStatus.RUNNING && guard++ < 2000) {
            now += 1_000_000_000L
            state = engine.tick(now)
            if (state.leg != previousLeg || state.currentRound != previousRound) {
                transitions.add(state.leg to state.currentRound)
                previousLeg = state.leg
                previousRound = state.currentRound
            }
            if (state.status == SimulationStatus.RUNNING) {
                val idx = legIndex(state)
                val withinLeg = state.completedDistanceMeters - idx * shortLength
                assertTrue(withinLeg >= -1e-6 && withinLeg <= shortLength + 1e-6)
                val expected = locate(legPoints(idx), withinLeg)
                assertLatLng(expected.first, state.fix)
                if (withinLeg > 1.0 && shortLength - withinLeg > 1.0) {
                    assertAngle(expected.second, state.fix!!.bearingDegrees)
                }
                if (idx % 2 == 1) {
                    // RETURN legs travel back along the reversed geometry.
                    assertTrue(state.fix!!.bearingDegrees.isFinite())
                }
            }
        }

        assertEquals(SimulationStatus.COMPLETED, state.status)
        assertEquals(
            listOf(
                RouteLeg.OUTBOUND to 1,
                RouteLeg.RETURN to 1,
                RouteLeg.OUTBOUND to 2,
                RouteLeg.RETURN to 2,
                RouteLeg.OUTBOUND to 3,
                RouteLeg.RETURN to 3,
            ),
            transitions,
        )
        assertEquals(3, state.currentRound)
        assertEquals(RouteLeg.RETURN, state.leg)
        assertEquals(total, state.completedDistanceMeters, 1e-5)
        assertEquals(total, state.totalDistanceMeters, 1e-6)
        assertLatLng(decodedShort.first(), state.fix, 1e-6)
        assertEquals(0.0, state.actualSpeedKmh, 0.0)
        assertEquals(0.0, state.fix!!.speedMps, 0.0)
    }

    @Test
    fun roundTripReturnLegUsesReversedBearingAndNoJumpAtTurningPoint() {
        // Short ~22 m outbound leg so the 3 s tick cap is not hit before the turning point.
        val p = LatLng(-6.20000, 106.80000)
        val q = LatLng(-6.20000, 106.80020)
        val path = PolylineCodec.encode(listOf(p, q), 5)
        val decoded = PolylineCodec.decode(path, 5)
        val legLen = Geo.pathLengthMeters(decoded)
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(
            routeConfig(path = path, tripMode = TripMode.ROUNDTRIP, roundCount = 1),
            nowNanos = 0L,
        )
        val speedMps = 36.0 / 3.6 // 10 m/s
        val elapsedSeconds = legLen / speedMps + 0.2
        assertTrue("Test tick must stay under the 3 s cap", elapsedSeconds < 3.0)
        val nanosForTurn = (elapsedSeconds * 1e9).toLong()
        var state = engine.tick(nanosForTurn)
        assertEquals(SimulationStatus.RUNNING, state.status)
        assertEquals(RouteLeg.RETURN, state.leg)
        assertEquals(1, state.currentRound)
        val overshoot = state.completedDistanceMeters - legLen
        assertTrue("Expected small overshoot past turning point, was $overshoot", overshoot in 1.5..2.5)
        // Position is ~2 m past Q along the reversed path.
        val expected = locate(decoded.reversed(), overshoot)
        assertLatLng(expected.first, state.fix, 1e-5)
        val reverseBearing = Geo.bearingDegrees(q, p)
        assertAngle(reverseBearing, state.fix!!.bearingDegrees, 1.0)

        // Continue a little further and make sure we travel back toward the origin.
        val prevDistanceToOrigin = Geo.haversineMeters(
            state.fix!!.let { LatLng(it.lat, it.lng) },
            decoded.first(),
        )
        state = engine.tick(nanosForTurn + 1_000_000_000L)
        assertEquals(SimulationStatus.RUNNING, state.status)
        assertEquals(RouteLeg.RETURN, state.leg)
        val newDistanceToOrigin = Geo.haversineMeters(
            state.fix!!.let { LatLng(it.lat, it.lng) },
            decoded.first(),
        )
        assertTrue(newDistanceToOrigin < prevDistanceToOrigin)
        assertAngle(reverseBearing, state.fix!!.bearingDegrees, 1.0)
    }

    @Test
    fun roundTripStartsAtOriginRegardlessOfZeroRoundCount() {
        val engine = DefaultSimulationEngine(Random(1))
        val state = engine.startNew(
            routeConfig(tripMode = TripMode.ROUNDTRIP, roundCount = 0),
            nowNanos = 0L,
        )
        assertEquals(1, state.roundCount)
        assertEquals(2.0 * shortLength, state.totalDistanceMeters, 1e-6)
    }

    @Test
    fun oneTripIgnoresRoundCountAndUsesOnlyOutboundLeg() {
        val engine = DefaultSimulationEngine(Random(1))
        val state = engine.startNew(
            routeConfig(tripMode = TripMode.ONE_TRIP, roundCount = 7),
            nowNanos = 0L,
        )
        assertEquals(1, state.roundCount)
        assertEquals(TripMode.ONE_TRIP, state.tripMode)
        assertEquals(shortLength, state.totalDistanceMeters, 1e-6)
    }

    @Test
    fun followsEncodedGeometryRatherThanStraightLineOrWaypoints() {
        // Geometry makes a large detour (A -> far north-east -> far south-east -> B).
        val detour = listOf(
            LatLng(-6.20, 106.80),
            LatLng(-6.10, 106.90),
            LatLng(-6.20, 106.95),
            LatLng(-6.25, 106.85),
        )
        val encoded = PolylineCodec.encode(detour, 5)
        val decoded = PolylineCodec.decode(encoded, 5)
        val geometryLength = Geo.pathLengthMeters(decoded)
        val straightLine = Geo.haversineMeters(decoded.first(), decoded.last())
        assertTrue(geometryLength > straightLine * 2.0)

        val waypoints = listOf(
            RouteWaypoint(id = "w1", name = "Waypoint 1", lat = -6.30, lng = 106.70),
            RouteWaypoint(id = "w2", name = "Waypoint 2", lat = -6.01, lng = 106.99),
        )
        val engine = DefaultSimulationEngine(Random(1))
        val state = engine.startNew(
            SessionConfig(
                sessionId = "detour",
                mode = SessionMode.ROUTE,
                origin = decoded.first(),
                destination = decoded.last(),
                waypoints = waypoints,
                encodedOutboundPath = encoded,
                polylinePrecision = 5,
                tripMode = TripMode.ONE_TRIP,
                targetSpeedKmh = 36.0,
                routeDistanceMeters = straightLine,
            ),
            nowNanos = 0L,
        )
        assertEquals(geometryLength, state.totalDistanceMeters, 1e-6)

        // Walk to the farthest detour point and confirm the marker actually reaches it.
        val detourPoint = decoded[1]
        val distanceToDetourPoint = Geo.pathLengthMeters(decoded.take(2))
        val nanos = ((distanceToDetourPoint / (36.0 / 3.6)) * 1e9).toLong() + 1_000_000L
        var current = state
        var now = 0L
        while (now < nanos && current.status == SimulationStatus.RUNNING) {
            now = minOf(now + 1_000_000_000L, nanos)
            current = engine.tick(now)
        }
        val position = LatLng(current.fix!!.lat, current.fix!!.lng)
        assertTrue(
            "Expected to pass near detour point, distance was ${Geo.haversineMeters(position, detourPoint)}",
            Geo.haversineMeters(position, detourPoint) < 15.0,
        )
    }

    @Test
    fun zeroTargetSpeedKeepsSessionRunningButStationary() {
        val engine = DefaultSimulationEngine(Random(1))
        val state = engine.startNew(routeConfig(targetSpeedKmh = 0.0), 0L)
        assertEquals(SimulationStatus.RUNNING, state.status)
        assertEquals(0.0, state.targetSpeedKmh, 0.0)
        assertEquals(0.0, state.actualSpeedKmh, 0.0)
        assertEquals(0.0, state.fix!!.speedMps, 0.0)

        var now = 0L
        var current = state
        repeat(10) {
            now += 1_000_000_000L
            current = engine.tick(now)
        }
        assertEquals(SimulationStatus.RUNNING, current.status)
        assertEquals(0.0, current.completedDistanceMeters, 0.0)
        assertLatLng(decodedShort.first(), current.fix)
        assertEquals(0.0, current.fix!!.speedMps, 0.0)
        assertEquals(0.0, current.actualSpeedKmh, 0.0)
        assertEquals(SimulationStatus.RUNNING, engine.checkpoint()!!.status)

        // Setting a non-zero target makes it move on the next tick only.
        val updated = engine.updateTargetSpeed(36.0, now + 1_000_000_000L)
        assertEquals(0.0, updated.completedDistanceMeters, 0.0)
        assertEquals(36.0, updated.actualSpeedKmh, 0.0)
        val moved = engine.tick(now + 1_000_000_000L)
        assertEquals(10.0, moved.completedDistanceMeters, 1e-6)

        // Back to zero mid-route freezes the marker, still RUNNING.
        val stopped = engine.updateTargetSpeed(0.0, now + 2_000_000_000L)
        assertEquals(0.0, stopped.actualSpeedKmh, 0.0)
        val frozen = engine.tick(now + 3_000_000_000L)
        assertEquals(SimulationStatus.RUNNING, frozen.status)
        assertEquals(10.0, frozen.completedDistanceMeters, 1e-6)
    }

    @Test
    fun targetSpeedIsClampedToZeroThroughOneHundredFifty() {
        val engine = DefaultSimulationEngine(Random(1))
        var state = engine.startNew(routeConfig(path = longPath, targetSpeedKmh = 500.0), 0L)
        assertEquals(150.0, state.targetSpeedKmh, 0.0)
        assertEquals(150.0, state.actualSpeedKmh, 0.0)

        state = engine.tick(1_000_000_000L)
        assertEquals(150.0, state.actualSpeedKmh, 0.0)
        assertEquals(150.0 / 3.6, state.completedDistanceMeters, 1e-6)
        assertEquals(150.0 / 3.6, state.fix!!.speedMps, 1e-6)

        val clampedLow = engine.updateTargetSpeed(-25.0, 2_000_000_000L)
        assertEquals(0.0, clampedLow.targetSpeedKmh, 0.0)
        assertEquals(0.0, clampedLow.actualSpeedKmh, 0.0)
        val notMoved = engine.tick(3_000_000_000L)
        assertEquals(150.0 / 3.6, notMoved.completedDistanceMeters, 1e-6)

        val clampedHigh = engine.updateTargetSpeed(999.0, 4_000_000_000L)
        assertEquals(150.0, clampedHigh.targetSpeedKmh, 0.0)
        assertEquals(150.0, clampedHigh.actualSpeedKmh, 0.0)
        assertEquals(150.0 / 3.6, clampedHigh.completedDistanceMeters, 1e-6)
    }

    @Test
    fun enhanceRealismOffUsesExactTargetSpeed() {
        val engine = DefaultSimulationEngine(Random(1))
        var state = engine.startNew(routeConfig(path = longPath, targetSpeedKmh = 50.0), 0L)
        var now = 0L
        repeat(20) {
            now += 1_000_000_000L
            state = engine.tick(now)
            assertEquals(50.0, state.actualSpeedKmh, 0.0)
            assertEquals(50.0 / 3.6, state.fix!!.speedMps, 1e-9)
            assertEquals(0.0, engine.checkpoint()!!.realismFactor, 0.0)
        }
        assertEquals(50.0 / 3.6 * 20.0, state.completedDistanceMeters, 1e-5)
    }

    @Test
    fun enhanceRealismOnFollowsDocumentedFormulaAndStaysWithinThirtyPercent() {
        val seed = 42
        val engine = DefaultSimulationEngine(Random(seed))
        val expectedRandom = Random(seed)
        val target = 60.0
        var state = engine.startNew(
            routeConfig(path = longPath, targetSpeedKmh = target, enhanceRealism = true),
            0L,
        )
        var expectedFactor = 0.0
        var now = 0L
        var minActual = state.actualSpeedKmh
        var maxActual = state.actualSpeedKmh
        var previousActual = state.actualSpeedKmh
        var previousFactor = 0.0
        val factorLower = -1.0
        val factorUpper = 1.0

        repeat(200) {
            now += 1_000_000_000L
            val nextFactor = (expectedFactor * 0.60 +
                (expectedRandom.nextDouble() * 2.0 - 1.0) * 0.85).coerceIn(factorLower, factorUpper)
            expectedFactor = nextFactor
            val expectedActual = (target * (1.0 + nextFactor * 0.30)).coerceIn(0.0, 150.0)
            state = engine.tick(now)
            assertEquals(SimulationStatus.RUNNING, state.status)
            assertEquals("Actual mismatch at tick $it", expectedActual, state.actualSpeedKmh, 1e-9)
            assertEquals(expectedFactor, engine.checkpoint()!!.realismFactor, 1e-12)
            assertTrue(state.actualSpeedKmh >= target * 0.7 - 1e-9)
            assertTrue(state.actualSpeedKmh <= target * 1.3 + 1e-9)
            assertTrue(state.actualSpeedKmh in 0.0..150.0)
            // Smoothness: consecutive values cannot leap beyond the formula's maximum step.
            val maxStep = target * 0.30 * 1.3 + 1e-6
            assertTrue(abs(state.actualSpeedKmh - previousActual) <= maxStep)
            assertTrue(abs(expectedFactor - previousFactor) <= 1.3)
            previousActual = state.actualSpeedKmh
            previousFactor = expectedFactor
            minActual = minOf(minActual, state.actualSpeedKmh)
            maxActual = maxOf(maxActual, state.actualSpeedKmh)
        }
        assertTrue("Expected fluctuation below target, min was $minActual", minActual < target - 1.0)
        assertTrue("Expected fluctuation above target, max was $maxActual", maxActual > target + 1.0)
        assertTrue(engine.checkpoint()!!.realismFactor != 0.0)
    }

    @Test
    fun enhanceRealismOnBoundsForTargetZeroAndTargetMax() {
        val engine = DefaultSimulationEngine(Random(7))
        var state = engine.startNew(
            routeConfig(path = longPath, targetSpeedKmh = 0.0, enhanceRealism = true),
            0L,
        )
        var now = 0L
        repeat(10) {
            now += 1_000_000_000L
            state = engine.tick(now)
            assertEquals(0.0, state.actualSpeedKmh, 0.0)
            assertEquals(0.0, engine.checkpoint()!!.realismFactor, 0.0)
            assertEquals(SimulationStatus.RUNNING, state.status)
        }
        assertEquals(0.0, state.completedDistanceMeters, 0.0)

        engine.updateTargetSpeed(150.0, now)
        repeat(100) {
            now += 1_000_000_000L
            state = engine.tick(now)
            assertTrue("actual ${state.actualSpeedKmh}", state.actualSpeedKmh >= 150.0 * 0.7 - 1e-9)
            assertTrue("actual ${state.actualSpeedKmh}", state.actualSpeedKmh <= 150.0 + 1e-9)
        }

        engine.updateTargetSpeed(5.0, now)
        repeat(50) {
            now += 1_000_000_000L
            state = engine.tick(now)
            assertTrue(state.actualSpeedKmh >= 3.5 - 1e-9)
            assertTrue(state.actualSpeedKmh <= 6.5 + 1e-9)
        }
    }

    @Test
    fun togglingEnhanceRealismResetsFactorAndUpdatesDisplayWithoutMoving() {
        val engine = DefaultSimulationEngine(Random(11))
        var state = engine.startNew(routeConfig(path = longPath, targetSpeedKmh = 40.0), 0L)
        state = engine.tick(1_000_000_000L)
        assertEquals(40.0, state.actualSpeedKmh, 0.0)
        val completedBeforeToggle = state.completedDistanceMeters

        val enabled = engine.setEnhanceRealism(true, 2_000_000_000L)
        assertTrue(enabled.enhanceRealism)
        assertEquals(SimulationStatus.RUNNING, enabled.status)
        assertEquals(completedBeforeToggle, enabled.completedDistanceMeters, 0.0)
        assertEquals(40.0, enabled.actualSpeedKmh, 1e-9)
        assertEquals(0.0, engine.checkpoint()!!.realismFactor, 0.0)

        val expectedRandom = Random(11)
        val nextFactor = ((expectedRandom.nextDouble() * 2.0 - 1.0) * 0.85).coerceIn(-1.0, 1.0)
        val expectedActual = (40.0 * (1.0 + nextFactor * 0.30)).coerceIn(0.0, 150.0)
        state = engine.tick(3_000_000_000L)
        assertEquals(expectedActual, state.actualSpeedKmh, 1e-9)
        assertEquals(nextFactor, engine.checkpoint()!!.realismFactor, 1e-12)
        val completedWithRealism = state.completedDistanceMeters
        // Last tick was at 1 s, this tick is at 3 s -> 2 s elapsed at the fluctuated speed.
        assertEquals(completedBeforeToggle + expectedActual / 3.6 * 2.0, completedWithRealism, 1e-6)

        val disabled = engine.setEnhanceRealism(false, 4_000_000_000L)
        assertFalse(disabled.enhanceRealism)
        assertEquals(40.0, disabled.actualSpeedKmh, 0.0)
        assertEquals(0.0, engine.checkpoint()!!.realismFactor, 0.0)
        assertEquals(completedWithRealism, disabled.completedDistanceMeters, 0.0)

        state = engine.tick(5_000_000_000L)
        assertEquals(40.0, state.actualSpeedKmh, 0.0)
        // 2 s elapsed since the previous tick at 3 s.
        assertEquals(completedWithRealism + 40.0 / 3.6 * 2.0, state.completedDistanceMeters, 1e-6)
        assertEquals(0.0, engine.checkpoint()!!.realismFactor, 0.0)
    }

    @Test
    fun restoreReusesPersistedRealismFactorForNextTick() {
        val original = DefaultSimulationEngine(Random(3))
        original.startNew(
            routeConfig(path = longPath, targetSpeedKmh = 60.0, enhanceRealism = true),
            0L,
        )
        var now = 0L
        repeat(5) {
            now += 1_000_000_000L
            original.tick(now)
        }
        val checkpoint = original.checkpoint()!!
        val factor = checkpoint.realismFactor
        assertTrue(factor != 0.0)
        assertTrue(factor in -1.0..1.0)

        val restored = DefaultSimulationEngine(Random(99))
        val restoredState = restored.restore(checkpoint, nowNanos = 100_000_000_000L)
        assertEquals(60.0, restoredState.targetSpeedKmh, 0.0)

        val firstRandom = Random(99)
        val expectedFactor = (factor * 0.60 + (firstRandom.nextDouble() * 2.0 - 1.0) * 0.85)
            .coerceIn(-1.0, 1.0)
        val expectedActual = (60.0 * (1.0 + expectedFactor * 0.30)).coerceIn(0.0, 150.0)
        val next = restored.tick(101_000_000_000L)
        assertEquals(expectedActual, next.actualSpeedKmh, 1e-9)
        assertEquals(expectedFactor, restored.checkpoint()!!.realismFactor, 1e-12)
    }

    @Test
    fun pauseAndResumeDoNotMoveWhilePausedAndDoNotCountPausedTime() {
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(routeConfig(), 0L)
        var state = engine.tick(1_000_000_000L)
        assertEquals(10.0, state.completedDistanceMeters, 1e-6)
        val fixAtPause = state.fix!!

        val paused = engine.pause(2_000_000_000L)
        assertEquals(SimulationStatus.PAUSED, paused.status)
        assertEquals(0.0, paused.actualSpeedKmh, 0.0)
        assertEquals(0.0, paused.fix!!.speedMps, 0.0)
        assertEquals(36.0, paused.targetSpeedKmh, 0.0)
        assertEquals(10.0, paused.completedDistanceMeters, 1e-6)
        assertLatLng(LatLng(fixAtPause.lat, fixAtPause.lng), paused.fix)
        assertAngle(fixAtPause.bearingDegrees, paused.fix.bearingDegrees)
        assertEquals(SimulationStatus.PAUSED, engine.checkpoint()!!.status)

        val pausedTick = engine.tick(500_000_000_000L)
        assertEquals(paused, pausedTick)
        assertEquals(10.0, pausedTick.completedDistanceMeters, 1e-6)

        val resumed = engine.resume(600_000_000_000L)
        assertEquals(SimulationStatus.RUNNING, resumed.status)
        assertEquals(10.0, resumed.completedDistanceMeters, 1e-6)
        assertLatLng(LatLng(fixAtPause.lat, fixAtPause.lng), resumed.fix)

        // Same instant as resume -> no elapsed time, no movement.
        val zeroTick = engine.tick(600_000_000_000L)
        assertEquals(10.0, zeroTick.completedDistanceMeters, 1e-6)

        // One second after resume moves exactly 10 m, not 600 seconds worth.
        val next = engine.tick(601_000_000_000L)
        assertEquals(20.0, next.completedDistanceMeters, 1e-6)
        assertLatLng(locate(decodedShort, 20.0).first, next.fix)

        // Redundant pause/resume calls are no-ops.
        val notPaused = engine.resume(602_000_000_000L)
        assertEquals(SimulationStatus.RUNNING, notPaused.status)
    }

    @Test
    fun targetSpeedChangesTakeEffectOnNextTickOnly() {
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(routeConfig(), 0L)
        var state = engine.tick(1_000_000_000L)
        assertEquals(10.0, state.completedDistanceMeters, 1e-6)
        val positionBefore = state.fix!!

        val updated = engine.updateTargetSpeed(72.0, 1_500_000_000L)
        assertEquals(72.0, updated.targetSpeedKmh, 0.0)
        assertEquals(72.0, updated.actualSpeedKmh, 0.0)
        assertEquals(10.0, updated.completedDistanceMeters, 1e-6)
        assertLatLng(LatLng(positionBefore.lat, positionBefore.lng), updated.fix)
        assertEquals(36.0 / 3.6, updated.fix!!.speedMps, 1e-9)

        // Time elapsed since the last tick (1.5 s) is used with the new target: 20 m/s * 1.5 = 30 m.
        state = engine.tick(2_500_000_000L)
        assertEquals(40.0, state.completedDistanceMeters, 1e-6)
        assertEquals(20.0, state.fix!!.speedMps, 1e-6)
        assertLatLng(locate(decodedShort, 40.0).first, state.fix)

        // PAUSED: target updates, actual display stays 0.
        engine.pause(3_000_000_000L)
        val pausedUpdate = engine.updateTargetSpeed(18.0, 3_100_000_000L)
        assertEquals(SimulationStatus.PAUSED, pausedUpdate.status)
        assertEquals(18.0, pausedUpdate.targetSpeedKmh, 0.0)
        assertEquals(0.0, pausedUpdate.actualSpeedKmh, 0.0)
        assertEquals(40.0, pausedUpdate.completedDistanceMeters, 1e-6)

        engine.resume(4_000_000_000L)
        val moved = engine.tick(5_000_000_000L)
        assertEquals(40.0 + 5.0, moved.completedDistanceMeters, 1e-6)
        assertEquals(18.0, moved.actualSpeedKmh, 0.0)
    }

    @Test
    fun restorePreservesLegRoundPositionAndDoesNotAdvanceDuringDowntime() {
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(
            routeConfig(tripMode = TripMode.ROUNDTRIP, roundCount = 3, targetSpeedKmh = 36.0),
            0L,
        )
        // 320 s at 10 m/s = 3200 m -> round 2 outbound (leg index 2) for a ~1.4 km outbound.
        var now = 0L
        repeat(320) {
            now += 1_000_000_000L
            engine.tick(now)
        }
        val before = engine.state()
        assertEquals(RouteLeg.OUTBOUND, before.leg)
        assertEquals(2, before.currentRound)
        assertEquals(3200.0, before.completedDistanceMeters, 1e-4)

        val checkpoint = engine.checkpoint()!!
        val json = AppJson.encodeToString(EngineCheckpoint.serializer(), checkpoint)
        val decoded = AppJson.decodeFromString(EngineCheckpoint.serializer(), json)
        assertEquals(checkpoint, decoded)

        val restoredEngine = DefaultSimulationEngine(Random(2))
        val downtimeNow = 10_000_000_000_000L
        val restored = restoredEngine.restore(decoded, downtimeNow)

        assertEquals(before.status, restored.status)
        assertEquals(before.leg, restored.leg)
        assertEquals(before.currentRound, restored.currentRound)
        assertEquals(before.roundCount, restored.roundCount)
        assertEquals(before.tripMode, restored.tripMode)
        assertEquals(before.completedDistanceMeters, restored.completedDistanceMeters, 1e-9)
        assertEquals(before.totalDistanceMeters, restored.totalDistanceMeters, 1e-9)
        assertEquals(before.targetSpeedKmh, restored.targetSpeedKmh, 0.0)
        assertEquals(before.actualSpeedKmh, restored.actualSpeedKmh, 0.0)
        assertLatLng(before.fix!!.let { LatLng(it.lat, it.lng) }, restored.fix)
        assertEquals(before.fix!!.bearingDegrees, restored.fix!!.bearingDegrees, 1e-6)
        assertTrue(restored.updatedAtMillis > 0L)

        // Tick at the restore instant: zero elapsed time.
        val zeroTick = restoredEngine.tick(downtimeNow)
        assertEquals(before.completedDistanceMeters, zeroTick.completedDistanceMeters, 1e-9)

        // Downtime never advances the route; elapsed time is capped at 3 s (30 m).
        val cappedTick = restoredEngine.tick(downtimeNow + 3600_000_000_000L)
        assertEquals(before.completedDistanceMeters + 30.0, cappedTick.completedDistanceMeters, 1e-6)
        assertLatLng(
            locate(decodedShort, cappedTick.completedDistanceMeters - 2 * shortLength).first,
            cappedTick.fix,
        )

        // Continue to the end: 6 legs, final position returns to origin A.
        var state = cappedTick
        var time = downtimeNow + 3600_000_000_000L
        var guard = 0
        while (state.status == SimulationStatus.RUNNING && guard++ < 2000) {
            time += 1_000_000_000L
            state = restoredEngine.tick(time)
        }
        assertEquals(SimulationStatus.COMPLETED, state.status)
        assertEquals(3, state.currentRound)
        assertEquals(RouteLeg.RETURN, state.leg)
        assertEquals(6.0 * shortLength, state.completedDistanceMeters, 1e-4)
        assertLatLng(decodedShort.first(), state.fix)
    }

    @Test
    fun restoreKeepsPausedAndHoldingAndCompletedStates() {
        // PAUSED
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(routeConfig(), 0L)
        var now = 0L
        repeat(5) {
            now += 1_000_000_000L
            engine.tick(now)
        }
        val paused = engine.pause(now + 1_000_000_000L)
        val pausedCheckpoint = engine.checkpoint()!!
        val restoredPausedEngine = DefaultSimulationEngine(Random(2))
        val restoredPaused = restoredPausedEngine.restore(pausedCheckpoint, 500_000_000_000L)
        assertEquals(SimulationStatus.PAUSED, restoredPaused.status)
        assertEquals(0.0, restoredPaused.actualSpeedKmh, 0.0)
        assertEquals(0.0, restoredPaused.fix!!.speedMps, 0.0)
        assertEquals(paused.completedDistanceMeters, restoredPaused.completedDistanceMeters, 1e-9)
        assertLatLng(paused.fix!!.let { LatLng(it.lat, it.lng) }, restoredPaused.fix)
        val stillPaused = restoredPausedEngine.tick(600_000_000_000L)
        assertEquals(restoredPaused.completedDistanceMeters, stillPaused.completedDistanceMeters, 0.0)
        restoredPausedEngine.resume(700_000_000_000L)
        val moved = restoredPausedEngine.tick(701_000_000_000L)
        assertEquals(restoredPaused.completedDistanceMeters + 10.0, moved.completedDistanceMeters, 1e-6)

        // HOLDING
        val holdingEngine = DefaultSimulationEngine(Random(1))
        holdingEngine.startNew(routeConfig(holdAtEnd = true), 0L)
        now = 0L
        var holdingState = holdingEngine.state()
        var guard = 0
        while (holdingState.status == SimulationStatus.RUNNING && guard++ < 1000) {
            now += 1_000_000_000L
            holdingState = holdingEngine.tick(now)
        }
        val holdingCheckpoint = holdingEngine.checkpoint()!!
        val restoredHoldingEngine = DefaultSimulationEngine(Random(3))
        val restoredHolding = restoredHoldingEngine.restore(holdingCheckpoint, 900_000_000_000L)
        assertEquals(SimulationStatus.HOLDING, restoredHolding.status)
        assertEquals(0.0, restoredHolding.actualSpeedKmh, 0.0)
        assertEquals(0.0, restoredHolding.fix!!.speedMps, 0.0)
        assertLatLng(decodedShort.last(), restoredHolding.fix)
        assertEquals(shortLength, restoredHolding.completedDistanceMeters, 1e-6)
        assertEquals(SimulationStatus.HOLDING, restoredHoldingEngine.tick(901_000_000_000L).status)
        val completed = restoredHoldingEngine.setHoldAtEnd(false, 902_000_000_000L)
        assertEquals(SimulationStatus.COMPLETED, completed.status)
        assertEquals(0.0, completed.fix!!.speedMps, 0.0)

        // COMPLETED
        val completedEngine = DefaultSimulationEngine(Random(1))
        completedEngine.startNew(routeConfig(holdAtEnd = false), 0L)
        now = 0L
        var completedState = completedEngine.state()
        guard = 0
        while (completedState.status == SimulationStatus.RUNNING && guard++ < 1000) {
            now += 1_000_000_000L
            completedState = completedEngine.tick(now)
        }
        val completedCheckpoint = completedEngine.checkpoint()!!
        val restoredCompletedEngine = DefaultSimulationEngine(Random(4))
        val restoredCompleted = restoredCompletedEngine.restore(completedCheckpoint, 1_000_000_000_000L)
        assertEquals(SimulationStatus.COMPLETED, restoredCompleted.status)
        assertEquals(0.0, restoredCompleted.actualSpeedKmh, 0.0)
        assertEquals(0.0, restoredCompleted.fix!!.speedMps, 0.0)
        assertLatLng(decodedShort.last(), restoredCompleted.fix)
        assertEquals(shortLength, restoredCompleted.completedDistanceMeters, 1e-6)
    }

    @Test
    fun restoreNormalSessionKeepsStationaryPointAndStatus() {
        val engine = DefaultSimulationEngine(Random(1))
        val initial = engine.startNew(normalConfig(targetSpeedKmh = 20.0), 0L)
        val checkpoint = engine.checkpoint()!!
        assertEquals(0, checkpoint.legIndex)
        assertEquals(0.0, checkpoint.totalDistanceMeters, 0.0)
        assertEquals(0.0, checkpoint.completedDistanceMeters, 0.0)

        val restoredEngine = DefaultSimulationEngine(Random(2))
        val restored = restoredEngine.restore(checkpoint, 123_000_000_000L)
        assertEquals(SimulationStatus.RUNNING, restored.status)
        assertEquals(RouteLeg.NONE, restored.leg)
        assertEquals(TripMode.ONE_TRIP, restored.tripMode)
        assertEquals(1, restored.currentRound)
        assertEquals(1, restored.roundCount)
        assertEquals(0.0, restored.totalDistanceMeters, 0.0)
        assertEquals(0.0, restored.actualSpeedKmh, 0.0)
        assertEquals(0.0, restored.fix!!.speedMps, 0.0)
        assertLatLng(a, restored.fix)
        assertEquals(initial.fix!!.accuracyMeters, restored.fix.accuracyMeters, 0.0)
        val ticked = restoredEngine.tick(200_000_000_000L)
        assertLatLng(a, ticked.fix)
        assertEquals(0.0, ticked.completedDistanceMeters, 0.0)
    }

    @Test
    fun restoreClampsSpeedsAndClearsRealismFactorWhenDisabledOrStationary() {
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(routeConfig(targetSpeedKmh = 36.0), 0L)
        engine.tick(1_000_000_000L)
        val base = engine.checkpoint()!!

        val high = DefaultSimulationEngine(Random(2)).restore(
            base.copy(targetSpeedKmh = 500.0, actualSpeedKmh = 400.0),
            0L,
        )
        assertEquals(150.0, high.targetSpeedKmh, 0.0)
        assertEquals(150.0, high.actualSpeedKmh, 0.0)
        assertEquals(150.0 / 3.6, high.fix!!.speedMps, 1e-9)

        val negativeEngine = DefaultSimulationEngine(Random(2))
        val negative = negativeEngine.restore(
            base.copy(targetSpeedKmh = -20.0, actualSpeedKmh = 30.0, realismFactor = 0.5),
            0L,
        )
        assertEquals(0.0, negative.targetSpeedKmh, 0.0)
        assertEquals(0.0, negative.actualSpeedKmh, 0.0)
        assertEquals(0.0, negative.fix!!.speedMps, 0.0)
        assertEquals(0.0, negativeEngine.checkpoint()!!.realismFactor, 0.0)

        val realismDisabledEngine = DefaultSimulationEngine(Random(2))
        val realismDisabled = realismDisabledEngine.restore(
            base.copy(enhanceRealism = false, realismFactor = 0.8),
            0L,
        )
        assertEquals(0.0, realismDisabledEngine.checkpoint()!!.realismFactor, 0.0)
        assertEquals(36.0, realismDisabled.actualSpeedKmh, 0.0)
    }

    @Test
    fun restoreRejectsCorruptCheckpoints() {
        val source = DefaultSimulationEngine(Random(1))
        source.startNew(
            routeConfig(tripMode = TripMode.ROUNDTRIP, roundCount = 2),
            0L,
        )
        var now = 0L
        repeat(200) {
            now += 1_000_000_000L
            source.tick(now)
        }
        val valid = source.checkpoint()!!
        assertTrue(valid.legIndex >= 0)

        val invalidCheckpoints = listOf(
            valid.copy(status = SimulationStatus.IDLE),
            valid.copy(status = SimulationStatus.ERROR),
            valid.copy(status = SimulationStatus.RECOVERING),
            valid.copy(legIndex = -1),
            valid.copy(legIndex = 4),
            valid.copy(distanceOnLegMeters = -1.0),
            valid.copy(distanceOnLegMeters = Double.NaN),
            valid.copy(distanceOnLegMeters = shortLength * 10.0),
            valid.copy(completedDistanceMeters = -5.0),
            valid.copy(completedDistanceMeters = Double.POSITIVE_INFINITY),
            valid.copy(totalDistanceMeters = Double.NaN),
            valid.copy(targetSpeedKmh = Double.NaN),
            valid.copy(actualSpeedKmh = Double.NEGATIVE_INFINITY),
            valid.copy(realismFactor = Double.NaN),
            valid.copy(realismFactor = 1.5),
            valid.copy(realismFactor = -1.5),
            valid.copy(fix = null),
            valid.copy(fix = valid.fix!!.copy(lat = Double.NaN)),
            valid.copy(fix = valid.fix!!.copy(speedMps = Double.POSITIVE_INFINITY)),
            valid.copy(status = SimulationStatus.HOLDING),
            valid.copy(config = valid.config.copy(encodedOutboundPath = "")),
            valid.copy(config = valid.config.copy(encodedOutboundPath = PolylineCodec.encode(listOf(a), 5))),
            valid.copy(config = valid.config.copy(encodedOutboundPath = PolylineCodec.encode(listOf(a, a), 5))),
            valid.copy(config = valid.config.copy(polylinePrecision = 0)),
            valid.copy(config = valid.config.copy(accuracyMeters = -1.0)),
            valid.copy(config = SessionConfig(
                sessionId = "bad",
                mode = SessionMode.NORMAL,
                normalPoint = null,
            )),
        )

        for ((index, corrupt) in invalidCheckpoints.withIndex()) {
            val engine = DefaultSimulationEngine(Random(1))
            try {
                engine.restore(corrupt, 0L)
                throw AssertionError("Checkpoint #$index should have been rejected: $corrupt")
            } catch (expected: IllegalArgumentException) {
                assertNull("Engine must stay empty after failed restore #$index", engine.checkpoint())
                assertEquals(SimulationStatus.IDLE, engine.state().status)
            }
        }

        // Normal session checkpoint with non-zero leg index is also invalid.
        val normalSource = DefaultSimulationEngine(Random(1))
        normalSource.startNew(normalConfig(), 0L)
        val normalCheckpoint = normalSource.checkpoint()!!
        assertThrows(IllegalArgumentException::class.java) {
            DefaultSimulationEngine(Random(1)).restore(normalCheckpoint.copy(legIndex = 1), 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DefaultSimulationEngine(Random(1)).restore(normalCheckpoint.copy(distanceOnLegMeters = 12.0), 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DefaultSimulationEngine(Random(1)).restore(
                normalCheckpoint.copy(config = normalCheckpoint.config.copy(normalPoint = null)),
                0L,
            )
        }
    }

    @Test
    fun checkpointIsAvailableUntilStopAndSurvivesCompletedSessions() {
        val engine = DefaultSimulationEngine(Random(1))
        assertNull(engine.checkpoint())

        engine.startNew(routeConfig(holdAtEnd = true), 0L)
        val runningCheckpoint = engine.checkpoint()
        assertNotNull(runningCheckpoint)
        assertEquals(SimulationStatus.RUNNING, runningCheckpoint!!.status)
        assertCheckpointMatchesState(engine.state(), runningCheckpoint)

        val paused = engine.pause(1_000_000_000L)
        assertEquals(SimulationStatus.PAUSED, paused.status)
        assertEquals(SimulationStatus.PAUSED, engine.checkpoint()!!.status)

        val stopped = engine.stop(2_000_000_000L)
        assertEquals(SimulationStatus.IDLE, stopped.status)
        assertNull(stopped.fix)
        assertNull(engine.checkpoint())
        assertFalse(engine.checkpoint() != null)
        assertEquals(SimulationStatus.IDLE, engine.state().status)
    }

    private fun assertCheckpointMatchesState(state: com.lokagps.app.core.model.EngineState, checkpoint: EngineCheckpoint) {
        assertEquals(state.status, checkpoint.status)
        assertEquals(state.targetSpeedKmh, checkpoint.targetSpeedKmh, 0.0)
        assertEquals(state.actualSpeedKmh, checkpoint.actualSpeedKmh, 0.0)
        assertEquals(state.totalDistanceMeters, checkpoint.totalDistanceMeters, 0.0)
        assertEquals(state.completedDistanceMeters, checkpoint.completedDistanceMeters, 0.0)
        assertEquals(state.fix, checkpoint.fix)
        assertEquals(state.enhanceRealism, checkpoint.enhanceRealism)
        assertEquals(state.holdAtEnd, checkpoint.holdAtEnd)
        assertEquals(state.realismPercent, checkpoint.realismPercent)
        assertEquals(state.updatedAtMillis, checkpoint.updatedAtMillis)
    }

    @Test
    fun realismPercentClampsAppliesLiveAndSurvivesCheckpoint() {
        val startConfig = routeConfig(targetSpeedKmh = 36.0, enhanceRealism = true)
            .copy(realismPercent = 50)
        val engine = DefaultSimulationEngine(Random(1))
        val initial = engine.startNew(startConfig, 0L)
        assertEquals(50, initial.realismPercent)
        assertEquals(50, engine.checkpoint()!!.realismPercent)

        var now = 0L
        var ticked = initial
        var guard = 0
        while (abs(engine.checkpoint()!!.realismFactor) < 1e-6 && guard++ < 50) {
            now += 1_000_000_000L
            ticked = engine.tick(now)
        }
        val beforeFactor = engine.checkpoint()!!.realismFactor
        val beforeDistance = ticked.completedDistanceMeters

        val changed = engine.setRealismPercent(25, now + 1_000_000_000L)
        assertEquals(25, changed.realismPercent)
        assertEquals(25, engine.checkpoint()!!.realismPercent)
        assertEquals(beforeDistance, changed.completedDistanceMeters, 0.0)
        assertEquals(beforeFactor, engine.checkpoint()!!.realismFactor, 0.0)
        assertEquals(
            36.0 * (1.0 + beforeFactor * 0.25),
            changed.actualSpeedKmh,
            1e-9,
        )

        assertEquals(1, engine.setRealismPercent(0, now + 2_000_000_000L).realismPercent)
        assertEquals(50, engine.setRealismPercent(99, now + 3_000_000_000L).realismPercent)
        val checkpoint = engine.checkpoint()!!
        assertEquals(50, checkpoint.realismPercent)

        val restoredEngine = DefaultSimulationEngine(Random(2))
        val restored = restoredEngine.restore(checkpoint, now + 4_000_000_000L)
        assertEquals(50, restored.realismPercent)
        assertEquals(50, restoredEngine.checkpoint()!!.realismPercent)

        val paused = restoredEngine.pause(now + 5_000_000_000L)
        assertEquals(SimulationStatus.PAUSED, paused.status)
        val pausedChanged = restoredEngine.setRealismPercent(10, now + 6_000_000_000L)
        assertEquals(SimulationStatus.PAUSED, pausedChanged.status)
        assertEquals(10, pausedChanged.realismPercent)
        assertEquals(0.0, pausedChanged.actualSpeedKmh, 0.0)

        val clampedStart = DefaultSimulationEngine(Random(1)).startNew(
            routeConfig().copy(realismPercent = 0),
            0L,
        )
        assertEquals(1, clampedStart.realismPercent)
        val clampedRestore = DefaultSimulationEngine(Random(1)).restore(
            checkpoint.copy(realismPercent = 99),
            0L,
        )
        assertEquals(50, clampedRestore.realismPercent)
    }

    @Test
    fun updatesAfterCompletionAreIgnoredExceptHoldFlag() {
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(routeConfig(holdAtEnd = false), 0L)
        var now = 0L
        var state = engine.state()
        var guard = 0
        while (state.status == SimulationStatus.RUNNING && guard++ < 1000) {
            now += 1_000_000_000L
            state = engine.tick(now)
        }
        assertEquals(SimulationStatus.COMPLETED, state.status)
        val completed = state

        assertEquals(completed, engine.pause(now + 1_000_000_000L))
        assertEquals(completed, engine.resume(now + 2_000_000_000L))
        assertEquals(completed, engine.updateTargetSpeed(100.0, now + 3_000_000_000L))
        assertEquals(completed, engine.setEnhanceRealism(true, now + 4_000_000_000L))
        assertEquals(completed, engine.setRealismPercent(45, now + 4_500_000_000L))
        assertEquals(completed, engine.tick(now + 5_000_000_000L))

        val holdDisabled = engine.setHoldAtEnd(false, now + 6_000_000_000L)
        assertEquals(SimulationStatus.COMPLETED, holdDisabled.status)
        assertFalse(holdDisabled.holdAtEnd)
    }

    @Test
    fun stopClearsStateAndAllowsCleanRestart() {
        val engine = DefaultSimulationEngine(Random(1))
        engine.startNew(routeConfig(targetSpeedKmh = 36.0), 0L)
        engine.tick(1_000_000_000L)
        val stopped = engine.stop(2_000_000_000L)
        assertEquals(SimulationStatus.IDLE, stopped.status)
        assertNull(stopped.fix)
        assertEquals(0.0, stopped.completedDistanceMeters, 0.0)
        assertEquals(0.0, stopped.totalDistanceMeters, 0.0)
        assertNull(engine.checkpoint())
        assertEquals(SimulationStatus.IDLE, engine.tick(3_000_000_000L).status)
        assertEquals(SimulationStatus.IDLE, engine.pause(4_000_000_000L).status)
        assertNull(engine.checkpoint())

        val restarted = engine.startNew(normalConfig(), 5_000_000_000L)
        assertEquals(SimulationStatus.RUNNING, restarted.status)
        assertLatLng(a, restarted.fix)
        assertNotNull(engine.checkpoint())
    }
}
