package com.lokagps.app.ui.viewmodel

import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.Place
import com.lokagps.app.core.model.PlaceSuggestion
import com.lokagps.app.core.model.RouteDraft
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.core.model.TripMode

enum class AppTab { MAP, FAVORITES, SETTINGS }

enum class MapMode { NORMAL, ROUTES }

enum class FavKind { LOCATION, ROUTE }

/** Where a searched / picked / dragged place should be written. */
sealed interface PlaceTarget {
    data object NormalPoint : PlaceTarget
    data object Origin : PlaceTarget
    data object Destination : PlaceTarget
    data object AddWaypoint : PlaceTarget
    data class MoveWaypoint(val id: String) : PlaceTarget
    data object MoveNormalActive : PlaceTarget
}

data class RouteUiState(
    val draft: RouteDraft = RouteDraft(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val roundCountText: String = "1",
    val loadedFavoriteId: Long? = null,
    val favoriteName: String? = null,
) {
    val roundCountValid: Boolean
        get() = roundCountText.toIntOrNull()?.let { it in 1..99 } == true

    val effectiveSpeed: Double
        get() = draft.targetSpeedKmh ?: RouteDraft.defaultSpeedFor(draft.travelProfile)

    val hasCompleteStops: Boolean
        get() = draft.origin != null && draft.destination != null

    /** Route exists, is fresh, and trip count is valid. Connection status is checked in the UI. */
    val routeReady: Boolean
        get() = hasCompleteStops &&
            draft.selectedAlternative != null &&
            !isLoading &&
            error == null &&
            (draft.tripMode == TripMode.ONE_TRIP || roundCountValid)

    val canSave: Boolean
        get() = routeReady
}

data class SearchUiState(
    val visible: Boolean = false,
    val target: PlaceTarget? = null,
    val query: String = "",
    val results: List<PlaceSuggestion> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val hasSearched: Boolean = false,
)

data class PickState(
    val active: Boolean = false,
    val target: PlaceTarget? = null,
    val choosing: Boolean = false,
    /** Current map-center coordinate under the crosshair. */
    val center: com.lokagps.app.core.model.LatLng? = null,
    /** Monotonic id so the map knows to recenter when picking starts. */
    val requestId: Int = 0,
)

data class ReliabilityStatus(
    val mockLocation: Boolean = false,
    val locationPermission: Boolean = false,
    val notifications: Boolean = true,
    val batteryUnrestricted: Boolean = false,
    val exactAlarm: Boolean = true,
    val autoResumeAfterReboot: Boolean = true,
    val loaded: Boolean = false,
) {
    /** Critical checks: 1 (mock app), 3 (notifications), 4 (battery), 5 (exact alarm). */
    val criticalOk: Boolean
        get() = mockLocation && notifications && batteryUnrestricted && exactAlarm

    val criticalMissing: List<String>
        get() = buildList {
            if (!mockLocation) add("Mock location app")
            if (!notifications) add("Izin notifikasi")
            if (!batteryUnrestricted) add("Optimasi baterai nonaktif")
            if (!exactAlarm) add("Alarm & pengingat")
        }

    val missingCount: Int
        get() = criticalMissing.size
}

data class SaveLocationDialogState(
    val place: Place,
    val name: String,
)

data class SaveRouteDialogState(
    val name: String,
    val isExisting: Boolean,
    val saveAsNew: Boolean = false,
)

data class RenameDialogState(
    val kind: FavKind,
    val id: Long,
    val name: String,
)

data class DeleteDialogState(
    val kind: FavKind,
    val id: Long,
    val name: String,
)

data class MoveConfirmDialogState(
    val place: Place,
)

data class DialogState(
    val saveLocation: SaveLocationDialogState? = null,
    val saveRoute: SaveRouteDialogState? = null,
    val rename: RenameDialogState? = null,
    val delete: DeleteDialogState? = null,
    val moveConfirm: MoveConfirmDialogState? = null,
    val guard: Boolean = false,
    val protectionVisible: Boolean = false,
    val addWaypointChoice: Boolean = false,
    val favoriteWaypointPick: Boolean = false,
) {
    val anyVisible: Boolean
        get() = saveLocation != null || saveRoute != null || rename != null || delete != null ||
            moveConfirm != null || guard || protectionVisible || addWaypointChoice || favoriteWaypointPick
}

/** True when the Active HUD should replace the builder for the given mock state. */
fun isSessionHudVisible(state: MockState): Boolean =
    state.session != null && state.status != SimulationStatus.IDLE

fun isRecoveryBannerVisible(state: MockState): Boolean =
    state.status != SimulationStatus.HOLDING &&
        (state.holdingFallback || state.status == SimulationStatus.RECOVERING || !state.engineAlive)
