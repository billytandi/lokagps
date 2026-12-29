package com.lokagps.app.domain.simulation

import com.lokagps.app.core.model.GeoFix
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EngineCheckpointStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleCheckpoint() = EngineCheckpoint(
        config = SessionConfig(
            sessionId = "cp-1",
            mode = SessionMode.ROUTE,
            origin = LatLng(-6.2, 106.8),
            originName = "A",
            destination = LatLng(-6.19, 106.81),
            destinationName = "B",
            waypoints = listOf(RouteWaypoint(id = "w1", name = "W1", address = "Jl. Test", lat = -6.195, lng = 106.805)),
            travelProfile = TravelProfile.WALKING,
            encodedOutboundPath = "encoded-path",
            polylinePrecision = 5,
            routeDistanceMeters = 1234.5,
            routeDurationSeconds = 567.8,
            tripMode = TripMode.ROUNDTRIP,
            roundCount = 3,
            targetSpeedKmh = 42.0,
            enhanceRealism = true,
            holdAtEnd = true,
            accuracyMeters = 6.0,
            createdAtMillis = 111L,
        ),
        status = SimulationStatus.PAUSED,
        legIndex = 2,
        distanceOnLegMeters = 50.0,
        completedDistanceMeters = 1500.0,
        totalDistanceMeters = 4000.0,
        targetSpeedKmh = 42.0,
        actualSpeedKmh = 0.0,
        realismFactor = 0.35,
        enhanceRealism = true,
        holdAtEnd = true,
        fix = GeoFix(
            lat = -6.195,
            lng = 106.805,
            speedMps = 0.0,
            bearingDegrees = 123.4,
            accuracyMeters = 6.0,
        ),
        updatedAtMillis = 999L,
    )

    @Test
    fun saveLoadAndClearRoundTrip() {
        val file = File(tempFolder.root, "nested/dir/engine_checkpoint.json")
        val store = EngineCheckpointStore(file)
        assertNull(store.load())

        val checkpoint = sampleCheckpoint()
        assertTrue(store.save(checkpoint))
        assertTrue(file.exists())

        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals(checkpoint, loaded)

        store.clear()
        assertFalse(file.exists())
        assertNull(store.load())

        // Saving again after clear works.
        assertTrue(store.save(checkpoint))
        assertEquals(checkpoint, store.load())
    }

    @Test
    fun saveOverwritesPreviousCheckpoint() {
        val file = File(tempFolder.root, "engine_checkpoint.json")
        val store = EngineCheckpointStore(file)
        val first = sampleCheckpoint()
        val second = first.copy(
            status = SimulationStatus.RUNNING,
            legIndex = 1,
            distanceOnLegMeters = 12.5,
            completedDistanceMeters = 82.5,
            actualSpeedKmh = 42.0,
            fix = first.fix!!.copy(speedMps = 42.0 / 3.6),
            updatedAtMillis = 1234L,
        )
        assertTrue(store.save(first))
        assertTrue(store.save(second))
        assertEquals(second, store.load())
    }

    @Test
    fun corruptedFileReturnsNull() {
        val file = File(tempFolder.root, "engine_checkpoint.json")
        file.writeText("{ this is not valid json")
        val store = EngineCheckpointStore(file)
        assertNull(store.load())

        file.writeText("")
        assertNull(store.load())

        // A valid save recovers from corruption.
        val checkpoint = sampleCheckpoint()
        assertTrue(store.save(checkpoint))
        assertEquals(checkpoint, store.load())
    }

    @Test
    fun clearOnMissingFileDoesNotThrow() {
        val file = File(tempFolder.root, "does_not_exist/engine_checkpoint.json")
        val store = EngineCheckpointStore(file)
        store.clear()
        assertNull(store.load())
    }
}
