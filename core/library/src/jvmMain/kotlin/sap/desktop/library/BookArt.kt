package sap.desktop.library

import org.jaudiotagger.audio.AudioFileIO
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** Where a book's own art can come from: an image next to it, or art inside its audio tags. */
public object BookArt {
    /** The cover image beside the book (chosen like the scanner does), or null. */
    public fun folderCover(
        root: Path,
        folderPath: String,
    ): Path? {
        val dir = bookDirectory(root, folderPath) ?: return null
        val images = listNames(dir).filter { AudioFormats.isImage(it) }
        return CoverPicker.pick(images)?.let(dir::resolve)
    }

    /**
     * The picture embedded in the book's first audio file, or null if there is none.
     * jaudiotagger throws many unchecked types on malformed files; art is optional.
     */
    @Suppress("TooGenericExceptionCaught")
    public fun embedded(
        root: Path,
        folderPath: String,
    ): ByteArray? {
        val target = root.resolve(folderPath)
        val file =
            if (Files.isRegularFile(target)) {
                target
            } else {
                firstAudioFile(target)
                    ?: return null
            }
        return try {
            AudioFileIO
                .read(file.toFile())
                .tag
                ?.firstArtwork
                ?.binaryData
        } catch (e: Exception) {
            io.github.aakira.napier.Napier
                .d("No readable embedded art in $file", e)
            null
        }
    }

    private fun bookDirectory(
        root: Path,
        folderPath: String,
    ): Path? {
        val target = root.resolve(folderPath)
        return when {
            Files.isDirectory(target) -> target
            Files.isRegularFile(target) -> target.parent
            else -> null
        }
    }

    private fun firstAudioFile(dir: Path): Path? {
        val audio =
            listNames(dir).filter {
                AudioFormats.isAudio(it) &&
                    Files.isRegularFile(dir.resolve(it))
            }
        val group = BookGrouping.group(audio, isRoot = false).firstOrNull { !it.isSingleFile }
        return group?.files?.firstOrNull()?.let(dir::resolve)
    }

    private fun listNames(dir: Path): List<String> =
        try {
            Files.newDirectoryStream(dir).use { stream ->
                stream.map { it.fileName.toString() }.filter { !it.startsWith(".") }
            }
        } catch (e: IOException) {
            io.github.aakira.napier.Napier
                .w("Cannot list $dir for cover art", e)
            emptyList()
        }
}
