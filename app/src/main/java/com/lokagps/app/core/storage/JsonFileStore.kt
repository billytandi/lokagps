package com.lokagps.app.core.storage

import android.content.Context
import com.lokagps.app.core.model.AppJson
import com.lokagps.app.core.model.AppSettings
import com.lokagps.app.core.model.ReliabilityPrefs
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Small, crash-safe JSON file store. Writes go to a temp file, are fsynced, then atomically
 * renamed over the target, so a process death can never leave a half-written checkpoint.
 * Pure JVM so it can be unit tested and shared by all app processes.
 */
class JsonFileStore<T>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val json: Json = AppJson,
) {
    fun read(): T? {
        if (!file.exists()) return null
        return runCatching {
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) null else json.decodeFromString(serializer, text)
        }.getOrNull()
    }

    /** Returns true when the write completed; false means the previous file (if any) is intact. */
    fun write(value: T): Boolean {
        val parent = file.parentFile ?: return false
        return runCatching {
            if (!parent.exists()) parent.mkdirs()
            val tmp = File(parent, "${file.name}.tmp")
            val bytes = json.encodeToString(serializer, value).toByteArray(Charsets.UTF_8)
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            try {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        }.getOrDefault(false)
    }

    fun delete() {
        runCatching { if (file.exists()) file.delete() }
    }

    fun exists(): Boolean = file.exists()
}

object ReliabilityPrefsStore {
    private const val FILE_NAME = "reliability_prefs.json"

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun store(context: Context): JsonFileStore<ReliabilityPrefs> =
        JsonFileStore(file(context), ReliabilityPrefs.serializer())

    fun read(context: Context): ReliabilityPrefs =
        store(context).read() ?: ReliabilityPrefs()

    fun write(context: Context, prefs: ReliabilityPrefs): Boolean =
        store(context).write(prefs)
}

object AppSettingsStore {
    private const val FILE_NAME = "app_settings.json"

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun store(context: Context): JsonFileStore<AppSettings> =
        JsonFileStore(file(context), AppSettings.serializer())

    fun read(context: Context): AppSettings =
        (store(context).read() ?: AppSettings()).normalized()

    fun write(context: Context, settings: AppSettings): Boolean =
        store(context).write(settings.normalized())
}
