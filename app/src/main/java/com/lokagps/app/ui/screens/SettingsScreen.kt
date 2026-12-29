package com.lokagps.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lokagps.app.core.model.TravelProfile
import com.lokagps.app.core.model.TripMode
import com.lokagps.app.ui.components.CircleFab
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.viewmodel.LokaGpsViewModel
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    vm: LokaGpsViewModel,
    modifier: Modifier = Modifier,
) {
    val settings by vm.appSettings.collectAsStateWithLifecycle()
    val reliability by vm.reliability.collectAsStateWithLifecycle()
    val optimal = reliability.loaded && reliability.criticalOk

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircleFab(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                onClick = { vm.selectTab(com.lokagps.app.ui.viewmodel.AppTab.MAP) },
                size = 42.dp,
                container = MaterialTheme.colorScheme.surface,
                content = MaterialTheme.colorScheme.onSurface,
                elevation = 4.dp,
            )
            Column {
                Text(
                    text = "Pengaturan",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Preferensi tersimpan di perangkat ini",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- Protection card ----
            Surface(
                onClick = vm::openProtection,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = if (optimal) Color(0xFFECFDF5) else Color(0xFFFFFBEB),
                border = BorderStroke(1.dp, if (optimal) Color(0xFFA7F3D0) else Brand.Amber.copy(alpha = 0.5f)),
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (optimal) Color(0xFFD1FAE5) else Brand.Amber.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (optimal) Icons.Filled.Shield else Icons.Filled.GppMaybe,
                            contentDescription = null,
                            tint = if (optimal) Brand.Green else Brand.AmberDark,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (optimal) "Perlindungan Optimal" else "Perlindungan Terbatas",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (optimal) Color(0xFF065F46) else Brand.AmberDark,
                        )
                        Text(
                            text = if (!reliability.loaded) {
                                "Memeriksa perlindungan…"
                            } else if (optimal) {
                                "Mock app, notifikasi, baterai, alarm aktif"
                            } else {
                                "${reliability.missingCount} pemeriksaan belum aktif"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (optimal) Color(0xFF047857) else Brand.AmberDark,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (optimal) Brand.Green else Brand.Amber,
                    ) {
                        Text(
                            text = if (optimal) "Optimal" else "Terbatas",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = if (optimal) Color(0xFF047857) else Brand.AmberDark,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // ---- Realism card ----
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Persentase Realisme",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${settings.realismPercent}%",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = settings.realismPercent.toFloat(),
                    onValueChange = { vm.updateRealismPercent(it.roundToInt()) },
                    valueRange = 1f..50f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("1%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("50%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                SettingsSubText("Variasi kecepatan ±${settings.realismPercent}% saat Enhance Realism aktif. Berlaku langsung di sesi berjalan.")
            }

            SettingsSectionTitle("DEFAULT PERJALANAN")
            SettingsCard {
                // Speed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Kecepatan default", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(
                        text = "${settings.defaultSpeedKmh.roundToInt()} km/jam",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = settings.defaultSpeedKmh.toFloat().coerceIn(0f, 150f),
                    onValueChange = { vm.setDefaultSpeed(it.toDouble()) },
                    valueRange = 0f..150f,
                    modifier = Modifier.fillMaxWidth(),
                )
                SettingsDivider()

                // Trip mode
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Mode trip default", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TripModePill(mode = settings.defaultTripMode, onSelect = vm::setDefaultTripMode)
                }
                SettingsDivider()

                // Times
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Times default", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = settings.defaultRoundCount.toString(),
                        onValueChange = { raw ->
                            raw.filter { it.isDigit() }.take(3).toIntOrNull()?.let(vm::setDefaultRoundCount)
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.width(86.dp),
                    )
                }
                SettingsDivider()

                // Profile
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Profil default", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    ProfileSegmented(selected = settings.defaultProfile, onSelect = vm::setDefaultProfile)
                }
                SettingsDivider()

                SettingsSwitchRowV2(
                    title = "Enhance Realism",
                    subtitle = "Aktif otomatis untuk rute baru",
                    checked = settings.defaultEnhanceRealism,
                    onCheckedChange = vm::setDefaultEnhanceRealism,
                )
                SettingsDivider()
                SettingsSwitchRowV2(
                    title = "Hold At End",
                    subtitle = "Tahan posisi di akhir rute untuk rute baru",
                    checked = settings.defaultHoldAtEnd,
                    onCheckedChange = vm::setDefaultHoldAtEnd,
                )
            }

            SettingsSectionTitle("SISTEM")
            SettingsCard {
                SettingsSwitchRowV2(
                    title = "Lanjut otomatis setelah reboot",
                    subtitle = "Watchdog menyalakan ulang sesi setelah HP restart",
                    checked = settings.autoResumeAfterReboot,
                    onCheckedChange = vm::setAutoResumeAfterReboot,
                )
                Spacer(Modifier.height(12.dp))
                Surface(
                    onClick = vm::resetAppSettings,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFFF5F5),
                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Reset ke default",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFDC2626),
                        )
                    }
                }
            }

            Text(
                text = "Pengaturan disimpan otomatis di perangkat",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = -6.dp),
        letterSpacing = 0.6.sp,
    )
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    )
}

@Composable
private fun SettingsSubText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 15.sp,
    )
}

@Composable
private fun SettingsSwitchRowV2(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            SettingsSubText(subtitle)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TripModePill(mode: TripMode, onSelect: (TripMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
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
private fun ProfileSegmented(selected: TravelProfile, onSelect: (TravelProfile) -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TravelProfile.entries.forEach { profile ->
                val active = profile == selected
                Surface(
                    onClick = { onSelect(profile) },
                    shape = RoundedCornerShape(11.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                ) {
                    Text(
                        text = if (profile == TravelProfile.WALKING) "Jalan kaki" else "Kendaraan",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}
