package com.lokagps.app.domain.simulation

import com.lokagps.app.core.storage.JsonFileStore
import java.io.File

/** Crash-safe JSON persistence for [EngineCheckpoint] snapshots. */
class EngineCheckpointStore(file: File) {
    private val store = JsonFileStore(file, EngineCheckpoint.serializer())

    fun load(): EngineCheckpoint? = store.read()

    fun save(checkpoint: EngineCheckpoint): Boolean = store.write(checkpoint)

    fun clear() {
        store.delete()
    }
}
