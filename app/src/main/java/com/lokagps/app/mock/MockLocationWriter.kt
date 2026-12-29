@file:Suppress("DEPRECATION")

package com.lokagps.app.mock

import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import com.lokagps.app.core.model.GeoFix

/** Raised when the platform refuses mock locations (mock app not selected / permission revoked). */
class MockPermissionException(message: String, cause: Throwable? = null) : SecurityException(message, cause)

/**
 * Raised when the platform silently stripped our test-provider overrides (observed on OEM ROMs when
 * any process of the package dies, e.g. a UI crash) while mock permission itself is still granted.
 * The caller re-registers and keeps injecting; it must never treat this as permission revocation.
 */
class MockProvidersLostException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

/**
 * Sole owner of the test providers. Everything here runs on the injector handler thread.
 * Only providers this class actually registered are ever removed.
 */
class MockLocationWriter(context: Context) {
    private val locationManager =
        context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val registered = LinkedHashSet<String>()

    val isRegistered: Boolean
        get() = registered.contains(LocationManager.GPS_PROVIDER)

    private fun targetProviders(): List<String> = buildList {
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
    }

    @Suppress("DEPRECATION")
    fun register() {
        val lm = locationManager ?: throw MockPermissionException("LocationManager tidak tersedia di perangkat ini")
        for (provider in targetProviders()) {
            // Never treat a failed re-enable as fatal: OEMs may have stripped the override, in which
            // case we fall through and add it again (addTestProvider is where a real permission
            // revocation is detected).
            if (registered.contains(provider) && enable(lm, provider, critical = false)) {
                continue
            }
            // Either not registered yet, or re-enabling an old registration failed: (re)add it.
            registered.remove(provider)
            var available = false
            try {
                lm.addTestProvider(
                    provider,
                    false,
                    false,
                    false,
                    false,
                    true,
                    true,
                    true,
                    Criteria.POWER_LOW,
                    Criteria.ACCURACY_FINE,
                )
                available = true
            } catch (_: IllegalArgumentException) {
                // Most commonly "Provider already exists": an earlier test registration or our own
                // registration that survived a process restart. Enable it below; never remove real ones.
                available = true
            } catch (e: SecurityException) {
                if (provider == LocationManager.GPS_PROVIDER) {
                    throw MockPermissionException("Izin mock location ditolak saat mendaftarkan provider GPS", e)
                }
            } catch (_: Throwable) {
                // Non-critical provider (network/fused): keep going with the others.
            }
            if (!available) continue
            if (enable(lm, provider, critical = provider == LocationManager.GPS_PROVIDER)) {
                registered.add(provider)
            }
        }
        if (!registered.contains(LocationManager.GPS_PROVIDER)) {
            throw MockPermissionException("Provider GPS mock tidak dapat didaftarkan")
        }
    }

    @Suppress("DEPRECATION")
    private fun enable(lm: LocationManager, provider: String, critical: Boolean): Boolean {
        return try {
            lm.setTestProviderEnabled(provider, true)
            true
        } catch (e: SecurityException) {
            if (critical) throw MockPermissionException("Izin mock location ditolak saat mengaktifkan provider", e)
            false
        } catch (_: Throwable) {
            false
        }
    }

    /** Removes only test providers we registered. Safe to call repeatedly. */
    fun unregister() {
        val lm = locationManager
        if (lm != null) {
            for (provider in registered.toList()) {
                runCatching { lm.setTestProviderEnabled(provider, false) }
                runCatching {
                    @Suppress("DEPRECATION")
                    lm.removeTestProvider(provider)
                }
            }
        }
        registered.clear()
    }

    /** Injects [fix] into every live test provider with fresh wall + elapsed-realtime timestamps. */
    fun inject(fix: GeoFix) {
        val lm = locationManager ?: throw MockPermissionException("LocationManager tidak tersedia")
        val providers = registered.toList()
        if (providers.isEmpty()) throw MockPermissionException("Provider mock belum terdaftar")
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtimeNanos()
        var successes = 0
        var securityFailures = 0
        var gpsSecurityFailure: SecurityException? = null
        var lastNonSecurityFailure: Throwable? = null
        val accuracy = fix.accuracyMeters.takeIf { it.isFinite() && it > 0.0 }?.toFloat() ?: 1f
        val bearing = normalizeBearing(fix.bearingDegrees)
        val speed = if (fix.speedMps.isFinite() && fix.speedMps > 0.0) fix.speedMps.toFloat() else 0f
        for (provider in providers) {
            try {
                val location = Location(provider).apply {
                    latitude = fix.lat
                    longitude = fix.lng
                    this.accuracy = accuracy.coerceAtLeast(1f)
                    altitude = fix.altitudeMeters
                    this.speed = speed
                    this.bearing = bearing
                    time = nowWall
                    elapsedRealtimeNanos = nowElapsed
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        verticalAccuracyMeters = accuracy.coerceAtLeast(1f)
                        speedAccuracyMetersPerSecond = 0.5f
                        bearingAccuracyDegrees = 5f
                    }
                }
                lm.setTestProviderLocation(provider, location)
                successes++
            } catch (e: SecurityException) {
                securityFailures++
                if (provider == LocationManager.GPS_PROVIDER) gpsSecurityFailure = e
            } catch (e: Throwable) {
                // Per-provider failure (e.g. fused unavailable on this ROM): other providers continue.
                lastNonSecurityFailure = e
            }
        }
        if (gpsSecurityFailure != null || (successes == 0 && securityFailures > 0)) {
            throw MockPermissionException(
                "Izin mock location dicabut atau aplikasi mock tidak dipilih",
                gpsSecurityFailure,
            )
        }
        if (successes == 0) {
            throw MockProvidersLostException(
                "Provider mock tidak lagi aktif (dihapus sistem)",
                lastNonSecurityFailure,
            )
        }
    }

    private fun normalizeBearing(value: Double): Float {
        if (!value.isFinite()) return 0f
        val mod = value % 360.0
        return (if (mod < 0) mod + 360.0 else mod).toFloat()
    }
}
