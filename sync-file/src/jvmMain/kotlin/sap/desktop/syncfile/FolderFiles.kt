package sap.desktop.syncfile

import io.github.aakira.napier.Napier
import sap.desktop.sync.ChangeSet
import sap.desktop.sync.CompactedState
import sap.desktop.sync.MalformedSyncDataException
import sap.desktop.sync.UnsupportedSyncFormatException
import sap.desktop.sync.WireFormat
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlin.io.path.name

/** One push file: written at [timeMs] by [deviceId]. */
internal data class PushFile(
    val path: Path,
    val timeMs: Long,
    val deviceId: String,
)

/** File naming and safe reading and writing in the sync folder. */
internal object FolderFiles {
    const val STATE_FILE = "state.json"
    private const val SUFFIX = ".json"
    private const val TIME_DIGITS = 13

    fun pushName(
        timeMs: Long,
        deviceId: String,
    ) = "${timeMs.toString().padStart(TIME_DIGITS, '0')}-$deviceId$SUFFIX"

    /** The push files in [folder]; temporary, state and unrelated files are not among them. */
    fun pushFiles(folder: Path): List<PushFile> =
        Files.newDirectoryStream(folder).use { entries ->
            entries.mapNotNull { parse(it) }
        }

    private fun parse(path: Path): PushFile? {
        val name = path.name
        val dash = name.indexOf('-')
        val time = name.substringBefore('-').toLongOrNull()
        val valid = name.endsWith(SUFFIX) && name != STATE_FILE && dash > 0 && time != null
        return if (valid && Files.isRegularFile(path)) {
            PushFile(path, time, name.substring(dash + 1, name.length - SUFFIX.length))
        } else {
            null
        }
    }

    fun read(path: Path): String? =
        try {
            Files.readString(path)
        } catch (e: IOException) {
            Napier.w("Cannot read ${path.name}: ${e.message}", e)
            null
        }

    /** Writes [text] to a temporary file and moves it into place, so readers never see half. */
    fun writeAtomically(
        target: Path,
        text: String,
    ) {
        val temp = target.resolveSibling(".${target.name}.${UUID.randomUUID()}.tmp")
        try {
            Files.writeString(temp, text)
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE)
            } catch (e: AtomicMoveNotSupportedException) {
                Napier.d("Atomic move unsupported here: ${e.message}")
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    /** A push file's change set, or null (logged) if it is unreadable, damaged or too new. */
    fun readChangeSet(file: PushFile): ChangeSet? {
        val text = read(file.path) ?: return null
        return try {
            WireFormat.decode(text)
        } catch (e: MalformedSyncDataException) {
            Napier.w("Ignoring damaged sync file ${file.path.name}: ${e.message}", e)
            null
        } catch (e: UnsupportedSyncFormatException) {
            Napier.w("Ignoring ${file.path.name}: ${e.message}", e)
            null
        }
    }

    /** The compacted state in [text], or null (logged) if it is damaged or too new. */
    fun decodeState(text: String): CompactedState? =
        try {
            WireFormat.decodeState(text)
        } catch (e: MalformedSyncDataException) {
            Napier.w("Ignoring a damaged $STATE_FILE: ${e.message}", e)
            null
        } catch (e: UnsupportedSyncFormatException) {
            Napier.w("Ignoring $STATE_FILE: ${e.message}", e)
            null
        }
}
