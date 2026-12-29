package com.lokagps.app.domain.simulation

import com.lokagps.app.core.model.EngineState
import com.lokagps.app.core.model.GeoFix
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.RouteLeg
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.core.model.TripMode
import com.lokagps.app.core.util.Geo
import com.lokagps.app.core.util.PolylineCodec
import kotlin.math.abs
import kotlin.random.Random

/**
 * Pure (Android-free) implementation of [SimulationEngine]. Not thread-safe: callers must
 * serialize access. All time comes from the `nowNanos` parameters.
 */
class DefaultSimulationEngine(private val random: Random = Random.Default) : SimulationEngine {

    private data class Segment(
        val start: LatLng,
        val end: LatLng,
        val startDistance: Double,
        val length: Double,
        val bearing: Double,
    ) {
        val endDistance: Double get() = startDistance + length
    }

    private class Leg(
        val points: List<LatLng>,
        val length: Double,
        val segments: List<Segment>,
        val initialBearing: Double,
    )

    private class BuiltSession(
        val config: SessionConfig,
        val legs: List<Leg>,
        val outboundLength: Double,
        val totalDistance: Double,
        val roundCount: Int,
        val tripMode: TripMode,
    )

    private var session: BuiltSession? = null
    private var status: SimulationStatus = SimulationStatus.IDLE
    private var legIndex: Int = 0
    private var distanceOnLeg: Double = 0.0
    private var targetSpeedKmh: Double = 0.0
    private var actualSpeedKmh: Double = 0.0
    private var realismFactor: Double = 0.0
    private var enhanceRealism: Boolean = false
    private var realismPercent: Int = 30
    private var holdAtEnd: Boolean = false
    private var fix: GeoFix? = null
    private var lastTickNanos: Long = 0L
    private var updatedAtMillis: Long = 0L

    override fun startNew(config: SessionConfig, nowNanos: Long): EngineState {
        val built = buildSession(config)
        session = built
        status = SimulationStatus.RUNNING
        legIndex = 0
        distanceOnLeg = 0.0
        targetSpeedKmh = clampSpeed(config.targetSpeedKmh)
        actualSpeedKmh = 0.0
        realismFactor = 0.0
        enhanceRealism = config.enhanceRealism
        realismPercent = config.realismPercent.coerceIn(1, 50)
        holdAtEnd = config.holdAtEnd
        lastTickNanos = nowNanos
        updatedAtMillis = System.currentTimeMillis()

        when (config.mode) {
            SessionMode.NORMAL -> {
                val point = config.normalPoint!!
                fix = GeoFix(
                    lat = point.lat,
                    lng = point.lng,
                    speedMps = 0.0,
                    bearingDegrees = 0.0,
                    accuracyMeters = config.accuracyMeters,
                    altitudeMeters = 0.0,
                )
            }

            SessionMode.ROUTE -> {
                actualSpeedKmh = if (targetSpeedKmh == 0.0) 0.0 else targetSpeedKmh
                val firstLeg = built.legs.first()
                val (position, bearing) = positionOnLeg(firstLeg, 0.0)
                fix = GeoFix(
                    lat = position.lat,
                    lng = position.lng,
                    speedMps = 0.0,
                    bearingDegrees = bearing,
                    accuracyMeters = config.accuracyMeters,
                    altitudeMeters = 0.0,
                )
            }
        }
        return state()
    }

    override fun restore(checkpoint: EngineCheckpoint, nowNanos: Long): EngineState {
        val config = checkpoint.config
        val built = buildSession(config)
        val isNormal = config.mode == SessionMode.NORMAL

        require(
            checkpoint.status == SimulationStatus.RUNNING ||
                checkpoint.status == SimulationStatus.PAUSED ||
                checkpoint.status == SimulationStatus.HOLDING ||
                checkpoint.status == SimulationStatus.COMPLETED,
        ) { "Invalid checkpoint status: ${checkpoint.status}" }
        require(checkpoint.targetSpeedKmh.isFinite()) { "Target speed must be finite" }
        require(checkpoint.actualSpeedKmh.isFinite()) { "Actual speed must be finite" }
        require(
            checkpoint.realismFactor.isFinite() &&
                checkpoint.realismFactor in -1.0..1.0,
        ) { "Realism factor must be finite and within [-1, 1]" }
        require(
            checkpoint.distanceOnLegMeters.isFinite() &&
                checkpoint.distanceOnLegMeters >= 0.0,
        ) { "Distance on leg must be finite and non-negative" }
        require(
            checkpoint.completedDistanceMeters.isFinite() &&
                checkpoint.completedDistanceMeters >= 0.0,
        ) { "Completed distance must be finite and non-negative" }
        require(
            checkpoint.totalDistanceMeters.isFinite() &&
                checkpoint.totalDistanceMeters >= 0.0,
        ) { "Total distance must be finite and non-negative" }

        val checkpointFix = checkpoint.fix ?: throw IllegalArgumentException("Checkpoint fix is missing")
        require(
            checkpointFix.lat.isFinite() &&
                checkpointFix.lng.isFinite() &&
                checkpointFix.lat in -90.0..90.0 &&
                checkpointFix.lng in -180.0..180.0 &&
                checkpointFix.speedMps.isFinite() &&
                checkpointFix.bearingDegrees.isFinite() &&
                checkpointFix.accuracyMeters.isFinite() &&
                checkpointFix.accuracyMeters >= 0.0,
        ) { "Checkpoint fix is invalid" }

        var restoredLegIndex = 0
        var restoredDistance = 0.0
        if (isNormal) {
            require(checkpoint.legIndex == 0) { "Normal session cannot have a leg index" }
            require(checkpoint.distanceOnLegMeters <= 1e-6) { "Normal session cannot have leg distance" }
            require(checkpoint.completedDistanceMeters <= 1e-6) { "Normal session cannot have completed distance" }
        } else {
            require(checkpoint.legIndex in built.legs.indices) { "Leg index out of range" }
            restoredLegIndex = checkpoint.legIndex
            val legLength = built.outboundLength
            require(checkpoint.distanceOnLegMeters <= legLength + 1e-3) {
                "Distance on leg exceeds leg length"
            }
            restoredDistance = checkpoint.distanceOnLegMeters.coerceIn(0.0, legLength)
            require(checkpoint.completedDistanceMeters <= built.totalDistance + 1e-2) {
                "Completed distance exceeds total distance"
            }
            if (checkpoint.status == SimulationStatus.HOLDING || checkpoint.status == SimulationStatus.COMPLETED) {
                require(
                    restoredLegIndex == built.legs.lastIndex &&
                        legLength - restoredDistance <= 1e-3,
                ) { "Final status checkpoint is not at the end of the route" }
                restoredLegIndex = built.legs.lastIndex
                restoredDistance = legLength
            }
        }

        session = built
        status = checkpoint.status
        legIndex = restoredLegIndex
        distanceOnLeg = restoredDistance
        targetSpeedKmh = clampSpeed(checkpoint.targetSpeedKmh)
        enhanceRealism = checkpoint.enhanceRealism
        realismPercent = checkpoint.realismPercent.coerceIn(1, 50)
        holdAtEnd = checkpoint.holdAtEnd
        lastTickNanos = nowNanos
        updatedAtMillis = System.currentTimeMillis()

        var factor = if (checkpoint.enhanceRealism) checkpoint.realismFactor else 0.0
        if (targetSpeedKmh == 0.0) factor = 0.0
        realismFactor = factor

        if (isNormal) {
            val point = config.normalPoint!!
            actualSpeedKmh = 0.0
            fix = GeoFix(
                lat = point.lat,
                lng = point.lng,
                speedMps = 0.0,
                bearingDegrees = checkpointFix.bearingDegrees,
                accuracyMeters = config.accuracyMeters,
                altitudeMeters = 0.0,
            )
        } else {
            val leg = built.legs[legIndex]
            val (position, bearing) = positionOnLeg(leg, distanceOnLeg)
            val restoredActual = when {
                status != SimulationStatus.RUNNING -> 0.0
                targetSpeedKmh == 0.0 -> 0.0
                else -> clampSpeed(checkpoint.actualSpeedKmh)
            }
            actualSpeedKmh = restoredActual
            fix = GeoFix(
                lat = position.lat,
                lng = position.lng,
                speedMps = if (status == SimulationStatus.RUNNING) restoredActual / 3.6 else 0.0,
                bearingDegrees = bearing,
                accuracyMeters = config.accuracyMeters,
                altitudeMeters = 0.0,
            )
        }
        return state()
    }

    override fun tick(nowNanos: Long): EngineState {
        val built = session ?: return state()
        if (status != SimulationStatus.RUNNING) return state()

        val elapsedSeconds = ((nowNanos - lastTickNanos) / 1e9).coerceIn(0.0, MAX_TICK_SECONDS)
        lastTickNanos = nowNanos

        if (built.config.mode == SessionMode.NORMAL) {
            actualSpeedKmh = 0.0
            realismFactor = 0.0
            fix = fix?.copy(speedMps = 0.0)
            updatedAtMillis = System.currentTimeMillis()
            return state()
        }

        updateSpeedForTick()

        val advance = actualSpeedKmh / 3.6 * elapsedSeconds
        if (advance > 0.0) {
            advanceAlong(built, advance)
        } else {
            val leg = built.legs[legIndex]
            val (position, bearing) = positionOnLeg(leg, distanceOnLeg)
            fix = GeoFix(
                lat = position.lat,
                lng = position.lng,
                speedMps = if (status == SimulationStatus.RUNNING) actualSpeedKmh / 3.6 else 0.0,
                bearingDegrees = bearing,
                accuracyMeters = built.config.accuracyMeters,
                altitudeMeters = 0.0,
            )
        }
        updatedAtMillis = System.currentTimeMillis()
        return state()
    }

    override fun pause(nowNanos: Long): EngineState {
        if (session == null || status != SimulationStatus.RUNNING) return state()
        status = SimulationStatus.PAUSED
        actualSpeedKmh = 0.0
        fix = fix?.copy(speedMps = 0.0)
        updatedAtMillis = System.currentTimeMillis()
        return state()
    }

    override fun resume(nowNanos: Long): EngineState {
        if (session == null || status != SimulationStatus.PAUSED) return state()
        status = SimulationStatus.RUNNING
        lastTickNanos = nowNanos
        updatedAtMillis = System.currentTimeMillis()
        return state()
    }

    override fun stop(nowNanos: Long): EngineState {
        session = null
        status = SimulationStatus.IDLE
        legIndex = 0
        distanceOnLeg = 0.0
        targetSpeedKmh = 0.0
        actualSpeedKmh = 0.0
        realismFactor = 0.0
        enhanceRealism = false
        realismPercent = 30
        holdAtEnd = false
        fix = null
        lastTickNanos = 0L
        updatedAtMillis = System.currentTimeMillis()
        return state()
    }

    override fun updateTargetSpeed(speedKmh: Double, nowNanos: Long): EngineState {
        val built = session ?: return state()
        if (status != SimulationStatus.RUNNING && status != SimulationStatus.PAUSED) return state()
        val clamped = clampSpeed(speedKmh)
        targetSpeedKmh = clamped
        if (clamped == 0.0) realismFactor = 0.0
        actualSpeedKmh = computeActualForDisplay(built, clamped)
        updatedAtMillis = System.currentTimeMillis()
        return state()
    }

    override fun setEnhanceRealism(enabled: Boolean, nowNanos: Long): EngineState {
        val built = session ?: return state()
        if (status != SimulationStatus.RUNNING && status != SimulationStatus.PAUSED) return state()
        if (enhanceRealism == enabled) return state()
        enhanceRealism = enabled
        realismFactor = 0.0
        actualSpeedKmh = computeActualForDisplay(built, targetSpeedKmh)
        updatedAtMillis = System.currentTimeMillis()
        return state()
    }

    override fun setRealismPercent(percent: Int, nowNanos: Long): EngineState {
        val built = session ?: return state()
        if (status != SimulationStatus.RUNNING && status != SimulationStatus.PAUSED) return state()
        val clamped = percent.coerceIn(1, 50)
        if (realismPercent == clamped) return state()
        realismPercent = clamped
        actualSpeedKmh = computeActualForDisplay(built, targetSpeedKmh)
        updatedAtMillis = System.currentTimeMillis()
        return state()
    }

    override fun setHoldAtEnd(enabled: Boolean, nowNanos: Long): EngineState {
        if (session == null) return state()
        holdAtEnd = enabled
        if (status == SimulationStatus.HOLDING && !enabled) {
            status = SimulationStatus.COMPLETED
            actualSpeedKmh = 0.0
            fix = fix?.copy(speedMps = 0.0)
        }
        updatedAtMillis = System.currentTimeMillis()
        return state()
    }

    override fun state(): EngineState {
        val built = session
            ?: return EngineState(status = SimulationStatus.IDLE, updatedAtMillis = updatedAtMillis)
        val config = built.config
        val isNormal = config.mode == SessionMode.NORMAL
        val leg = when {
            isNormal -> RouteLeg.NONE
            legIndex % 2 == 0 -> RouteLeg.OUTBOUND
            else -> RouteLeg.RETURN
        }
        val total = if (isNormal) 0.0 else built.totalDistance
        val completed = if (isNormal) {
            0.0
        } else {
            (legIndex * built.outboundLength + distanceOnLeg).coerceIn(0.0, total)
        }
        return EngineState(
            status = status,
            fix = fix,
            targetSpeedKmh = targetSpeedKmh,
            actualSpeedKmh = actualSpeedKmh,
            totalDistanceMeters = total,
            completedDistanceMeters = completed,
            currentRound = if (isNormal) 1 else legIndex / 2 + 1,
            roundCount = if (isNormal) 1 else built.roundCount,
            leg = leg,
            tripMode = if (isNormal) TripMode.ONE_TRIP else built.tripMode,
            enhanceRealism = enhanceRealism,
            holdAtEnd = holdAtEnd,
            realismPercent = realismPercent,
            message = null,
            updatedAtMillis = updatedAtMillis,
        )
    }

    override fun checkpoint(): EngineCheckpoint? {
        val built = session ?: return null
        val config = built.config
        val isNormal = config.mode == SessionMode.NORMAL
        val completed = if (isNormal) {
            0.0
        } else {
            (legIndex * built.outboundLength + distanceOnLeg).coerceIn(0.0, built.totalDistance)
        }
        return EngineCheckpoint(
            config = config,
            status = status,
            legIndex = if (isNormal) 0 else legIndex,
            distanceOnLegMeters = if (isNormal) 0.0 else distanceOnLeg,
            completedDistanceMeters = completed,
            totalDistanceMeters = if (isNormal) 0.0 else built.totalDistance,
            targetSpeedKmh = targetSpeedKmh,
            actualSpeedKmh = actualSpeedKmh,
            realismFactor = realismFactor,
            enhanceRealism = enhanceRealism,
            holdAtEnd = holdAtEnd,
            realismPercent = realismPercent,
            fix = fix,
            updatedAtMillis = updatedAtMillis,
        )
    }

    private fun realismAmplitude(): Double = realismPercent.coerceIn(1, 50) / 100.0

    private fun computeActualForDisplay(built: BuiltSession, target: Double): Double {
        if (built.config.mode == SessionMode.NORMAL) return 0.0
        if (status != SimulationStatus.RUNNING) return 0.0
        if (target <= 0.0) return 0.0
        if (!enhanceRealism) return target
        return (target * (1.0 + realismFactor * realismAmplitude())).coerceIn(0.0, MAX_SPEED_KMH)
    }

    private fun updateSpeedForTick() {
        if (targetSpeedKmh <= 0.0) {
            realismFactor = 0.0
            actualSpeedKmh = 0.0
            return
        }
        if (enhanceRealism) {
            val next = (realismFactor * REALISM_PERSISTENCE +
                (random.nextDouble() * 2.0 - 1.0) * REALISM_DRIVE)
                .coerceIn(-1.0, 1.0)
            realismFactor = next
            actualSpeedKmh = (targetSpeedKmh * (1.0 + next * realismAmplitude()))
                .coerceIn(0.0, MAX_SPEED_KMH)
        } else {
            realismFactor = 0.0
            actualSpeedKmh = targetSpeedKmh
        }
    }

    private fun advanceAlong(built: BuiltSession, advanceMeters: Double) {
        var remaining = advanceMeters
        var guard = 0
        while (remaining > 0.0 && guard++ < MAX_ADVANCE_STEPS) {
            val leg = built.legs[legIndex]
            val available = (leg.length - distanceOnLeg).coerceAtLeast(0.0)
            when {
                remaining + DISTANCE_EPSILON < available -> {
                    distanceOnLeg += remaining
                    remaining = 0.0
                }

                legIndex < built.legs.lastIndex -> {
                    remaining = (remaining - available).coerceAtLeast(0.0)
                    legIndex += 1
                    distanceOnLeg = 0.0
                }

                else -> {
                    distanceOnLeg = leg.length
                    remaining = 0.0
                }
            }
        }

        val leg = built.legs[legIndex]
        val arrivedAtEnd = legIndex == built.legs.lastIndex &&
            leg.length - distanceOnLeg <= DISTANCE_EPSILON
        if (arrivedAtEnd) {
            distanceOnLeg = leg.length
            val (position, bearing) = positionOnLeg(leg, leg.length)
            actualSpeedKmh = 0.0
            fix = GeoFix(
                lat = position.lat,
                lng = position.lng,
                speedMps = 0.0,
                bearingDegrees = bearing,
                accuracyMeters = built.config.accuracyMeters,
                altitudeMeters = 0.0,
            )
            status = if (holdAtEnd) SimulationStatus.HOLDING else SimulationStatus.COMPLETED
        } else {
            val (position, bearing) = positionOnLeg(leg, distanceOnLeg)
            fix = GeoFix(
                lat = position.lat,
                lng = position.lng,
                speedMps = actualSpeedKmh / 3.6,
                bearingDegrees = bearing,
                accuracyMeters = built.config.accuracyMeters,
                altitudeMeters = 0.0,
            )
        }
    }

    private fun positionOnLeg(leg: Leg, distance: Double): Pair<LatLng, Double> {
        if (leg.segments.isEmpty()) {
            return (leg.points.firstOrNull() ?: LatLng(0.0, 0.0)) to leg.initialBearing
        }
        val clamped = distance.coerceIn(0.0, leg.length)
        val segment = leg.segments.firstOrNull { clamped <= it.endDistance + DISTANCE_EPSILON }
            ?: leg.segments.last()
        val fraction = if (segment.length > 0.0) {
            ((clamped - segment.startDistance) / segment.length).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val position = Geo.interpolate(segment.start, segment.end, fraction)
        return position to segment.bearing
    }

    private fun buildSession(config: SessionConfig): BuiltSession {
        require(config.accuracyMeters.isFinite() && config.accuracyMeters >= 0.0) {
            "Accuracy must be finite and non-negative"
        }
        return when (config.mode) {
            SessionMode.NORMAL -> {
                val point = config.normalPoint
                    ?: throw IllegalArgumentException("Normal session requires a normal point")
                require(
                    point.lat.isFinite() && point.lng.isFinite() &&
                        point.lat in -90.0..90.0 && point.lng in -180.0..180.0,
                ) { "Normal point is invalid" }
                BuiltSession(
                    config = config,
                    legs = emptyList(),
                    outboundLength = 0.0,
                    totalDistance = 0.0,
                    roundCount = 1,
                    tripMode = TripMode.ONE_TRIP,
                )
            }

            SessionMode.ROUTE -> {
                require(config.polylinePrecision in 1..7) { "Invalid polyline precision" }
                val decoded = try {
                    PolylineCodec.decode(config.encodedOutboundPath, config.polylinePrecision)
                } catch (e: Exception) {
                    throw IllegalArgumentException("Encoded route path is invalid", e)
                }
                require(decoded.size >= 2) { "Route path requires at least 2 points" }
                require(
                    decoded.all {
                        it.lat.isFinite() && it.lng.isFinite() &&
                            it.lat in -90.0..90.0 && it.lng in -180.0..180.0
                    },
                ) { "Route path contains invalid coordinates" }
                val outboundLength = Geo.pathLengthMeters(decoded)
                require(outboundLength.isFinite() && outboundLength > 0.0) {
                    "Route path length must be positive"
                }
                val isRoundTrip = config.tripMode == TripMode.ROUNDTRIP
                val rounds = if (isRoundTrip) config.roundCount.coerceAtLeast(1) else 1
                val legCount = if (isRoundTrip) 2 * rounds else 1
                val outboundLeg = buildLeg(decoded)
                val returnLeg = if (isRoundTrip) buildLeg(decoded.reversed()) else outboundLeg
                val legs = List(legCount) { index ->
                    if (index % 2 == 0) outboundLeg else returnLeg
                }
                BuiltSession(
                    config = config,
                    legs = legs,
                    outboundLength = outboundLength,
                    totalDistance = outboundLength * legCount,
                    roundCount = rounds,
                    tripMode = if (isRoundTrip) TripMode.ROUNDTRIP else TripMode.ONE_TRIP,
                )
            }
        }
    }

    private fun buildLeg(points: List<LatLng>): Leg {
        val segments = ArrayList<Segment>()
        var cumulative = 0.0
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val distance = Geo.haversineMeters(a, b)
            if (distance.isFinite() && distance > 0.0) {
                segments.add(
                    Segment(
                        start = a,
                        end = b,
                        startDistance = cumulative,
                        length = distance,
                        bearing = Geo.bearingDegrees(a, b),
                    ),
                )
                cumulative += distance
            }
        }
        val initialBearing = segments.firstOrNull()?.bearing ?: 0.0
        return Leg(
            points = points,
            length = cumulative,
            segments = segments,
            initialBearing = initialBearing,
        )
    }

    private fun clampSpeed(speedKmh: Double): Double {
        if (speedKmh.isNaN()) return 0.0
        return speedKmh.coerceIn(0.0, MAX_SPEED_KMH)
    }

    companion object {
        const val MAX_SPEED_KMH: Double = 150.0
        private const val MAX_TICK_SECONDS: Double = 3.0
        private const val REALISM_PERSISTENCE: Double = 0.60
        private const val REALISM_DRIVE: Double = 0.85
        private const val DISTANCE_EPSILON: Double = 1e-9
        private const val MAX_ADVANCE_STEPS: Int = 100_000
    }
}
