package sap.desktop.platform

import sap.desktop.library.BookFiles
import sap.desktop.library.BookFilesException
import sap.desktop.model.Book
import sap.desktop.playback.AudioFile
import sap.desktop.playback.BookSource
import sap.desktop.playback.BookUnavailableException
import java.nio.file.Paths

/** Finds a book's files under the library folder saved in the settings. */
internal class LibraryBookSource(
    private val config: ConfigStore,
    private val files: BookFiles = BookFiles(),
) : BookSource {
    override suspend fun files(book: Book): List<AudioFile> {
        val root =
            config.load().libraryRootPath
                ?: throw BookUnavailableException("No library folder is chosen.")
        try {
            return files.resolve(Paths.get(root), book.folderPath).map {
                AudioFile(it.path.toString(), it.durationMs, it.title)
            }
        } catch (e: BookFilesException) {
            throw BookUnavailableException(e.message.orEmpty(), e)
        }
    }
}
