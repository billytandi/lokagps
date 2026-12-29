package com.lokagps.app.mock

import android.content.Context
import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.GeoFix
import com.lokagps.app.core.model.MockState
import com.lokagps.app.core.storage.JsonFileStore
import kotlinx.serialization.Serializable
import java.io.File

/** Shared file names and action strings used by :injector and :watchdog. */
object InjectionFiles {
    const val SNAPSHOT_FILE = "injection_snapshot.json"
    const val HEARTBEAT_FILE = "injector_heartbeat.json"
    const val CHECKPOINT_FILE = "engine_checkpoint.json"

    fun snapshotFile(context: Context): File = File(context.filesDir, SNAPSHOT_FILE)
    fun heartbeatFile(context: Context): File = File(context.filesDir, HEARTBEAT_FILE)
    fun checkpointFile(context: Context): File = File(context.filesDir, CHECKPOINT_FILE)

    fun snapshotStore(context: Context): JsonFileStore<InjectionSnapshot> =
        JsonFileStore(snapshotFile(context), InjectionSnapshot.serializer(), AppJson)

    fun heartbeatStore(context: Context): JsonFileStore<InjectorHeartbeat> =
        JsonFileStore(heartbeatFile(context), InjectorHeartbeat.serializer(), AppJson)
}

object MockActions {
    const val ACTION_RECOVER = "com.lokagps.app.action.RECOVER"
    const val ACTION_WATCHDOG_TICK = "com.lokagps.app.action.WATCHDOG_TICK"
    const val ACTION_PAUSE = "com.lokagps.app.action.PAUSE"
    const val ACTION_RESUME = "com.lokagps.app.action.RESUME"
    const val ACTION_STOP = "com.lokagps.app.action.STOP"
}

/**
 * Durable hand-off from the injector process to the watchdog/boot receivers.
 * Written atomically every tick while a session is active.
 */
@Serializable
data class InjectionSnapshot(
    val active: Boolean = false,
    val configJson: String? = null,
    val lastState: MockState = MockState(),
    val lastFix: GeoFix? = null,
    val lastFixWallMillis: Long = 0L,
    val recoveryCount: Int = 0,
)

@Serializable
data class InjectorHeartbeat(
    val timestampMillis: Long = 0L,
    val active: Boolean = false,
)
