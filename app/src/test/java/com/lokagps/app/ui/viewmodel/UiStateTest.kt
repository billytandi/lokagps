package com.lokagps.app.ui.viewmodel

import com.lokagps.app.core.model.EngineState
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.RouteAlternative
import com.lokagps.app.core.model.RouteDraft
import com.lokagps.app.core.model.RouteEndpoint
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.core.model.TripMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiStateTest {

    private val origin = RouteEndpoint(name = "A", lat = -6.2, lng = 106.8)
    private val destination = RouteEndpoint(name = "B", lat = -6.21, lng = 106.82)
    private val alt = RouteAlternative(
        id = "alt",
        distanceMeters = 1000.0,
        durationSeconds = 100.0,
        encodedPolyline = "abc",
    )

    @Test
    fun routeReadyRequiresStopsAlternativeAndValidRoundCount() {
        val ready = RouteUiState(
            draft = RouteDraft(
                origin = origin,
                destination = destination,
                alternatives = listOf(alt),
                selectedAlternativeId = alt.id,
            ),
            roundCountText = "1",
        )
        assertTrue(ready.routeReady)
        assertTrue(ready.canSave)
        assertFalse(ready.copy(isLoading = true).routeReady)
        assertFalse(ready.copy(error = "Gagal").routeReady)
        assertFalse(ready.copy(draft = ready.draft.copy(origin = null)).routeReady)
        assertFalse(ready.copy(draft = ready.draft.copy(alternatives = emptyList(), selectedAlternativeId = null)).routeReady)

        val roundtrip = ready.copy(
            draft = ready.draft.copy(tripMode = TripMode.ROUNDTRIP, roundCount = 2),
            roundCountText = "2",
        )
        assertTrue(roundtrip.routeReady)
        assertFalse(roundtrip.copy(roundCountText = "0").routeReady)
        assertFalse(roundtrip.copy(roundCountText = "").routeReady)
        assertTrue(roundtrip.copy(roundCountText = "").roundCountValid.not())
    }

    @Test
    fun effectiveSpeedFallsBackToTravelProfileDefault() {
        assertEquals(40.0, RouteUiState(draft = RouteDraft()).effectiveSpeed, 0.0)
        assertEquals(5.0, RouteUiState(draft = RouteDraft(travelProfile = com.lokagps.app.core.model.TravelProfile.WALKING)).effectiveSpeed, 0.0)
        assertEquals(22.0, RouteUiState(draft = RouteDraft(targetSpeedKmh = 22.0)).effectiveSpeed, 0.0)
        assertEquals("1", RouteUiState().roundCountText)
    }

    @Test
    fun pickStateDefaultsToInactive() {
        val pick = PickState()
        assertFalse(pick.active)
        assertEquals(null, pick.target)
        assertFalse(pick.choosing)
        assertEquals(null, pick.center)
        assertEquals(0, pick.requestId)
    }

    @Test
    fun sessionHudVisibilityAndRecoveryBannerRules() {
        val session = SessionConfig(sessionId = "s", mode = SessionMode.NORMAL)
        val active = MockState(status = SimulationStatus.RUNNING, session = session)
        assertTrue(isSessionHudVisible(active))
        assertTrue(isSessionHudVisible(active.copy(status = SimulationStatus.PAUSED)))
        assertTrue(isSessionHudVisible(active.copy(status = SimulationStatus.HOLDING)))
        assertFalse(isSessionHudVisible(active.copy(status = SimulationStatus.IDLE)))
        assertFalse(isSessionHudVisible(active.copy(session = null)))

        assertFalse(isRecoveryBannerVisible(active))
        assertTrue(isRecoveryBannerVisible(active.copy(holdingFallback = true)))
        assertTrue(isRecoveryBannerVisible(active.copy(status = SimulationStatus.RECOVERING)))
        assertTrue(isRecoveryBannerVisible(active.copy(engineAlive = false)))
        assertFalse(
            isRecoveryBannerVisible(
                active.copy(status = SimulationStatus.HOLDING, holdingFallback = true, engineAlive = false),
            ),
        )
    }
}
