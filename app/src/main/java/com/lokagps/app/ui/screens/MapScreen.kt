package com.lokagps.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lokagps.app.core.model.LatLng
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.RouteDraft
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.util.PolylineCodec
import com.lokagps.app.ui.components.ActiveHudContent
import com.lokagps.app.ui.components.BrandChip
import com.lokagps.app.ui.components.NormalBuilderContent
import com.lokagps.app.ui.components.OutlinedActionButton
import com.lokagps.app.ui.components.ProtectionChip
import com.lokagps.app.ui.components.RouteBuilderContent
import com.lokagps.app.ui.ipc.MockConnectionStatus
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.viewmodel.LokaGpsViewModel
import com.lokagps.app.ui.viewmodel.MapMode
import com.lokagps.app.ui.viewmodel.PickState
import com.lokagps.app.ui.viewmodel.PlaceTarget
import com.lokagps.app.ui.viewmodel.isSessionHudVisible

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

    val session = mockState.session
    val hudVisible = isSessionHudVisible(mockState)
    val sessionId = session?.sessionId

    // Reset follow mode for every new session; user drag temporarily disables it.
    var follow by remember(sessionId) { mutableStateOf(true) }

    val markers = buildMarkers(
        hudVisible = hudVisible,
        mockState = mockState,
        mode = mode,
        normalPoint = normalPoint,
        draft = routeUi.draft,
        pickState = pickState,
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
    // "Lihat" on a saved location: fit the camera around that Normal point (small padding box).
    val focusNormal = !hudVisible && mode == MapMode.NORMAL && normalPoint != null && mapFocusTick > 0
    val fitKey = routeFitKey ?: if (focusNormal) "normal:$mapFocusTick" else null
    val fitPoints = if (routeFitKey != null) {
        routeFitPoints
    } else if (focusNormal && normalPoint != null) {
        remember(mapFocusTick, normalPoint) {
            val p = normalPoint!!
            listOf(LatLng(p.lat, p.lng), LatLng(p.lat + 0.004, p.lng + 0.004))
        }
    } else {
        emptyList()
    }

    val followFix: LatLng? = if (hudVisible) {
        mockState.engine.fix?.let { LatLng(it.lat, it.lng) }
            ?: session?.normalPoint
            ?: session?.origin
    } else null

    val configuration = LocalConfiguration.current
    val panelMaxHeight = (configuration.screenHeightDp * 0.58f).dp

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        MapCanvas(
            modifier = Modifier.fillMaxSize(),
            markers = markers,
            geometry = geometry,
            fitPoints = fitPoints,
            fitKey = fitKey,
            followFix = followFix,
            followKey = sessionId,
            followEnabled = hudVisible && follow,
            onMapClick = { lat, lng -> vm.onMapTap(lat, lng) },
            onMarkerDragEnd = { marker, lat, lng ->
                marker.target?.let { target -> vm.moveStop(target, lat, lng) }
            },
            onUserGesture = { if (hudVisible) follow = false },
        )

        // ---- Top overlay --------------------------------------------------------------
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BrandChip()
                ProtectionChip(
                    status = reliability,
                    connection = connection,
                    onClick = vm::openProtection,
                )
            }
            AttributionChip()
            if (pickState.active && pickState.target != null) {
                PickBanner(
                    target = pickState.target!!,
                    choosing = pickState.choosing,
                    onCancel = vm::cancelPick,
                )
            }
        }

        // ---- Recenter / resume follow button --------------------------------------------
        if (hudVisible && followFix != null && !follow) {
            Surface(
                onClick = { follow = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 68.dp, end = 12.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 8.dp,
            ) {
                Box(
                    modifier = Modifier.size(46.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = "Ikuti posisi terkini",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
        }

        // ---- Bottom panel ----------------------------------------------------------------
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 18.dp,
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = panelMaxHeight)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 40.dp, height = 4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }

                if (hudVisible) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(top = 4.dp, bottom = 18.dp),
                    ) {
                        ActiveHudContent(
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
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(top = 2.dp),
                    ) {
                        ModeSwitch(mode = mode, onSelect = vm::selectMode)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(top = 10.dp, bottom = 6.dp),
                    ) {
                        when (mode) {
                            MapMode.NORMAL -> NormalBuilderContent(
                                place = normalPoint,
                                onSearch = vm::openSearchForNormal,
                                onPick = { vm.startPick(PlaceTarget.NormalPoint) },
                            )
                            MapMode.ROUTES -> RouteBuilderContent(
                                state = routeUi,
                                onOpenSearchOrigin = vm::openSearchForOrigin,
                                onPickOrigin = vm::pickForOrigin,
                                onClearOrigin = vm::clearOrigin,
                                onOpenSearchDestination = vm::openSearchForDestination,
                                onPickDestination = vm::pickForDestination,
                                onClearDestination = vm::clearDestination,
                                onSwapStops = vm::swapStops,
                                onMoveWaypointPick = vm::moveWaypointByPick,
                                onRemoveWaypoint = vm::removeWaypoint,
                                onMoveWaypointUp = vm::moveWaypointUp,
                                onMoveWaypointDown = vm::moveWaypointDown,
                                onAddWaypoint = vm::openAddWaypointChoice,
                                onSelectProfile = vm::selectProfile,
                                onSelectAlternative = vm::selectAlternative,
                                onRetryRoute = vm::retryRouteCalculation,
                                onTripMode = vm::setTripMode,
                                onRoundCountText = vm::setRoundCountText,
                                onSpeedChange = vm::setTargetSpeed,
                                onEnhanceRealism = vm::setEnhanceRealism,
                                onHoldAtEnd = vm::setHoldAtEnd,
                            )
                        }
                    }
                    BuilderFooter(
                        mode = mode,
                        connection = connection,
                        normalPointName = normalPoint?.name,
                        canSaveNormal = normalPoint != null,
                        canSaveRoute = routeUi.canSave,
                        canStartNormal = normalPoint != null && connection == MockConnectionStatus.CONNECTED,
                        canStartRoute = routeUi.routeReady && connection == MockConnectionStatus.CONNECTED,
                        onSaveNormal = vm::openSaveLocationDialog,
                        onSaveRoute = vm::openSaveRouteDialog,
                        onStartNormal = vm::startNormalMocking,
                        onStartRoute = vm::startRouteMocking,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeSwitch(
    mode: MapMode,
    onSelect: (MapMode) -> Unit,
) {
    val items = listOf(MapMode.NORMAL to "Normal", MapMode.ROUTES to "Routes")
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        items.forEachIndexed { index, (itemMode, label) ->
            SegmentedButton(
                selected = mode == itemMode,
                onClick = { onSelect(itemMode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = items.size),
                icon = {
                    Icon(
                        imageVector = if (itemMode == MapMode.NORMAL) Icons.Filled.MyLocation else Icons.AutoMirrored.Filled.AltRoute,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun BuilderFooter(
    mode: MapMode,
    connection: MockConnectionStatus,
    normalPointName: String?,
    canSaveNormal: Boolean,
    canSaveRoute: Boolean,
    canStartNormal: Boolean,
    canStartRoute: Boolean,
    onSaveNormal: () -> Unit,
    onSaveRoute: () -> Unit,
    onStartNormal: () -> Unit,
    onStartRoute: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (mode) {
                MapMode.NORMAL -> {
                    OutlinedActionButton(
                        text = "Simpan",
                        icon = Icons.Filled.BookmarkBorder,
                        onClick = onSaveNormal,
                        enabled = canSaveNormal,
                        compact = false,
                    )
                    StartButton(
                        text = "Start Mocking",
                        enabled = canStartNormal,
                        onClick = onStartNormal,
                        modifier = Modifier.weight(1f),
                    )
                }
                MapMode.ROUTES -> {
                    OutlinedActionButton(
                        text = "Simpan",
                        icon = Icons.Filled.BookmarkBorder,
                        onClick = onSaveRoute,
                        enabled = canSaveRoute,
                        compact = false,
                    )
                    StartButton(
                        text = "Start Route",
                        enabled = canStartRoute,
                        onClick = onStartRoute,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (connection != MockConnectionStatus.CONNECTED) {
            Text(
                text = "Menghubungkan layanan mock… tombol mulai aktif setelah terhubung.",
                style = MaterialTheme.typography.bodySmall,
                color = Brand.AmberDark,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
            )
        } else if (mode == MapMode.NORMAL && normalPointName != null) {
            Text(
                text = "Akan mengunci GPS di “${normalPointName.take(38)}”",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun StartButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun AttributionChip() {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
    ) {
        Text(
            text = "© OpenStreetMap contributors",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun PickBanner(
    target: PlaceTarget,
    choosing: Boolean,
    onCancel: () -> Unit,
) {
    val subtitle = when (target) {
        PlaceTarget.Origin -> "Untuk titik A (awal)"
        PlaceTarget.Destination -> "Untuk titik B (tujuan)"
        PlaceTarget.AddWaypoint -> "Untuk waypoint baru"
        is PlaceTarget.MoveWaypoint -> "Untuk memindahkan waypoint"
        PlaceTarget.NormalPoint -> "Untuk titik lokasi Normal"
        PlaceTarget.MoveNormalActive -> "Untuk lokasi baru (Pindah Titik)"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.MyLocation,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ketuk peta untuk memilih lokasi",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = if (choosing) "Memilih lokasi…" else subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                )
            }
            if (choosing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp).padding(end = 0.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(6.dp))
            } else {
                TextButton(
                    onClick = onCancel,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                ) {
                    Text("Batal", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun buildMarkers(
    hudVisible: Boolean,
    mockState: MockState,
    mode: MapMode,
    normalPoint: com.lokagps.app.core.model.Place?,
    draft: RouteDraft,
    pickState: PickState,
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
            MapMode.NORMAL -> {
                normalPoint?.let {
                    add(MapMarker(key = "normal", lat = it.lat, lng = it.lng, kind = MarkerKind.NORMAL_PIN, label = it.name))
                }
            }
            MapMode.ROUTES -> {
                val draggable = !pickState.active
                draft.origin?.let {
                    add(
                        MapMarker(
                            key = "origin",
                            lat = it.lat,
                            lng = it.lng,
                            kind = MarkerKind.ORIGIN,
                            draggable = draggable,
                            target = PlaceTarget.Origin,
                        ),
                    )
                }
                draft.waypoints.forEachIndexed { index, wp ->
                    add(
                        MapMarker(
                            key = "wp-${wp.id}",
                            lat = wp.lat,
                            lng = wp.lng,
                            kind = MarkerKind.WAYPOINT,
                            label = "W${index + 1}",
                            draggable = draggable,
                            target = PlaceTarget.MoveWaypoint(wp.id),
                        ),
                    )
                }
                draft.destination?.let {
                    add(
                        MapMarker(
                            key = "destination",
                            lat = it.lat,
                            lng = it.lng,
                            kind = MarkerKind.DESTINATION,
                            draggable = draggable,
                            target = PlaceTarget.Destination,
                        ),
                    )
                }
            }
        }
    }
}
