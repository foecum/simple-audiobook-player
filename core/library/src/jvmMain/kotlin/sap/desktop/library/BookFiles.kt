package sap.desktop.library

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path

/** An audio file of a book and how long it plays. */
public data class BookFile(
    val path: Path,
    val durationMs: Long,
    /** The file's title tag, if it has one. */
    val title: String? = null,
)

/** The book's files cannot be found or read. The message is fit to show the user. */
public class BookFilesException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Lists the audio files of a book on disk, in listening order. */
public class BookFiles(
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * @param folderPath the book's `folderPath`: a folder, or the file of a single-file book,
     * relative to [root].
     * @throws BookFilesException if nothing playable is there, e.g. an unmounted drive.
     */
    public suspend fun resolve(
        root: Path,
        folderPath: String,
    ): List<BookFile> =
        withContext(io) {
            val target = root.resolve(folderPath)
            val names =
                when {
                    Files.isRegularFile(target) -> listOf(target)
                    Files.isDirectory(target) -> folderFiles(target)
                    else -> throw BookFilesException(
                        "The book is not at $target. Is the drive mounted?",
                    )
                }
            val files = names.mapNotNull(::readOrNull)
            if (files.isEmpty()) throw BookFilesException("No playable audio files in $target.")
            files
        }

    /** The files of the folder book in [dir], found the same way the scanner grouped them. */
    private fun folderFiles(dir: Path): List<Path> {
        val audio =
            try {
                Files.newDirectoryStream(dir).use { stream ->
                    stream
                        .filter { !it.fileName.toString().startsWith(".") }
                        .filter {
                            Files.isRegularFile(it) &&
                                AudioFormats.isAudio(it.fileName.toString())
                        }.map { it.fileName.toString() }
                }
            } catch (e: java.io.IOException) {
                throw BookFilesException("Cannot read $dir: ${e.message}", e)
            }
        val group = BookGrouping.group(audio, isRoot = false).firstOrNull { !it.isSingleFile }
        return group?.files.orEmpty().map(dir::resolve)
    }

    private fun readOrNull(path: Path): BookFile? =
        try {
            TagReader.read(path).let { BookFile(path, it.durationMs, it.title) }
        } catch (e: UnreadableAudioException) {
            Napier.w("Skipping unreadable audio file $path", e)
            null
        }
}
