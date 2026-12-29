package com.lokagps.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lokagps.app.core.model.RouteAlternative
import com.lokagps.app.core.model.RouteEndpoint
import com.lokagps.app.core.model.RouteWaypoint
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.util.Fmt
import com.lokagps.app.ui.viewmodel.RouteUiState
import kotlin.math.roundToInt

@Composable
fun RouteBuilderContent(
    state: RouteUiState,
    onOpenSearchOrigin: () -> Unit,
    onPickOrigin: () -> Unit,
    onClearOrigin: () -> Unit,
    onOpenSearchDestination: () -> Unit,
    onPickDestination: () -> Unit,
    onClearDestination: () -> Unit,
    onSwapStops: () -> Unit,
    onMoveWaypointPick: (String) -> Unit,
    onRemoveWaypoint: (String) -> Unit,
    onMoveWaypointUp: (String) -> Unit,
    onMoveWaypointDown: (String) -> Unit,
    onAddWaypoint: () -> Unit,
    onSelectProfile: (TravelProfile) -> Unit,
    onSelectAlternative: (String) -> Unit,
    onRetryRoute: () -> Unit,
    onTripMode: (TripMode) -> Unit,
    onRoundCountText: (String) -> Unit,
    onSpeedChange: (Double) -> Unit,
    onEnhanceRealism: (Boolean) -> Unit,
    onHoldAtEnd: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val draft = state.draft
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Stops (A, waypoints W1..Wn, B)
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Rute Perjalanan",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                OutlinedActionButton(
                    text = "Tukar",
                    icon = Icons.Filled.SwapVert,
                    onClick = onSwapStops,
                    enabled = draft.origin != null || draft.destination != null,
                )
            }
            Spacer(Modifier.height(8.dp))
            EndpointRow(
                badge = "A",
                badgeColor = Brand.Teal,
                endpoint = draft.origin,
                placeholder = "Pilih titik awal",
                onSearch = onOpenSearchOrigin,
                onPick = onPickOrigin,
                onClear = if (draft.origin != null) onClearOrigin else null,
            )
            draft.waypoints.forEachIndexed { index, wp ->
                Spacer(Modifier.height(6.dp))
                WaypointRow(
                    number = index + 1,
                    total = draft.waypoints.size,
                    waypoint = wp,
                    onMoveUp = { onMoveWaypointUp(wp.id) },
                    onMoveDown = { onMoveWaypointDown(wp.id) },
                    onPick = { onMoveWaypointPick(wp.id) },
                    onRemove = { onRemoveWaypoint(wp.id) },
                )
            }
            Spacer(Modifier.height(6.dp))
            EndpointRow(
                badge = "B",
                badgeColor = Brand.Coral,
                endpoint = draft.destination,
                placeholder = "Pilih titik tujuan",
                onSearch = onOpenSearchDestination,
                onPick = onPickDestination,
                onClear = if (draft.destination != null) onClearDestination else null,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedActionButton(
                text = "Tambah waypoint",
                icon = Icons.Filled.Add,
                onClick = onAddWaypoint,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // 2. Travel profile
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Profil perjalanan",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TravelProfile.entries.forEachIndexed { index, profile ->
                    SegmentedButton(
                        selected = draft.travelProfile == profile,
                        onClick = { onSelectProfile(profile) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = TravelProfile.entries.size),
                        icon = {
                            Icon(
                                imageVector = if (profile == TravelProfile.WALKING) Icons.AutoMirrored.Filled.DirectionsWalk else Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text(profile.label) },
                    )
                }
            }
        }

        // 3. Route alternatives / loading / error / hints
        AlternativesSection(
            state = state,
            onSelectAlternative = onSelectAlternative,
            onRetry = onRetryRoute,
        )

        // 4. Trip settings card (exact order: trip mode + times, speed, enhance realism, hold at end)
        TripSettingsCard(
            state = state,
            onTripMode = onTripMode,
            onRoundCountText = onRoundCountText,
            onSpeedChange = onSpeedChange,
            onEnhanceRealism = onEnhanceRealism,
            onHoldAtEnd = onHoldAtEnd,
        )
    }
}

@Composable
private fun EndpointRow(
    badge: String,
    badgeColor: Color,
    endpoint: RouteEndpoint?,
    placeholder: String,
    onSearch: () -> Unit,
    onPick: () -> Unit,
    onClear: (() -> Unit)?,
) {
    Surface(
        onClick = onSearch,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (endpoint != null) {
                    Text(
                        text = endpoint.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (endpoint.address.isNotBlank()) {
                        Text(
                            text = endpoint.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onSearch, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Cari $placeholder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onPick, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.MyLocation,
                    contentDescription = "Pilih $placeholder di peta",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp),
                )
            }
            if (onClear != null) {
                IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus $placeholder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WaypointRow(
    number: Int,
    total: Int,
    waypoint: RouteWaypoint,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .height(22.dp)
                    .width(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brand.Amber.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "W$number",
                    color = Brand.AmberDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = waypoint.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (waypoint.address.isNotBlank()) {
                    Text(
                        text = waypoint.address,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onMoveUp, enabled = number > 1, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = "Naikkan waypoint W$number",
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onMoveDown, enabled = number < total, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Turunkan waypoint W$number",
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onPick, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Filled.MyLocation,
                    contentDescription = "Pindah waypoint W$number",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Hapus waypoint W$number",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun AlternativesSection(
    state: RouteUiState,
    onSelectAlternative: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val draft = state.draft
    val origin = draft.origin
    val destination = draft.destination
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Pilihan Rute",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            if (!state.isLoading && state.error == null && draft.alternatives.isNotEmpty()) {
                PillBadge("${draft.alternatives.size} rute")
            }
        }
        when {
            origin == null || destination == null -> {
                val hint = when {
                    origin == null && destination == null -> "Pilih titik A dan B untuk menghitung rute."
                    origin == null -> "Pilih titik A (awal) untuk menghitung rute."
                    else -> "Pilih titik B (tujuan) untuk menghitung rute."
                }
                ClickableHintRow(text = hint)
            }
            state.isLoading -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                ) {
                    InlineLoadingRow(
                        text = "Menghitung rute terbaik…",
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
            state.error != null -> {
                ErrorRetryCard(message = state.error, onRetry = onRetry)
            }
            draft.alternatives.isEmpty() -> {
                ClickableHintRow(
                    text = "Belum ada rute yang dipilih. Ketuk untuk menghitung ulang.",
                    onClick = onRetry,
                )
            }
            else -> {
                draft.alternatives.forEachIndexed { index, alternative ->
                    AlternativeCard(
                        alternative = alternative,
                        index = index,
                        selected = alternative.id == draft.selectedAlternativeId,
                        onClick = { onSelectAlternative(alternative.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AlternativeCard(
    alternative: RouteAlternative,
    index: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(2.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alternative.label.ifBlank { if (index == 0) "Rute utama" else "Alternatif ${index + 1}" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Straighten,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = Fmt.distanceKmOneDecimal(alternative.distanceMeters),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = Fmt.duration(alternative.durationSeconds),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                PillBadge(
                    text = "Dipilih",
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun TripSettingsCard(
    state: RouteUiState,
    onTripMode: (TripMode) -> Unit,
    onRoundCountText: (String) -> Unit,
    onSpeedChange: (Double) -> Unit,
    onEnhanceRealism: (Boolean) -> Unit,
    onHoldAtEnd: (Boolean) -> Unit,
) {
    val draft = state.draft
    val roundtrip = draft.tripMode == TripMode.ROUNDTRIP
    val showRoundError = roundtrip && !state.roundCountValid
    val effectiveSpeed = state.effectiveSpeed.roundToInt()
    SectionCard {
        Text(
            text = "Pengaturan Perjalanan",
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(10.dp))

        // 1. Roundtrip Mode dropdown + Times input on its right (always visible; Times disabled on One Trip)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            TripModeDropdown(
                mode = draft.tripMode,
                onSelect = onTripMode,
                modifier = Modifier.weight(1.08f),
            )
            OutlinedTextField(
                value = state.roundCountText,
                onValueChange = onRoundCountText,
                enabled = roundtrip,
                singleLine = true,
                label = { Text("Times") },
                isError = showRoundError,
                supportingText = {
                    Text(
                        text = when {
                            showRoundError -> "Masukkan 1–99"
                            roundtrip -> "1–99 putaran"
                            else -> " "
                        },
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(0.92f),
            )
        }

        Spacer(Modifier.height(4.dp))

        // 2. Speed slider 0..150 km/h
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Kecepatan",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$effectiveSpeed km/jam",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = effectiveSpeed.toFloat().coerceIn(0f, 150f),
            onValueChange = { onSpeedChange(it.toDouble()) },
            valueRange = 0f..150f,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "0 = diam, sesi tetap aktif",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Spacer(Modifier.height(12.dp))

        // 3. Enhance Realism
        SettingSwitchRow(
            title = "Enhance Realism",
            helper = "Kecepatan naik-turun agresif ±25–30% di sekitar target saat berjalan.",
            checked = draft.enhanceRealism,
            onCheckedChange = onEnhanceRealism,
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Spacer(Modifier.height(12.dp))

        // 4. Hold At End
        SettingSwitchRow(
            title = "Hold At End",
            helper = "Setelah semua trip selesai, tahan posisi di titik akhir & mock tetap aktif sampai Stop.",
            checked = draft.holdAtEnd,
            onCheckedChange = onHoldAtEnd,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripModeDropdown(
    mode: TripMode,
    onSelect: (TripMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = mode.label,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Roundtrip Mode", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            TripMode.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}
