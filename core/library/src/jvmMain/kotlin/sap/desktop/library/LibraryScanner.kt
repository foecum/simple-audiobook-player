package sap.desktop.library

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

/**
 * Walks a library folder and returns the audiobooks in it. Never writes to the library.
 * Unreadable files are skipped, logged, and reported in [ScanResult.problems].
 */
public class LibraryScanner(
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** @throws LibraryRootUnavailableException if [root] is not a readable directory. */
    public suspend fun scan(root: Path): ScanResult =
        withContext(io) {
            if (!Files.isDirectory(root)) throw LibraryRootUnavailableException(root.toString())
            val run = ScanRun(root)
            run.walk(root)
            ScanResult(run.books, run.problems)
        }
}

private class ScanRun(
    private val root: Path,
) {
    val books = mutableListOf<ScannedBook>()
    val problems = mutableListOf<ScanProblem>()

    suspend fun walk(dir: Path) {
        currentCoroutineContext().ensureActive()
        val entries = list(dir) ?: return
        val audio = entries.filter { Files.isRegularFile(it) && AudioFormats.isAudio(name(it)) }
        BookGrouping.group(audio.map(::name), isRoot = dir == root).forEach { group ->
            BookBuilder(root, dir, entries, ::report).build(group)?.let { books += it }
        }
        entries.filter { Files.isDirectory(it, LinkOption.NOFOLLOW_LINKS) }.forEach { walk(it) }
    }

    private fun list(dir: Path): List<Path>? =
        try {
            Files.newDirectoryStream(dir).use { stream ->
                stream
                    .filter {
                        !name(
                            it,
                        ).startsWith(".")
                    }.sortedWith(compareBy(NaturalOrder) { name(it) })
            }
        } catch (e: IOException) {
            if (dir == root) throw LibraryRootUnavailableException(root.toString(), e)
            report(dir, "Cannot list folder: ${e.message}", e)
            null
        }

    private fun report(
        path: Path,
        message: String,
        cause: Throwable? = null,
    ) {
        val relative = relativePath(root, path)
        Napier.w("Library scan problem at '$relative': $message", cause)
        problems += ScanProblem(relative, message)
    }
}

private fun name(path: Path): String = path.fileName.toString()

private fun relativePath(
    root: Path,
    path: Path,
): String = root.relativize(path).joinToString("/") { it.toString() }

/** Reads the files of one [BookGroup] and assembles a [ScannedBook]. */
private class BookBuilder(
    private val root: Path,
    private val dir: Path,
    private val entries: List<Path>,
    private val report: (Path, String, Throwable?) -> Unit,
) {
    fun build(group: BookGroup): ScannedBook? {
        val readable = group.files.mapNotNull { file -> readOrReport(file) }
        if (readable.isEmpty()) return null
        val tags = readable.map { it.second }
        val fallbackName =
            if (group.isSingleFile) {
                group.files.first().substringBeforeLast('.')
            } else {
                name(dir)
            }
        val allRead = readable.size == group.files.size
        return ScannedBook(
            folderPath =
                relativePath(
                    root,
                    if (group.isSingleFile) dir.resolve(group.files.first()) else dir,
                ),
            title =
                tags.firstNotNullOfOrNull { it.album }
                    ?: tags.firstNotNullOfOrNull { it.title } ?: fallbackName,
            author =
                tags.firstNotNullOfOrNull { it.albumArtist }
                    ?: tags.firstNotNullOfOrNull { it.artist },
            coverPath = findCover(group),
            durationMs = if (allRead) readable.sumOf { it.second.durationMs } else null,
            files = readable.map { it.first },
        )
    }

    private fun readOrReport(file: String): Pair<String, TagInfo>? =
        try {
            file to TagReader.read(dir.resolve(file))
        } catch (e: UnreadableAudioException) {
            report(dir.resolve(file), "Unreadable audio file", e)
            null
        }

    private fun findCover(group: BookGroup): String? {
        val images =
            entries
                .filter { Files.isRegularFile(it) && AudioFormats.isImage(name(it)) }
                .map(::name)
        if (!group.isSingleFile) return CoverPicker.pick(images)
        val stem = group.files.first().substringBeforeLast('.')
        val sameName = images.firstOrNull { it.substringBeforeLast('.').equals(stem, true) }
        val aloneInFolder = entries.count { AudioFormats.isAudio(name(it)) } == 1
        return sameName ?: if (aloneInFolder) CoverPicker.pick(images) else null
    }
}
