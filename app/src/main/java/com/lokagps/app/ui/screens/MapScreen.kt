package com.lokagps.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.RouteDraft
import com.lokagps.app.core.model.RoutingMode
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SheetHeight
import com.lokagps.app.core.util.PolylineCodec
import com.lokagps.app.core.util.currentDeviceLocation
import com.lokagps.app.ui.components.ActiveFloatingControls
import com.lokagps.app.ui.components.ActiveHudV2Content
import com.lokagps.app.ui.components.BottomSheetShell
import com.lokagps.app.ui.components.CenterMapLabel
import com.lokagps.app.ui.components.CircleFab
import com.lokagps.app.ui.components.CrosshairOverlay
import com.lokagps.app.ui.components.NormalSheetActions
import com.lokagps.app.ui.components.NormalSheetContent
import com.lokagps.app.ui.components.PickConfirmationCard
import com.lokagps.app.ui.components.PillBadge
import com.lokagps.app.ui.components.PlayFab
import com.lokagps.app.ui.components.StatusBadge
import com.lokagps.app.ui.components.TopNormalCard
import com.lokagps.app.ui.components.TopRoutesCard
import com.lokagps.app.ui.components.TripSettingsSheetActions
import com.lokagps.app.ui.components.TripSettingsSheetContent
import com.lokagps.app.ui.ipc.MockConnectionStatus
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.util.Fmt
import com.lokagps.app.ui.viewmodel.LokaGpsViewModel
import com.lokagps.app.ui.viewmodel.MapMode
import com.lokagps.app.ui.viewmodel.PickState
import com.lokagps.app.ui.viewmodel.PlaceTarget
import com.lokagps.app.ui.viewmodel.isSessionHudVisible
import kotlinx.coroutines.launch

@Composable
fun MapScreen(
    vm: LokaGpsViewModel,
    modifier: Modifier = Modifier,
) {
    val mockState by vm.mockState.collectAsStateWithLifecycle()
    val connection by vm.connectionStatus.collectAsStateWithLifecycle()
    val mode by vm.mapMode.collectAsStateWithLifecycle()
    val normalPoint by vm.normalPoint.collectAsStateWithLifecycle()
    val mapFocusTick by vm.mapFocusTick.collectAsStateWithLifecycle()
    val routeUi by vm.routeUi.collectAsStateWithLifecycle()
    val pickState by vm.pickState.collectAsStateWithLifecycle()
    val reliability by vm.reliability.collectAsStateWithLifecycle()
    val appSettings by vm.appSettings.collectAsStateWithLifecycle()

    val session = mockState.session
    val hudVisible = isSessionHudVisible(mockState)
    val sessionId = session?.sessionId

    // Reset follow mode for every new session; user drag temporarily disables it.
    var follow by remember(sessionId) { mutableStateOf(true) }
    var topExpanded by remember(sessionId) { mutableStateOf(false) }

    // ---- GPS / current-location button ------------------------------------------------
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var deviceLocation by remember { mutableStateOf<LatLng?>(null) }
    var gpsLoading by remember { mutableStateOf(false) }
    var gpsFocusPoint by remember { mutableStateOf<LatLng?>(null) }
    var gpsFocusTick by remember { mutableIntStateOf(0) }
    var mockRecenterTick by remember { mutableIntStateOf(0) }

    fun hasLocationPermissionForGps(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun fetchDeviceLocationNow() {
        if (gpsLoading) return
        gpsLoading = true
        scope.launch {
            val location = runCatching { currentDeviceLocation(context) }.getOrNull()
            gpsLoading = false
            if (location != null) {
                deviceLocation = location
                gpsFocusPoint = location
                gpsFocusTick += 1
            } else {
                vm.emitSnackbar("Lokasi saat ini tidak tersedia. Pastikan GPS dan izin lokasi aktif.")
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.values.any { it }) {
            fetchDeviceLocationNow()
        } else {
            vm.emitSnackbar("Izin lokasi diperlukan untuk mengecek lokasi saat ini")
        }
    }

    val onGpsClick: () -> Unit = {
        if (hudVisible) {
            // While mocking, the GPS button jumps to and follows the simulated position.
            follow = true
            mockRecenterTick += 1
        } else if (!hasLocationPermissionForGps()) {
            runCatching {
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            }
        } else {
            fetchDeviceLocationNow()
        }
    }

    // A new map focus (place selection, mode switch, pick, or session start) overrides the
    // one-shot real-GPS focus. Tapping the GPS button does not change these keys.
    LaunchedEffect(pickState.active, hudVisible, mapFocusTick, mode) {
        gpsFocusPoint = null
    }

    val markers = buildMarkers(
        hudVisible = hudVisible,
        mockState = mockState,
        mode = mode,
        normalPoint = normalPoint,
        draft = routeUi.draft,
        deviceLocation = deviceLocation,
    )

    val draft = routeUi.draft
    val alternatives = draft.alternatives
    val selectedId = draft.selectedAlternativeId
    val geometry: MapRouteGeometry = remember(
        hudVisible,
        sessionId,
        session?.mode,
        session?.encodedOutboundPath,
        session?.polylinePrecision,
        mode,
        alternatives,
        selectedId,
    ) {
        if (hudVisible && session != null) {
            if (session.mode == SessionMode.ROUTE && session.encodedOutboundPath.isNotEmpty()) {
                val points = PolylineCodec.decode(session.encodedOutboundPath, session.polylinePrecision)
                MapRouteGeometry(selected = MapPolyline("active-$sessionId", points))
            } else {
                MapRouteGeometry()
            }
        } else if (mode == MapMode.ROUTES) {
            val decoded = alternatives.map { alt ->
                MapPolyline(alt.id, PolylineCodec.decode(alt.encodedPolyline, alt.polylinePrecision))
            }
            val selectedAlt = alternatives.firstOrNull { it.id == selectedId } ?: alternatives.firstOrNull()
            val selectedPoly = selectedAlt?.let { alt -> decoded.firstOrNull { it.key == alt.id } }
            MapRouteGeometry(
                alternatives = decoded.filter { it.key != selectedAlt?.id },
                selected = selectedPoly,
            )
        } else {
            MapRouteGeometry()
        }
    }

    val selectedAlternative = draft.selectedAlternative
    val routeFitKey = if (!hudVisible && mode == MapMode.ROUTES && selectedAlternative != null) {
        "${selectedAlternative.id}:${selectedAlternative.polylinePrecision}:${selectedAlternative.encodedPolyline.hashCode()}"
    } else null
    val routeFitPoints = remember(geometry.selected) { geometry.selected?.points.orEmpty() }
    val fitKey = routeFitKey
    val fitPoints = if (routeFitKey != null) routeFitPoints else emptyList()

    val followFix: LatLng? = if (hudVisible) {
        mockState.engine.fix?.let { LatLng(it.lat, it.lng) }
            ?: session?.normalPoint
            ?: session?.origin
    } else null

    val normalFocusCenter = if (!hudVisible && mode == MapMode.NORMAL && normalPoint != null) {
        LatLng(normalPoint!!.lat, normalPoint!!.lng)
    } else null
    val gpsFocusActive = !hudVisible && !pickState.active && gpsFocusPoint != null
    val focusCenter = when {
        pickState.active -> pickState.center
        gpsFocusActive -> gpsFocusPoint
        normalFocusCenter != null -> normalFocusCenter
        else -> null
    }
    val focusCenterKey = when {
        pickState.active -> pickState.requestId
        gpsFocusActive -> -10_000_000 - gpsFocusTick
        normalFocusCenter != null -> -mapFocusTick
        else -> 0
    }
    val configuration = LocalConfiguration.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val routeFullSheet = minOf(configuration.screenHeightDp * 0.59f, 580f)
        .coerceAtLeast(170f).dp
    val sheetHeightDp = when (appSettings.sheetHeight) {
        SheetHeight.FULL -> routeFullSheet
        SheetHeight.HALF -> routeFullSheet * 0.72f
        SheetHeight.CLOSED -> 82.dp + navBottom
    }
    // Keep fitted routes clear of both the sheet and the floating play button (64dp + 10dp).
    val fitBottomPadding = sheetHeightDp + 74.dp

    Box(modifier = modifier.fillMaxSize()) {
        MapCanvas(
            modifier = Modifier.fillMaxSize(),
            markers = markers,
            geometry = geometry,
            fitPoints = fitPoints,
            fitKey = fitKey,
            followFix = followFix,
            followKey = sessionId,
            followEnabled = hudVisible && follow,
            followRecenterTick = mockRecenterTick,
            focusCenter = focusCenter,
            focusCenterKey = focusCenterKey,
            onCameraIdle = { lat, lng -> vm.onMapCameraIdle(lat, lng) },
            fitBottomPadding = fitBottomPadding,
            onUserGesture = { if (hudVisible) follow = false },
        )

        // ---- Center crosshair / selected place label ---------------------------------
        if (pickState.active) {
            CrosshairOverlay(modifier = Modifier.align(Alignment.Center))
            CenterMapLabel(
                text = pickCenterLabel(pickState),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 96.dp),
            )
        } else if (!hudVisible && mode == MapMode.NORMAL && normalPoint != null && !gpsFocusActive) {
            CrosshairOverlay(modifier = Modifier.align(Alignment.Center))
            CenterMapLabel(
                text = normalPoint?.name ?: "Lokasi",
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 96.dp),
            )
        }

        // ---- Top overlay --------------------------------------------------------------
        if (!pickState.active) {
            if (hudVisible && session != null) {
                ActiveTopOverlay(
                    state = mockState,
                    reliabilityOptimal = reliability.criticalOk,
                    expanded = topExpanded,
                    gpsLoading = gpsLoading,
                    onToggleExpanded = { topExpanded = !topExpanded },
                    onOpenSettings = { vm.selectTab(com.lokagps.app.ui.viewmodel.AppTab.SETTINGS) },
                    onGpsClick = onGpsClick,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp)
                        .padding(top = 8.dp),
                ) {
                    when (mode) {
                        MapMode.NORMAL -> TopNormalCard(
                            onSearch = vm::openSearchForNormal,
                            onPick = { vm.startPick(PlaceTarget.NormalPoint) },
                        )
                        MapMode.ROUTES -> TopRoutesCard(
                            state = routeUi,
                            onSelectProfile = vm::selectProfile,
                            onSelectRoutingMode = vm::selectRoutingMode,
                            onSwapStops = vm::swapStops,
                            onAddWaypoint = vm::openAddWaypointChoice,
                            onOpenSearchOrigin = vm::openSearchForOrigin,
                            onPickOrigin = vm::pickForOrigin,
                            onClearOrigin = vm::clearOrigin,
                            onOpenSearchDestination = vm::openSearchForDestination,
                            onPickDestination = vm::pickForDestination,
                            onClearDestination = vm::clearDestination,
                            onMoveWaypointByPick = vm::moveWaypointByPick,
                            onMoveWaypointUp = vm::moveWaypointUp,
                            onMoveWaypointDown = vm::moveWaypointDown,
                            onRemoveWaypoint = vm::removeWaypoint,
                            onRetry = vm::retryRouteCalculation,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ShieldFab(
                                    optimal = reliability.criticalOk,
                                    loaded = reliability.loaded,
                                    onClick = { vm.selectTab(com.lokagps.app.ui.viewmodel.AppTab.SETTINGS) },
                                )
                                GpsFab(
                                    loading = gpsLoading,
                                    mockActive = false,
                                    onClick = onGpsClick,
                                )
                            }
                            if (mode == MapMode.ROUTES &&
                                draft.routingMode == RoutingMode.ROAD &&
                                alternatives.isNotEmpty()
                            ) {
                                alternatives.forEachIndexed { index, alt ->
                                    val selected = alt.id == draft.selectedAlternativeId
                                    Surface(
                                        onClick = { vm.selectAlternative(alt.id) },
                                        modifier = Modifier.size(38.dp),
                                        shape = CircleShape,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                        shadowElevation = 6.dp,
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.End,
                        ) {
                            CircleFab(
                                icon = if (mode == MapMode.NORMAL) Icons.Filled.MyLocation else Icons.AutoMirrored.Filled.AltRoute,
                                contentDescription = if (mode == MapMode.NORMAL) "Mode Routes" else "Mode Normal",
                                onClick = {
                                    vm.selectMode(if (mode == MapMode.NORMAL) MapMode.ROUTES else MapMode.NORMAL)
                                },
                                container = MaterialTheme.colorScheme.surface,
                                content = MaterialTheme.colorScheme.primary,
                            )
                            CircleFab(
                                icon = Icons.Filled.Favorite,
                                contentDescription = "My Favorites",
                                onClick = { vm.selectTab(com.lokagps.app.ui.viewmodel.AppTab.FAVORITES) },
                                container = MaterialTheme.colorScheme.surface,
                                content = Brand.Coral,
                            )
                        }
                    }
                }
            }
        }

        // ---- Bottom stack ---------------------------------------------------------------
        if (pickState.active) {
            PickConfirmationCard(
                title = pickTitle(pickState.target),
                subtitle = "Geser peta hingga crosshair berada di lokasi yang diinginkan.",
                coords = pickState.center?.let { Fmt.coords(it.lat, it.lng) },
                choosing = pickState.choosing,
                onConfirm = vm::confirmPick,
                onCancel = vm::cancelPick,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (hudVisible) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ActiveFloatingControls(
                    status = mockState.status,
                    onPause = vm::pauseSession,
                    onResume = vm::resumeSession,
                    onStop = vm::stopSession,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                BottomSheetShell(
                    anchor = appSettings.sheetHeight,
                    onAnchorChange = vm::setSheetHeight,
                    headerLeft = { HudHeader(mockState) },
                ) {
                    ActiveHudV2Content(
                        state = mockState,
                        connection = connection,
                        onPause = vm::pauseSession,
                        onResume = vm::resumeSession,
                        onStop = vm::stopSession,
                        onMoveNormal = vm::openSearchForNormalMove,
                        onSpeedChange = vm::updateSpeedLive,
                        onEnhanceRealismChange = vm::setEnhanceRealismLive,
                        onHoldAtEndChange = vm::setHoldAtEndLive,
                    )
                }
            }
        } else {
            val canStartNormal = normalPoint != null && connection == MockConnectionStatus.CONNECTED
            val canStartRoute = routeUi.routeReady && connection == MockConnectionStatus.CONNECTED
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlayFab(
                    onClick = {
                        if (mode == MapMode.NORMAL) vm.startNormalMocking() else vm.startRouteMocking()
                    },
                    enabled = if (mode == MapMode.NORMAL) canStartNormal else canStartRoute,
                    contentDescription = if (mode == MapMode.NORMAL) "Start Mocking" else "Start Route",
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                BottomSheetShell(
                    anchor = appSettings.sheetHeight,
                    onAnchorChange = vm::setSheetHeight,
                    title = if (mode == MapMode.NORMAL) "Lokasi Normal" else "Pengaturan Perjalanan",
                    fullScreenFraction = if (mode == MapMode.NORMAL) 0.42f else 0.59f,
                    fullMaxHeight = if (mode == MapMode.NORMAL) 380.dp else 580.dp,
                    footer = {
                        if (mode == MapMode.NORMAL) {
                            NormalSheetActions(
                                place = normalPoint,
                                canStart = canStartNormal,
                                onSave = vm::openSaveLocationDialog,
                                onStart = vm::startNormalMocking,
                            )
                        } else {
                            TripSettingsSheetActions(
                                state = routeUi,
                                connection = connection,
                                onSave = vm::openSaveRouteDialog,
                                onStart = vm::startRouteMocking,
                            )
                        }
                    },
                ) {
                    when (mode) {
                        MapMode.NORMAL -> NormalSheetContent(
                            place = normalPoint,
                            connection = connection,
                            canStart = canStartNormal,
                        )
                        MapMode.ROUTES -> TripSettingsSheetContent(
                            state = routeUi,
                            connection = connection,
                            onTripMode = vm::setTripMode,
                            onRoundCountText = vm::setRoundCountText,
                            onSpeedChange = vm::setTargetSpeed,
                            onEnhanceRealism = vm::setEnhanceRealism,
                            onHoldAtEnd = vm::setHoldAtEnd,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShieldFab(
    optimal: Boolean,
    loaded: Boolean,
    onClick: () -> Unit,
) {
    val accent = if (optimal) Brand.Green else Brand.Amber
    CircleFab(
        icon = if (optimal) Icons.Filled.Shield else Icons.Filled.GppMaybe,
        contentDescription = "Pengaturan dan perlindungan",
        onClick = onClick,
        container = MaterialTheme.colorScheme.surface,
        content = accent,
        size = 50.dp,
    )
}

@Composable
private fun GpsFab(
    loading: Boolean,
    mockActive: Boolean,
    onClick: () -> Unit,
) {
    if (loading) {
        Surface(
            modifier = Modifier.size(50.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp,
                )
            }
        }
    } else {
        CircleFab(
            icon = Icons.Filled.GpsFixed,
            contentDescription = if (mockActive) "Ke lokasi mock" else "Cek lokasi saat ini",
            onClick = onClick,
            size = 50.dp,
        )
    }
}

@Composable
private fun HudHeader(state: MockState) {
    val session = state.session ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StatusBadge(state.status)
        PillBadge(
            text = if (session.mode == SessionMode.NORMAL) {
                "Mode Normal"
            } else {
                "Mode Rute • ${session.travelProfile.label}"
            },
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ActiveTopOverlay(
    state: MockState,
    reliabilityOptimal: Boolean,
    expanded: Boolean,
    gpsLoading: Boolean,
    onToggleExpanded: () -> Unit,
    onOpenSettings: () -> Unit,
    onGpsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.session ?: return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShieldFab(optimal = reliabilityOptimal, loaded = true, onClick = onOpenSettings)
                GpsFab(loading = gpsLoading, mockActive = true, onClick = onGpsClick)
            }
            Surface(
                onClick = onToggleExpanded,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(
                        imageVector = if (session.mode == SessionMode.NORMAL) Icons.Filled.LocationOn else Icons.AutoMirrored.Filled.AltRoute,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (session.mode == SessionMode.NORMAL) "Lokasi Normal" else "Rute Aktif",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Tutup" else "Buka",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            ActiveSummaryCard(session)
        }
    }
}

@Composable
private fun ActiveSummaryCard(session: SessionConfig) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
            if (session.mode == SessionMode.NORMAL) {
                Text("Lokasi Normal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(
                    text = session.normalLabel?.takeIf { it.isNotBlank() } ?: "Lokasi",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                session.normalPoint?.let {
                    Text(
                        text = Fmt.coords(it.lat, it.lng),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = "Rute Aktif • ${session.travelProfile.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                SummaryStop("A", Brand.Teal, session.originName ?: "Titik A")
                session.waypoints.forEachIndexed { index, wp ->
                    SummaryStop("W${index + 1}", Brand.AmberDark, wp.name)
                }
                SummaryStop("B", Brand.Coral, session.destinationName ?: "Titik B")
            }
        }
    }
}

@Composable
private fun SummaryStop(badge: String, color: Color, name: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .height(20.dp)
                .width(30.dp)
                .clip(RoundedCornerShape(50))
                .background(color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(badge, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun pickTitle(target: PlaceTarget?): String = when (target) {
    PlaceTarget.NormalPoint -> "Pilih Lokasi Normal"
    PlaceTarget.Origin -> "Pilih Titik A"
    PlaceTarget.Destination -> "Pilih Titik B"
    PlaceTarget.AddWaypoint -> "Tambah Waypoint"
    is PlaceTarget.MoveWaypoint -> "Pindah Waypoint"
    PlaceTarget.MoveNormalActive -> "Pindah Titik Aktif"
    null -> "Pilih Lokasi"
}

private fun pickCenterLabel(state: PickState): String = when (state.target) {
    null -> "Pilih lokasi"
    PlaceTarget.NormalPoint -> "Lokasi Normal"
    PlaceTarget.Origin -> "Titik A"
    PlaceTarget.Destination -> "Titik B"
    PlaceTarget.AddWaypoint -> "Waypoint baru"
    is PlaceTarget.MoveWaypoint -> "Pindah waypoint"
    PlaceTarget.MoveNormalActive -> "Pindah titik aktif"
}

private fun buildMarkers(
    hudVisible: Boolean,
    mockState: MockState,
    mode: MapMode,
    normalPoint: com.lokagps.app.core.model.Place?,
    draft: RouteDraft,
    deviceLocation: LatLng? = null,
): List<MapMarker> = buildList {
    val session = mockState.session
    if (hudVisible && session != null) {
        when (session.mode) {
            SessionMode.NORMAL -> {
                val fix = mockState.engine.fix
                val pos = fix?.let { LatLng(it.lat, it.lng) } ?: session.normalPoint
                if (pos != null) {
                    add(MapMarker(key = "active", lat = pos.lat, lng = pos.lng, kind = MarkerKind.ACTIVE))
                }
            }
            SessionMode.ROUTE -> {
                session.origin?.let {
                    add(MapMarker(key = "origin", lat = it.lat, lng = it.lng, kind = MarkerKind.ORIGIN))
                }
                session.destination?.let {
                    add(MapMarker(key = "destination", lat = it.lat, lng = it.lng, kind = MarkerKind.DESTINATION))
                }
                session.waypoints.forEachIndexed { index, wp ->
                    add(
                        MapMarker(
                            key = "wp-${wp.id}",
                            lat = wp.lat,
                            lng = wp.lng,
                            kind = MarkerKind.WAYPOINT,
                            label = "W${index + 1}",
                        ),
                    )
                }
                val fix = mockState.engine.fix
                val pos = fix?.let { LatLng(it.lat, it.lng) } ?: session.origin
                if (pos != null) {
                    add(MapMarker(key = "active", lat = pos.lat, lng = pos.lng, kind = MarkerKind.ACTIVE))
                }
            }
        }
    } else {
        when (mode) {
            MapMode.NORMAL -> Unit
            MapMode.ROUTES -> {
                draft.origin?.let {
                    add(MapMarker(key = "origin", lat = it.lat, lng = it.lng, kind = MarkerKind.ORIGIN))
                }
                draft.waypoints.forEachIndexed { index, wp ->
                    add(
                        MapMarker(
                            key = "wp-${wp.id}",
                            lat = wp.lat,
                            lng = wp.lng,
                            kind = MarkerKind.WAYPOINT,
                            label = "W${index + 1}",
                        ),
                    )
                }
                draft.destination?.let {
                    add(MapMarker(key = "destination", lat = it.lat, lng = it.lng, kind = MarkerKind.DESTINATION))
                }
            }
        }
    }
    if (!hudVisible && deviceLocation != null) {
        add(
            MapMarker(
                key = "device-location",
                lat = deviceLocation.lat,
                lng = deviceLocation.lng,
                kind = MarkerKind.MY_LOCATION,
            ),
        )
    }
}
