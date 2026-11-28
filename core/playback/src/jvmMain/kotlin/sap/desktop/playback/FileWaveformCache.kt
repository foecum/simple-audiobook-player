package sap.desktop.playback

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Waveforms saved as small files, one per book, named by book id. Each file records a
 * fingerprint of the book's audio files (paths, sizes, modification times, durations), so a
 * changed book is analysed again. A file that cannot be read is ignored, never fatal.
 */
public class FileWaveformCache(
    private val dir: Path,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : WaveformCache {
    override suspend fun load(
        bookId: String,
        files: List<AudioFile>,
    ): Waveform? =
        withContext(io) {
            val file = fileFor(bookId)
            if (!Files.isRegularFile(file)) return@withContext null
            try {
                DataInputStream(Files.newInputStream(file).buffered()).use { input ->
                    val matches = input.readUTF() == MAGIC && input.readUTF() == fingerprint(files)
                    if (matches) {
                        Waveform(
                            ByteArray(input.readInt()).also { input.readFully(it) },
                        )
                    } else {
                        null
                    }
                }
            } catch (e: IOException) {
                Napier.w("Ignoring unreadable waveform file $file", e)
                null
            }
        }

    override suspend fun save(
        bookId: String,
        files: List<AudioFile>,
        waveform: Waveform,
    ) {
        withContext(io) {
            Files.createDirectories(dir)
            val target = fileFor(bookId)
            val temp = target.resolveSibling(target.fileName.toString() + ".tmp")
            DataOutputStream(Files.newOutputStream(temp).buffered()).use { out ->
                out.writeUTF(MAGIC)
                out.writeUTF(fingerprint(files))
                out.writeInt(waveform.levels.size)
                out.write(waveform.levels)
            }
            Files.move(
                temp,
                target,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }
    }

    private fun fileFor(bookId: String): Path = dir.resolve("$bookId.wf")

    private fun fingerprint(files: List<AudioFile>): String {
        val text =
            files.joinToString("\n") { f ->
                val file = java.io.File(f.path)
                "${f.path}|${file.length()}|${file.lastModified()}|${f.durationMs}"
            }
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") {
            "%02x".format(it)
        }
    }

    private companion object {
        /** Bump when the measurement changes, so old files are redone. */
        const val MAGIC = "sap-waveform-1"
    }
}
