package com.lokagps.app.ui.ipc

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.DeadObjectException
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.RemoteException
import android.util.Log
import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.ipc.IMockController
import com.lokagps.app.ipc.IMockListener
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MockConnectionStatus { DISCONNECTED, CONNECTED }

/**
 * Thin binder client for the foreground MockService running in the `:injector` process.
 * Only talks through the AIDL contract so the UI has no compile-time dependency on the service.
 *
 * - binds with the application context (the service keeps running without the UI)
 * - registers a oneway state listener and restores state + active config on (re)connect
 * - queues a pending startSession until the service is connected
 * - rebinds automatically on disconnect / binding death / null binding
 */
class MockControllerConnection(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(MockState())
    val state: StateFlow<MockState> = _state.asStateFlow()

    private val _status = MutableStateFlow(MockConnectionStatus.DISCONNECTED)
    val status: StateFlow<MockConnectionStatus> = _status.asStateFlow()

    /** Session config restored from the service after UI process death (or null when idle). */
    private val _activeConfig = MutableStateFlow<SessionConfig?>(null)
    val activeConfig: StateFlow<SessionConfig?> = _activeConfig.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private var controller: IMockController? = null
    private var isBound = false
    private var shouldRun = false
    private var pendingStartJson: String? = null
    private var watchDogGeneration = 0

    private val listener = object : IMockListener.Stub() {
        override fun onState(stateJson: String?) {
            val raw = stateJson ?: return
            val parsed = runCatching { AppJson.decodeFromString(MockState.serializer(), raw) }.getOrNull() ?: return
            _state.value = parsed
            if (parsed.status == SimulationStatus.IDLE) {
                _activeConfig.value = null
                if (pendingStartJson == null) {
                    // keep state as-is: IDLE is the canonical "no session" value
                }
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service == null) {
                handleDisconnect()
                return
            }
            val ctrl = IMockController.Stub.asInterface(service)
            controller = ctrl
            _status.value = MockConnectionStatus.CONNECTED
            runCatching { ctrl.registerListener(listener) }
                .onFailure { Log.w(TAG, "registerListener failed", it) }
            refreshFromService(ctrl)
            flushPendingStart(ctrl)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            handleDisconnect()
        }

        override fun onBindingDied(name: ComponentName?) {
            handleDisconnect()
        }

        override fun onNullBinding(name: ComponentName?) {
            handleDisconnect()
        }
    }

    private val rebindRunnable = Runnable {
        if (shouldRun && controller == null) {
            doBind()
        }
    }

    /** Begins binding (idempotent). */
    fun bind() {
        shouldRun = true
        doBind()
    }

    /** Unbinds and stops automatic rebinding. The foreground service itself keeps running. */
    fun close() {
        shouldRun = false
        mainHandler.removeCallbacks(rebindRunnable)
        val ctrl = controller
        controller = null
        if (ctrl != null) {
            runCatching { ctrl.unregisterListener(listener) }
        }
        if (isBound) {
            isBound = false
            runCatching { appContext.unbindService(serviceConnection) }
        }
        _status.value = MockConnectionStatus.DISCONNECTED
    }

    private fun doBind() {
        if (!shouldRun || isBound) return
        val intent = Intent().setClassName(appContext.packageName, SERVICE_CLASS)
        val bound = runCatching {
            appContext.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        }.getOrElse {
            Log.w(TAG, "bindService failed", it)
            false
        }
        isBound = bound
        if (bound) {
            scheduleConnectWatchdog()
        } else {
            scheduleRebind(REBIND_DELAY_MS)
        }
    }

    private fun scheduleConnectWatchdog() {
        val generation = ++watchDogGeneration
        mainHandler.postDelayed({
            if (generation == watchDogGeneration && shouldRun && controller == null) {
                // Binding never produced a controller (service missing or crashed on start).
                Log.w(TAG, "MockService connect timeout, retrying")
                handleDisconnect()
            }
        }, CONNECT_TIMEOUT_MS)
    }

    private fun scheduleRebind(delayMs: Long = REBIND_DELAY_MS) {
        if (!shouldRun) return
        mainHandler.removeCallbacks(rebindRunnable)
        mainHandler.postDelayed(rebindRunnable, delayMs)
    }

    private fun handleDisconnect() {
        mainHandler.post {
            watchDogGeneration++
            val ctrl = controller
            controller = null
            if (ctrl != null) {
                runCatching { ctrl.unregisterListener(listener) }
            }
            _status.value = MockConnectionStatus.DISCONNECTED
            if (isBound) {
                isBound = false
                runCatching { appContext.unbindService(serviceConnection) }
            }
            if (shouldRun) {
                scheduleRebind()
            }
        }
    }

    private fun refreshFromService(ctrl: IMockController) {
        val stateJson = runCatching { ctrl.getStateJson() }.getOrNull()
        val parsedState = stateJson?.let { raw ->
            runCatching { AppJson.decodeFromString(MockState.serializer(), raw) }.getOrNull()
        }
        if (parsedState != null) {
            _state.value = parsedState
        }
        val activeJson = runCatching { ctrl.getActiveConfigJson() }.getOrNull()
        val parsedConfig = activeJson
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?.let { raw -> runCatching { AppJson.decodeFromString(SessionConfig.serializer(), raw) }.getOrNull() }
        _activeConfig.value = parsedConfig ?: parsedState?.session
        if (_state.value.status == SimulationStatus.IDLE && _activeConfig.value == null) {
            // Nothing running; make sure stale state from a previous binding is not shown.
            if (parsedState == null) _state.value = MockState()
        }
    }

    private fun flushPendingStart(ctrl: IMockController) {
        val pending = pendingStartJson ?: return
        pendingStartJson = null
        try {
            ctrl.startSession(pending)
        } catch (e: DeadObjectException) {
            // Service died right after connecting; keep the request and let rebind retry.
            pendingStartJson = pending
            handleDisconnect()
        } catch (e: RemoteException) {
            _errors.tryEmit("Gagal memulai sesi: layanan mock terputus. Coba lagi.")
            handleDisconnect()
        } catch (e: SecurityException) {
            _errors.tryEmit("Gagal memulai sesi: izin ditolak sistem (${e.message ?: "SecurityException"}).")
        } catch (e: Exception) {
            _errors.tryEmit("Gagal memulai sesi: ${e.message ?: "kesalahan tidak dikenal"}.")
        }
    }

    // ---- Commands ----------------------------------------------------------------

    /**
     * Starts a session. If the service is not connected yet the request is queued and sent
     * as soon as the binding completes. Returns false only when the command was rejected
     * synchronously with a SecurityException.
     */
    fun startSession(configJson: String): Boolean {
        val ctrl = controller
        if (ctrl == null) {
            pendingStartJson = configJson
            ensureBinding()
            return true
        }
        return try {
            ctrl.startSession(configJson)
            true
        } catch (e: DeadObjectException) {
            pendingStartJson = configJson
            handleDisconnect()
            true
        } catch (e: RemoteException) {
            pendingStartJson = configJson
            handleDisconnect()
            true
        } catch (e: SecurityException) {
            _errors.tryEmit("Gagal memulai sesi: ${e.message ?: "izin ditolak sistem"}.")
            false
        } catch (e: Exception) {
            _errors.tryEmit("Gagal memulai sesi: ${e.message ?: "kesalahan tidak dikenal"}.")
            false
        }
    }

    fun pause() = fireAndForget("menjeda sesi") { it.pause() }

    fun resume() = fireAndForget("melanjutkan sesi") { it.resume() }

    fun stop() {
        pendingStartJson = null
        _activeConfig.value = null
        val ctrl = controller
        if (ctrl == null) {
            _state.value = MockState()
            return
        }
        try {
            ctrl.stop()
        } catch (e: DeadObjectException) {
            handleDisconnect()
        } catch (e: RemoteException) {
            _errors.tryEmit("Gagal menghentikan sesi: layanan mock terputus.")
            handleDisconnect()
        } catch (e: Exception) {
            _errors.tryEmit("Gagal menghentikan sesi: ${e.message ?: "kesalahan tidak dikenal"}.")
        }
    }

    fun updateSpeed(kmh: Double) {
        val ctrl = controller ?: return
        try {
            ctrl.updateSpeed(kmh.coerceIn(0.0, 150.0))
        } catch (e: RemoteException) {
            handleDisconnect()
        } catch (_: Exception) {
        }
    }

    fun setEnhanceRealism(enabled: Boolean) = fireAndForget("mengubah Enhance Realism") { it.setEnhanceRealism(enabled) }

    fun setHoldAtEnd(enabled: Boolean) = fireAndForget("mengubah Hold At End") { it.setHoldAtEnd(enabled) }

    fun updateRealismPercent(percent: Int) = fireAndForget("mengubah Persentase Realisme") { it.updateRealismPercent(percent) }

    private fun fireAndForget(action: String, block: (IMockController) -> Unit) {
        val ctrl = controller
        if (ctrl == null) {
            _errors.tryEmit("Layanan mock belum terhubung, gagal $action.")
            return
        }
        try {
            block(ctrl)
        } catch (e: DeadObjectException) {
            _errors.tryEmit("Layanan mock terputus saat $action.")
            handleDisconnect()
        } catch (e: RemoteException) {
            _errors.tryEmit("Layanan mock terputus saat $action.")
            handleDisconnect()
        } catch (e: Exception) {
            _errors.tryEmit("Gagal $action: ${e.message ?: "kesalahan tidak dikenal"}.")
        }
    }

    private fun ensureBinding() {
        if (!shouldRun) bind()
        else if (controller == null) doBind()
    }

    companion object {
        private const val TAG = "MockControllerConn"
        const val SERVICE_CLASS = "com.lokagps.app.mock.MockService"
        private const val REBIND_DELAY_MS = 900L
        private const val CONNECT_TIMEOUT_MS = 5000L
    }
}
