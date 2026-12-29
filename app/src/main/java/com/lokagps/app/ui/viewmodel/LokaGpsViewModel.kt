package com.lokagps.app.ui.viewmodel

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.AppSettings
import com.lokagps.app.core.model.RoutingMode
import com.lokagps.app.core.model.SheetHeight
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.Place
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.PlaceSuggestion
import com.lokagps.app.core.model.ReliabilityPrefs
import com.lokagps.app.core.model.RouteDraft
import com.lokagps.app.core.model.RouteEndpoint
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.SavedLocation
import com.lokagps.app.core.model.SavedRoute
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import com.lokagps.app.core.storage.AppSettingsStore
import com.lokagps.app.core.storage.ReliabilityPrefsStore
import com.lokagps.app.ui.AppContainer
import com.lokagps.app.ui.ipc.MockConnectionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Single UI view model for LokaGPS: map + builder + active HUD, favorites, search and
 * reliability state. Survives configuration changes; process death is restored from the
 * mock controller (state + active config) when the binder reconnects.
 */
class LokaGpsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = AppContainer(application)
    private val routingRepo = container.routingRepository
    private val geocodingRepo = container.geocodingRepository
    private val favoritesRepo = container.favoritesRepository
    private val connection = container.mockConnection

    // ---- Exposed state ----------------------------------------------------------

    private val _tab = MutableStateFlow(AppTab.MAP)
    val tab: StateFlow<AppTab> = _tab.asStateFlow()

    private val _mapMode = MutableStateFlow(MapMode.NORMAL)
    val mapMode: StateFlow<MapMode> = _mapMode.asStateFlow()

    private val _appSettings = MutableStateFlow(AppSettings())
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    private val _normalPoint = MutableStateFlow<Place?>(null)
    val normalPoint: StateFlow<Place?> = _normalPoint.asStateFlow()

    /** Bumped whenever the user asks to show a saved location on the map (camera re-fit). */
    private val _mapFocusTick = MutableStateFlow(0)
    val mapFocusTick: StateFlow<Int> = _mapFocusTick.asStateFlow()

    private val _routeUi = MutableStateFlow(RouteUiState())
    val routeUi: StateFlow<RouteUiState> = _routeUi.asStateFlow()

    private val _searchUi = MutableStateFlow(SearchUiState())
    val searchUi: StateFlow<SearchUiState> = _searchUi.asStateFlow()

    private val _pickState = MutableStateFlow(PickState())
    val pickState: StateFlow<PickState> = _pickState.asStateFlow()

    private val _reliability = MutableStateFlow(ReliabilityStatus())
    val reliability: StateFlow<ReliabilityStatus> = _reliability.asStateFlow()

    private val _notificationDeniedOnce = MutableStateFlow(false)
    val notificationDeniedOnce: StateFlow<Boolean> = _notificationDeniedOnce.asStateFlow()

    /** True while a start request is waiting for the user to finish fixing protection. */
    private val _pendingStartWaiting = MutableStateFlow(false)
    val pendingStartWaiting: StateFlow<Boolean> = _pendingStartWaiting.asStateFlow()

    private val _dialogs = MutableStateFlow(DialogState())
    val dialogs: StateFlow<DialogState> = _dialogs.asStateFlow()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    val mockState: StateFlow<MockState> = connection.state
    val connectionStatus: StateFlow<MockConnectionStatus> = connection.status

    val favoriteLocations: StateFlow<List<SavedLocation>> =
        favoritesRepo.locations
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoriteRoutes: StateFlow<List<SavedRoute>> =
        favoritesRepo.routes
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ---- Internal state ---------------------------------------------------------

    private var searchJob: Job? = null
    private var pickJob: Job? = null
    private var recalcJob: Job? = null
    private var recalcSeq = 0
    private var pickSeq = 0
    private var lastCameraCenter: LatLng? = null
    private var lastSyncedSessionId: String? = null
    private var pendingStart: PendingStart? = null

    private data class PendingStart(
        val config: SessionConfig,
        val favoriteLocationId: Long? = null,
        val favoriteRouteId: Long? = null,
        val snackbarOnStart: String? = null,
    )

    init {
        val app = getApplication<Application>()
        val storedSettings = AppSettingsStore.read(app)
        val reliabilityPrefs = ReliabilityPrefsStore.read(app)
        val syncedSettings = storedSettings.copy(
            autoResumeAfterReboot = reliabilityPrefs.autoResumeAfterReboot,
        ).normalized()
        _appSettings.value = syncedSettings
        if (syncedSettings != storedSettings || !AppSettingsStore.store(app).exists()) {
            AppSettingsStore.write(app, syncedSettings)
        }
        applyDefaultsToFreshDraft()
        refreshReliability()
        connection.bind()

        viewModelScope.launch {
            connection.state.collect { state -> syncFromMockState(state) }
        }
        viewModelScope.launch {
            connection.activeConfig.collect { cfg ->
                if (cfg != null && cfg.sessionId != lastSyncedSessionId && connection.state.value.session == null) {
                    lastSyncedSessionId = cfg.sessionId
                    applySessionToUi(cfg)
                }
            }
        }
        viewModelScope.launch {
            connection.errors.collect { message -> emitSnackbar(message) }
        }
    }

    override fun onCleared() {
        connection.close()
        super.onCleared()
    }

    // ---- Snackbar / tabs / mode ---------------------------------------------------

    fun emitSnackbar(message: String) {
        _snackbar.tryEmit(message)
    }

    fun selectTab(tab: AppTab) {
        _tab.value = tab
    }

    fun selectMode(mode: MapMode) {
        if (isSessionHudVisible(connection.state.value)) return
        if (_mapMode.value == mode) return
        cancelPick()
        closeSearch()
        _mapMode.value = mode
        if (mode == MapMode.ROUTES) {
            val s = _routeUi.value
            if (s.hasCompleteStops && s.draft.alternatives.isEmpty() && !s.isLoading && s.error == null) {
                recalcRoutes()
            }
        }
    }

    // ---- App settings --------------------------------------------------------------

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_appSettings.value).normalized()
        if (next == _appSettings.value) return
        _appSettings.value = next
        AppSettingsStore.write(getApplication(), next)
        applyDefaultsToFreshDraft()
    }

    private fun applyDefaultsToFreshDraft() {
        val settings = _appSettings.value
        _routeUi.update { s ->
            val d = s.draft
            val untouched = d.origin == null && d.destination == null && d.waypoints.isEmpty() &&
                d.alternatives.isEmpty() && d.selectedAlternativeId == null && s.loadedFavoriteId == null
            if (!untouched) {
                s
            } else {
                s.copy(
                    draft = d.copy(
                        travelProfile = settings.defaultProfile,
                        targetSpeedKmh = settings.defaultSpeedKmh,
                        tripMode = settings.defaultTripMode,
                        roundCount = settings.defaultRoundCount,
                        enhanceRealism = settings.defaultEnhanceRealism,
                        holdAtEnd = settings.defaultHoldAtEnd,
                        realismPercent = settings.realismPercent,
                    ),
                    roundCountText = settings.defaultRoundCount.toString(),
                )
            }
        }
    }

    fun updateRealismPercent(percent: Int) {
        val clamped = percent.coerceIn(1, 50)
        if (_appSettings.value.realismPercent == clamped) return
        updateSettings { it.copy(realismPercent = clamped) }
        _routeUi.update { s ->
            if (s.loadedFavoriteId == null) s.copy(draft = s.draft.copy(realismPercent = clamped)) else s
        }
        if (isSessionHudVisible(connection.state.value) || connection.state.value.session != null) {
            connection.updateRealismPercent(clamped)
        }
    }

    fun setDefaultSpeed(kmh: Double) = updateSettings {
        it.copy(defaultSpeedKmh = kmh.coerceIn(0.0, 150.0))
    }

    fun setDefaultTripMode(mode: TripMode) = updateSettings { it.copy(defaultTripMode = mode) }

    fun setDefaultRoundCount(count: Int) = updateSettings {
        it.copy(defaultRoundCount = count.coerceIn(1, 99))
    }

    fun setDefaultProfile(profile: TravelProfile) = updateSettings { it.copy(defaultProfile = profile) }

    fun setDefaultEnhanceRealism(enabled: Boolean) = updateSettings {
        it.copy(defaultEnhanceRealism = enabled)
    }

    fun setDefaultHoldAtEnd(enabled: Boolean) = updateSettings { it.copy(defaultHoldAtEnd = enabled) }

    fun setSheetHeight(height: SheetHeight) = updateSettings { it.copy(sheetHeight = height) }

    fun resetAppSettings() {
        val fresh = AppSettings()
        _appSettings.value = fresh
        val app = getApplication<Application>()
        AppSettingsStore.write(app, fresh)
        ReliabilityPrefsStore.write(app, ReliabilityPrefs(autoResumeAfterReboot = true))
        refreshReliability()
        _routeUi.update { s ->
            val d = s.draft
            val untouched = d.origin == null && d.destination == null && d.waypoints.isEmpty() &&
                d.alternatives.isEmpty() && s.loadedFavoriteId == null
            if (!untouched) {
                s
            } else {
                s.copy(
                    draft = d.copy(
                        travelProfile = fresh.defaultProfile,
                        targetSpeedKmh = fresh.defaultSpeedKmh,
                        tripMode = fresh.defaultTripMode,
                        roundCount = fresh.defaultRoundCount,
                        enhanceRealism = fresh.defaultEnhanceRealism,
                        holdAtEnd = fresh.defaultHoldAtEnd,
                        realismPercent = fresh.realismPercent,
                    ),
                    roundCountText = fresh.defaultRoundCount.toString(),
                )
            }
        }
        if (connection.state.value.session != null) {
            connection.updateRealismPercent(fresh.realismPercent)
        }
        emitSnackbar("Pengaturan dikembalikan ke default")
    }

    // ---- Normal mode ---------------------------------------------------------------

    fun openSearchForNormal() = openSearch(PlaceTarget.NormalPoint)

    fun openSearchForNormalMove() {
        if (!isSessionHudVisible(connection.state.value)) return
        openSearch(PlaceTarget.MoveNormalActive)
    }

    fun startNormalMocking() {
        val place = _normalPoint.value ?: return
        val config = SessionConfig(
            sessionId = UUID.randomUUID().toString(),
            mode = SessionMode.NORMAL,
            normalPoint = LatLng(place.lat, place.lng),
            normalLabel = place.name.ifBlank { "Lokasi" },
            accuracyMeters = 5.0,
            createdAtMillis = System.currentTimeMillis(),
        )
        requestStart(PendingStart(config = config))
    }

    fun openSaveLocationDialog() {
        val place = _normalPoint.value ?: return
        _dialogs.update {
            it.copy(
                saveLocation = SaveLocationDialogState(
                    place = place,
                    name = place.name.ifBlank { "Lokasi saya" },
                ),
            )
        }
    }

    fun updateSaveLocationName(name: String) {
        _dialogs.update { it.copy(saveLocation = it.saveLocation?.copy(name = name)) }
    }

    fun dismissSaveLocation() {
        _dialogs.update { it.copy(saveLocation = null) }
    }

    fun confirmSaveLocation() {
        val dlg = _dialogs.value.saveLocation ?: return
        val name = dlg.name.trim().ifBlank { dlg.place.name.ifBlank { "Lokasi saya" } }
        _dialogs.update { it.copy(saveLocation = null) }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val saved = runCatching {
                favoritesRepo.saveLocation(
                    SavedLocation(
                        name = name,
                        address = dlg.place.address,
                        lat = dlg.place.lat,
                        lng = dlg.place.lng,
                        createdAt = now,
                        lastUsedAt = now,
                    ),
                )
            }.getOrNull()
            if (saved != null && saved > 0L) {
                emitSnackbar("Lokasi disimpan ke My Favorites")
            } else {
                emitSnackbar("Gagal menyimpan lokasi")
            }
        }
    }

    fun confirmMoveNormal() {
        val dlg = _dialogs.value.moveConfirm ?: return
        _dialogs.update { it.copy(moveConfirm = null) }
        val place = dlg.place
        _normalPoint.value = place
        val config = SessionConfig(
            sessionId = UUID.randomUUID().toString(),
            mode = SessionMode.NORMAL,
            normalPoint = LatLng(place.lat, place.lng),
            normalLabel = place.name.ifBlank { "Lokasi" },
            accuracyMeters = 5.0,
            createdAtMillis = System.currentTimeMillis(),
        )
        // Replaces the running session without releasing the mock location provider.
        executeStart(PendingStart(config = config, snackbarOnStart = "Lokasi dipindahkan"))
    }

    fun dismissMoveConfirm() {
        _dialogs.update { it.copy(moveConfirm = null) }
    }

    // ---- Search --------------------------------------------------------------------

    fun openSearch(target: PlaceTarget) {
        if (target == PlaceTarget.MoveNormalActive && !isSessionHudVisible(connection.state.value)) return
        pickJob?.cancel()
        _pickState.value = PickState()
        searchJob?.cancel()
        _searchUi.value = SearchUiState(visible = true, target = target)
        _dialogs.update { it.copy(addWaypointChoice = false) }
    }

    fun closeSearch() {
        searchJob?.cancel()
        _searchUi.value = SearchUiState()
    }

    fun onSearchQueryChange(query: String) {
        _searchUi.update { it.copy(query = query, error = null) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _searchUi.update { it.copy(results = emptyList(), loading = false, hasSearched = false, error = null) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            executeSearch(trimmed)
        }
    }

    fun retrySearch() {
        val q = _searchUi.value.query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { executeSearch(q) }
    }

    private suspend fun executeSearch(query: String) {
        _searchUi.update { if (it.query.trim() == query) it.copy(loading = true, error = null) else it }
        val result = geocodingRepo.search(query)
        _searchUi.update { s ->
            if (s.query.trim() != query) {
                s
            } else {
                result.fold(
                    onSuccess = { list ->
                        s.copy(results = list, loading = false, error = null, hasSearched = true)
                    },
                    onFailure = { e ->
                        val msg = e.message?.takeIf { it.isNotBlank() }
                            ?: "Pencarian gagal. Periksa koneksi internet."
                        s.copy(results = emptyList(), loading = false, error = msg, hasSearched = true)
                    },
                )
            }
        }
    }

    fun selectSearchResult(suggestion: PlaceSuggestion) {
        val target = _searchUi.value.target ?: return
        val lat = suggestion.lat
        val lng = suggestion.lng
        if (lat != null && lng != null) {
            val place = Place(
                name = suggestion.name.ifBlank { "Lokasi dipilih" },
                address = suggestion.address,
                lat = lat,
                lng = lng,
            )
            closeSearch()
            assignPlace(target, place)
            return
        }
        // Some providers return lightweight suggestions without coordinates; resolve via text search.
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _searchUi.update { it.copy(loading = true, error = null) }
            val fullQuery = listOf(suggestion.name, suggestion.address)
                .filter { it.isNotBlank() }
                .joinToString(", ")
            val resolved = geocodingRepo.search(fullQuery).getOrNull()
                ?.firstOrNull { it.lat != null && it.lng != null }
            if (resolved != null) {
                val place = Place(
                    name = resolved.name.ifBlank { suggestion.name.ifBlank { "Lokasi dipilih" } },
                    address = resolved.address.ifBlank { suggestion.address },
                    lat = resolved.lat!!,
                    lng = resolved.lng!!,
                )
                closeSearch()
                assignPlace(target, place)
            } else {
                _searchUi.update {
                    it.copy(
                        loading = false,
                        error = "Detail lokasi tidak tersedia. Coba pilih hasil lain atau pilih lewat peta.",
                    )
                }
            }
        }
    }

    fun switchSearchToPick() {
        val target = _searchUi.value.target ?: return
        startPick(target)
    }

    // ---- Pick on map ---------------------------------------------------------------

    fun startPick(target: PlaceTarget) {
        if (target == PlaceTarget.MoveNormalActive && !isSessionHudVisible(connection.state.value)) return
        searchJob?.cancel()
        _searchUi.value = SearchUiState()
        pickJob?.cancel()
        _dialogs.update { it.copy(addWaypointChoice = false, favoriteWaypointPick = false) }
        val initialCenter = when (target) {
            PlaceTarget.NormalPoint -> _normalPoint.value?.let { LatLng(it.lat, it.lng) }
            PlaceTarget.Origin -> _routeUi.value.draft.origin?.let { LatLng(it.lat, it.lng) }
            PlaceTarget.Destination -> _routeUi.value.draft.destination?.let { LatLng(it.lat, it.lng) }
            is PlaceTarget.MoveWaypoint -> _routeUi.value.draft.waypoints
                .firstOrNull { it.id == target.id }?.let { LatLng(it.lat, it.lng) }
            PlaceTarget.AddWaypoint, PlaceTarget.MoveNormalActive -> null
        } ?: lastCameraCenter
        pickSeq += 1
        _pickState.value = PickState(
            active = true,
            target = target,
            choosing = false,
            center = initialCenter,
            requestId = pickSeq,
        )
        _tab.value = AppTab.MAP
    }

    fun cancelPick() {
        if (pickJob != null) {
            pickJob?.cancel()
            pickJob = null
        }
        if (_pickState.value != PickState()) {
            _pickState.value = PickState()
        }
    }

    /** Called by MapCanvas whenever the camera settles; keeps crosshair state in sync. */
    fun onMapCameraIdle(lat: Double, lng: Double) {
        val center = LatLng(lat, lng)
        lastCameraCenter = center
        val ps = _pickState.value
        if (ps.active && !ps.choosing) {
            _pickState.value = ps.copy(center = center)
        }
    }

    /** Confirms the crosshair center as the chosen point for the active pick target. */
    fun confirmPick() {
        val ps = _pickState.value
        if (!ps.active || ps.choosing) return
        val target = ps.target ?: return
        val center = ps.center ?: lastCameraCenter ?: return
        _pickState.value = ps.copy(choosing = true, center = center)
        pickJob = viewModelScope.launch {
            val fallback = fallbackNameFor(target)
            val reverseResult = try {
                geocodingRepo.reverse(center.lat, center.lng).getOrNull()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            val place = reverseResult?.let { p ->
                Place(
                    name = p.name.takeIf { it.isNotBlank() } ?: fallback,
                    address = p.address,
                    lat = center.lat,
                    lng = center.lng,
                )
            } ?: Place(name = fallback, address = "", lat = center.lat, lng = center.lng)
            pickJob = null
            _pickState.value = PickState()
            assignPlace(target, place)
        }
    }

    private fun fallbackNameFor(target: PlaceTarget): String = when (target) {
        PlaceTarget.Origin -> "Titik A"
        PlaceTarget.Destination -> "Titik B"
        PlaceTarget.AddWaypoint -> "Waypoint ${_routeUi.value.draft.waypoints.size + 1}"
        is PlaceTarget.MoveWaypoint -> {
            val idx = _routeUi.value.draft.waypoints.indexOfFirst { it.id == target.id }
            if (idx >= 0) "Waypoint ${idx + 1}" else "Waypoint"
        }
        PlaceTarget.NormalPoint, PlaceTarget.MoveNormalActive -> "Lokasi dipilih"
    }

    private fun assignPlace(target: PlaceTarget, place: Place) {
        when (target) {
            PlaceTarget.NormalPoint -> {
                _normalPoint.value = place
                _mapFocusTick.value += 1
            }
            PlaceTarget.Origin -> {
                _routeUi.update { s ->
                    s.copy(draft = s.draft.copy(origin = place.toEndpoint()))
                }
                recalcRoutes()
            }
            PlaceTarget.Destination -> {
                _routeUi.update { s ->
                    s.copy(draft = s.draft.copy(destination = place.toEndpoint()))
                }
                recalcRoutes()
            }
            PlaceTarget.AddWaypoint -> {
                val wp = RouteWaypoint(
                    id = "w-${UUID.randomUUID()}",
                    name = place.name,
                    address = place.address,
                    lat = place.lat,
                    lng = place.lng,
                )
                _routeUi.update { s ->
                    s.copy(draft = s.draft.copy(waypoints = s.draft.waypoints + wp))
                }
                recalcRoutes()
            }
            is PlaceTarget.MoveWaypoint -> {
                var changed = false
                _routeUi.update { s ->
                    val updated = s.draft.waypoints.map { wp ->
                        if (wp.id == target.id) {
                            changed = true
                            wp.copy(name = place.name, address = place.address, lat = place.lat, lng = place.lng)
                        } else {
                            wp
                        }
                    }
                    s.copy(draft = s.draft.copy(waypoints = updated))
                }
                if (changed) recalcRoutes()
            }
            PlaceTarget.MoveNormalActive -> {
                _dialogs.update { it.copy(moveConfirm = MoveConfirmDialogState(place = place)) }
            }
        }
    }

    private fun Place.toEndpoint() = RouteEndpoint(name = name, address = address, lat = lat, lng = lng)

    // ---- Route builder -------------------------------------------------------------

    fun openSearchForOrigin() = openSearch(PlaceTarget.Origin)
    fun openSearchForDestination() = openSearch(PlaceTarget.Destination)

    fun pickForOrigin() = startPick(PlaceTarget.Origin)
    fun pickForDestination() = startPick(PlaceTarget.Destination)

    fun clearOrigin() {
        if (isSessionHudVisible(connection.state.value)) return
        _routeUi.update { it.copy(draft = it.draft.copy(origin = null)) }
        recalcRoutes()
    }

    fun clearDestination() {
        if (isSessionHudVisible(connection.state.value)) return
        _routeUi.update { it.copy(draft = it.draft.copy(destination = null)) }
        recalcRoutes()
    }

    fun swapStops() {
        val s = _routeUi.value
        if (s.draft.origin == null && s.draft.destination == null) return
        _routeUi.update {
            it.copy(
                draft = it.draft.copy(
                    origin = it.draft.destination,
                    destination = it.draft.origin,
                    waypoints = it.draft.waypoints.reversed(),
                ),
            )
        }
        recalcRoutes()
    }

    fun openAddWaypointChoice() {
        _dialogs.update { it.copy(addWaypointChoice = true) }
    }

    fun dismissAddWaypointChoice() {
        _dialogs.update { it.copy(addWaypointChoice = false) }
    }

    fun chooseAddWaypointSearch() {
        _dialogs.update { it.copy(addWaypointChoice = false) }
        openSearch(PlaceTarget.AddWaypoint)
    }

    fun chooseAddWaypointPick() {
        _dialogs.update { it.copy(addWaypointChoice = false) }
        startPick(PlaceTarget.AddWaypoint)
    }

    fun chooseAddWaypointFavorite() {
        _dialogs.update { it.copy(addWaypointChoice = false, favoriteWaypointPick = true) }
    }

    fun dismissFavoriteWaypointPick() {
        _dialogs.update { it.copy(favoriteWaypointPick = false) }
    }

    fun chooseFavoriteWaypoint(location: SavedLocation) {
        _dialogs.update { it.copy(favoriteWaypointPick = false) }
        assignPlace(
            PlaceTarget.AddWaypoint,
            Place(
                name = location.name,
                address = location.address,
                lat = location.lat,
                lng = location.lng,
            ),
        )
    }

    fun removeWaypoint(id: String) {
        _routeUi.update { s ->
            s.copy(draft = s.draft.copy(waypoints = s.draft.waypoints.filterNot { it.id == id }))
        }
        recalcRoutes()
    }

    fun moveWaypointUp(id: String) = moveWaypoint(id, -1)

    fun moveWaypointDown(id: String) = moveWaypoint(id, +1)

    private fun moveWaypoint(id: String, delta: Int) {
        var changed = false
        _routeUi.update { s ->
            val list = s.draft.waypoints.toMutableList()
            val index = list.indexOfFirst { it.id == id }
            val target = index + delta
            if (index >= 0 && target in list.indices) {
                val item = list.removeAt(index)
                list.add(target, item)
                changed = true
            }
            s.copy(draft = s.draft.copy(waypoints = list.toList()))
        }
        if (changed) recalcRoutes()
    }

    fun moveWaypointByPick(id: String) {
        startPick(PlaceTarget.MoveWaypoint(id))
    }

    fun selectProfile(profile: TravelProfile) {
        val d = _routeUi.value.draft
        if (d.travelProfile == profile) return
        val oldDefault = RouteDraft.defaultSpeedFor(d.travelProfile)
        val newDefault = if (profile == TravelProfile.VEHICLE) {
            _appSettings.value.defaultSpeedKmh
        } else {
            RouteDraft.defaultSpeedFor(profile)
        }
        val speed = d.targetSpeedKmh
        val nextSpeed = if (speed == null || speed == oldDefault || speed == _appSettings.value.defaultSpeedKmh) {
            newDefault
        } else {
            speed
        }
        _routeUi.update { it.copy(draft = it.draft.copy(travelProfile = profile, targetSpeedKmh = nextSpeed)) }
        recalcRoutes()
    }

    fun selectRoutingMode(mode: RoutingMode) {
        if (isSessionHudVisible(connection.state.value)) return
        if (_routeUi.value.draft.routingMode == mode) return
        _routeUi.update { s ->
            s.copy(draft = s.draft.copy(routingMode = mode))
        }
        recalcRoutes(immediate = true)
    }

    fun selectAlternative(id: String) {
        _routeUi.update { s ->
            if (s.draft.alternatives.any { it.id == id }) {
                s.copy(draft = s.draft.copy(selectedAlternativeId = id))
            } else {
                s
            }
        }
    }

    fun setTripMode(mode: TripMode) {
        _routeUi.update { s ->
            val parsed = s.roundCountText.toIntOrNull()?.takeIf { it in 1..99 }
            val draft = s.draft.copy(
                tripMode = mode,
                roundCount = if (mode == TripMode.ROUNDTRIP && parsed != null) parsed else s.draft.roundCount,
            )
            s.copy(draft = draft)
        }
    }

    fun setRoundCountText(raw: String) {
        val filtered = raw.filter { it.isDigit() }.take(3)
        _routeUi.update { s ->
            val parsed = filtered.toIntOrNull()?.takeIf { it in 1..99 }
            s.copy(
                roundCountText = filtered,
                draft = if (parsed != null) s.draft.copy(roundCount = parsed) else s.draft,
            )
        }
    }

    fun setTargetSpeed(kmh: Double) {
        val value = kmh.coerceIn(0.0, 150.0).roundToInt().toDouble()
        _routeUi.update { it.copy(draft = it.draft.copy(targetSpeedKmh = value)) }
        if (_routeUi.value.draft.routingMode == RoutingMode.CUSTOM) {
            recalcRoutes(immediate = true)
        }
    }

    fun setEnhanceRealism(enabled: Boolean) {
        _routeUi.update { it.copy(draft = it.draft.copy(enhanceRealism = enabled)) }
    }

    fun setHoldAtEnd(enabled: Boolean) {
        _routeUi.update { it.copy(draft = it.draft.copy(holdAtEnd = enabled)) }
    }

    fun retryRouteCalculation() {
        recalcRoutes(immediate = true)
    }

    private fun recalcRoutes(immediate: Boolean = false) {
        recalcJob?.cancel()
        val seq = ++recalcSeq
        val snapshot = _routeUi.value.draft
        val origin = snapshot.origin
        val destination = snapshot.destination
        if (origin == null || destination == null) {
            _routeUi.update {
                it.copy(
                    draft = it.draft.copy(alternatives = emptyList(), selectedAlternativeId = null),
                    isLoading = false,
                    error = null,
                )
            }
            return
        }
        // Clear stale alternatives right away so Start/Save can never use a stale route.
        _routeUi.update {
            it.copy(
                draft = it.draft.copy(alternatives = emptyList(), selectedAlternativeId = null),
                isLoading = true,
                error = null,
            )
        }
        if (snapshot.routingMode == RoutingMode.CUSTOM) {
            val alternative = snapshot.buildCustomAlternative()
            _routeUi.update { s ->
                s.copy(
                    draft = s.draft.copy(
                        alternatives = listOfNotNull(alternative),
                        selectedAlternativeId = alternative?.id,
                    ),
                    isLoading = false,
                    error = if (alternative == null) "Rute Kustom membutuhkan minimal 2 titik yang berbeda." else null,
                )
            }
            return
        }
        recalcJob = viewModelScope.launch {
            if (!immediate) delay(ROUTE_DEBOUNCE_MS)
            val result = routingRepo.getRoutes(origin, snapshot.waypoints, destination, snapshot.travelProfile)
            if (seq != recalcSeq) return@launch
            result.fold(
                onSuccess = { rawAlternatives ->
                    val alternatives = if (snapshot.waypoints.isNotEmpty()) {
                        rawAlternatives.take(1)
                    } else {
                        rawAlternatives
                    }
                    _routeUi.update { s ->
                        s.copy(
                            draft = s.draft.copy(
                                alternatives = alternatives,
                                selectedAlternativeId = alternatives.firstOrNull()?.id,
                            ),
                            isLoading = false,
                            error = if (alternatives.isEmpty()) "Rute tidak ditemukan untuk titik tersebut." else null,
                        )
                    }
                },
                onFailure = { e ->
                    val msg = e.message?.takeIf { it.isNotBlank() }
                        ?: "Gagal menghitung rute. Periksa koneksi internet."
                    _routeUi.update { s ->
                        s.copy(
                            draft = s.draft.copy(alternatives = emptyList(), selectedAlternativeId = null),
                            isLoading = false,
                            error = msg,
                        )
                    }
                },
            )
        }
    }

    fun openSaveRouteDialog() {
        val s = _routeUi.value
        val o = s.draft.origin ?: return
        val d = s.draft.destination ?: return
        if (!s.canSave) return
        val existingId = s.loadedFavoriteId
        val defaultName = s.favoriteName?.takeIf { existingId != null && it.isNotBlank() }
            ?: "${o.name} → ${d.name}"
        _dialogs.update {
            it.copy(
                saveRoute = SaveRouteDialogState(
                    name = defaultName,
                    isExisting = existingId != null,
                    saveAsNew = false,
                ),
            )
        }
    }

    fun updateSaveRouteName(name: String) {
        _dialogs.update { it.copy(saveRoute = it.saveRoute?.copy(name = name)) }
    }

    fun setSaveRouteAsNew(saveAsNew: Boolean) {
        _dialogs.update { it.copy(saveRoute = it.saveRoute?.copy(saveAsNew = saveAsNew)) }
    }

    fun dismissSaveRoute() {
        _dialogs.update { it.copy(saveRoute = null) }
    }

    fun confirmSaveRoute() {
        val dlg = _dialogs.value.saveRoute ?: return
        val s = _routeUi.value
        val o = s.draft.origin ?: return
        val d = s.draft.destination ?: return
        val alt = s.draft.selectedAlternative ?: return
        val updateId = if (dlg.isExisting && !dlg.saveAsNew) s.loadedFavoriteId else null
        val name = dlg.name.trim().ifBlank { "${o.name} → ${d.name}" }
        val roundCount = if (s.draft.tripMode == TripMode.ROUNDTRIP) {
            s.roundCountText.toIntOrNull()?.coerceIn(1, 99) ?: s.draft.roundCount
        } else 1
        _dialogs.update { it.copy(saveRoute = null) }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = updateId?.let { runCatching { favoritesRepo.getRoute(it) }.getOrNull() }
            val route = SavedRoute(
                id = existing?.id ?: 0L,
                name = name,
                origin = o,
                destination = d,
                waypoints = s.draft.waypoints,
                travelProfile = s.draft.travelProfile,
                encodedPolyline = alt.encodedPolyline,
                polylinePrecision = alt.polylinePrecision,
                distanceMeters = alt.distanceMeters,
                durationSeconds = alt.durationSeconds,
                tripMode = s.draft.tripMode,
                roundCount = roundCount,
                targetSpeedKmh = s.effectiveSpeed,
                enhanceRealism = s.draft.enhanceRealism,
                holdAtEnd = s.draft.holdAtEnd,
                realismPercent = s.draft.realismPercent.coerceIn(1, 50),
                routingMode = s.draft.routingMode,
                createdAt = existing?.createdAt ?: now,
                lastUsedAt = now,
            )
            val newId = runCatching { favoritesRepo.saveRoute(route) }.getOrNull()
            if (newId != null && newId > 0L) {
                _routeUi.update { it.copy(loadedFavoriteId = newId, favoriteName = name) }
                emitSnackbar(if (existing != null) "Perubahan rute disimpan" else "Rute disimpan ke My Favorites")
            } else {
                emitSnackbar("Gagal menyimpan rute")
            }
        }
    }

    fun startRouteMocking() {
        val s = _routeUi.value
        if (!s.routeReady) return
        val roundCount = if (s.draft.tripMode == TripMode.ROUNDTRIP) {
            s.roundCountText.toIntOrNull()?.takeIf { it in 1..99 } ?: return
        } else 1
        val draft = s.draft.copy(
            roundCount = roundCount,
            targetSpeedKmh = s.effectiveSpeed,
        )
        val config = draft.toSessionConfig(
            sessionId = UUID.randomUUID().toString(),
            accuracyMeters = 5.0,
            createdAtMillis = System.currentTimeMillis(),
        ) ?: return
        requestStart(PendingStart(config = config))
    }

    // ---- Active session controls -----------------------------------------------------

    fun pauseSession() = connection.pause()

    fun resumeSession() = connection.resume()

    fun stopSession() {
        pickJob?.cancel()
        if (_pickState.value.target == PlaceTarget.MoveNormalActive) _pickState.value = PickState()
        if (_searchUi.value.target == PlaceTarget.MoveNormalActive) closeSearch()
        connection.stop()
    }

    fun updateSpeedLive(kmh: Double) = connection.updateSpeed(kmh.coerceIn(0.0, 150.0))

    fun setEnhanceRealismLive(enabled: Boolean) = connection.setEnhanceRealism(enabled)

    fun setHoldAtEndLive(enabled: Boolean) = connection.setHoldAtEnd(enabled)

    // ---- Favorites -------------------------------------------------------------------

    /** "Lihat" on a saved location: load it as the Normal point and center the map on it. */
    fun showFavoriteLocation(location: SavedLocation) {
        if (isSessionHudVisible(connection.state.value)) {
            emitSnackbar("Hentikan sesi aktif dulu")
            return
        }
        cancelPick()
        closeSearch()
        _normalPoint.value = Place(
            name = location.name,
            address = location.address,
            lat = location.lat,
            lng = location.lng,
        )
        _mapMode.value = MapMode.NORMAL
        _tab.value = AppTab.MAP
        _mapFocusTick.value += 1
        emitSnackbar("Lokasi ditampilkan di peta")
    }

    fun startFavoriteLocation(location: SavedLocation) {
        if (isSessionHudVisible(connection.state.value)) {
            emitSnackbar("Hentikan sesi aktif dulu")
            return
        }
        val place = Place(name = location.name, address = location.address, lat = location.lat, lng = location.lng)
        cancelPick()
        closeSearch()
        _normalPoint.value = place
        _mapMode.value = MapMode.NORMAL
        _tab.value = AppTab.MAP
        val config = SessionConfig(
            sessionId = UUID.randomUUID().toString(),
            mode = SessionMode.NORMAL,
            normalPoint = LatLng(location.lat, location.lng),
            normalLabel = location.name.ifBlank { "Lokasi" },
            accuracyMeters = 5.0,
            createdAtMillis = System.currentTimeMillis(),
        )
        requestStart(PendingStart(config = config, favoriteLocationId = location.id))
    }

    fun startFavoriteRoute(route: SavedRoute) {
        if (isSessionHudVisible(connection.state.value)) {
            emitSnackbar("Hentikan sesi aktif dulu")
            return
        }
        loadDraftForEditing(
            draft = RouteDraft.fromSavedRoute(route),
            favoriteId = route.id,
            favoriteName = route.name,
            roundCount = route.roundCount,
        )
        _mapMode.value = MapMode.ROUTES
        _tab.value = AppTab.MAP
        val s = _routeUi.value
        val draft = s.draft.copy(targetSpeedKmh = s.effectiveSpeed)
        val config = draft.toSessionConfig(
            sessionId = UUID.randomUUID().toString(),
            accuracyMeters = 5.0,
            createdAtMillis = System.currentTimeMillis(),
        )
        if (config == null) {
            emitSnackbar("Rute tersimpan tidak valid")
            return
        }
        requestStart(PendingStart(config = config, favoriteRouteId = route.id))
    }

    fun editFavoriteRoute(route: SavedRoute) {
        loadDraftForEditing(
            draft = RouteDraft.fromSavedRoute(route),
            favoriteId = route.id,
            favoriteName = route.name,
            roundCount = route.roundCount,
        )
        _mapMode.value = MapMode.ROUTES
        _tab.value = AppTab.MAP
        emitSnackbar("Rute dimuat ke editor")
    }

    private fun loadDraftForEditing(draft: RouteDraft, favoriteId: Long, favoriteName: String, roundCount: Int) {
        recalcJob?.cancel()
        recalcSeq++
        pickJob?.cancel()
        _pickState.value = PickState()
        searchJob?.cancel()
        _searchUi.value = SearchUiState()
        _routeUi.value = RouteUiState(
            draft = draft,
            isLoading = false,
            error = null,
            roundCountText = roundCount.coerceIn(1, 99).toString(),
            loadedFavoriteId = favoriteId,
            favoriteName = favoriteName,
        )
    }

    fun requestRenameLocation(location: SavedLocation) {
        _dialogs.update { it.copy(rename = RenameDialogState(FavKind.LOCATION, location.id, location.name)) }
    }

    fun requestRenameRoute(route: SavedRoute) {
        _dialogs.update { it.copy(rename = RenameDialogState(FavKind.ROUTE, route.id, route.name)) }
    }

    fun updateRenameName(name: String) {
        _dialogs.update { it.copy(rename = it.rename?.copy(name = name)) }
    }

    fun dismissRename() {
        _dialogs.update { it.copy(rename = null) }
    }

    fun confirmRename() {
        val dlg = _dialogs.value.rename ?: return
        val newName = dlg.name.trim()
        if (newName.isEmpty()) {
            emitSnackbar("Nama tidak boleh kosong")
            return
        }
        _dialogs.update { it.copy(rename = null) }
        viewModelScope.launch {
            val ok = runCatching {
                when (dlg.kind) {
                    FavKind.LOCATION -> {
                        val loc = favoritesRepo.getLocation(dlg.id)
                        if (loc != null) {
                            favoritesRepo.saveLocation(loc.copy(name = newName))
                            true
                        } else false
                    }
                    FavKind.ROUTE -> {
                        val route = favoritesRepo.getRoute(dlg.id)
                        if (route != null) {
                            favoritesRepo.saveRoute(route.copy(name = newName))
                            true
                        } else false
                    }
                }
            }.getOrDefault(false)
            if (ok) {
                if (dlg.kind == FavKind.ROUTE && _routeUi.value.loadedFavoriteId == dlg.id) {
                    _routeUi.update { it.copy(favoriteName = newName) }
                }
                emitSnackbar(if (dlg.kind == FavKind.LOCATION) "Nama lokasi diperbarui" else "Nama rute diperbarui")
            } else {
                emitSnackbar("Gagal mengubah nama")
            }
        }
    }

    fun requestDeleteLocation(location: SavedLocation) {
        _dialogs.update { it.copy(delete = DeleteDialogState(FavKind.LOCATION, location.id, location.name)) }
    }

    fun requestDeleteRoute(route: SavedRoute) {
        _dialogs.update { it.copy(delete = DeleteDialogState(FavKind.ROUTE, route.id, route.name)) }
    }

    fun dismissDelete() {
        _dialogs.update { it.copy(delete = null) }
    }

    fun confirmDelete() {
        val dlg = _dialogs.value.delete ?: return
        _dialogs.update { it.copy(delete = null) }
        viewModelScope.launch {
            val ok = runCatching {
                when (dlg.kind) {
                    FavKind.LOCATION -> favoritesRepo.deleteLocation(dlg.id)
                    FavKind.ROUTE -> favoritesRepo.deleteRoute(dlg.id)
                }
            }.isSuccess
            if (ok) {
                if (dlg.kind == FavKind.ROUTE && _routeUi.value.loadedFavoriteId == dlg.id) {
                    _routeUi.update { it.copy(loadedFavoriteId = null, favoriteName = null) }
                }
                emitSnackbar(if (dlg.kind == FavKind.LOCATION) "Lokasi dihapus" else "Rute dihapus")
            } else {
                emitSnackbar("Gagal menghapus")
            }
        }
    }

    // ---- Reliability / protection / start guard ----------------------------------------

    fun refreshReliability() {
        _reliability.value = readReliability()
    }

    private fun readReliability(): ReliabilityStatus {
        val app = getApplication<Application>()
        val pkg = app.packageName
        val mockOk = runCatching {
            val appOps = app.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            @Suppress("DEPRECATION")
            val mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), pkg)
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
        val fine = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val notifications = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        val battery = runCatching {
            val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.isIgnoringBatteryOptimizations(pkg)
        }.getOrDefault(false)
        val exactAlarm = if (Build.VERSION.SDK_INT >= 31) {
            runCatching {
                val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.canScheduleExactAlarms()
            }.getOrDefault(false)
        } else true
        val prefs = ReliabilityPrefsStore.read(app)
        return ReliabilityStatus(
            mockLocation = mockOk,
            locationPermission = fine && coarse,
            notifications = notifications,
            batteryUnrestricted = battery,
            exactAlarm = exactAlarm,
            autoResumeAfterReboot = prefs.autoResumeAfterReboot,
            loaded = true,
        )
    }

    fun setAutoResumeAfterReboot(enabled: Boolean) {
        val app = getApplication<Application>()
        val prefs = ReliabilityPrefsStore.read(app).copy(autoResumeAfterReboot = enabled)
        ReliabilityPrefsStore.write(app, prefs)
        _appSettings.value = _appSettings.value.copy(autoResumeAfterReboot = enabled)
        AppSettingsStore.write(app, _appSettings.value)
        refreshReliability()
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        if (!granted) _notificationDeniedOnce.value = true
        refreshReliability()
    }

    fun openProtection() {
        refreshReliability()
        _dialogs.update { it.copy(protectionVisible = true) }
    }

    fun closeProtection() {
        _dialogs.update { it.copy(protectionVisible = false) }
        val pending = pendingStart
        if (pending != null) {
            refreshReliability()
            if (_reliability.value.criticalOk) {
                executeStart(pending)
            } else {
                _dialogs.update { it.copy(guard = true) }
            }
        }
    }

    private fun requestStart(pending: PendingStart) {
        refreshReliability()
        if (_reliability.value.criticalOk) {
            executeStart(pending)
        } else {
            pendingStart = pending
            _pendingStartWaiting.value = true
            _dialogs.update { it.copy(guard = true) }
        }
    }

    fun forceStartPending() {
        val pending = pendingStart
        if (pending == null) {
            _pendingStartWaiting.value = false
            _dialogs.update { it.copy(guard = false) }
            return
        }
        executeStart(pending)
    }

    fun cancelPendingStart() {
        pendingStart = null
        _pendingStartWaiting.value = false
        _dialogs.update { it.copy(guard = false) }
    }

    fun openProtectionFromGuard() {
        refreshReliability()
        _dialogs.update { it.copy(guard = false, protectionVisible = true) }
    }

    private fun executeStart(pending: PendingStart) {
        pendingStart = null
        _pendingStartWaiting.value = false
        _dialogs.update { it.copy(guard = false) }
        val ok = connection.startSession(AppJson.encodeToString(SessionConfig.serializer(), pending.config))
        if (!ok) {
            emitSnackbar("Gagal memulai sesi. Periksa Perlindungan lalu coba lagi.")
            return
        }
        // Reflect the session locally right away; controller state will confirm it.
        when (pending.config.mode) {
            SessionMode.NORMAL -> {
                _mapMode.value = MapMode.NORMAL
                val pt = pending.config.normalPoint
                if (pt != null) {
                    val cur = _normalPoint.value
                    val address = if (cur != null && cur.lat == pt.lat && cur.lng == pt.lng) cur.address else ""
                    _normalPoint.value = Place(
                        name = pending.config.normalLabel?.takeIf { it.isNotBlank() } ?: "Lokasi",
                        address = address,
                        lat = pt.lat,
                        lng = pt.lng,
                    )
                }
            }
            SessionMode.ROUTE -> _mapMode.value = MapMode.ROUTES
        }
        pending.favoriteLocationId?.let { id ->
            viewModelScope.launch { runCatching { favoritesRepo.touchLocation(id) } }
        }
        pending.favoriteRouteId?.let { id ->
            viewModelScope.launch { runCatching { favoritesRepo.touchRoute(id) } }
        }
        pending.snackbarOnStart?.let { emitSnackbar(it) }
    }

    // ---- Restore from controller -------------------------------------------------------

    private fun syncFromMockState(state: MockState) {
        val session = state.session
        if (state.status == SimulationStatus.IDLE || session == null) {
            if (state.status == SimulationStatus.IDLE) {
                lastSyncedSessionId = null
                if (_pickState.value.target == PlaceTarget.MoveNormalActive) cancelPick()
                if (_searchUi.value.target == PlaceTarget.MoveNormalActive) closeSearch()
                _dialogs.update {
                    if (it.moveConfirm != null) it.copy(moveConfirm = null) else it
                }
            }
            return
        }
        if (session.sessionId != lastSyncedSessionId) {
            lastSyncedSessionId = session.sessionId
            applySessionToUi(session)
        }
    }

    private fun applySessionToUi(session: SessionConfig) {
        recalcJob?.cancel()
        recalcSeq++
        pickJob?.cancel()
        if (pickJob != null) pickJob = null
        _pickState.value = PickState()
        searchJob?.cancel()
        _searchUi.value = SearchUiState()
        _dialogs.update {
            if (it.moveConfirm != null) it.copy(moveConfirm = null) else it
        }
        when (session.mode) {
            SessionMode.NORMAL -> {
                _mapMode.value = MapMode.NORMAL
                val pt = session.normalPoint
                if (pt != null) {
                    val cur = _normalPoint.value
                    val address = if (cur != null && cur.lat == pt.lat && cur.lng == pt.lng) cur.address else ""
                    _normalPoint.value = Place(
                        name = session.normalLabel?.takeIf { it.isNotBlank() } ?: "Lokasi",
                        address = address,
                        lat = pt.lat,
                        lng = pt.lng,
                    )
                }
            }
            SessionMode.ROUTE -> {
                _mapMode.value = MapMode.ROUTES
                _routeUi.value = RouteUiState(
                    draft = RouteDraft.fromSession(session),
                    isLoading = false,
                    error = null,
                    roundCountText = session.roundCount.coerceIn(1, 99).toString(),
                    loadedFavoriteId = null,
                    favoriteName = null,
                )
            }
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 450L
        private const val ROUTE_DEBOUNCE_MS = 400L
    }
}
