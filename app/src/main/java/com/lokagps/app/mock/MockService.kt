package com.lokagps.app.mock

import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.RemoteCallbackList
import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.EngineState
import com.lokagps.app.core.model.GeoFix
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.model.SessionConfig
import com.lokagps.app.core.model.SessionMode
import com.lokagps.app.core.model.SimulationStatus
import com.lokagps.app.domain.simulation.EngineCheckpointStore
import com.lokagps.app.ipc.IEngineCallback
import com.lokagps.app.ipc.IEngineService
import com.lokagps.app.ipc.IMockController
import com.lokagps.app.ipc.IMockListener

/**
 * Foreground service in :injector. Sole owner of the mock test providers; injects engine fixes
 * at 1 Hz and falls back to the cached last fix (speed 0) whenever the engine is unavailable.
 * All mutable state lives on a single HandlerThread. Binder calls only post to it.
 */
class MockService : Service() {
    private lateinit var handlerThread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var writer: MockLocationWriter
    private lateinit var notificationManager: NotificationManager
    private lateinit var wakeLock: PowerManager.WakeLock

    private val listeners = RemoteCallbackList<IMockListener>()

    @Volatile
    private var publishedStateJson: String = ""
    @Volatile
    private var publishedConfigJson: String? = null
    @Volatile
    private var lastSnapshotActive: Boolean = false
    @Volatile
    private var inForeground: Boolean = false

    // ---- handler-confined state ----
    private var currentState: MockState = MockState(status = SimulationStatus.IDLE)
    private var activeConfig: SessionConfig? = null
    private var activeConfigJson: String? = null
    private var lastFix: GeoFix? = null
    private var lastFixWallMillis: Long = 0L
    private var lastEngineState: EngineState? = null
    private var lastEngineStateNanos: Long = 0L
    private var engineRequestStartedNanos: Long = 0L
    private var holdingFallback: Boolean = false
    private var recoveryCount: Int = 0
    private var recoveringMessage: String = DEFAULT_LOST_MESSAGE
    private var sessionActive: Boolean = false
    private var tickerScheduled: Boolean = false
    private var tickCount: Long = 0L
    private var lastNotificationKey: String = ""
    /** Drops stale HOLDING/COMPLETED/PAUSED callbacks from a session being replaced. */
    private var awaitingFreshStartState: Boolean = false

    // Controls issued while the engine was unavailable, replayed on the next live engine state.
    private var pendingControl: PendingControl? = null
    private var pendingSpeedKmh: Double? = null
    private var pendingEnhanceRealism: Boolean? = null
    private var pendingHoldAtEnd: Boolean? = null
    private var pendingRealismPercent: Int? = null

    // ---- engine connection state ----
    private var engineService: IEngineService? = null
    private var engineConnecting: Boolean = false
    private var engineAlive: Boolean = false
    private var retryScheduled: Boolean = false
    private var rebindAttempts: Int = 0
    private var engineDeathRecipient: IBinder.DeathRecipient? = null
    private var engineCallback: IEngineCallback? = null
    private var pendingEngineAction: PendingAction = PendingAction.None

    private val controller = object : IMockController.Stub() {
        override fun startSession(configJson: String?) {
            val json = configJson ?: ""
            handler.post { handleStartSession(json) }
        }

        override fun pause() {
            handler.post { handlePause() }
        }

        override fun resume() {
            handler.post { handleResume() }
        }

        override fun stop() {
            handler.post { handleStop() }
        }

        override fun updateSpeed(targetSpeedKmh: Double) {
            handler.post { handleUpdateSpeed(targetSpeedKmh) }
        }

        override fun setEnhanceRealism(enabled: Boolean) {
            handler.post { handleSetEnhanceRealism(enabled) }
        }

        override fun setHoldAtEnd(enabled: Boolean) {
            handler.post { handleSetHoldAtEnd(enabled) }
        }

        override fun updateRealismPercent(percent: Int) {
            handler.post { handleSetRealismPercent(percent) }
        }

        override fun getStateJson(): String = publishedStateJson

        override fun getActiveConfigJson(): String? = publishedConfigJson

        override fun registerListener(listener: IMockListener?) {
            if (listener == null) return
            runCatching { listeners.register(listener) }
            // Deliver from the handler thread so ordering matches published state updates.
            handler.post { runCatching { listener.onState(publishedStateJson) } }
        }

        override fun unregisterListener(listener: IMockListener?) {
            if (listener == null) return
            runCatching { listeners.unregister(listener) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        handlerThread = HandlerThread("mock-injector").also { it.start() }
        handler = Handler(handlerThread.looper)
        writer = MockLocationWriter(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
        }
        MockNotification.ensureChannel(this)
        currentState = MockState(status = SimulationStatus.IDLE, updatedAtMillis = System.currentTimeMillis())
        publishedStateJson = encodeMockState(currentState)
        // If this process was freshly created (bind-only from UI, START_STICKY, or watchdog) while an
        // active snapshot exists on disk, resume it immediately instead of reporting IDLE.
        handler.post { handleRecoverIntent(0) }
    }

    override fun onBind(intent: Intent?): IBinder = controller

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            MockActions.ACTION_PAUSE -> {
                handler.post { handlePauseFromIntent() }
                return if (isActiveOnDisk()) START_STICKY else START_NOT_STICKY
            }
            MockActions.ACTION_RESUME -> {
                handler.post { handleResumeFromIntent() }
                return if (isActiveOnDisk()) START_STICKY else START_NOT_STICKY
            }
            MockActions.ACTION_STOP -> {
                handler.post { handleStop() }
                return START_NOT_STICKY
            }
            else -> {
                val activeOnDisk = isActiveOnDisk()
                handler.post { handleRecoverIntent(startId) }
                return if (activeOnDisk) START_STICKY else START_NOT_STICKY
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping recents must never interrupt an active mock session.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val wasActive = lastSnapshotActive
        runCatching {
            handler.post {
                sessionActive = false
                cancelTicker()
                cancelRetryTimer()
                runCatching { writer.unregister() }
                releaseWakeLock()
                detachEngine()
                if (wasActive) {
                    // Leave the snapshot active so START_STICKY / watchdog recovers; signal the
                    // heartbeat as dead right away so the watchdog does not wait for staleness.
                    writeHeartbeat(false)
                }
            }
            handlerThread.quitSafely()
        }
        if (!wasActive) runCatching { WatchdogScheduler.cancel(this) }
        runCatching { if (inForeground) stopForeground(STOP_FOREGROUND_REMOVE) }
        inForeground = false
        runCatching { notificationManager.cancel(MockNotification.NOTIFICATION_ID) }
        super.onDestroy()
    }

    // ---- state, persistence, notification helpers ----

    private fun encodeMockState(state: MockState): String =
        runCatching { AppJson.encodeToString(MockState.serializer(), state) }.getOrDefault("{}")

    private fun setActiveConfig(json: String?) {
        activeConfigJson = json
        publishedConfigJson = json
    }

    private fun publishState(state: MockState, persist: Boolean = true) {
        val stamped = state.copy(updatedAtMillis = System.currentTimeMillis())
        currentState = stamped
        publishedStateJson = encodeMockState(stamped)
        notifyListeners(publishedStateJson)
        if (persist && sessionActive) writeActiveSnapshot(stamped)
        if (stamped.isActive) updateNotificationIfChanged(stamped)
    }

    private fun notifyListeners(json: String) {
        val count = runCatching { listeners.beginBroadcast() }.getOrNull() ?: return
        try {
            for (i in 0 until count) {
                runCatching { listeners.getBroadcastItem(i).onState(json) }
            }
        } finally {
            runCatching { listeners.finishBroadcast() }
        }
    }

    private fun ensureForeground() {
        runCatching {
            val notification = MockNotification.build(this, currentState)
            MockNotification.startForegroundCompat(this, notification)
            inForeground = true
            lastNotificationKey = MockNotification.keyFor(currentState)
        }
    }

    private fun updateNotificationIfChanged(state: MockState) {
        if (!state.isActive) return
        val key = MockNotification.keyFor(state)
        if (key == lastNotificationKey) return
        lastNotificationKey = key
        runCatching { notificationManager.notify(MockNotification.NOTIFICATION_ID, MockNotification.build(this, state)) }
    }

    private fun stopForegroundCompat() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        inForeground = false
        lastNotificationKey = ""
    }

    /**
     * Marks the service as started (not merely bound) so Android keeps it + its START_STICKY
     * restart behaviour alive even if the UI process dies or unbinds.
     */
    private fun markStartedForReliability() {
        runCatching { startService(Intent(this, MockService::class.java)) }
    }

    private fun writeActiveSnapshot(state: MockState) {
        val ok = runCatching {
            InjectionFiles.snapshotStore(applicationContext).write(
                InjectionSnapshot(
                    active = true,
                    configJson = activeConfigJson,
                    lastState = state,
                    lastFix = lastFix,
                    lastFixWallMillis = lastFixWallMillis,
                    recoveryCount = recoveryCount,
                )
            )
        }.getOrDefault(false)
        if (ok) lastSnapshotActive = true
    }

    private fun writeInactiveSnapshot(state: MockState) {
        lastSnapshotActive = false
        runCatching {
            InjectionFiles.snapshotStore(applicationContext).write(
                InjectionSnapshot(
                    active = false,
                    configJson = null,
                    lastState = state,
                    lastFix = null,
                    lastFixWallMillis = 0L,
                    recoveryCount = recoveryCount,
                )
            )
        }
        writeHeartbeat(false)
    }

    private fun writeHeartbeat(active: Boolean) {
        runCatching {
            InjectionFiles.heartbeatStore(applicationContext).write(
                InjectorHeartbeat(timestampMillis = System.currentTimeMillis(), active = active)
            )
        }
    }

    private fun clearCheckpointFile() {
        runCatching { EngineCheckpointStore(InjectionFiles.checkpointFile(applicationContext)).clear() }
    }

    private fun isActiveOnDisk(): Boolean =
        runCatching { InjectionFiles.snapshotStore(applicationContext).read()?.active == true }.getOrDefault(false)

    private fun acquireWakeLock() {
        runCatching { if (!wakeLock.isHeld) wakeLock.acquire() }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock.isHeld) wakeLock.release() }
    }

    private fun seedFix(config: SessionConfig): GeoFix? {
        val point = when (config.mode) {
            SessionMode.NORMAL -> config.normalPoint ?: config.origin
            SessionMode.ROUTE -> config.origin ?: config.normalPoint
        } ?: return null
        val accuracy = config.accuracyMeters.takeIf { it.isFinite() && it > 0.0 } ?: 5.0
        return GeoFix(
            lat = point.lat,
            lng = point.lng,
            speedMps = 0.0,
            bearingDegrees = 0.0,
            accuracyMeters = accuracy,
        )
    }

    /**
     * Starts a fresh session. Replaces any existing engine session while keeping providers and the
     * foreground notification alive (used for Normal "Pindah Titik" and new route sessions).
     */
    private fun handleStartSession(configJson: String) {
        val config = try {
            AppJson.decodeFromString(SessionConfig.serializer(), configJson)
        } catch (t: Throwable) {
            if (sessionActive) {
                // A malformed control call must never tear down an already healthy session.
                publishState(currentState)
                return
            }
            failSessionWithError("Konfigurasi sesi tidak valid: ${t.message ?: t.javaClass.simpleName}", keepSession = false)
            return
        }
        val canonicalJson = runCatching {
            AppJson.encodeToString(SessionConfig.serializer(), config)
        }.getOrDefault(configJson)
        val initialFix = seedFix(config)
        val now = System.currentTimeMillis()
        val initialEngine = EngineState(
            status = SimulationStatus.RUNNING,
            fix = initialFix,
            targetSpeedKmh = config.targetSpeedKmh,
            actualSpeedKmh = 0.0,
            currentRound = if (config.mode == SessionMode.ROUTE) 1 else 0,
            roundCount = config.roundCount,
            tripMode = config.tripMode,
            enhanceRealism = config.enhanceRealism,
            holdAtEnd = config.holdAtEnd,
            realismPercent = config.realismPercent.coerceIn(1, 50),
            updatedAtMillis = now,
        )

        // Reset session state up front; providers/foreground from a previous session are kept.
        cancelTicker()
        cancelRetryTimer()
        activeConfig = config
        setActiveConfig(canonicalJson)
        lastFix = initialFix
        lastFixWallMillis = if (initialFix != null) now else 0L
        lastEngineState = initialEngine
        lastEngineStateNanos = 0L
        engineRequestStartedNanos = System.nanoTime()
        holdingFallback = false
        recoveryCount = 0
        rebindAttempts = 0
        pendingControl = null
        pendingSpeedKmh = null
        pendingEnhanceRealism = null
        pendingHoldAtEnd = null
        pendingRealismPercent = null
        recoveringMessage = DEFAULT_LOST_MESSAGE
        tickCount = 0L
        sessionActive = true
        awaitingFreshStartState = true
        // Stop any engine session from the previous run, then drop its checkpoint so a crash before
        // the new engine start can never resurrect the old route; worst case the engine reports a
        // missing checkpoint and we hold the new session's seeded fix and keep retrying.
        engineService?.let { svc -> runCatching { svc.stop() } }
        clearCheckpointFile()

        currentState = MockState(
            status = SimulationStatus.RUNNING,
            engine = initialEngine,
            session = config,
            holdingFallback = false,
            engineAlive = engineService != null,
            recoveryCount = 0,
            message = null,
            updatedAtMillis = now,
        )
        publishedStateJson = encodeMockState(currentState)
        // Foreground + durable snapshot first, then make the service "started" so it survives UI
        // unbind/process death (a bind-only service is destroyed when its last client goes away).
        ensureForeground()
        writeActiveSnapshot(currentState)
        writeHeartbeat(true)
        markStartedForReliability()
        notifyListeners(publishedStateJson)

        try {
            writer.register()
        } catch (t: Throwable) {
            val msg = if (t is SecurityException) {
                PERMISSION_REVOKED_MESSAGE
            } else {
                "Gagal mendaftarkan provider mock: ${t.message ?: t.javaClass.simpleName}"
            }
            failSessionWithError(msg)
            return
        }
        acquireWakeLock()
        WatchdogScheduler.schedule(this)

        // Inject the seeded fix immediately so mocking is live before the engine answers.
        if (initialFix != null && !injectSafely(initialFix)) return

        scheduleTick()
        dispatchEngineStart(canonicalJson)
    }

    // ---- recovery entrypoints ----

    private fun handleRecoverIntent(startId: Int) {
        if (sessionActive) {
            ensureForeground()
            WatchdogScheduler.schedule(this)
            scheduleTick()
            if (engineService == null && !engineConnecting && !retryScheduled) {
                pendingEngineAction = PendingAction.Recover
                beginRecoveryBinding()
            }
            return
        }
        val snapshot = runCatching { InjectionFiles.snapshotStore(applicationContext).read() }.getOrNull()
        if (snapshot == null || !snapshot.active) {
            stopForegroundCompat()
            runCatching { stopSelf() }
            return
        }
        recoverFromSnapshot(snapshot)
    }

    /**
     * Process-death recovery: foreground first, then providers + cached last fix injection
     * (speed 0) BEFORE the engine is bound; finally recover the engine from its checkpoint.
     */
    private fun recoverFromSnapshot(snapshot: InjectionSnapshot, initialControl: PendingControl? = null) {
        val configJson = snapshot.configJson
        val config = configJson?.takeIf { it.isNotBlank() }?.let {
            runCatching { AppJson.decodeFromString(SessionConfig.serializer(), it) }.getOrNull()
        }
        if (config == null) {
            val error = MockState(
                status = SimulationStatus.ERROR,
                message = "Snapshot sesi tidak dapat dipulihkan",
                updatedAtMillis = System.currentTimeMillis(),
            )
            currentState = error
            publishedStateJson = encodeMockState(error)
            setActiveConfig(null)
            writeInactiveSnapshot(error)
            WatchdogScheduler.cancel(this)
            runCatching { writer.unregister() }
            releaseWakeLock()
            stopForegroundCompat()
            stopSelf()
            return
        }
        sessionActive = true
        activeConfig = config
        setActiveConfig(configJson)
        lastFix = snapshot.lastFix
        lastFixWallMillis = if (snapshot.lastFix != null) {
            snapshot.lastFixWallMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        } else {
            0L
        }
        lastEngineState = snapshot.lastState.engine
        lastEngineStateNanos = 0L
        engineRequestStartedNanos = System.nanoTime()
        recoveryCount = snapshot.recoveryCount.coerceAtLeast(0) + 1
        rebindAttempts = 0
        awaitingFreshStartState = false
        holdingFallback = true
        recoveringMessage = "Memulihkan sesi — posisi terakhir ditahan"
        pendingControl = initialControl
        pendingSpeedKmh = null
        pendingEnhanceRealism = null
        pendingHoldAtEnd = null
        pendingRealismPercent = null
        tickCount = 0L

        val recovering = MockState(
            status = SimulationStatus.RECOVERING,
            engine = lastEngineState ?: EngineState(status = SimulationStatus.RECOVERING, fix = lastFix),
            session = config,
            holdingFallback = true,
            engineAlive = false,
            recoveryCount = recoveryCount,
            message = recoveringMessage,
            updatedAtMillis = System.currentTimeMillis(),
        )
        currentState = recovering
        publishedStateJson = encodeMockState(recovering)

        // 1. Foreground immediately (startForegroundService contract) + survive UI unbind.
        ensureForeground()
        markStartedForReliability()
        // 2. Providers, wake lock, watchdog, then re-inject the cached last fix before the engine.
        try {
            writer.register()
        } catch (t: Throwable) {
            val msg = if (t is SecurityException) {
                PERMISSION_REVOKED_MESSAGE
            } else {
                "Gagal mendaftarkan provider mock: ${t.message ?: t.javaClass.simpleName}"
            }
            failSessionWithError(msg)
            return
        }
        acquireWakeLock()
        WatchdogScheduler.schedule(this)
        val cached = lastFix?.copy(speedMps = 0.0)
        if (cached != null && !injectSafely(cached)) return
        writeActiveSnapshot(currentState)
        writeHeartbeat(true)
        notifyListeners(publishedStateJson)
        scheduleTick()

        // 3. Recover the engine from its checkpoint.
        pendingEngineAction = PendingAction.Recover
        beginRecoveryBinding()
    }

    /** Fatal cleanup: permission revoked or another unrecoverable injector-side error. */
    private fun failSessionWithError(message: String, keepSession: Boolean = true) {
        sessionActive = false
        awaitingFreshStartState = false
        cancelTicker()
        cancelRetryTimer()
        pendingEngineAction = PendingAction.None
        engineService?.let { svc -> runCatching { svc.stop() } }
        clearCheckpointFile()
        runCatching { writer.unregister() }
        releaseWakeLock()
        WatchdogScheduler.cancel(this)

        val baseEngine = lastEngineState ?: currentState.engine
        val errorState = MockState(
            status = SimulationStatus.ERROR,
            engine = baseEngine.copy(status = SimulationStatus.ERROR, message = message),
            session = if (keepSession) activeConfig else null,
            holdingFallback = false,
            engineAlive = false,
            recoveryCount = recoveryCount,
            message = message,
            updatedAtMillis = System.currentTimeMillis(),
        )
        currentState = errorState
        publishedStateJson = encodeMockState(errorState)
        setActiveConfig(null)
        activeConfig = null
        lastFix = null
        lastFixWallMillis = 0L
        lastEngineState = null
        lastEngineStateNanos = 0L
        engineRequestStartedNanos = 0L
        holdingFallback = false
        pendingControl = null
        pendingSpeedKmh = null
        pendingEnhanceRealism = null
        pendingHoldAtEnd = null
        pendingRealismPercent = null
        lastNotificationKey = ""
        lastSnapshotActive = false
        writeInactiveSnapshot(errorState)
        notifyListeners(publishedStateJson)
        stopForegroundCompat()
        stopSelf()
    }

    /** Hold At End OFF: route finished; release everything and keep COMPLETED for bound UI. */
    private fun onEngineCompleted(es: EngineState) {
        sessionActive = false
        awaitingFreshStartState = false
        cancelTicker()
        cancelRetryTimer()
        pendingEngineAction = PendingAction.None
        lastEngineState = es
        writeInactiveSnapshot(currentState)
        WatchdogScheduler.cancel(this)
        engineService?.let { svc -> runCatching { svc.stop() } }
        clearCheckpointFile()
        detachEngine()
        runCatching { writer.unregister() }
        releaseWakeLock()
        setActiveConfig(null)
        activeConfig = null
        lastFix = null
        lastFixWallMillis = 0L
        lastEngineStateNanos = 0L
        engineRequestStartedNanos = 0L
        holdingFallback = false
        pendingControl = null
        pendingSpeedKmh = null
        pendingEnhanceRealism = null
        pendingHoldAtEnd = null
        pendingRealismPercent = null
        lastNotificationKey = ""
        stopForegroundCompat()
        stopSelf()
    }

    // ---- explicit controls ----

    private fun handlePause() {
        if (!sessionActive) return
        val status = currentState.status
        if (status == SimulationStatus.HOLDING || status == SimulationStatus.COMPLETED) return
        pendingControl = PendingControl.PAUSE
        if (status != SimulationStatus.RECOVERING && engineService != null && engineAlive) {
            try {
                engineService?.pause()
            } catch (_: Throwable) {
                handleEngineLost()
                return
            }
        }
        if (sessionActive && currentState.status == SimulationStatus.RUNNING) {
            publishState(
                currentState.copy(
                    status = SimulationStatus.PAUSED,
                    engine = currentState.engine.copy(status = SimulationStatus.PAUSED),
                    message = null,
                )
            )
        }
    }

    private fun handleResume() {
        if (!sessionActive) return
        val status = currentState.status
        if (status == SimulationStatus.HOLDING || status == SimulationStatus.COMPLETED) return
        pendingControl = PendingControl.RESUME
        if (status != SimulationStatus.RECOVERING && engineService != null && engineAlive) {
            try {
                engineService?.resume()
            } catch (_: Throwable) {
                handleEngineLost()
                return
            }
        }
        if (sessionActive && currentState.status == SimulationStatus.PAUSED) {
            publishState(
                currentState.copy(
                    status = SimulationStatus.RUNNING,
                    engine = currentState.engine.copy(status = SimulationStatus.RUNNING),
                    message = null,
                )
            )
        }
    }

    private fun handlePauseFromIntent() {
        if (sessionActive) {
            handlePause()
            return
        }
        val snapshot = runCatching { InjectionFiles.snapshotStore(applicationContext).read() }.getOrNull()
        if (snapshot?.active == true) recoverFromSnapshot(snapshot, PendingControl.PAUSE)
    }

    private fun handleResumeFromIntent() {
        if (sessionActive) {
            handleResume()
            return
        }
        val snapshot = runCatching { InjectionFiles.snapshotStore(applicationContext).read() }.getOrNull()
        if (snapshot?.active == true) recoverFromSnapshot(snapshot, PendingControl.RESUME)
    }

    private fun handleUpdateSpeed(kmh: Double) {
        if (!sessionActive || !kmh.isFinite()) return
        val value = if (kmh < 0.0) 0.0 else kmh
        val svc = engineService
        if (svc != null && engineAlive && currentState.status != SimulationStatus.RECOVERING) {
            try {
                svc.updateSpeed(value)
                pendingSpeedKmh = null
                return
            } catch (_: Throwable) {
                pendingSpeedKmh = value
                handleEngineLost()
                return
            }
        }
        pendingSpeedKmh = value
    }

    private fun handleSetEnhanceRealism(enabled: Boolean) {
        if (!sessionActive) return
        val svc = engineService
        if (svc != null && engineAlive && currentState.status != SimulationStatus.RECOVERING) {
            try {
                svc.setEnhanceRealism(enabled)
                pendingEnhanceRealism = null
                return
            } catch (_: Throwable) {
                pendingEnhanceRealism = enabled
                handleEngineLost()
                return
            }
        }
        pendingEnhanceRealism = enabled
    }

    private fun handleSetHoldAtEnd(enabled: Boolean) {
        if (!sessionActive) return
        val svc = engineService
        if (svc != null && engineAlive && currentState.status != SimulationStatus.RECOVERING) {
            try {
                svc.setHoldAtEnd(enabled)
                pendingHoldAtEnd = null
                return
            } catch (_: Throwable) {
                pendingHoldAtEnd = enabled
                handleEngineLost()
                return
            }
        }
        pendingHoldAtEnd = enabled
    }

    private fun handleSetRealismPercent(percent: Int) {
        if (!sessionActive) return
        val clamped = percent.coerceIn(1, 50)
        val cfg = activeConfig
        if (cfg != null && cfg.realismPercent != clamped) {
            val updated = cfg.copy(realismPercent = clamped)
            activeConfig = updated
            setActiveConfig(AppJson.encodeToString(SessionConfig.serializer(), updated))
            publishState(
                currentState.copy(
                    session = updated,
                    engine = currentState.engine.copy(realismPercent = clamped),
                )
            )
        }
        val svc = engineService
        if (svc != null && engineAlive && currentState.status != SimulationStatus.RECOVERING) {
            try {
                svc.updateRealismPercent(clamped)
                pendingRealismPercent = null
                return
            } catch (_: Throwable) {
                pendingRealismPercent = clamped
                handleEngineLost()
                return
            }
        }
        pendingRealismPercent = clamped
    }

    /** Explicit Stop: releases mock providers, snapshot, alarm, wake lock, FGS and engine session. */
    private fun handleStop() {
        val wasActive = sessionActive
        sessionActive = false
        awaitingFreshStartState = false
        cancelTicker()
        cancelRetryTimer()
        pendingEngineAction = PendingAction.None
        engineService?.let { svc -> runCatching { svc.stop() } }
        clearCheckpointFile()
        runCatching { writer.unregister() }
        WatchdogScheduler.cancel(this)

        val idle = MockState(
            status = SimulationStatus.IDLE,
            engine = EngineState(status = SimulationStatus.IDLE, updatedAtMillis = System.currentTimeMillis()),
            session = null,
            holdingFallback = false,
            engineAlive = false,
            recoveryCount = recoveryCount,
            message = null,
            updatedAtMillis = System.currentTimeMillis(),
        )
        currentState = idle
        publishedStateJson = encodeMockState(idle)
        setActiveConfig(null)
        activeConfig = null
        lastFix = null
        lastFixWallMillis = 0L
        lastEngineState = null
        lastEngineStateNanos = 0L
        engineRequestStartedNanos = 0L
        holdingFallback = false
        pendingControl = null
        pendingSpeedKmh = null
        pendingEnhanceRealism = null
        pendingHoldAtEnd = null
        pendingRealismPercent = null
        tickCount = 0L
        lastNotificationKey = ""
        lastSnapshotActive = false
        writeInactiveSnapshot(idle)
        notifyListeners(publishedStateJson)
        releaseWakeLock()
        stopForegroundCompat()
        if (!wasActive) detachEngine()
        stopSelf()
    }

    // ---- engine binding, death detection, recovery backoff ----

    private val engineConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            handler.post { handleEngineConnected(service) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            handler.post { handleEngineLost() }
        }

        override fun onBindingDied(name: ComponentName?) {
            handler.post { handleEngineLost() }
        }

        override fun onNullBinding(name: ComponentName?) {
            handler.post { handleEngineLost() }
        }
    }

    private fun engineCallback(): IEngineCallback {
        engineCallback?.let { return it }
        val cb = object : IEngineCallback.Stub() {
            override fun onState(stateJson: String?) {
                handler.post { handleEngineState(stateJson) }
            }
        }
        engineCallback = cb
        return cb
    }

    private fun dispatchEngineStart(configJson: String) {
        if (!sessionActive) return
        pendingEngineAction = PendingAction.Start(configJson)
        cancelRetryTimer()
        if (engineService != null) {
            dispatchPendingEngineAction()
        } else {
            if (engineConnecting) detachEngine()
            bindEngineNow()
        }
    }

    private fun beginRecoveryBinding() {
        if (!sessionActive) return
        cancelRetryTimer()
        if (engineService != null) {
            dispatchPendingEngineAction()
        } else {
            if (engineConnecting) detachEngine()
            bindEngineNow()
        }
    }

    private fun bindEngineNow() {
        if (!sessionActive) return
        if (engineService != null || engineConnecting) return
        engineConnecting = true
        val intent = Intent().setClassName(packageName, ENGINE_SERVICE_CLASS)
        val bound = try {
            bindService(intent, engineConnection, Context.BIND_AUTO_CREATE)
        } catch (_: Throwable) {
            false
        }
        if (!bound) {
            engineConnecting = false
            engineAlive = false
            scheduleRecoveryRetry()
        }
    }

    private fun handleEngineConnected(binder: IBinder?) {
        engineConnecting = false
        if (!sessionActive) {
            detachEngine()
            return
        }
        if (binder == null) {
            scheduleRecoveryRetry()
            return
        }
        val svc = IEngineService.Stub.asInterface(binder)
        if (svc == null) {
            scheduleRecoveryRetry()
            return
        }
        cancelRetryTimer()
        engineService = svc
        engineAlive = true
        val recipient = IBinder.DeathRecipient {
            handler.post { if (engineService === svc) handleEngineLost() }
        }
        try {
            binder.linkToDeath(recipient, 0)
            engineDeathRecipient = recipient
        } catch (_: Throwable) {
            engineDeathRecipient = null
        }
        try {
            svc.setCallback(engineCallback())
        } catch (_: Throwable) {
            handleEngineLost()
            return
        }
        dispatchPendingEngineAction()
    }

    private fun detachEngine() {
        val svc = engineService
        val wasConnecting = engineConnecting
        engineService = null
        engineConnecting = false
        engineAlive = false
        val death = engineDeathRecipient
        engineDeathRecipient = null
        if (svc != null) {
            svc.asBinder()?.let { binder ->
                if (death != null) runCatching { binder.unlinkToDeath(death, 0) }
            }
        }
        if (svc != null || wasConnecting) {
            runCatching { unbindService(engineConnection) }
        }
    }

    private fun dispatchPendingEngineAction() {
        val svc = engineService ?: return
        when (val action = pendingEngineAction) {
            is PendingAction.Start -> {
                pendingEngineAction = PendingAction.None
                engineAlive = true
                engineRequestStartedNanos = System.nanoTime()
                try {
                    svc.start(action.configJson)
                } catch (_: Throwable) {
                    handleEngineLost()
                    return
                }
                scheduleRecoveryTimeout()
            }
            PendingAction.Recover -> {
                engineAlive = true
                sendEngineRecover(svc)
            }
            PendingAction.None -> {}
        }
    }

    private fun sendEngineRecover(svc: IEngineService) {
        pendingEngineAction = PendingAction.None
        engineAlive = true
        engineRequestStartedNanos = System.nanoTime()
        try {
            svc.recover()
        } catch (_: Throwable) {
            handleEngineLost()
            return
        }
        scheduleRecoveryTimeout()
    }

    private fun handleEngineLost(message: String = DEFAULT_LOST_MESSAGE) {
        val hadService = engineService != null
        detachEngine()
        if (!sessionActive) return
        if (retryScheduled && !hadService) return
        awaitingFreshStartState = false
        engineAlive = false
        holdingFallback = true
        recoveringMessage = message
        pendingEngineAction = if (pendingEngineAction is PendingAction.Start) {
            pendingEngineAction
        } else {
            PendingAction.Recover
        }
        lastEngineStateNanos = 0L
        publishRecoveringState()
        if (!retryScheduled) scheduleRecoveryRetry()
    }

    private fun publishRecoveringState() {
        if (!sessionActive) return
        publishState(
            MockState(
                status = SimulationStatus.RECOVERING,
                engine = lastEngineState ?: currentState.engine,
                session = activeConfig,
                holdingFallback = true,
                engineAlive = false,
                recoveryCount = recoveryCount,
                message = recoveringMessage,
            )
        )
    }

    private fun scheduleRecoveryRetry() {
        if (!sessionActive) return
        if (retryScheduled || engineConnecting) return
        retryScheduled = true
        handler.removeCallbacks(recoveryTimeoutRunnable)
        val index = rebindAttempts.coerceAtMost(RETRY_DELAYS_MS.lastIndex)
        val delay = RETRY_DELAYS_MS[index]
        rebindAttempts += 1
        recoveryCount += 1
        publishRecoveringState()
        handler.postDelayed(recoveryRetryRunnable, delay)
    }

    private val recoveryRetryRunnable = Runnable {
        retryScheduled = false
        if (!sessionActive) return@Runnable
        if (pendingEngineAction is PendingAction.Start) {
            if (engineConnecting) return@Runnable
            if (engineService != null) dispatchPendingEngineAction() else bindEngineNow()
            return@Runnable
        }
        pendingEngineAction = PendingAction.Recover
        val svc = engineService
        if (svc != null) {
            if (currentState.status != SimulationStatus.RECOVERING) publishRecoveringState()
            sendEngineRecover(svc)
        } else {
            if (engineConnecting) return@Runnable
            bindEngineNow()
        }
    }

    private fun scheduleRecoveryTimeout() {
        handler.removeCallbacks(recoveryTimeoutRunnable)
        handler.postDelayed(recoveryTimeoutRunnable, RECOVERY_TIMEOUT_MS)
    }

    private val recoveryTimeoutRunnable = Runnable {
        if (!sessionActive) return@Runnable
        val started = engineRequestStartedNanos
        if (started == 0L) return@Runnable
        if (lastEngineStateNanos < started) {
            handleEngineLost("Engine simulasi tidak merespons — memulihkan...")
        }
    }

    private fun cancelRetryTimer() {
        handler.removeCallbacks(recoveryRetryRunnable)
        handler.removeCallbacks(recoveryTimeoutRunnable)
        retryScheduled = false
    }

    private fun callEngine(block: (IEngineService) -> Unit) {
        val svc = engineService ?: return
        try {
            block(svc)
        } catch (_: Throwable) {
            handleEngineLost()
        }
    }

    // ---- engine state callbacks ----

    private fun handleEngineState(json: String?) {
        if (!sessionActive) return
        val es = runCatching {
            AppJson.decodeFromString(EngineState.serializer(), json ?: "")
        }.getOrNull() ?: return
        if (awaitingFreshStartState) {
            when (es.status) {
                SimulationStatus.RUNNING, SimulationStatus.ERROR -> awaitingFreshStartState = false
                else -> return
            }
        }
        when (es.status) {
            SimulationStatus.IDLE -> Unit
            SimulationStatus.COMPLETED -> {
                lastEngineState = es
                lastEngineStateNanos = System.nanoTime()
                engineAlive = true
                rebindAttempts = 0
                if (es.fix != null) {
                    lastFix = es.fix
                    lastFixWallMillis = System.currentTimeMillis()
                }
                cancelRetryTimer()
                val completed = MockState(
                    status = SimulationStatus.COMPLETED,
                    engine = es,
                    session = activeConfig,
                    holdingFallback = false,
                    engineAlive = true,
                    recoveryCount = recoveryCount,
                    message = es.message,
                )
                publishState(completed, persist = false)
                onEngineCompleted(es)
            }
            SimulationStatus.ERROR -> {
                lastEngineState = es
                lastEngineStateNanos = System.nanoTime()
                engineAlive = true
                holdingFallback = true
                val detail = es.message?.takeIf { it.isNotBlank() }
                recoveringMessage = if (detail != null) {
                    "Engine simulasi: $detail — posisi ditahan, memulihkan..."
                } else {
                    "Engine simulasi galat — posisi ditahan, memulihkan..."
                }
                pendingEngineAction = PendingAction.Recover
                publishRecoveringState()
                scheduleRecoveryRetry()
            }
            else -> handleEngineActiveState(es)
        }
    }

    private fun handleEngineActiveState(es: EngineState) {
        lastEngineState = es
        lastEngineStateNanos = System.nanoTime()
        engineAlive = true
        rebindAttempts = 0
        recoveringMessage = DEFAULT_LOST_MESSAGE
        if (es.fix != null) {
            lastFix = es.fix
            lastFixWallMillis = System.currentTimeMillis()
        }
        publishState(
            MockState(
                status = es.status,
                engine = es,
                session = activeConfig,
                holdingFallback = false,
                engineAlive = true,
                recoveryCount = recoveryCount,
                message = es.message,
            )
        )
        // Replay controls/overrides issued while the engine was unavailable.
        applyPendingControl(es.status)
        val desiredRealism = activeConfig?.realismPercent?.coerceIn(1, 50)
        if (desiredRealism != null && es.realismPercent != desiredRealism) {
            pendingRealismPercent = desiredRealism
        }
        applyPendingOverrides(es.status)
        // Inject the new fix immediately; the 1 Hz loop continues as fallback.
        es.fix?.let { fix -> injectFromEngine(fix) }
        if (sessionActive) {
            writeActiveSnapshot(currentState)
            writeHeartbeat(true)
        }
    }

    private fun injectFromEngine(fix: GeoFix) {
        if (!sessionActive) return
        injectSafely(fix)
    }

    /**
     * Injects [fix] through the test providers. Returns false only when the injector must abort the
     * session because mock permission was revoked. Non-security failures are recovered by
     * re-registering stripped provider overrides and retrying; the mock is never released for them.
     */
    private fun injectSafely(fix: GeoFix): Boolean {
        if (!writer.isRegistered) {
            try {
                writer.register()
            } catch (_: MockPermissionException) {
                failSessionWithError(PERMISSION_REVOKED_MESSAGE)
                return false
            } catch (_: Throwable) {
                // Could not register right now; the ticker keeps retrying and never releases.
                return true
            }
        }
        return try {
            writer.inject(fix)
            true
        } catch (_: MockPermissionException) {
            failSessionWithError(PERMISSION_REVOKED_MESSAGE)
            false
        } catch (_: MockProvidersLostException) {
            // Some OEM ROMs strip every mock override of the package when any of its processes dies
            // (e.g. a UI crash) even though mock permission is still granted. Re-register and inject.
            try {
                writer.register()
                writer.inject(fix)
                true
            } catch (_: MockPermissionException) {
                failSessionWithError(PERMISSION_REVOKED_MESSAGE)
                false
            } catch (_: Throwable) {
                // Keep the session claimed and retry next tick; never release the mock here.
                true
            }
        } catch (_: Throwable) {
            // Transient provider hiccup: keep the mock claimed; the 1 Hz ticker will retry.
            true
        }
    }

    private fun applyPendingControl(status: SimulationStatus) {
        when (pendingControl) {
            PendingControl.PAUSE -> when (status) {
                SimulationStatus.RUNNING -> {
                    pendingControl = null
                    callEngine { it.pause() }
                }
                SimulationStatus.PAUSED, SimulationStatus.HOLDING -> pendingControl = null
                else -> Unit
            }
            PendingControl.RESUME -> when (status) {
                SimulationStatus.PAUSED -> {
                    pendingControl = null
                    callEngine { it.resume() }
                }
                SimulationStatus.RUNNING -> pendingControl = null
                else -> Unit
            }
            null -> Unit
        }
    }

    private fun applyPendingOverrides(status: SimulationStatus) {
        if (posSkipped(status)) return
        pendingSpeedKmh?.let { value ->
            if (status == SimulationStatus.RUNNING || status == SimulationStatus.PAUSED) {
                pendingSpeedKmh = null
                callEngine { it.updateSpeed(value) }
            }
        }
        pendingEnhanceRealism?.let { value ->
            if (status == SimulationStatus.RUNNING || status == SimulationStatus.PAUSED) {
                pendingEnhanceRealism = null
                callEngine { it.setEnhanceRealism(value) }
            }
        }
        pendingHoldAtEnd?.let { value ->
            pendingHoldAtEnd = null
            callEngine { it.setHoldAtEnd(value) }
        }
        pendingRealismPercent?.let { value ->
            if (status == SimulationStatus.RUNNING || status == SimulationStatus.PAUSED) {
                pendingRealismPercent = null
                callEngine { it.updateRealismPercent(value) }
            }
        }
    }

    private fun posSkipped(status: SimulationStatus): Boolean =
        status == SimulationStatus.IDLE ||
            status == SimulationStatus.ERROR ||
            status == SimulationStatus.COMPLETED

    // ---- 1 Hz injector loop + fallback ----

    private val tickRunnable = object : Runnable {
        override fun run() {
            tickerScheduled = false
            if (!sessionActive) return
            try {
                performTick()
            } catch (_: Throwable) {
                // Never let the loop die or release the mock on an unexpected error.
            }
            if (sessionActive) scheduleTick()
        }
    }

    private fun scheduleTick() {
        if (!sessionActive || tickerScheduled) return
        tickerScheduled = true
        handler.postDelayed(tickRunnable, TICK_INTERVAL_MS)
    }

    private fun cancelTicker() {
        tickerScheduled = false
        handler.removeCallbacks(tickRunnable)
    }

    private fun performTick() {
        val nowNanos = System.nanoTime()
        val statusBefore = currentState.status

        // Stall detection only while the engine is supposed to tick. HOLDING is intentionally quiet.
        if (statusBefore == SimulationStatus.RUNNING || statusBefore == SimulationStatus.PAUSED) {
            val last = lastEngineStateNanos
            val reference = if (last != 0L) last else engineRequestStartedNanos
            if (reference != 0L && nowNanos - reference > ENGINE_STALL_NANOS) {
                handleEngineLost("Engine simulasi tidak merespons — memulihkan...")
            }
        }

        val status = currentState.status
        val engineState = lastEngineState
        val fresh = engineAlive &&
            engineState != null &&
            lastEngineStateNanos != 0L &&
            (nowNanos - lastEngineStateNanos) <= ENGINE_STALE_NANOS

        var fallback = false
        val fixToInject: GeoFix? = when {
            status == SimulationStatus.HOLDING -> {
                // Engine intentionally stops ticking while HOLDING; only a dead engine is a fallback.
                fallback = !engineAlive
                lastFix?.copy(speedMps = 0.0)
            }
            (status == SimulationStatus.RUNNING || status == SimulationStatus.PAUSED) &&
                fresh && engineState?.fix != null -> {
                fallback = false
                engineState.fix
            }
            else -> {
                fallback = true
                lastFix?.copy(speedMps = 0.0)
            }
        }

        if (sessionActive && currentState.holdingFallback != fallback) {
            publishState(currentState.copy(holdingFallback = fallback, engineAlive = engineAlive))
        }
        if (!sessionActive) return

        if (fixToInject != null) {
            if (!injectSafely(fixToInject)) return
        }

        writeActiveSnapshot(currentState)
        writeHeartbeat(true)
        tickCount += 1
    }

    // ---- internal types + constants ----

    private sealed interface PendingAction {
        object None : PendingAction
        data class Start(val configJson: String) : PendingAction
        object Recover : PendingAction
    }

    private enum class PendingControl { PAUSE, RESUME }

    companion object {
        private const val ENGINE_SERVICE_CLASS = "com.lokagps.app.mock.EngineService"
        private const val WAKE_LOCK_TAG = "LokaGPS:Mock"
        private const val TICK_INTERVAL_MS = 1000L
        private const val ENGINE_STALE_NANOS = 2_200_000_000L
        private const val ENGINE_STALL_NANOS = 3_000_000_000L
        private const val RECOVERY_TIMEOUT_MS = 4_000L
        private val RETRY_DELAYS_MS = longArrayOf(400L, 800L, 1500L, 3000L)
        private const val PERMISSION_REVOKED_MESSAGE =
            "Izin mock location dicabut atau aplikasi mock tidak dipilih. Aktifkan \"Select mock debug app\" di Opsi Pengembang lalu mulai ulang sesi."
        private const val DEFAULT_LOST_MESSAGE = "Engine simulasi terputus — memulihkan..."
    }
}
