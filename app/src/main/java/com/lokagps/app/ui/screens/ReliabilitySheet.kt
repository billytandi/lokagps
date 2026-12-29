package com.lokagps.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lokagps.app.ui.components.PillBadge
import com.lokagps.app.ui.components.SettingSwitchRow
import com.lokagps.app.ui.theme.Brand
import com.lokagps.app.ui.viewmodel.ReliabilityStatus
import kotlinx.coroutines.delay

/**
 * Full-screen "Perlindungan" panel. Polls every second while open (and refreshes on ON_RESUME)
 * so returning from a system settings screen updates the checklist immediately.
 */
@Composable
fun ReliabilityOverlay(
    status: ReliabilityStatus,
    notificationDeniedOnce: Boolean,
    pendingStartWaiting: Boolean,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
    onAutoResumeChange: (Boolean) -> Unit,
    onNotificationResult: (Boolean) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnRefresh by rememberUpdatedState(onRefresh)

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> onNotificationResult(granted) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ -> currentOnRefresh() }

    // 1-second polling while the panel is visible.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            currentOnRefresh()
        }
    }

    // Refresh immediately whenever the host resumes (e.g. back from system settings).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) currentOnRefresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val optimal = status.criticalOk
    val canContinuePending = pendingStartWaiting && optimal

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Perlindungan",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Jaga sesi mocking tetap andal",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Periksa ulang",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "summary") {
                    SummaryCard(status)
                }

                if (pendingStartWaiting) {
                    item(key = "pending") {
                        PendingBanner(optimal = optimal)
                    }
                }

                item(key = "title-checks") {
                    Text(
                        text = "Pemeriksaan",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                }

                // 1. Mock location app (critical)
                item(key = "mock") {
                    CheckCard(
                        icon = Icons.Filled.DeveloperMode,
                        title = "Mock location app",
                        description = "Pilih LokaGPS sebagai aplikasi lokasi mock di Opsi Pengembang.",
                        ok = status.mockLocation,
                        critical = true,
                        actionLabel = if (status.mockLocation) "Opsi Pengembang" else "Buka Opsi Pengembang",
                        actionFilled = !status.mockLocation,
                        onAction = {
                            val opened = tryLaunch(
                                context,
                                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
                            )
                            if (!opened) {
                                val info = tryLaunch(context, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
                                onMessage(
                                    if (info) {
                                        "Opsi Pengembang belum aktif. Ketuk nomor build 7 kali untuk mengaktifkannya."
                                    } else {
                                        "Tidak dapat membuka pengaturan pengembang."
                                    },
                                )
                            }
                        },
                    )
                }

                // 2. Location permission (recommended, non-critical)
                item(key = "location") {
                    CheckCard(
                        icon = Icons.Filled.LocationOn,
                        title = "Izin lokasi",
                        description = "Disarankan agar peta dapat menampilkan posisi Anda.",
                        ok = status.locationPermission,
                        critical = false,
                        recommended = true,
                        actionLabel = if (status.locationPermission) null else "Izinkan",
                        actionFilled = true,
                        onAction = if (status.locationPermission) {
                            null
                        } else {
                            {
                                locationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            }
                        },
                        secondaryAction = if (status.locationPermission) {
                            null
                        } else {
                            {
                                tryLaunch(context, appDetailsIntent(context))
                                Unit
                            }
                        },
                        secondaryActionLabel = if (status.locationPermission) null else "Pengaturan",
                    )
                }

                // 3. Notifications (critical)
                item(key = "notifications") {
                    val api33 = Build.VERSION.SDK_INT >= 33
                    val needsFix = !status.notifications
                    val showSettingsInstead = needsFix && (!api33 || notificationDeniedOnce)
                    CheckCard(
                        icon = Icons.Filled.NotificationsActive,
                        title = "Izin notifikasi",
                        description = when {
                            !needsFix -> "Notifikasi foreground aktif agar sesi tetap berjalan di latar belakang."
                            showSettingsInstead && notificationDeniedOnce ->
                                "Izin ditolak. Aktifkan izin notifikasi LokaGPS lewat Pengaturan aplikasi."
                            api33 -> "Notifikasi foreground wajib agar sesi mocking tetap berjalan di latar belakang."
                            else -> "Aktifkan notifikasi LokaGPS agar sesi tetap berjalan di latar belakang."
                        },
                        ok = status.notifications,
                        critical = true,
                        actionLabel = when {
                            !needsFix -> null
                            showSettingsInstead -> "Buka Pengaturan Notifikasi"
                            else -> "Izinkan Notifikasi"
                        },
                        actionFilled = needsFix,
                        onAction = if (!needsFix) {
                            null
                        } else if (showSettingsInstead) {
                            {
                                val ok = tryLaunch(context, appNotificationSettingsIntent(context))
                                if (!ok) tryLaunch(context, appDetailsIntent(context))
                            }
                        } else {
                            { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        },
                    )
                }

                // 4. Battery optimization (critical)
                item(key = "battery") {
                    CheckCard(
                        icon = Icons.Filled.BatteryChargingFull,
                        title = "Optimasi baterai nonaktif",
                        description = "Kecualikan LokaGPS dari optimasi baterai agar layanan tidak dimatikan sistem.",
                        ok = status.batteryUnrestricted,
                        critical = true,
                        actionLabel = if (status.batteryUnrestricted) null else "Atur Baterai",
                        actionFilled = !status.batteryUnrestricted,
                        onAction = if (status.batteryUnrestricted) {
                            null
                        } else {
                            {
                                val direct = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}"),
                                )
                                if (!tryLaunch(context, direct)) {
                                    val generic = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    if (!tryLaunch(context, generic)) {
                                        tryLaunch(context, appDetailsIntent(context))
                                        onMessage("Tidak dapat membuka pengaturan baterai.")
                                    }
                                }
                            }
                        },
                    )
                }

                // 5. Exact alarm (critical, API 31+)
                item(key = "alarm") {
                    CheckCard(
                        icon = Icons.Filled.Alarm,
                        title = "Alarm & pengingat",
                        description = "Izin alarm tepat waktu untuk watchdog pemulihan sesi.",
                        ok = status.exactAlarm,
                        critical = true,
                        actionLabel = if (status.exactAlarm) null else "Izinkan Alarm",
                        actionFilled = !status.exactAlarm,
                        onAction = if (status.exactAlarm) {
                            null
                        } else {
                            {
                                val requested = if (Build.VERSION.SDK_INT >= 31) {
                                    tryLaunch(
                                        context,
                                        Intent(
                                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:${context.packageName}"),
                                        ),
                                    )
                                } else {
                                    false
                                }
                                if (!requested) {
                                    val fallback = tryLaunch(context, appDetailsIntent(context))
                                    if (!fallback) onMessage("Tidak dapat membuka pengaturan alarm.")
                                }
                            }
                        },
                    )
                }

                // 6. Auto resume after reboot (preference switch)
                item(key = "auto-resume") {
                    AutoResumeCard(
                        enabled = status.autoResumeAfterReboot,
                        onEnabledChange = onAutoResumeChange,
                    )
                }

                item(key = "footnote") {
                    Text(
                        text = "Pemeriksaan penting diperlukan agar mocking tetap berjalan saat layar mati, " +
                            "baterai lemah, atau perangkat dinyalakan ulang.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 12.dp,
            ) {
                Button(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = if (canContinuePending) "Lanjutkan & Mulai" else if (pendingStartWaiting) "Kembali" else "Selesai",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(status: ReliabilityStatus) {
    val optimal = status.criticalOk
    val accent = if (optimal) Brand.Green else Brand.Amber
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = accent.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (optimal) Icons.Filled.VerifiedUser else Icons.Filled.GppMaybe,
                    contentDescription = null,
                    tint = if (optimal) Brand.Green else Brand.AmberDark,
                    modifier = Modifier.size(25.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (optimal) "Perlindungan Optimal" else "Perlindungan Terbatas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (optimal) Brand.Green else Brand.AmberDark,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (optimal) {
                        "Semua pemeriksaan penting sudah aktif. Sesi mocking siap dijalankan."
                    } else {
                        "${status.missingCount} pemeriksaan penting belum aktif: " +
                            status.criticalMissing.joinToString(", ") + "."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun PendingBanner(optimal: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (optimal) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = if (optimal) Brand.Green else Brand.AmberDark,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (optimal) {
                    "Semua siap. Sesi yang tertunda akan dimulai saat panel ini ditutup."
                } else {
                    "Sesi menunggu. Selesaikan pemeriksaan penting di bawah agar bisa dimulai."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun CheckCard(
    icon: ImageVector,
    title: String,
    description: String,
    ok: Boolean,
    critical: Boolean,
    onAction: (() -> Unit)?,
    actionLabel: String? = null,
    actionFilled: Boolean = false,
    recommended: Boolean = false,
    secondaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
) {
    val accent = if (ok) Brand.Green else if (critical) Brand.AmberDark else Brand.Blue
    val borderColor = if (ok) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    } else if (critical) {
        Brand.Amber.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (ok) Icons.Filled.CheckCircle else icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (critical) {
                            PillBadge(
                                text = "Penting",
                                containerColor = if (ok) {
                                    Brand.Green.copy(alpha = 0.14f)
                                } else {
                                    Brand.Amber.copy(alpha = 0.2f)
                                },
                                contentColor = if (ok) Brand.Green else Brand.AmberDark,
                            )
                        } else if (recommended) {
                            PillBadge(
                                text = "Disarankan",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (ok) Brand.Green else accent),
                        )
                        Text(
                            text = if (ok) "Aktif" else "Belum aktif",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (ok) Brand.Green else accent,
                        )
                    }
                }
            }
            if (onAction != null && actionLabel != null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (secondaryAction != null && secondaryActionLabel != null) {
                        TextButton(onClick = secondaryAction) {
                            Text(secondaryActionLabel, style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    if (actionFilled) {
                        FilledTonalButton(
                            onClick = onAction,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            modifier = Modifier.height(38.dp),
                        ) {
                            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        TextButton(onClick = onAction) {
                            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoResumeCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        shadowElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Brand.Purple.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        tint = Brand.Purple,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Otomatis setelah restart",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                PillBadge(
                    text = "Opsional",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            SettingSwitchRow(
                title = "Lanjutkan sesi setelah perangkat restart",
                helper = "Jika aktif, sesi yang sedang berjalan dilanjutkan otomatis setelah perangkat dinyalakan ulang.",
                checked = enabled,
                onCheckedChange = onEnabledChange,
            )
        }
    }
}

// ---- System settings helpers -------------------------------------------------------------

private fun tryLaunch(context: Context, intent: Intent): Boolean =
    runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

private fun appDetailsIntent(context: Context): Intent =
    Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    )

private fun appNotificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
