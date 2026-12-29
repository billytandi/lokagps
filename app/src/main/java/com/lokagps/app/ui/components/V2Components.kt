package com.lokagps.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.Place
import com.lokagps.app.core.model.RouteLeg
import com.lokagps.app.core.model.RoutingMode
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SheetHeight
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import com.lokagps.app.ui.ipc.MockConnectionStatus
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.util.Fmt
import com.lokagps.app.ui.viewmodel.RouteUiState
import com.lokagps.app.ui.viewmodel.isRecoveryBannerVisible
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// ---- Floating buttons ---------------------------------------------------------------

@Composable
fun CircleFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    container: Color = MaterialTheme.colorScheme.surface,
    content: Color = MaterialTheme.colorScheme.primary,
    elevation: Dp = 8.dp,
    enabled: Boolean = true,
    border: BorderStroke? = null,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(size),
        shape = CircleShape,
        color = if (enabled) container else container.copy(alpha = 0.55f),
        shadowElevation = elevation,
        border = border,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) content else content.copy(alpha = 0.45f),
                modifier = Modifier.size(size * 0.45f),
            )
        }
    }
}

@Composable
fun PlayFab(
    onClick: () -> Unit,
    enabled: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(64.dp),
        shape = CircleShape,
        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        shadowElevation = 12.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

// ---- Top cards ----------------------------------------------------------------------

@Composable
fun TopNormalCard(
    onSearch: () -> Unit,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onSearch,
                modifier = Modifier.weight(0.50f).height(52.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Cari Tempat",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                onClick = onPick,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Filled.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Geser peta untuk pilih lokasi",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun TopRoutesCard(
    state: RouteUiState,
    onSelectProfile: (TravelProfile) -> Unit,
    onSelectRoutingMode: (RoutingMode) -> Unit,
    onSwapStops: () -> Unit,
    onAddWaypoint: () -> Unit,
    onOpenSearchOrigin: () -> Unit,
    onPickOrigin: () -> Unit,
    onClearOrigin: () -> Unit,
    onOpenSearchDestination: () -> Unit,
    onPickDestination: () -> Unit,
    onClearDestination: () -> Unit,
    onMoveWaypointByPick: (String) -> Unit,
    onMoveWaypointUp: (String) -> Unit,
    onMoveWaypointDown: (String) -> Unit,
    onRemoveWaypoint: (String) -> Unit,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val draft = state.draft
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Profile toggle
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        ProfileButton(
                            icon = Icons.Filled.DirectionsCar,
                            label = "Kendaraan",
                            selected = draft.travelProfile == TravelProfile.VEHICLE,
                            onClick = { onSelectProfile(TravelProfile.VEHICLE) },
                        )
                        ProfileButton(
                            icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                            label = "Jalan kaki",
                            selected = draft.travelProfile == TravelProfile.WALKING,
                            onClick = { onSelectProfile(TravelProfile.WALKING) },
                        )
                    }
                }
                // Routing mode toggle
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        ModeOption(
                            label = RoutingMode.ROAD.label,
                            selected = draft.routingMode == RoutingMode.ROAD,
                            onClick = { onSelectRoutingMode(RoutingMode.ROAD) },
                        )
                        ModeOption(
                            label = RoutingMode.CUSTOM.label,
                            selected = draft.routingMode == RoutingMode.CUSTOM,
                            onClick = { onSelectRoutingMode(RoutingMode.CUSTOM) },
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                ToolRing(icon = Icons.Filled.SwapVert, description = "Tukar A/B", onClick = onSwapStops)
                ToolRing(icon = Icons.Filled.Add, description = "Tambah waypoint", onClick = onAddWaypoint)
            }

            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 236.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                StopRow(
                    badge = "A",
                    badgeColor = Brand.Teal,
                    title = draft.origin?.name ?: "Pilih titik awal",
                    subtitle = draft.origin?.address?.takeIf { it.isNotBlank() } ?: "Titik A",
                    placeholder = draft.origin == null,
                    onSearch = onOpenSearchOrigin,
                    onPick = onPickOrigin,
                    onClear = if (draft.origin != null) onClearOrigin else null,
                )
                draft.waypoints.forEachIndexed { index, wp ->
                    WaypointStopRow(
                        number = index + 1,
                        total = draft.waypoints.size,
                        title = wp.name,
                        subtitle = wp.address,
                        onPick = { onMoveWaypointByPick(wp.id) },
                        onMoveUp = { onMoveWaypointUp(wp.id) },
                        onMoveDown = { onMoveWaypointDown(wp.id) },
                        onRemove = { onRemoveWaypoint(wp.id) },
                    )
                }
                StopRow(
                    badge = "B",
                    badgeColor = Brand.Coral,
                    title = draft.destination?.name ?: "Pilih titik tujuan",
                    subtitle = draft.destination?.address?.takeIf { it.isNotBlank() } ?: "Titik B",
                    placeholder = draft.destination == null,
                    onSearch = onOpenSearchDestination,
                    onPick = onPickDestination,
                    onClear = if (draft.destination != null) onClearDestination else null,
                )
            }
            if (state.isLoading || state.error != null) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    onClick = { onRetry?.invoke() },
                    enabled = state.error != null && onRetry != null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (state.error != null) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Text(
                            text = if (state.isLoading) {
                                "Menghitung rute…"
                            } else {
                                "${state.error} • Ketuk untuk coba lagi"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun ModeOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun ToolRing(icon: ImageVector, description: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(36.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun StopRow(
    badge: String,
    badgeColor: Color,
    title: String,
    subtitle: String,
    placeholder: Boolean,
    onSearch: () -> Unit,
    onPick: () -> Unit,
    onClear: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(badgeColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(badge, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (placeholder) FontWeight.Normal else FontWeight.Bold,
                color = if (placeholder) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StopIconButton(Icons.Filled.Search, "Cari $title", onSearch)
        StopIconButton(Icons.Filled.MyLocation, "Pilih $title lewat peta", onPick, tint = MaterialTheme.colorScheme.primary)
        if (onClear != null) {
            StopIconButton(Icons.Filled.DeleteOutline, "Hapus $title", onClear)
        }
    }
}

@Composable
private fun WaypointStopRow(
    number: Int,
    total: Int,
    title: String,
    subtitle: String,
    onPick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .height(24.dp)
                .width(34.dp)
                .clip(RoundedCornerShape(50))
                .background(Brand.Amber.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            Text("W$number", color = Brand.AmberDark, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        StopIconButton(Icons.Filled.MyLocation, "Pindah W$number", onPick, tint = MaterialTheme.colorScheme.primary)
        StopIconButton(Icons.Filled.KeyboardArrowUp, "Naikkan W$number", onMoveUp, enabled = number > 1)
        StopIconButton(Icons.Filled.KeyboardArrowDown, "Turunkan W$number", onMoveDown, enabled = number < total)
        StopIconButton(Icons.Filled.DeleteOutline, "Hapus W$number", onRemove, tint = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun StopIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(30.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) tint else tint.copy(alpha = 0.3f),
            modifier = Modifier.size(17.dp),
        )
    }
}

// ---- Draggable sheet ----------------------------------------------------------------

@Composable
fun BottomSheetShell(
    anchor: SheetHeight,
    onAnchorChange: (SheetHeight) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    headerLeft: (@Composable () -> Unit)? = null,
    fullScreenFraction: Float = 0.62f,
    fullMaxHeight: Dp = 580.dp,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // The surface height includes the navigation-bar inset consumed by the column below.
    val closedDp = 82.dp + navBottom
    val fullDp = minOf(configuration.screenHeightDp * fullScreenFraction, fullMaxHeight.value)
        .coerceAtLeast(170f).dp
    val halfDp = fullDp * 0.72f
    val closedPx = with(density) { closedDp.toPx() }
    val fullPx = with(density) { fullDp.toPx() }

    fun heightFor(value: SheetHeight): Dp = when (value) {
        SheetHeight.CLOSED -> closedDp
        SheetHeight.HALF -> halfDp
        SheetHeight.FULL -> fullDp
    }

    val currentAnchor by rememberUpdatedState(anchor)
    val currentOnAnchorChange by rememberUpdatedState(onAnchorChange)
    var dragging by remember { mutableStateOf(false) }
    var dragHeightPx by remember { mutableFloatStateOf(0f) }
    val animatedHeight = remember { Animatable(heightFor(anchor), Dp.VectorConverter) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(anchor, fullDp) {
        if (!dragging) animatedHeight.animateTo(heightFor(anchor))
    }

    val dragHeight = with(density) { dragHeightPx.toDp() }
    val displayHeight = if (dragging) dragHeight else animatedHeight.value

    val scrollState = rememberScrollState()
    LaunchedEffect(anchor) {
        scrollState.scrollTo(0)
    }

    val dragState = rememberDraggableState { delta ->
        dragHeightPx = (dragHeightPx - delta).coerceIn(closedPx, fullPx)
    }

    Surface(
        modifier = modifier.fillMaxWidth().height(displayHeight),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 18.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .navigationBarsPadding(),
        ) {
            // Only the handle strip drags the sheet; header content remains tappable.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(32.dp)
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStarted = {
                            dragging = true
                            dragHeightPx = with(density) { animatedHeight.value.toPx() }
                        },
                        onDragStopped = { velocity ->
                            val currentPx = dragHeightPx.coerceIn(closedPx, fullPx)
                            val projected = (currentPx - velocity * 0.12f).coerceIn(closedPx, fullPx)
                            val best = listOf(SheetHeight.CLOSED, SheetHeight.HALF, SheetHeight.FULL)
                                .minByOrNull { abs(projected - with(density) { heightFor(it).toPx() }) }
                                ?: currentAnchor
                            val releaseHeight = with(density) { currentPx.toDp() }
                            val destination = heightFor(best)
                            scope.launch {
                                // Keep the sheet where the finger released it, then settle to the nearest anchor.
                                animatedHeight.snapTo(releaseHeight)
                                dragging = false
                                if (best != currentAnchor) currentOnAnchorChange(best)
                                animatedHeight.animateTo(destination)
                            }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (headerLeft != null) {
                    headerLeft()
                    Spacer(Modifier.weight(1f))
                } else {
                    Text(
                        text = title.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    onClick = {
                        val next = if (anchor == SheetHeight.FULL) SheetHeight.CLOSED else SheetHeight.FULL
                        onAnchorChange(next)
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (anchor == SheetHeight.FULL) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                            contentDescription = if (anchor == SheetHeight.FULL) "Tutup panel" else "Buka panel",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (anchor != SheetHeight.CLOSED || dragging) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = if (footer == null) 16.dp else 4.dp),
                    content = content,
                )
                if (footer != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 8.dp, bottom = 12.dp),
                    ) {
                        footer()
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---- Bottom sheet contents ----------------------------------------------------------

@Composable
fun NormalSheetContent(
    place: Place?,
    connection: MockConnectionStatus,
    canStart: Boolean,
) {
    if (place == null) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
                Spacer(Modifier.height(6.dp))
                Text("Belum ada lokasi dipilih", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Cari tempat atau geser peta lalu tekan Pilih untuk menentukan lokasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(25.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (place.address.isNotBlank()) {
                    Text(
                        text = place.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ) {
            Text(
                text = Fmt.coords(place.lat, place.lng),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
    if (!canStart && connection != MockConnectionStatus.CONNECTED) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Menghubungkan layanan mock… tombol mulai aktif setelah terhubung.",
            style = MaterialTheme.typography.bodySmall,
            color = Brand.AmberDark,
        )
    }
}

@Composable
fun NormalSheetActions(
    place: Place?,
    canStart: Boolean,
    onSave: () -> Unit,
    onStart: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(
            onClick = onSave,
            enabled = place != null,
            modifier = Modifier.height(46.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
            Icon(Icons.Filled.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text("Simpan", style = MaterialTheme.typography.labelLarge)
        }
        Button(
            onClick = onStart,
            enabled = place != null && canStart,
            modifier = Modifier.weight(1f).height(46.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(5.dp))
            Text("Start Mocking", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun TripSettingsSheetContent(
    state: RouteUiState,
    connection: MockConnectionStatus,
    onTripMode: (TripMode) -> Unit,
    onRoundCountText: (String) -> Unit,
    onSpeedChange: (Double) -> Unit,
    onEnhanceRealism: (Boolean) -> Unit,
    onHoldAtEnd: (Boolean) -> Unit,
) {
    val draft = state.draft
    val roundtrip = draft.tripMode == TripMode.ROUNDTRIP
    val showRoundError = roundtrip && !state.roundCountValid
    val speed = state.effectiveSpeed.roundToInt()

    if (draft.routingMode == RoutingMode.CUSTOM) {
        val alt = draft.selectedAlternative
        val pointCount = draft.waypoints.size + 2
        val distance = alt?.let { Fmt.distanceKmOneDecimal(it.distanceMeters) } ?: "—"
        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.AltRoute,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp),
                )
                Text(
                    text = "Rute Kustom",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (draft.origin != null && draft.destination != null) {
                        "$pointCount titik • $distance"
                    } else {
                        "Pilih A dan B"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1.15f)) {
            Text(
                text = "Roundtrip Mode",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
            )
            TripModeField(
                mode = draft.tripMode,
                onSelect = onTripMode,
            )
        }
        Column(modifier = Modifier.weight(0.85f)) {
            Text(
                text = "Times",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
            )
            OutlinedTextField(
                value = state.roundCountText,
                onValueChange = onRoundCountText,
                enabled = roundtrip,
                singleLine = true,
                isError = showRoundError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (roundtrip) {
        Text(
            text = if (showRoundError) "Masukkan 1–99" else "1–99 putaran",
            style = MaterialTheme.typography.labelSmall,
            color = if (showRoundError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        )
    }

    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Kecepatan",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$speed km/jam",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Slider(
        value = speed.toFloat().coerceIn(0f, 150f),
        onValueChange = { onSpeedChange(it.toDouble()) },
        valueRange = 0f..150f,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        text = "0 = diam, sesi tetap aktif",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp),
    )

    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )

    CompactSwitchRow(
        title = "Enhance Realism",
        helper = "Kecepatan naik-turun ±${draft.realismPercent.coerceIn(1, 50)}% di sekitar target.",
        checked = draft.enhanceRealism,
        onCheckedChange = onEnhanceRealism,
    )
    Spacer(Modifier.height(6.dp))
    CompactSwitchRow(
        title = "Hold At End",
        helper = "Tahan posisi di titik akhir sampai Stop.",
        checked = draft.holdAtEnd,
        onCheckedChange = onHoldAtEnd,
    )

    if (connection != MockConnectionStatus.CONNECTED) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Menghubungkan layanan mock… tombol mulai aktif setelah terhubung.",
            style = MaterialTheme.typography.bodySmall,
            color = Brand.AmberDark,
        )
    }
}

@Composable
fun TripSettingsSheetActions(
    state: RouteUiState,
    connection: MockConnectionStatus,
    onSave: () -> Unit,
    onStart: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(
            onClick = onSave,
            enabled = state.canSave,
            modifier = Modifier.height(46.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
            Icon(Icons.Filled.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text("Simpan", style = MaterialTheme.typography.labelLarge)
        }
        Button(
            onClick = onStart,
            enabled = state.routeReady && connection == MockConnectionStatus.CONNECTED,
            modifier = Modifier.weight(1f).height(46.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(5.dp))
            Text("Start Route", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun TripModeField(mode: TripMode, onSelect: (TripMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TripMode.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
fun CompactSwitchRow(
    title: String,
    helper: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (helper != null) {
                Text(
                    text = helper,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (helper == null) {
            Text(
                text = if (checked) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

// ---- Crosshair / pick ---------------------------------------------------------------

@Composable
fun CrosshairOverlay(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier.size(88.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.27f
        val armInner = size.minDimension * 0.36f
        val armOuter = size.minDimension * 0.5f
        val stroke = 3.dp.toPx()
        val halo = 5.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.95f), radius, center, style = Stroke(width = halo + stroke * 2))
        drawCircle(Color(0xFF111827), radius, center, style = Stroke(width = stroke))
        val lines = listOf(
            Offset(center.x, center.y - armInner) to Offset(center.x, center.y - armOuter),
            Offset(center.x, center.y + armInner) to Offset(center.x, center.y + armOuter),
            Offset(center.x - armInner, center.y) to Offset(center.x - armOuter, center.y),
            Offset(center.x + armInner, center.y) to Offset(center.x + armOuter, center.y),
        )
        lines.forEach { (a, b) ->
            drawLine(Color.White.copy(alpha = 0.95f), a, b, strokeWidth = halo + stroke * 1.5f, cap = StrokeCap.Round)
        }
        lines.forEach { (a, b) ->
            drawLine(Color(0xFF111827), a, b, strokeWidth = stroke, cap = StrokeCap.Round)
        }
        drawCircle(Color.White, radius = 7.dp.toPx(), center = center)
        drawCircle(primary, radius = 4.dp.toPx(), center = center)
    }
}

@Composable
fun CenterMapLabel(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PickConfirmationCard(
    title: String,
    subtitle: String,
    coords: String?,
    choosing: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 16.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (coords != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = coords,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !choosing,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Batal", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onConfirm,
                    enabled = !choosing && coords != null,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (choosing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Memilih…")
                    } else {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Pilih", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

// ---- Active HUD (v2) -----------------------------------------------------------------

@Composable
fun ActiveFloatingControls(
    status: SimulationStatus,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (status) {
            SimulationStatus.RUNNING -> CircleFab(
                icon = Icons.Filled.Pause,
                contentDescription = "Jeda",
                onClick = onPause,
                size = 58.dp,
                container = MaterialTheme.colorScheme.primary,
                content = Color.White,
                elevation = 12.dp,
            )
            SimulationStatus.PAUSED -> CircleFab(
                icon = Icons.Filled.PlayArrow,
                contentDescription = "Lanjutkan",
                onClick = onResume,
                size = 58.dp,
                container = MaterialTheme.colorScheme.primary,
                content = Color.White,
                elevation = 12.dp,
            )
            else -> Unit
        }
        CircleFab(
            icon = Icons.Filled.Stop,
            contentDescription = "Stop",
            onClick = onStop,
            size = 52.dp,
            container = MaterialTheme.colorScheme.surface,
            content = MaterialTheme.colorScheme.error,
            elevation = 10.dp,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        )
    }
}

@Composable
fun ActiveHudV2Content(
    state: MockState,
    connection: MockConnectionStatus,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onMoveNormal: () -> Unit,
    onSpeedChange: (Double) -> Unit,
    onEnhanceRealismChange: (Boolean) -> Unit,
    onHoldAtEndChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.session ?: return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (isRecoveryBannerVisible(state)) RecoveryBanner(state)
        if (connection == MockConnectionStatus.DISCONNECTED) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            ) {
                Text(
                    text = "Menghubungkan ulang ke layanan mock…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        when (session.mode) {
            SessionMode.NORMAL -> ActiveNormalHud(
                state = state,
                session = session,
                onMoveNormal = onMoveNormal,
            )
            SessionMode.ROUTE -> ActiveRouteHudV2(
                state = state,
                session = session,
                onSpeedChange = onSpeedChange,
                onEnhanceRealismChange = onEnhanceRealismChange,
                onHoldAtEndChange = onHoldAtEndChange,
            )
        }
    }
}

@Composable
fun ActiveNormalHud(
    state: MockState,
    session: SessionConfig,
    onMoveNormal: () -> Unit,
) {
    val status = state.status
    val label = session.normalLabel?.takeIf { it.isNotBlank() } ?: "Lokasi"
    val point = session.normalPoint
    val coords = point?.let { Fmt.coords(it.lat, it.lng) }
        ?: state.engine.fix?.let { Fmt.coords(it.lat, it.lng) }
        ?: "—"

    when (status) {
        SimulationStatus.HOLDING -> ActiveInfoCard(
            title = "Menahan posisi di $label",
            subtitle = coords,
            note = "Mock location tetap aktif di titik ini. Tekan Stop untuk melepas.",
            accent = statusAccent(status),
        )
        SimulationStatus.COMPLETED -> ActiveInfoCard(
            title = "Mocking selesai",
            subtitle = coords,
            note = "Sesi mode Normal telah berakhir di $label.",
            accent = statusAccent(status),
        )
        SimulationStatus.ERROR -> ActiveErrorCard(state)
        SimulationStatus.RECOVERING -> ActiveInfoCard(
            title = "Memulihkan engine…",
            subtitle = coords,
            note = "Lokasi terkunci di $label. Sesi akan lanjut otomatis.",
            accent = statusAccent(status),
        )
        else -> {
            val paused = status == SimulationStatus.PAUSED
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (paused) "Lokasi terkunci (dijeda)" else "Lokasi terkunci",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = coords,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (paused) {
                                "Dijeda — lokasi tetap di titik ini sampai dilanjutkan."
                            } else {
                                "Mocking aktif • akurasi ±${session.accuracyMeters.roundToInt()} m"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onMoveNormal,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pindah Titik", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ActiveRouteHudV2(
    state: MockState,
    session: SessionConfig,
    onSpeedChange: (Double) -> Unit,
    onEnhanceRealismChange: (Boolean) -> Unit,
    onHoldAtEndChange: (Boolean) -> Unit,
) {
    val status = state.status
    val engine = state.engine
    val hasEngineData = engine.updatedAtMillis > 0L
    val tripMode = if (hasEngineData) engine.tripMode else session.tripMode
    val roundCount = (if (hasEngineData) engine.roundCount else session.roundCount).coerceAtLeast(1)
    val currentRound = (if (hasEngineData) engine.currentRound else 1).coerceIn(1, roundCount)
    val leg = if (hasEngineData) engine.leg else RouteLeg.OUTBOUND
    val enhanceOn = if (hasEngineData) engine.enhanceRealism else session.enhanceRealism
    val holdOn = if (hasEngineData) engine.holdAtEnd else session.holdAtEnd
    val targetSpeed = if (hasEngineData) engine.targetSpeedKmh else session.targetSpeedKmh
    val actualSpeed = if (hasEngineData) engine.actualSpeedKmh else 0.0
    val totalMeters = if (engine.totalDistanceMeters > 0.0) {
        engine.totalDistanceMeters
    } else {
        session.routeDistanceMeters * if (session.tripMode == TripMode.ROUNDTRIP) session.roundCount.coerceAtLeast(1) else 1
    }
    val completedMeters = if (engine.totalDistanceMeters > 0.0) {
        engine.completedDistanceMeters.coerceIn(0.0, totalMeters)
    } else 0.0
    val remainingMeters = (totalMeters - completedMeters).coerceAtLeast(0.0)
    val progress = if (totalMeters > 0.0) (completedMeters / totalMeters).coerceIn(0.0, 1.0) else 0.0

    val roundTitle = if (tripMode == TripMode.ROUNDTRIP) {
        "Putaran $currentRound/$roundCount"
    } else {
        "One Trip"
    }
    val roundSub = when (leg) {
        RouteLeg.RETURN -> "Kembali ke A"
        RouteLeg.OUTBOUND -> "Menuju B"
        RouteLeg.NONE -> "Selesai"
    }

    when (status) {
        SimulationStatus.HOLDING -> {
            val holdName = if (leg == RouteLeg.RETURN) {
                session.originName?.takeIf { it.isNotBlank() } ?: "Titik A"
            } else {
                session.destinationName?.takeIf { it.isNotBlank() } ?: "Titik B"
            }
            ActiveInfoCard(
                title = "Menahan posisi di $holdName",
                subtitle = "$roundTitle • $roundSub",
                note = "Semua trip selesai. Mock location tetap aktif di titik akhir sampai Stop.",
                accent = statusAccent(status),
            )
        }
        SimulationStatus.COMPLETED -> ActiveInfoCard(
            title = "Rute selesai",
            subtitle = "$roundTitle • $roundSub",
            note = "Mock location dilepas. Tekan Stop untuk menutup sesi.",
            accent = statusAccent(status),
        )
        SimulationStatus.ERROR -> ActiveErrorCard(state)
        SimulationStatus.RECOVERING -> ActiveInfoCard(
            title = "Memulihkan engine…",
            subtitle = "$roundTitle • $roundSub",
            note = "Sisa ${Fmt.distance(remainingMeters)} • ETA ${Fmt.eta(remainingMeters, targetSpeed)}",
            accent = statusAccent(status),
        )
        else -> {
            val paused = status == SimulationStatus.PAUSED
            // Hero speed
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kecepatan aktual",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            if (paused) {
                                Text(
                                    text = "Dijeda",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = statusAccent(SimulationStatus.PAUSED),
                                )
                            } else {
                                Text(
                                    text = Fmt.speed(actualSpeed),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "km/jam",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = roundTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = roundSub,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudMetric("Sisa jarak", Fmt.distance(remainingMeters), Modifier.weight(1f))
                HudMetric("ETA", Fmt.eta(remainingMeters, targetSpeed), Modifier.weight(1f))
                HudMetric("Progres", "${(progress * 100).roundToInt()}%", Modifier.weight(1f))
            }
            LinearProgressIndicator(
                progress = { progress.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            )

            LiveSpeedSliderV2(
                targetSpeed = targetSpeed,
                enabled = !paused,
                onSpeedChange = onSpeedChange,
            )
            if (paused) {
                Text(
                    text = "Dijeda — lanjutkan sesi untuk mengubah kecepatan.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "0 = diam, sesi tetap aktif",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            )
            CompactSwitchRow(
                title = "Enhance Realism",
                helper = null,
                checked = enhanceOn,
                onCheckedChange = onEnhanceRealismChange,
            )
            CompactSwitchRow(
                title = "Hold At End",
                helper = null,
                checked = holdOn,
                onCheckedChange = onHoldAtEndChange,
            )
        }
    }
}

@Composable
private fun HudMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ActiveInfoCard(
    title: String,
    subtitle: String,
    note: String,
    accent: Color,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ActiveErrorCard(state: MockState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Sesi mengalami gangguan",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = state.message?.takeIf { it.isNotBlank() }
                    ?: state.engine.message?.takeIf { it.isNotBlank() }
                    ?: "Terjadi kesalahan pada engine mock location.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun LiveSpeedSliderV2(
    targetSpeed: Double,
    enabled: Boolean,
    onSpeedChange: (Double) -> Unit,
) {
    var sliderValue by remember { mutableFloatStateOf(targetSpeed.toFloat().coerceIn(0f, 150f)) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(targetSpeed) {
        if (!dragging) sliderValue = targetSpeed.toFloat().coerceIn(0f, 150f)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Kecepatan target",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${sliderValue.roundToInt()} km/jam",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Slider(
        value = sliderValue.coerceIn(0f, 150f),
        onValueChange = {
            dragging = true
            sliderValue = it
        },
        onValueChangeFinished = {
            dragging = false
            onSpeedChange(sliderValue.roundToInt().toDouble())
        },
        enabled = enabled,
        valueRange = 0f..150f,
        modifier = Modifier.fillMaxWidth(),
    )
}
