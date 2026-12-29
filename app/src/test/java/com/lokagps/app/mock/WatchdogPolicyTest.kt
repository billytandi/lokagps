package com.lokagps.app.mock

import com.lokagps.app.core.model.GeoFix
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.SimulationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchdogPolicyTest {
    private fun snapshot(active: Boolean) = InjectionSnapshot(
        active = active,
        configJson = "{}",
        lastState = MockState(status = if (active) SimulationStatus.RUNNING else SimulationStatus.IDLE),
        lastFix = GeoFix(lat = -6.2, lng = 106.8),
        lastFixWallMillis = 1_000L,
        recoveryCount = 2,
    )

    @Test
    fun heartbeatFreshWithinWindowIsNotStale() {
        val now = 100_000L
        val hb = InjectorHeartbeat(timestampMillis = now - WatchdogPolicy.HEARTBEAT_STALE_MS, active = true)
        assertFalse(WatchdogPolicy.isHeartbeatStale(now, hb))
    }

    @Test
    fun heartbeatOlderThanWindowIsStale() {
        val now = 100_000L
        val hb = InjectorHeartbeat(timestampMillis = now - WatchdogPolicy.HEARTBEAT_STALE_MS - 1, active = true)
        assertTrue(WatchdogPolicy.isHeartbeatStale(now, hb))
    }

    @Test
    fun missingOrInactiveHeartbeatIsStale() {
        assertTrue(WatchdogPolicy.isHeartbeatStale(100_000L, null))
        assertTrue(WatchdogPolicy.isHeartbeatStale(100_000L, InjectorHeartbeat(99_999L, active = false)))
        assertTrue(WatchdogPolicy.isHeartbeatStale(100_000L, InjectorHeartbeat(0L, active = true)))
    }

    @Test
    fun recoverOnlyWhenSnapshotActiveAndHeartbeatStale() {
        val now = 200_000L
        val fresh = InjectorHeartbeat(now - 500L, active = true)
        val stale = InjectorHeartbeat(now - 20_000L, active = true)
        assertFalse(WatchdogPolicy.shouldRecover(now, snapshot(active = false), stale))
        assertFalse(WatchdogPolicy.shouldRecover(now, null, stale))
        assertFalse(WatchdogPolicy.shouldRecover(now, snapshot(active = true), fresh))
        assertTrue(WatchdogPolicy.shouldRecover(now, snapshot(active = true), stale))
        assertTrue(WatchdogPolicy.shouldRecover(now, snapshot(active = true), null))
    }

    @Test
    fun snapshotRoundTripsThroughAppJson() {
        val original = snapshot(active = true)
        val text = com.lokagps.app.core.model.AppJson.encodeToString(InjectionSnapshot.serializer(), original)
        val decoded = com.lokagps.app.core.model.AppJson.decodeFromString(InjectionSnapshot.serializer(), text)
        assertEquals(original, decoded)
        assertEquals(SimulationStatus.RUNNING, decoded.lastState.status)
        assertEquals(-6.2, decoded.lastFix!!.lat, 0.0)
    }
}
