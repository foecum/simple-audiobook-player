package sap.desktop.platform

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import sap.desktop.sync.SyncState
import sap.desktop.sync.SyncStateStore
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Remembers how far this device has synced, in a JSON file next to the settings. It belongs to
 * one sync folder; pointing it at another folder starts over, so the new folder gets everything.
 * A damaged file also just means starting over: merging is idempotent, nothing is lost.
 */
internal class JsonSyncStateStore(
    private val file: Path,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : SyncStateStore {
    @Serializable
    private class Stored(
        val folder: String? = null,
        val pulledCursor: Long? = null,
        val pushedThrough: Long = 0,
        val echoKeys: List<String> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private var folder: String? = null
    private var state: SyncState? = null

    /** Uses the saved position if it was for [folder], otherwise starts again. */
    suspend fun bindTo(folder: String) {
        if (folder == this.folder) return
        val stored = readFile()
        this.folder = folder
        state = if (stored?.folder == folder) stored.toState() else SyncState()
    }

    /** The position for the bound folder; unbound, a fresh start (a snapshot), never a guess. */
    override suspend fun load(): SyncState = state ?: SyncState()

    override suspend fun save(state: SyncState) {
        this.state = state
        val text =
            json.encodeToString(
                Stored.serializer(),
                Stored(folder, state.pulledCursor, state.pushedThrough, state.echoKeys.toList()),
            )
        withContext(io) {
            try {
                file.parent?.let { Files.createDirectories(it) }
                val temp = file.resolveSibling(file.fileName.toString() + ".tmp")
                Files.writeString(temp, text)
                move(temp)
            } catch (e: IOException) {
                Napier.w("Could not save the sync position: ${e.message}", e)
            }
        }
    }

    private fun move(temp: Path) {
        try {
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: AtomicMoveNotSupportedException) {
            Napier.d("Atomic move unsupported: ${e.message}")
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private suspend fun readFile(): Stored? =
        withContext(io) {
            if (!Files.exists(file)) return@withContext null
            try {
                json.decodeFromString(Stored.serializer(), Files.readString(file))
            } catch (e: SerializationException) {
                Napier.w("Ignoring a damaged sync position file: ${e.message}", e)
                null
            } catch (e: IOException) {
                Napier.w("Cannot read the sync position file: ${e.message}", e)
                null
            }
        }

    private fun Stored.toState() = SyncState(pulledCursor, pushedThrough, echoKeys.toSet())
}
