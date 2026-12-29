package com.lokagps.app.ui.screens

import android.graphics.PointF
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lokagps.app.core.model.LatLng as GeoLatLng
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.viewmodel.PlaceTarget
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng as MlLatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point as GeoPoint

const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

val MONAS = GeoLatLng(-6.1754, 106.8272)
private const val DEFAULT_ZOOM = 12.5
private const val FOLLOW_ZOOM = 16.5

private const val SOURCE_ALTERNATIVES = "lokagps-alternatives"
private const val SOURCE_SELECTED = "lokagps-selected"
private const val LAYER_ALTERNATIVES = "lokagps-alternatives-line"
private const val LAYER_SELECTED_CASING = "lokagps-selected-casing"
private const val LAYER_SELECTED = "lokagps-selected-line"

enum class MarkerKind { ORIGIN, DESTINATION, WAYPOINT, NORMAL_PIN, ACTIVE }

data class MapMarker(
    val key: String,
    val lat: Double,
    val lng: Double,
    val kind: MarkerKind,
    val label: String = "",
    val draggable: Boolean = false,
    val target: PlaceTarget? = null,
)

data class MapPolyline(
    val key: String,
    val points: List<GeoLatLng>,
)

data class MapRouteGeometry(
    val alternatives: List<MapPolyline> = emptyList(),
    val selected: MapPolyline? = null,
)

@Stable
class MapHolder {
    var map: MapLibreMap? = null
    var style: Style? = null
    var mapReady by mutableStateOf(false)
    var styleLoaded by mutableStateOf(false)
    var cameraTick by mutableIntStateOf(0)
    var lastFollowKey: String? = null
    var disposed: Boolean = false
}

/**
 * Full-size MapLibre map with a Compose marker overlay. The map instance is created once per
 * composition and bound to the host lifecycle (including when the composable enters an already
 * RESUMED activity, e.g. returning from the My Favorites tab).
 */
@Composable
fun MapCanvas(
    modifier: Modifier = Modifier,
    markers: List<MapMarker>,
    geometry: MapRouteGeometry,
    fitPoints: List<GeoLatLng>,
    fitKey: String?,
    followFix: GeoLatLng?,
    followKey: String?,
    followEnabled: Boolean,
    onMapClick: (Double, Double) -> Unit,
    onMarkerDragEnd: (MapMarker, Double, Double) -> Unit,
    onUserGesture: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { MapHolder() }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current

    val mapView = remember {
        runCatching { MapLibre.getInstance(context.applicationContext) }
        MapView(context).apply { onCreate(null) }
    }

    val currentOnMapClick by rememberUpdatedState(onMapClick)
    val currentOnUserGesture by rememberUpdatedState(onUserGesture)
    val currentGeometry by rememberUpdatedState(geometry)

    DisposableEffect(lifecycleOwner, mapView) {
        holder.disposed = false
        var started = false
        var resumed = false

        fun doPause() {
            if (resumed) {
                runCatching { mapView.onPause() }
                resumed = false
            }
        }

        fun doStop() {
            doPause()
            if (started) {
                runCatching { mapView.onStop() }
                started = false
            }
        }

        fun doStart() {
            if (!started) {
                runCatching { mapView.onStart() }
                started = true
            }
        }

        fun doResume() {
            doStart()
            if (!resumed) {
                runCatching { mapView.onResume() }
                resumed = true
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> doStart()
                Lifecycle.Event.ON_RESUME -> doResume()
                Lifecycle.Event.ON_PAUSE -> doPause()
                Lifecycle.Event.ON_STOP -> doStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        val currentState = lifecycleOwner.lifecycle.currentState
        if (currentState.isAtLeast(Lifecycle.State.RESUMED)) doResume()
        else if (currentState.isAtLeast(Lifecycle.State.STARTED)) doStart()

        mapView.getMapAsync { map ->
            if (holder.disposed) return@getMapAsync
            holder.map = map
            val ui = map.uiSettings
            // MapLibre logo/attribution views are replaced by a small always-visible
            // "© OpenStreetMap contributors" chip drawn by MapScreen above the bottom panel.
            ui.setLogoEnabled(false)
            ui.setAttributionEnabled(false)
            ui.setCompassEnabled(false)
            map.setMinZoomPreference(2.5)
            map.setMaxZoomPreference(20.0)
            val initialTarget = MlLatLng(MONAS.lat, MONAS.lng)
            map.cameraPosition = CameraPosition.Builder()
                .target(initialTarget)
                .zoom(DEFAULT_ZOOM)
                .build()

            map.addOnMapClickListener { latLng ->
                currentOnMapClick(latLng.latitude, latLng.longitude)
                true
            }
            map.addOnCameraMoveListener {
                holder.cameraTick++
            }
            map.addOnCameraIdleListener {
                holder.cameraTick++
            }
            map.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    currentOnUserGesture()
                }
            }
            holder.mapReady = true
            map.setStyle(Style.Builder().fromUri(MAP_STYLE_URL)) { style ->
                if (holder.disposed) return@setStyle
                holder.style = style
                ensureRouteLayers(style)
                applyGeometry(style, currentGeometry)
                holder.styleLoaded = true
                holder.cameraTick++
            }
            mapView.post { holder.cameraTick++ }
        }

        onDispose {
            holder.disposed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            doStop()
            runCatching { mapView.onDestroy() }
            holder.mapReady = false
            holder.styleLoaded = false
            holder.map = null
            holder.style = null
        }
    }

    // Push route geometry into the style whenever routes change (or after the style loads).
    LaunchedEffect(geometry, holder.styleLoaded) {
        val style = holder.style
        if (holder.styleLoaded && style != null) {
            applyGeometry(style, geometry)
        }
    }

    // Fit the camera around a freshly calculated / selected route while editing.
    LaunchedEffect(fitKey, holder.styleLoaded) {
        val map = holder.map ?: return@LaunchedEffect
        if (!holder.styleLoaded || fitKey == null || fitPoints.size < 2) return@LaunchedEffect
        val boundsBuilder = LatLngBounds.Builder()
        fitPoints.forEach { p -> boundsBuilder.include(MlLatLng(p.lat, p.lng)) }
        val bounds = runCatching { boundsBuilder.build() }.getOrNull() ?: return@LaunchedEffect
        val left = with(density) { 56.dp.roundToPx() }
        val right = with(density) { 56.dp.roundToPx() }
        val top = with(density) { 170.dp.roundToPx() }
        val bottomDp = (configuration.screenHeightDp * 0.58f + 28f).coerceIn(240f, configuration.screenHeightDp - 180f)
        val bottom = with(density) { bottomDp.dp.roundToPx() }
        val update = runCatching {
            CameraUpdateFactory.newLatLngBounds(bounds, left, top, right, bottom)
        }.getOrNull() ?: return@LaunchedEffect
        runCatching { map.easeCamera(update, 700) }
    }

    // Follow the active fix every tick while "follow" mode is on.
    LaunchedEffect(followKey, followFix?.lat, followFix?.lng, followEnabled, holder.mapReady) {
        val map = holder.map ?: return@LaunchedEffect
        if (!holder.mapReady || !followEnabled || followFix == null) return@LaunchedEffect
        val target = MlLatLng(followFix.lat, followFix.lng)
        if (followKey == null || followKey != holder.lastFollowKey) {
            holder.lastFollowKey = followKey
            runCatching {
                map.easeCamera(CameraUpdateFactory.newLatLngZoom(target, FOLLOW_ZOOM), 650)
            }
        } else {
            runCatching {
                map.easeCamera(CameraUpdateFactory.newLatLng(target), 950)
            }
        }
    }

    Box(modifier = modifier.clipToBounds()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )
        if (holder.mapReady) {
            MarkerOverlay(holder = holder, markers = markers, onMarkerDragEnd = onMarkerDragEnd)
        }
        if (!holder.styleLoaded) {
            MapLoadingBadge(modifier = Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun MapLoadingBadge(modifier: Modifier = Modifier) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(7000)
        slow = true
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shadowElevation = 4.dp,
    ) {
        Text(
            text = if (slow) "Peta belum termuat. Periksa koneksi internet." else "Memuat peta…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun MarkerOverlay(
    holder: MapHolder,
    markers: List<MapMarker>,
    onMarkerDragEnd: (MapMarker, Double, Double) -> Unit,
) {
    val map = holder.map ?: return
    val tick = holder.cameraTick
    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        markers.forEach { marker ->
            val point = remember(tick, marker.lat, marker.lng, marker.key) {
                runCatching {
                    map.projection.toScreenLocation(MlLatLng(marker.lat, marker.lng))
                }.getOrNull()
            }
            if (point != null) {
                key(marker.key) {
                    MarkerNode(
                        holder = holder,
                        marker = marker,
                        baseX = point.x,
                        baseY = point.y,
                        onMarkerDragEnd = onMarkerDragEnd,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkerNode(
    holder: MapHolder,
    marker: MapMarker,
    baseX: Float,
    baseY: Float,
    onMarkerDragEnd: (MapMarker, Double, Double) -> Unit,
) {
    var drag by remember(marker.key) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var dragging by remember(marker.key) { mutableStateOf(false) }
    val currentOnDragEnd by rememberUpdatedState(onMarkerDragEnd)
    val currentBaseX by rememberUpdatedState(baseX)
    val currentBaseY by rememberUpdatedState(baseY)
    val anchorY = if (marker.kind == MarkerKind.NORMAL_PIN) 1f else 0.5f

    val dragModifier = if (marker.draggable) {
        Modifier.pointerInput(marker.key, marker.target) {
            detectDragGestures(
                onDragStart = {
                    drag = androidx.compose.ui.geometry.Offset.Zero
                    dragging = true
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    drag += dragAmount
                },
                onDragEnd = {
                    val dx = drag.x
                    val dy = drag.y
                    drag = androidx.compose.ui.geometry.Offset.Zero
                    dragging = false
                    val map = holder.map
                    if (map != null) {
                        val screen = PointF(currentBaseX + dx, currentBaseY + dy)
                        val ll = runCatching { map.projection.fromScreenLocation(screen) }.getOrNull()
                        if (ll != null) {
                            currentOnDragEnd(marker, ll.latitude, ll.longitude)
                        }
                    }
                },
                onDragCancel = {
                    drag = androidx.compose.ui.geometry.Offset.Zero
                    dragging = false
                },
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .graphicsLayer {
                translationX = baseX - size.width / 2f + drag.x
                translationY = baseY - size.height * anchorY + drag.y
                val scale = if (dragging) 1.16f else 1f
                scaleX = scale
                scaleY = scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, anchorY)
            }
            .then(dragModifier),
    ) {
        MarkerVisual(marker)
    }
}

@Composable
private fun MarkerVisual(marker: MapMarker) {
    when (marker.kind) {
        MarkerKind.ORIGIN -> RoundLetterBadge(text = "A", color = Brand.Teal, size = 36.dp, fontSize = 15.sp)
        MarkerKind.DESTINATION -> RoundLetterBadge(text = "B", color = Brand.Coral, size = 36.dp, fontSize = 15.sp)
        MarkerKind.WAYPOINT -> WaypointBadge(text = marker.label.ifBlank { "W" })
        MarkerKind.NORMAL_PIN -> NormalPin()
        MarkerKind.ACTIVE -> ActivePositionMarker()
    }
}

@Composable
private fun RoundLetterBadge(text: String, color: Color, size: Dp, fontSize: androidx.compose.ui.unit.TextUnit) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(5.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(color)
            .border(2.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            lineHeight = fontSize,
        )
    }
}

@Composable
private fun WaypointBadge(text: String) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .width(40.dp)
            .shadow(4.dp, RoundedCornerShape(50), clip = false)
            .clip(RoundedCornerShape(50))
            .background(Brand.Amber)
            .border(2.dp, Color.White, RoundedCornerShape(50)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp,
            lineHeight = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun NormalPin() {
    Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = Icons.Filled.LocationOn,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(54.dp),
        )
        Icon(
            imageVector = Icons.Filled.LocationOn,
            contentDescription = null,
            tint = Brand.BlueBright,
            modifier = Modifier.size(44.dp),
        )
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(11.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
private fun ActivePositionMarker() {
    val transition = rememberInfiniteTransition(label = "active-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )
    Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .graphicsLayer {
                    val scale = 0.45f + 0.55f * pulse
                    scaleX = scale
                    scaleY = scale
                    alpha = (1f - pulse) * 0.45f
                }
                .clip(CircleShape)
                .background(Brand.BlueBright),
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .shadow(5.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(Brand.BlueBright)
                .border(3.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

// ---- MapLibre style helpers -------------------------------------------------------------

private fun ensureRouteLayers(style: Style) {
    if (style.getSource(SOURCE_ALTERNATIVES) == null) {
        style.addSource(
            GeoJsonSource(SOURCE_ALTERNATIVES, FeatureCollection.fromFeatures(emptyList<Feature>())),
        )
    }
    if (style.getSource(SOURCE_SELECTED) == null) {
        style.addSource(
            GeoJsonSource(SOURCE_SELECTED, FeatureCollection.fromFeatures(emptyList<Feature>())),
        )
    }
    if (style.getLayer(LAYER_ALTERNATIVES) == null) {
        style.addLayer(
            LineLayer(LAYER_ALTERNATIVES, SOURCE_ALTERNATIVES).withProperties(
                PropertyFactory.lineColor(Brand.MapAlternativeLine),
                PropertyFactory.lineWidth(4.5f),
                PropertyFactory.lineOpacity(0.55f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer(LAYER_SELECTED_CASING) == null) {
        style.addLayer(
            LineLayer(LAYER_SELECTED_CASING, SOURCE_SELECTED).withProperties(
                PropertyFactory.lineColor(Brand.MapSelectedCasing),
                PropertyFactory.lineWidth(10f),
                PropertyFactory.lineOpacity(0.9f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer(LAYER_SELECTED) == null) {
        style.addLayer(
            LineLayer(LAYER_SELECTED, SOURCE_SELECTED).withProperties(
                PropertyFactory.lineColor(Brand.MapSelectedLine),
                PropertyFactory.lineWidth(6f),
                PropertyFactory.lineOpacity(1f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
}

private fun applyGeometry(style: Style, geometry: MapRouteGeometry) {
    fun toFeature(polyline: MapPolyline): Feature? {
        if (polyline.points.size < 2) return null
        val points = polyline.points.map { GeoPoint.fromLngLat(it.lng, it.lat) }
        return Feature.fromGeometry(LineString.fromLngLats(points))
    }
    val altFeatures = geometry.alternatives.mapNotNull(::toFeature)
    val selectedFeatures = listOfNotNull(geometry.selected?.let(::toFeature))
    runCatching {
        style.getSourceAs<GeoJsonSource>(SOURCE_ALTERNATIVES)
            ?.setGeoJson(FeatureCollection.fromFeatures(altFeatures))
        style.getSourceAs<GeoJsonSource>(SOURCE_SELECTED)
            ?.setGeoJson(FeatureCollection.fromFeatures(selectedFeatures))
    }
}
