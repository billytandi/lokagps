package com.lokagps.app.core.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.util.Consumer
import com.lokagps.app.core.model.LatLng
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Fetches the device's real current location (not the mock engine) for the GPS button.
 * Tries enabled providers concurrently, rejects mock-flagged fixes (stale mock-provider cache after
 * ending a session), then falls back to the freshest real last-known fix.
 */
suspend fun currentDeviceLocation(
    context: Context,
    timeoutMs: Long = 8_000L,
): LatLng? {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null

    val lm = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return null
    val providers = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
    }.filter { provider ->
        runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
    }
    if (providers.isEmpty()) return null

    val lastKnown = providers
        .mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }
        .filter { it.time > 0L && !it.isMockFix() }
        .maxWithOrNull(
            compareBy<Location>(
                { it.time },
                { -(it.accuracy.takeIf { acc -> acc > 0f } ?: 10_000f) },
            ),
        )

    val fresh = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            val executor = ContextCompat.getMainExecutor(context)
            val lock = Any()
            var resolved = false
            var remaining = providers.size

            fun finish(location: Location?) {
                val shouldResolve: Boolean
                synchronized(lock) {
                    shouldResolve = !resolved
                    if (shouldResolve) resolved = true
                }
                if (!shouldResolve) return
                signal.cancel()
                if (cont.isActive) cont.resume(location)
            }

            fun providerFailed() {
                val exhausted: Boolean
                synchronized(lock) {
                    remaining -= 1
                    exhausted = remaining == 0 && !resolved
                    if (exhausted) resolved = true
                }
                if (exhausted) {
                    signal.cancel()
                    if (cont.isActive) cont.resume(null)
                }
            }

            providers.forEach { provider ->
                val consumer = Consumer<Location?> { location ->
                    if (location != null && !location.isMockFix()) {
                        finish(location)
                    } else {
                        providerFailed()
                    }
                }
                try {
                    LocationManagerCompat.getCurrentLocation(
                        lm,
                        provider,
                        signal,
                        executor,
                        consumer,
                    )
                } catch (_: SecurityException) {
                    providerFailed()
                } catch (_: Exception) {
                    providerFailed()
                }
            }
            cont.invokeOnCancellation { signal.cancel() }
        }
    }

    val best = fresh ?: lastKnown ?: return null
    return LatLng(best.latitude, best.longitude)
}

private fun Location.isMockFix(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        isMock
    } else {
        @Suppress("DEPRECATION")
        isFromMockProvider
    }
