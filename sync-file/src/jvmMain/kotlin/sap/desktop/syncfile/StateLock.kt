package sap.desktop.syncfile

import io.github.aakira.napier.Napier
import kotlinx.coroutines.delay
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/** The `state.lock` file: created exclusively, holding its creation time, stale after 60 s. */
internal class StateLock(
    private val folder: Path,
    private val nowMs: () -> Long,
    private val attempts: Int = DEFAULT_ATTEMPTS,
    private val backoffMs: Long = DEFAULT_BACKOFF_MS,
) {
    private val file: Path get() = folder.resolve(LockfilePolicy.FILE_NAME)

    /** Runs [block] holding the lock; returns null if the lock stayed held by someone else. */
    suspend fun <T> withLock(block: () -> T): T? {
        if (!acquire()) return null
        return try {
            block()
        } finally {
            Files.deleteIfExists(file)
        }
    }

    private suspend fun acquire(): Boolean {
        repeat(attempts) { attempt ->
            if (tryCreate()) return true
            if (attempt < attempts - 1) delay(backoffMs * (attempt + 1))
        }
        Napier.i("The sync lock is held by another device; skipping this time")
        return false
    }

    private fun tryCreate(): Boolean {
        val created = createExclusively()
        if (created) return true
        if (!isStale()) return false
        Napier.w("Breaking a stale sync lock")
        Files.deleteIfExists(file)
        return createExclusively()
    }

    private fun createExclusively(): Boolean =
        try {
            Files.writeString(file, nowMs().toString(), StandardOpenOption.CREATE_NEW)
            true
        } catch (e: FileAlreadyExistsException) {
            Napier.d("Sync lock exists: ${e.message}")
            false
        }

    private fun isStale(): Boolean =
        try {
            // An unreadable or half-written lock counts as just taken, never as stale.
            val createdAt = Files.readString(file).trim().toLongOrNull()
            createdAt != null && LockfilePolicy.isStale(createdAt, nowMs())
        } catch (e: IOException) {
            Napier.d("Cannot read the sync lock: ${e.message}")
            false
        }

    private companion object {
        const val DEFAULT_ATTEMPTS = 4
        const val DEFAULT_BACKOFF_MS = 250L
    }
}
