package com.lokagps.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.RouteLeg
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.core.model.TripMode
import com.lokagps.app.ui.ipc.MockConnectionStatus
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.util.Fmt
import com.lokagps.app.ui.viewmodel.isRecoveryBannerVisible
import kotlin.math.roundToInt

@Composable
fun statusAccent(status: SimulationStatus): Color {
    val dark = isSystemInDarkTheme()
    return when (status) {
        SimulationStatus.RUNNING -> if (dark) Brand.GreenLight else Brand.Green
        SimulationStatus.PAUSED -> if (dark) Color(0xFFFBBF24) else Brand.AmberDark
        SimulationStatus.RECOVERING -> if (dark) Color(0xFFFDBA74) else Color(0xFFC2410C)
        SimulationStatus.HOLDING -> if (dark) Color(0xFFC4B5FD) else Color(0xFF5B3FD6)
        SimulationStatus.COMPLETED -> if (dark) Brand.TealLight else Brand.Teal
        SimulationStatus.ERROR -> MaterialTheme.colorScheme.error
        SimulationStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun statusLabel(status: SimulationStatus): String = when (status) {
    SimulationStatus.RUNNING -> "Berjalan"
    SimulationStatus.PAUSED -> "Dijeda"
    SimulationStatus.RECOVERING -> "Memulihkan"
    SimulationStatus.HOLDING -> "Menahan Posisi"
    SimulationStatus.COMPLETED -> "Selesai"
    SimulationStatus.ERROR -> "Gangguan"
    SimulationStatus.IDLE -> "Siap"
}

@Composable
fun StatusBadge(status: SimulationStatus, modifier: Modifier = Modifier) {
    val accent = statusAccent(status)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.16f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = statusLabel(status),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
    }
}

@Composable
fun RecoveryBanner(state: MockState, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val amber = if (dark) Color(0xFFFBBF24) else Brand.AmberDark
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Brand.Amber.copy(alpha = if (dark) 0.18f else 0.14f),
        border = BorderStroke(1.dp, Brand.Amber.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = amber,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Engine dipulihkan — lokasi terakhir ditahan",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = amber,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = state.engine.message?.takeIf { it.isNotBlank() }
                        ?: "Engine sedang dipulihkan — lokasi terakhir tetap ditahan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.recoveryCount > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Pemulihan ke-${state.recoveryCount}" +
                            if (state.holdingFallback) " • Menahan fix terakhir" else "",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = amber,
                    )
                }
            }
        }
    }
}

@Composable
private fun DisconnectedBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = null,
                tint = Brand.Amber,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Menghubungkan ulang ke layanan mock…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HudButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color = MaterialTheme.colorScheme.primary,
    content: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container.copy(alpha = 0.35f),
            disabledContentColor = content.copy(alpha = 0.7f),
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun StopButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
    ) {
        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Stop", style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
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
            Spacer(Modifier.height(2.dp))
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
fun ActiveHudContent(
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
    val status = state.status
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusBadge(status)
            PillBadge(
                text = if (session.mode == SessionMode.NORMAL) {
                    "Mode Normal"
                } else {
                    "Mode Rute • ${session.travelProfile.label}"
                },
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (status == SimulationStatus.COMPLETED) "Mock dilepas" else "Sesi aktif",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (isRecoveryBannerVisible(state)) {
            RecoveryBanner(state)
        }
        if (connection == MockConnectionStatus.DISCONNECTED) {
            DisconnectedBanner()
        }

        when (session.mode) {
            SessionMode.NORMAL -> NormalHud(
                state = state,
                session = session,
                onPause = onPause,
                onResume = onResume,
                onStop = onStop,
                onMoveNormal = onMoveNormal,
            )
            SessionMode.ROUTE -> RouteHud(
                state = state,
                session = session,
                onPause = onPause,
                onResume = onResume,
                onStop = onStop,
                onSpeedChange = onSpeedChange,
                onEnhanceRealismChange = onEnhanceRealismChange,
                onHoldAtEndChange = onHoldAtEndChange,
            )
        }
    }
}

// ---- Normal HUD -------------------------------------------------------------------------

@Composable
private fun NormalHud(
    state: MockState,
    session: SessionConfig,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onMoveNormal: () -> Unit,
) {
    val status = state.status
    val label = session.normalLabel?.takeIf { it.isNotBlank() } ?: "Lokasi"
    val point = session.normalPoint
    val coords = point?.let { Fmt.coords(it.lat, it.lng) }
        ?: state.engine.fix?.let { Fmt.coords(it.lat, it.lng) }
        ?: "—"

    when (status) {
        SimulationStatus.HOLDING -> {
            SectionCard {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(statusAccent(status).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = statusAccent(status), modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Selesai — menahan posisi di $label",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = coords,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Mock location tetap aktif di titik ini. Tekan Stop untuk melepas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            StopButton(onClick = onStop, modifier = Modifier.fillMaxWidth())
        }
        SimulationStatus.COMPLETED -> {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = statusAccent(status), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Mocking selesai", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Sesi mode Normal telah berakhir di $label.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = coords,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HudButton(
                text = "Tutup",
                icon = Icons.Filled.CheckCircle,
                onClick = onStop,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SimulationStatus.ERROR -> {
            SessionErrorCard(state)
            HudButton(
                text = "Tutup",
                icon = Icons.Filled.Stop,
                onClick = onStop,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SimulationStatus.RECOVERING -> {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Lokasi terkunci", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = coords,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            StopButton(onClick = onStop, modifier = Modifier.fillMaxWidth())
        }
        else -> {
            // RUNNING or PAUSED
            val paused = status == SimulationStatus.PAUSED
            SectionCard {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (paused) "Lokasi terkunci (dijeda)" else "Lokasi terkunci",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                        ) {
                            Text(
                                text = coords,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (paused) {
                                "Dijeda — lokasi tetap di titik ini sampai dilanjutkan."
                            } else {
                                "Mocking aktif • akurasi ±${session.accuracyMeters.roundToInt()} m"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (paused) {
                HudButton(
                    text = "Lanjutkan",
                    icon = Icons.Filled.PlayArrow,
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                HudButton(
                    text = "Jeda",
                    icon = Icons.Filled.Pause,
                    onClick = onPause,
                    modifier = Modifier.fillMaxWidth(),
                    container = MaterialTheme.colorScheme.secondary,
                    content = MaterialTheme.colorScheme.onSecondary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HudButton(
                    text = "Pindah Titik",
                    icon = Icons.Filled.MyLocation,
                    onClick = onMoveNormal,
                    modifier = Modifier.weight(1f),
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                StopButton(onClick = onStop, modifier = Modifier.weight(1f))
            }
        }
    }
}

// ---- Route HUD --------------------------------------------------------------------------

@Composable
private fun RouteHud(
    state: MockState,
    session: SessionConfig,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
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

    val roundInfo = if (tripMode == TripMode.ROUNDTRIP) {
        when (leg) {
            RouteLeg.RETURN -> "Putaran $currentRound/$roundCount • Kembali ke A"
            RouteLeg.OUTBOUND -> "Putaran $currentRound/$roundCount • Menuju B"
            RouteLeg.NONE -> "Putaran $currentRound/$roundCount"
        }
    } else {
        "One Trip • Menuju B"
    }

    val holdAtOrigin = leg == RouteLeg.RETURN
    val holdName = if (holdAtOrigin) {
        session.originName?.takeIf { it.isNotBlank() } ?: "Titik A"
    } else {
        session.destinationName?.takeIf { it.isNotBlank() } ?: "Titik B"
    }

    when (status) {
        SimulationStatus.HOLDING -> {
            SectionCard {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(statusAccent(status).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = statusAccent(status), modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Selesai — menahan posisi di $holdName",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = roundInfo,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Kecepatan 0 km/jam • Mock location tetap aktif. Tekan Stop untuk melepas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            StopButton(onClick = onStop, modifier = Modifier.fillMaxWidth())
        }
        SimulationStatus.COMPLETED -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = statusAccent(status), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Perjalanan selesai", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = roundInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Total jarak", Fmt.distance(totalMeters), Modifier.weight(1f))
                        MetricTile(
                            "Putaran",
                            if (session.tripMode == TripMode.ROUNDTRIP) "$roundCount×" else "One Trip",
                            Modifier.weight(1f),
                        )
                        MetricTile("Target", "${targetSpeed.roundToInt()} km/jam", Modifier.weight(1f))
                    }
                }
                HudButton(
                    text = "Tutup",
                    icon = Icons.Filled.CheckCircle,
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        SimulationStatus.ERROR -> {
            SessionErrorCard(state)
            HudButton(
                text = "Tutup",
                icon = Icons.Filled.Stop,
                onClick = onStop,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SimulationStatus.RECOVERING -> {
            SectionCard {
                Text(
                    text = if (status == SimulationStatus.PAUSED) "Dijeda" else "Memulihkan engine…",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = roundInfo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Sisa ${Fmt.distance(remainingMeters)} • ETA ${Fmt.eta(remainingMeters, targetSpeed)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StopButton(onClick = onStop, modifier = Modifier.fillMaxWidth())
        }
        else -> {
            // RUNNING / PAUSED
            val paused = status == SimulationStatus.PAUSED

            // Hero speed card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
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
                                        style = MaterialTheme.typography.displaySmall,
                                        color = statusAccent(SimulationStatus.PAUSED),
                                    )
                                } else {
                                    Text(
                                        text = Fmt.speed(actualSpeed),
                                        style = MaterialTheme.typography.displaySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "km/jam",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                }
                            }
                        }
                        if (enhanceOn) {
                            PillBadge(
                                text = "target ${targetSpeed.roundToInt()}",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = roundInfo,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Remaining distance / ETA / progress
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Sisa jarak", Fmt.distance(remainingMeters), Modifier.weight(1f))
                    MetricTile("ETA", Fmt.eta(remainingMeters, targetSpeed), Modifier.weight(1f))
                    MetricTile("Progres", "${(progress * 100).roundToInt()}%", Modifier.weight(1f))
                }
                LinearProgressIndicator(
                    progress = { progress.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                )
            }

            // Live controls
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Kecepatan target",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    LiveSpeedSlider(
                        targetSpeed = targetSpeed,
                        enabled = !paused,
                        onSpeedChange = onSpeedChange,
                    )
                }
                Text(
                    text = if (paused) {
                        "Dijeda — lanjutkan sesi untuk mengubah kecepatan."
                    } else {
                        "0 = diam, sesi tetap aktif"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Spacer(Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Enhance Realism",
                    helper = "Kecepatan naik-turun agresif ±25–30% di sekitar target.",
                    checked = enhanceOn,
                    onCheckedChange = onEnhanceRealismChange,
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                Spacer(Modifier.height(12.dp))
                SettingSwitchRow(
                    title = "Hold At End",
                    helper = "Tahan posisi di titik akhir setelah semua trip selesai.",
                    checked = holdOn,
                    onCheckedChange = onHoldAtEndChange,
                )
            }

            // Primary controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (paused) {
                    HudButton(
                        text = "Lanjutkan",
                        icon = Icons.Filled.PlayArrow,
                        onClick = onResume,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    HudButton(
                        text = "Jeda",
                        icon = Icons.Filled.Pause,
                        onClick = onPause,
                        modifier = Modifier.weight(1f),
                        container = MaterialTheme.colorScheme.secondary,
                        content = MaterialTheme.colorScheme.onSecondary,
                    )
                }
                StopButton(onClick = onStop, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LiveSpeedSlider(
    targetSpeed: Double,
    enabled: Boolean,
    onSpeedChange: (Double) -> Unit,
) {
    var sliderValue by remember { mutableFloatStateOf(targetSpeed.toFloat().coerceIn(0f, 150f)) }
    var dragging by remember { mutableStateOf(false) }

    // Only re-sync from engine state when the engine's target speed actually changes
    // and the user is not dragging, so 1 Hz updates never fight the thumb.
    LaunchedEffect(targetSpeed) {
        if (!dragging) {
            sliderValue = targetSpeed.toFloat().coerceIn(0f, 150f)
        }
    }

    Column(modifier = Modifier.width(190.dp)) {
        Text(
            text = "${sliderValue.roundToInt()} km/jam",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        )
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
}

@Composable
private fun SessionErrorCard(state: MockState) {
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
