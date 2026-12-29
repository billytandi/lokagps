package com.lokagps.app.domain.simulation

import com.lokagps.app.core.model.EngineState
import com.lokagps.app.core.model.GeoFix
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SimulationStatus
import kotlinx.serialization.Serializable

/**
 * Complete resumable simulation state. Written atomically by the engine after every tick and on
 * every state change. The injector caches the last good fix separately, so recovery can re-inject
 * a location before the engine has finished restoring.
 */
@Serializable
data class EngineCheckpoint(
    val config: SessionConfig,
    val status: SimulationStatus = SimulationStatus.IDLE,
    /** Index into the leg sequence. One Trip has 1 leg; Roundtrip N has 2*N legs. */
    val legIndex: Int = 0,
    val distanceOnLegMeters: Double = 0.0,
    val completedDistanceMeters: Double = 0.0,
    val totalDistanceMeters: Double = 0.0,
    val targetSpeedKmh: Double = 0.0,
    val actualSpeedKmh: Double = 0.0,
    /** Mean-reverting fluctuation factor in [-1, 1]; 0 when realism is off. */
    val realismFactor: Double = 0.0,
    val enhanceRealism: Boolean = false,
    val holdAtEnd: Boolean = false,
    /** Speed variation percentage around the target (1..50). */
    val realismPercent: Int = 30,
    val fix: GeoFix? = null,
    val updatedAtMillis: Long = 0L,
)

/**
 * Pure simulation state machine. No Android dependencies: all time comes from [nowNanos]
 * (a monotonic clock such as System.nanoTime()), which makes every transition unit-testable.
 */
interface SimulationEngine {
    /** Starts a brand new session from [config] and returns the initial RUNNING state at A. */
    fun startNew(config: SessionConfig, nowNanos: Long): EngineState

    /**
     * Restores a persisted session and returns its state. RUNNING and HOLDING keep their status;
     * callers must not let time spent dead advance the route (position resumes at the checkpoint).
     * Throws IllegalArgumentException when the checkpoint cannot be restored.
     */
    fun restore(checkpoint: EngineCheckpoint, nowNanos: Long): EngineState

    /**
     * Advances the simulation to [nowNanos]. Only RUNNING moves. PAUSED, HOLDING, COMPLETED and
     * ERROR are returned unchanged. The first tick after start/restore/resume uses the time elapsed
     * since that moment, capped to a small maximum so stalls never teleport the marker.
     */
    fun tick(nowNanos: Long): EngineState

    fun pause(nowNanos: Long): EngineState

    fun resume(nowNanos: Long): EngineState

    fun stop(nowNanos: Long): EngineState

    /** Live updates allowed while RUNNING/PAUSED. 0 km/h keeps the session RUNNING but stationary. */
    fun updateTargetSpeed(speedKmh: Double, nowNanos: Long): EngineState

    fun setEnhanceRealism(enabled: Boolean, nowNanos: Long): EngineState

    fun setRealismPercent(percent: Int, nowNanos: Long): EngineState

    /** If toggled OFF while HOLDING, the state transitions to COMPLETED (injector then stops). */
    fun setHoldAtEnd(enabled: Boolean, nowNanos: Long): EngineState

    fun state(): EngineState

    /** Latest snapshot for persistence; null after stop() or before startNew()/restore(). */
    fun checkpoint(): EngineCheckpoint?
}
