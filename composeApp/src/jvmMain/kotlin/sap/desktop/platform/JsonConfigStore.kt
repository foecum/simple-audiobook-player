package sap.desktop.platform

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import sap.desktop.model.Accent
import sap.desktop.model.LibraryView
import sap.desktop.model.Settings
import sap.desktop.model.SyncBackendType
import sap.desktop.model.Theme
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.uuid.Uuid

/**
 * Stores [Settings] as a JSON file. A file that cannot be parsed is moved aside (to
 * `<name>.corrupt`) and replaced by defaults, so a damaged file never blocks startup.
 */
internal class JsonConfigStore(
    private val file: Path,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ConfigStore {
    // Files written by older versions lack newer fields; unknown ones are ignored, not fatal.
    private val json =
        Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    // Two first-launch loads must not each invent a device id.
    private val lock = Mutex()

    override suspend fun load(): Settings =
        lock.withLock {
            withContext(io) {
                if (Files.exists(file)) {
                    readOrNull() ?: freshDefaults()
                } else {
                    freshDefaults()
                }
            }
        }

    override suspend fun save(settings: Settings): Unit =
        lock.withLock { withContext(io) { write(settings) } }

    private fun readOrNull(): Settings? =
        try {
            json.decodeFromString<StoredSettings>(Files.readString(file)).toModel()
        } catch (e: SerializationException) {
            quarantine(e)
            null
        } catch (e: IllegalArgumentException) {
            quarantine(e)
            null
        }

    private fun quarantine(cause: Exception) {
        val aside = file.resolveSibling(file.fileName.toString() + ".corrupt")
        Napier.w("Settings file $file is unreadable; moving it to $aside and using defaults", cause)
        Files.move(file, aside, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun freshDefaults(): Settings =
        // Stamped at 0, not now: untouched defaults must lose to any real choice another device
        // syncs, or adding a device would reset everyone's settings.
        Settings.default(deviceId = Uuid.random().toString(), nowMs = 0).also(::write)

    private fun write(settings: Settings) {
        Files.createDirectories(file.toAbsolutePath().parent)
        val temp = file.resolveSibling(file.fileName.toString() + ".tmp")
        Files.writeString(temp, json.encodeToString(StoredSettings.from(settings)))
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

@Serializable
@Suppress("LongParameterList")
private data class StoredSettings(
    val libraryRootPath: String?,
    val theme: Theme,
    val playbackSpeed: Float,
    val autoRewindMs: Long,
    val autoRewindThresholdMs: Long,
    val skipSilence: Boolean,
    val volumeBoostDb: Float,
    val stopAtChapterEnd: Boolean,
    val syncBackend: SyncBackendType,
    val syncPath: String?,
    val deviceId: String,
    val updatedAt: Long,
    val accent: Accent = Accent.PURPLE,
    val ambientBackground: Boolean = false,
    val libraryView: LibraryView = LibraryView.THUMBNAILS,
) {
    fun toModel() =
        Settings(
            libraryRootPath,
            theme,
            playbackSpeed,
            autoRewindMs,
            autoRewindThresholdMs,
            skipSilence,
            volumeBoostDb,
            stopAtChapterEnd,
            syncBackend,
            syncPath,
            deviceId,
            updatedAt,
            accent,
            ambientBackground,
            libraryView,
        )

    companion object {
        fun from(s: Settings) =
            StoredSettings(
                s.libraryRootPath,
                s.theme,
                s.playbackSpeed,
                s.autoRewindMs,
                s.autoRewindThresholdMs,
                s.skipSilence,
                s.volumeBoostDb,
                s.stopAtChapterEnd,
                s.syncBackend,
                s.syncPath,
                s.deviceId,
                s.updatedAt,
                s.accent,
                s.ambientBackground,
                s.libraryView,
            )
    }
}
