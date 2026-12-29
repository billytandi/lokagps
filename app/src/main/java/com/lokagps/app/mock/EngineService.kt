package com.lokagps.app.mock

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.RemoteException
import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.EngineState
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.domain.simulation.DefaultSimulationEngine
import com.lokagps.app.domain.simulation.EngineCheckpointStore
import com.lokagps.app.ipc.IEngineCallback
import com.lokagps.app.ipc.IEngineService
import kotlin.random.Random

/**
 * Bound service in :engine. Single-threaded (HandlerThread) wrapper around [DefaultSimulationEngine]:
 * 1 Hz ticker, atomic checkpoint after every tick/state change, state callbacks to the injector.
 * Survives injector process death: it keeps ticking/checkpointing with no callback attached and a
 * later recover() simply re-attaches and emits the current state.
 */
class EngineService : Service() {
    private lateinit var handlerThread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var engine: DefaultSimulationEngine
    private lateinit var checkpointStore: EngineCheckpointStore

    @Volatile
    private var currentState: EngineState = EngineState()
    @Volatile
    private var callback: IEngineCallback? = null
    private var callbackDeath: IBinder.DeathRecipient? = null

    private var tickScheduled = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            tickScheduled = false
            val state = handleTick()
            if (state != null && isTickingStatus(state.status)) scheduleTick()
        }
    }

    private val binder = object : IEngineService.Stub() {
        override fun setCallback(cb: IEngineCallback?) {
            handler.post { attachCallback(cb) }
        }

        override fun start(configJson: String?) {
            handler.post { handleStart(configJson) }
        }

        override fun recover() {
            handler.post { handleRecover() }
        }

        override fun pause() {
            handler.post { mutate("pause") { engine.pause(System.nanoTime()) } }
        }

        override fun resume() {
            handler.post { mutate("resume") { engine.resume(System.nanoTime()) } }
        }

        override fun stop() {
            handler.post { handleStop() }
        }

        override fun updateSpeed(targetSpeedKmh: Double) {
            handler.post { mutate("updateSpeed") { engine.updateTargetSpeed(targetSpeedKmh, System.nanoTime()) } }
        }

        override fun setEnhanceRealism(enabled: Boolean) {
            handler.post { mutate("setEnhanceRealism") { engine.setEnhanceRealism(enabled, System.nanoTime()) } }
        }

        override fun setHoldAtEnd(enabled: Boolean) {
            handler.post { mutate("setHoldAtEnd") { engine.setHoldAtEnd(enabled, System.nanoTime()) } }
        }

        override fun updateRealismPercent(percent: Int) {
            handler.post { mutate("updateRealismPercent") { engine.setRealismPercent(percent, System.nanoTime()) } }
        }

        override fun getStateJson(): String = encodeState(currentState)
    }

    override fun onCreate() {
        super.onCreate()
        handlerThread = HandlerThread("mock-engine").also { it.start() }
        handler = Handler(handlerThread.looper)
        engine = DefaultSimulationEngine(Random.Default)
        checkpointStore = EngineCheckpointStore(InjectionFiles.checkpointFile(applicationContext))
        currentState = engine.state()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        runCatching {
            handler.removeCallbacksAndMessages(null)
            clearCallback()
            handlerThread.quitSafely()
        }
        super.onDestroy()
    }

    // ---- handler-thread internals ----

    private fun isTickingStatus(status: SimulationStatus): Boolean =
        status == SimulationStatus.RUNNING || status == SimulationStatus.PAUSED

    private fun attachCallback(cb: IEngineCallback?) {
        clearCallback()
        if (cb == null) return
        val recipient = IBinder.DeathRecipient {
            handler.post { if (callback === cb) { callback = null; callbackDeath = null } }
        }
        try {
            cb.asBinder().linkToDeath(recipient, 0)
            callback = cb
            callbackDeath = recipient
        } catch (_: RemoteException) {
            callback = null
            callbackDeath = null
        } catch (_: Throwable) {
            callback = null
            callbackDeath = null
        }
    }

    private fun clearCallback() {
        val old = callback
        val death = callbackDeath
        if (old != null && death != null) {
            runCatching { old.asBinder().unlinkToDeath(death, 0) }
        }
        callback = null
        callbackDeath = null
    }

    private fun encodeState(state: EngineState): String =
        runCatching { AppJson.encodeToString(EngineState.serializer(), state) }.getOrDefault("{}")

    private fun emit(state: EngineState) {
        currentState = state
        val cb = callback ?: return
        runCatching { cb.onState(encodeState(state)) }
    }

    private fun emitError(message: String) {
        val state = EngineState(
            status = SimulationStatus.ERROR,
            message = message,
            updatedAtMillis = System.currentTimeMillis(),
        )
        emit(state)
    }

    private fun persist() {
        runCatching { engine.checkpoint()?.let { checkpointStore.save(it) } }
    }

    private fun scheduleTick() {
        if (tickScheduled) return
        val status = currentState.status
        if (!isTickingStatus(status)) return
        tickScheduled = true
        handler.postDelayed(tickRunnable, TICK_INTERVAL_MS)
    }

    private fun stopTicker() {
        tickScheduled = false
        handler.removeCallbacks(tickRunnable)
    }

    private fun handleTick(): EngineState? {
        return try {
            val state = engine.tick(System.nanoTime())
            persist()
            emit(state)
            state
        } catch (t: Throwable) {
            stopTicker()
            emitError("Simulasi gagal: ${t.message ?: t.javaClass.simpleName}")
            null
        }
    }

    private fun handleStart(configJson: String?) {
        stopTicker()
        try {
            if (configJson.isNullOrBlank()) throw IllegalArgumentException("Konfigurasi sesi kosong")
            val config = AppJson.decodeFromString(SessionConfig.serializer(), configJson)
            val state = engine.startNew(config, System.nanoTime())
            if (state.fix == null) throw IllegalArgumentException("Titik awal tidak valid")
            persist()
            emit(state)
            if (isTickingStatus(state.status)) scheduleTick()
        } catch (t: Throwable) {
            // Make sure a failed start cannot leave the previous session alive in memory.
            stopTicker()
            runCatching { engine.stop(System.nanoTime()) }
            runCatching { checkpointStore.clear() }
            emitError("Gagal memulai simulasi: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private fun handleRecover() {
        try {
            val existing = engine.state()
            if (isLiveOrHolding(existing.status)) {
                // Engine already has an active session (injector died, engine kept running).
                emit(existing)
                if (isTickingStatus(existing.status)) scheduleTick() else stopTicker()
                return
            }
            val checkpoint = checkpointStore.load()
            if (checkpoint == null) {
                stopTicker()
                emitError("Checkpoint tidak ditemukan/rusak")
                return
            }
            val state = engine.restore(checkpoint, System.nanoTime())
            persist()
            emit(state)
            if (isTickingStatus(state.status)) scheduleTick() else stopTicker()
        } catch (t: Throwable) {
            stopTicker()
            runCatching { checkpointStore.clear() }
            emitError("Checkpoint tidak ditemukan/rusak")
        }
    }

    private fun isLiveOrHolding(status: SimulationStatus): Boolean =
        status == SimulationStatus.RUNNING ||
            status == SimulationStatus.PAUSED ||
            status == SimulationStatus.HOLDING ||
            status == SimulationStatus.COMPLETED

    private fun mutate(name: String, block: () -> EngineState) {
        try {
            val before = engine.state()
            if (before.status == SimulationStatus.IDLE || before.status == SimulationStatus.ERROR) {
                emit(before)
                return
            }
            val state = block()
            persist()
            emit(state)
            when (state.status) {
                SimulationStatus.RUNNING, SimulationStatus.PAUSED -> scheduleTick()
                SimulationStatus.HOLDING, SimulationStatus.COMPLETED, SimulationStatus.ERROR -> stopTicker()
                else -> {}
            }
        } catch (t: Throwable) {
            stopTicker()
            emitError("Operasi $name gagal: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private fun handleStop() {
        stopTicker()
        try {
            if (engine.state().status != SimulationStatus.IDLE) engine.stop(System.nanoTime())
        } catch (_: Throwable) {
        }
        runCatching { checkpointStore.clear() }
        emit(EngineState(status = SimulationStatus.IDLE, updatedAtMillis = System.currentTimeMillis()))
    }

    companion object {
        const val TICK_INTERVAL_MS = 1000L
    }
}
