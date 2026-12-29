package com.lokagps.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lokagps.app.core.model.SavedLocation
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.util.Fmt
import com.lokagps.app.ui.viewmodel.DialogState
import com.lokagps.app.ui.viewmodel.FavKind
import com.lokagps.app.ui.viewmodel.LokaGpsViewModel
import com.lokagps.app.ui.viewmodel.MoveConfirmDialogState
import com.lokagps.app.ui.viewmodel.ReliabilityStatus
import com.lokagps.app.ui.viewmodel.RenameDialogState
import com.lokagps.app.ui.viewmodel.SaveLocationDialogState
import com.lokagps.app.ui.viewmodel.SaveRouteDialogState
import com.lokagps.app.ui.viewmodel.DeleteDialogState

/** Renders the single highest-priority dialog from the VM's dialog state. */
@Composable
fun LokaGpsDialogs(vm: LokaGpsViewModel) {
    val dialogs by vm.dialogs.collectAsStateWithLifecycle()
    val reliability by vm.reliability.collectAsStateWithLifecycle()
    val favoriteLocations by vm.favoriteLocations.collectAsStateWithLifecycle()
    LokaGpsDialogsContent(
        dialogs = dialogs,
        reliability = reliability,
        favoriteLocations = favoriteLocations,
        onSaveLocationName = vm::updateSaveLocationName,
        onConfirmSaveLocation = vm::confirmSaveLocation,
        onDismissSaveLocation = vm::dismissSaveLocation,
        onSaveRouteName = vm::updateSaveRouteName,
        onSaveRouteAsNew = vm::setSaveRouteAsNew,
        onConfirmSaveRoute = vm::confirmSaveRoute,
        onDismissSaveRoute = vm::dismissSaveRoute,
        onRenameName = vm::updateRenameName,
        onConfirmRename = vm::confirmRename,
        onDismissRename = vm::dismissRename,
        onConfirmDelete = vm::confirmDelete,
        onDismissDelete = vm::dismissDelete,
        onConfirmMove = vm::confirmMoveNormal,
        onDismissMove = vm::dismissMoveConfirm,
        onChooseWaypointSearch = vm::chooseAddWaypointSearch,
        onChooseWaypointPick = vm::chooseAddWaypointPick,
        onChooseWaypointFavorite = vm::chooseAddWaypointFavorite,
        onDismissWaypointChoice = vm::dismissAddWaypointChoice,
        onChooseFavoriteLocation = vm::chooseFavoriteWaypoint,
        onDismissFavoritePick = vm::dismissFavoriteWaypointPick,
        onGuardOpenProtection = vm::openProtectionFromGuard,
        onGuardForceStart = vm::forceStartPending,
        onGuardDismiss = vm::cancelPendingStart,
    )
}

@Composable
fun LokaGpsDialogsContent(
    dialogs: DialogState,
    reliability: ReliabilityStatus,
    favoriteLocations: List<SavedLocation>,
    onSaveLocationName: (String) -> Unit,
    onConfirmSaveLocation: () -> Unit,
    onDismissSaveLocation: () -> Unit,
    onSaveRouteName: (String) -> Unit,
    onSaveRouteAsNew: (Boolean) -> Unit,
    onConfirmSaveRoute: () -> Unit,
    onDismissSaveRoute: () -> Unit,
    onRenameName: (String) -> Unit,
    onConfirmRename: () -> Unit,
    onDismissRename: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmMove: () -> Unit,
    onDismissMove: () -> Unit,
    onChooseWaypointSearch: () -> Unit,
    onChooseWaypointPick: () -> Unit,
    onChooseWaypointFavorite: () -> Unit,
    onDismissWaypointChoice: () -> Unit,
    onChooseFavoriteLocation: (SavedLocation) -> Unit,
    onDismissFavoritePick: () -> Unit,
    onGuardOpenProtection: () -> Unit,
    onGuardForceStart: () -> Unit,
    onGuardDismiss: () -> Unit,
) {
    when {
        dialogs.guard -> StartGuardDialog(
            status = reliability,
            onOpenProtection = onGuardOpenProtection,
            onForceStart = onGuardForceStart,
            onDismiss = onGuardDismiss,
        )
        dialogs.saveLocation != null -> SaveLocationDialog(
            state = dialogs.saveLocation,
            onNameChange = onSaveLocationName,
            onConfirm = onConfirmSaveLocation,
            onDismiss = onDismissSaveLocation,
        )
        dialogs.saveRoute != null -> SaveRouteDialog(
            state = dialogs.saveRoute,
            onNameChange = onSaveRouteName,
            onSaveAsNewChange = onSaveRouteAsNew,
            onConfirm = onConfirmSaveRoute,
            onDismiss = onDismissSaveRoute,
        )
        dialogs.rename != null -> RenameDialog(
            state = dialogs.rename,
            onNameChange = onRenameName,
            onConfirm = onConfirmRename,
            onDismiss = onDismissRename,
        )
        dialogs.delete != null -> DeleteDialog(
            state = dialogs.delete,
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete,
        )
        dialogs.moveConfirm != null -> MoveConfirmDialog(
            state = dialogs.moveConfirm,
            onConfirm = onConfirmMove,
            onDismiss = onDismissMove,
        )
        dialogs.addWaypointChoice -> AddWaypointChoiceDialog(
            onSearch = onChooseWaypointSearch,
            onPick = onChooseWaypointPick,
            onFavorite = onChooseWaypointFavorite,
            onDismiss = onDismissWaypointChoice,
        )
        dialogs.favoriteWaypointPick -> FavoriteWaypointPickDialog(
            locations = favoriteLocations,
            onSelect = onChooseFavoriteLocation,
            onDismiss = onDismissFavoritePick,
        )
    }
}

// ---- Save location -----------------------------------------------------------------------

@Composable
fun SaveLocationDialog(
    state: SaveLocationDialogState,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { DialogIcon(Icons.Filled.BookmarkAdd) },
        title = { Text("Simpan Lokasi", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Lokasi ini akan disimpan ke My Favorites.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text("Nama lokasi") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = state.place.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (state.place.address.isNotBlank()) {
                            Text(
                                text = state.place.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = Fmt.coords(state.place.lat, state.place.lng),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = state.name.trim().isNotEmpty()) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

// ---- Save route --------------------------------------------------------------------------

@Composable
fun SaveRouteDialog(
    state: SaveRouteDialogState,
    onNameChange: (String) -> Unit,
    onSaveAsNewChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { DialogIcon(Icons.Filled.Route) },
        title = {
            Text(
                text = if (state.isExisting && !state.saveAsNew) "Simpan Perubahan Rute" else "Simpan Rute",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (state.isExisting) {
                        "Rute ini sudah ada di My Favorites. Perbarui atau simpan sebagai rute baru."
                    } else {
                        "Rute akan disimpan ke My Favorites beserta profil dan pengaturan perjalanan."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text("Nama rute") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.isExisting) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Simpan sebagai rute baru",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "Rute lama tetap tersimpan tanpa perubahan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.saveAsNew,
                                onCheckedChange = onSaveAsNewChange,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = state.name.trim().isNotEmpty()) {
                Text(
                    text = if (state.isExisting && !state.saveAsNew) "Simpan Perubahan" else "Simpan",
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

// ---- Rename ------------------------------------------------------------------------------

@Composable
fun RenameDialog(
    state: RenameDialogState,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isLocation = state.kind == FavKind.LOCATION
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { DialogIcon(Icons.Filled.Edit) },
        title = { Text("Ubah Nama ${if (isLocation) "Lokasi" else "Rute"}", style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = state.name,
                onValueChange = onNameChange,
                label = { Text(if (isLocation) "Nama lokasi" else "Nama rute") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = state.name.trim().isNotEmpty()) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

// ---- Delete ------------------------------------------------------------------------------

@Composable
fun DeleteDialog(
    state: DeleteDialogState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isLocation = state.kind == FavKind.LOCATION
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            DialogIcon(Icons.Filled.DeleteOutline, tint = MaterialTheme.colorScheme.error)
        },
        title = {
            Text(
                text = "Hapus ${if (isLocation) "Lokasi" else "Rute"}?",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = "“${state.name}” akan dihapus permanen dari My Favorites. Tindakan ini tidak dapat dibatalkan.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text("Hapus", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

// ---- Move active normal point --------------------------------------------------------------

@Composable
fun MoveConfirmDialog(
    state: MoveConfirmDialogState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { DialogIcon(Icons.Filled.MyLocation) },
        title = { Text("Pindah Titik", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pindahkan lokasi aktif ke titik berikut?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = state.place.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (state.place.address.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = state.place.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = Fmt.coords(state.place.lat, state.place.lng),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = "Perubahan langsung diterapkan tanpa menghentikan sesi. Mock location tetap aktif.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Pindahkan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

// ---- Add waypoint choice -------------------------------------------------------------------

@Composable
fun AddWaypointChoiceDialog(
    onSearch: () -> Unit,
    onPick: () -> Unit,
    onFavorite: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 20.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Tambah Titik",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Pilih cara menambahkan waypoint ke rute",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                WaypointChoiceRow(
                    icon = Icons.Filled.Search,
                    title = "Cari Tempat",
                    subtitle = "Cari nama tempat atau alamat",
                    tint = MaterialTheme.colorScheme.primary,
                    background = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    onClick = onSearch,
                )
                WaypointChoiceRow(
                    icon = Icons.Filled.MyLocation,
                    title = "Pilih lewat peta",
                    subtitle = "Geser peta, lalu tekan Pilih",
                    tint = Brand.AmberDark,
                    background = Brand.Amber.copy(alpha = 0.16f),
                    onClick = onPick,
                )
                WaypointChoiceRow(
                    icon = Icons.Filled.Favorite,
                    title = "Ambil dari Favorit",
                    subtitle = "Gunakan lokasi tersimpan di My Favorites",
                    tint = Brand.Coral,
                    background = Brand.Coral.copy(alpha = 0.12f),
                    onClick = onFavorite,
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Batal",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WaypointChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    background: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(background),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun FavoriteWaypointPickDialog(
    locations: List<SavedLocation>,
    onSelect: (SavedLocation) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 20.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Ambil dari Favorit",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Pilih lokasi tersimpan untuk dijadikan waypoint",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                if (locations.isEmpty()) {
                    Text(
                        text = "Belum ada lokasi favorit. Simpan lokasi dari mode Normal terlebih dahulu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        locations.forEach { location ->
                            Surface(
                                onClick = { onSelect(location) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = location.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (location.address.isNotBlank()) {
                                            Text(
                                                text = location.address,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Batal",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---- Start guard ---------------------------------------------------------------------------

@Composable
fun StartGuardDialog(
    status: ReliabilityStatus,
    onOpenProtection: () -> Unit,
    onForceStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    val missing = status.criticalMissing
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            DialogIcon(Icons.Filled.GppMaybe, tint = Brand.AmberDark, container = Brand.Amber.copy(alpha = 0.18f))
        },
        title = {
            Text(
                text = "Perlindungan belum optimal",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Beberapa pemeriksaan penting belum aktif:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Brand.Amber.copy(alpha = 0.13f),
                    border = BorderStroke(1.dp, Brand.Amber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        missing.forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = Brand.AmberDark,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = item,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Tanpa perlindungan ini, sesi mocking berisiko berhenti saat layar mati, " +
                        "baterai dioptimalkan, atau perangkat dinyalakan ulang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Anda tetap bisa memulai sekarang, tetapi sesi bisa terhenti di tengah jalan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenProtection) {
                Text("Buka Perlindungan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onForceStart) {
                Text("Tetap Mulai", color = Brand.AmberDark, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun DialogIcon(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    container: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
    }
}
