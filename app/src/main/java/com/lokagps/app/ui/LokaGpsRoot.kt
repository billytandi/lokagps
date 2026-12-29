package com.lokagps.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lokagps.app.ui.screens.FavoritesScreen
import com.lokagps.app.ui.screens.LokaGpsDialogs
import com.lokagps.app.ui.screens.MapScreen
import com.lokagps.app.ui.screens.ReliabilityOverlay
import com.lokagps.app.ui.screens.SearchOverlay
import com.lokagps.app.ui.viewmodel.AppTab
import com.lokagps.app.ui.viewmodel.LokaGpsViewModel
import kotlinx.coroutines.delay

@Composable
fun LokaGpsRoot(vm: LokaGpsViewModel) {
    val tab by vm.tab.collectAsStateWithLifecycle()
    val searchUi by vm.searchUi.collectAsStateWithLifecycle()
    val pickState by vm.pickState.collectAsStateWithLifecycle()
    val dialogs by vm.dialogs.collectAsStateWithLifecycle()
    val reliability by vm.reliability.collectAsStateWithLifecycle()
    val favoriteLocations by vm.favoriteLocations.collectAsStateWithLifecycle()
    val favoriteRoutes by vm.favoriteRoutes.collectAsStateWithLifecycle()
    val notificationDeniedOnce by vm.notificationDeniedOnce.collectAsStateWithLifecycle()
    val pendingStartWaiting by vm.pendingStartWaiting.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    // ---- Snackbar events from the view model -------------------------------------------
    LaunchedEffect(vm) {
        vm.snackbar.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short,
                withDismissAction = false,
            )
        }
    }

    // ---- Re-check protection whenever the UI comes back to the foreground ----------------
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshReliability()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ---- First-launch location permission prompt (recommended, non-blocking) ------------
    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine && coarse
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ -> vm.refreshReliability() }
    var askedLocationOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!askedLocationOnce) {
            askedLocationOnce = true
            if (!hasLocationPermission()) {
                delay(500)
                if (!hasLocationPermission()) {
                    runCatching {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    }
                }
            }
        }
    }

    // ---- Back handling chain ------------------------------------------------------------
    val anyDialog = dialogs.guard || dialogs.saveLocation != null || dialogs.saveRoute != null ||
        dialogs.rename != null || dialogs.delete != null || dialogs.moveConfirm != null ||
        dialogs.addWaypointChoice
    val anyOverlay = searchUi.visible || dialogs.protectionVisible

    BackHandler(enabled = dialogs.protectionVisible) { vm.closeProtection() }
    BackHandler(enabled = !dialogs.protectionVisible && searchUi.visible) { vm.closeSearch() }
    BackHandler(enabled = !anyOverlay && dialogs.guard) { vm.cancelPendingStart() }
    BackHandler(enabled = !anyOverlay && !dialogs.guard && dialogs.saveLocation != null) { vm.dismissSaveLocation() }
    BackHandler(enabled = !anyOverlay && !dialogs.guard && dialogs.saveLocation == null && dialogs.saveRoute != null) { vm.dismissSaveRoute() }
    BackHandler(enabled = !anyOverlay && !dialogs.guard && dialogs.saveLocation == null && dialogs.saveRoute == null && dialogs.rename != null) { vm.dismissRename() }
    BackHandler(
        enabled = !anyOverlay && !dialogs.guard && dialogs.saveLocation == null && dialogs.saveRoute == null &&
            dialogs.rename == null && dialogs.delete != null,
    ) { vm.dismissDelete() }
    BackHandler(
        enabled = !anyOverlay && !dialogs.guard && dialogs.saveLocation == null && dialogs.saveRoute == null &&
            dialogs.rename == null && dialogs.delete == null && dialogs.moveConfirm != null,
    ) { vm.dismissMoveConfirm() }
    BackHandler(
        enabled = !anyOverlay && !dialogs.guard && dialogs.saveLocation == null && dialogs.saveRoute == null &&
            dialogs.rename == null && dialogs.delete == null && dialogs.moveConfirm == null && dialogs.addWaypointChoice,
    ) { vm.dismissAddWaypointChoice() }
    BackHandler(enabled = !anyOverlay && !anyDialog && pickState.active) { vm.cancelPick() }
    BackHandler(enabled = !anyOverlay && !anyDialog && !pickState.active && tab == AppTab.FAVORITES) {
        vm.selectTab(AppTab.MAP)
    }

    val hideChrome = searchUi.visible || dialogs.protectionVisible

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!hideChrome) {
                    NavigationBar(
                        tonalElevation = 3.dp,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        NavigationBarItem(
                            selected = tab == AppTab.MAP,
                            onClick = { vm.selectTab(AppTab.MAP) },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.Map,
                                    contentDescription = "Peta",
                                )
                            },
                            label = { Text("Peta", maxLines = 1) },
                        )
                        NavigationBarItem(
                            selected = tab == AppTab.FAVORITES,
                            onClick = { vm.selectTab(AppTab.FAVORITES) },
                            icon = {
                                Icon(
                                    imageVector = if (tab == AppTab.FAVORITES) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = "My Favorites",
                                )
                            },
                            label = { Text("My Favorites", maxLines = 1) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            val bottomPadding = innerPadding.calculateBottomPadding()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomPadding),
            ) {
                when (tab) {
                    AppTab.MAP -> MapScreen(
                        vm = vm,
                        modifier = Modifier.fillMaxSize(),
                    )
                    AppTab.FAVORITES -> FavoritesScreen(
                        locations = favoriteLocations,
                        routes = favoriteRoutes,
                        onStartLocation = vm::startFavoriteLocation,
                        onShowLocation = vm::showFavoriteLocation,
                        onRenameLocation = vm::requestRenameLocation,
                        onDeleteLocation = vm::requestDeleteLocation,
                        onStartRoute = vm::startFavoriteRoute,
                        onEditRoute = vm::editFavoriteRoute,
                        onRenameRoute = vm::requestRenameRoute,
                        onDeleteRoute = vm::requestDeleteRoute,
                        onOpenMap = { vm.selectTab(AppTab.MAP) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        if (searchUi.visible) {
            SearchOverlay(
                state = searchUi,
                onBack = vm::closeSearch,
                onQueryChange = vm::onSearchQueryChange,
                onRetry = vm::retrySearch,
                onSelectResult = vm::selectSearchResult,
                onPickOnMap = vm::switchSearchToPick,
            )
        }

        if (dialogs.protectionVisible) {
            ReliabilityOverlay(
                status = reliability,
                notificationDeniedOnce = notificationDeniedOnce,
                pendingStartWaiting = pendingStartWaiting,
                onRefresh = vm::refreshReliability,
                onClose = vm::closeProtection,
                onAutoResumeChange = vm::setAutoResumeAfterReboot,
                onNotificationResult = vm::onNotificationPermissionResult,
                onMessage = vm::emitSnackbar,
            )
        }

        LokaGpsDialogs(vm)

        // Drawn last so it stays visible above the map, panels and full-screen overlays.
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 58.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                actionColor = MaterialTheme.colorScheme.inversePrimary,
                dismissActionContentColor = MaterialTheme.colorScheme.inverseOnSurface,
            )
        }
    }
}
