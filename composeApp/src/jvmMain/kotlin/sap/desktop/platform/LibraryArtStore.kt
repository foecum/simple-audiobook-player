package sap.desktop.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import sap.desktop.library.BookArt
import sap.desktop.model.Book
import sap.desktop.ui.art.ArtException
import sap.desktop.ui.art.ArtStore
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import kotlin.math.max
import kotlin.math.roundToInt

private const val CACHE_SIZE = 200
private const val LOAD_FACTOR = 0.75f

/**
 * Art from, in order: an image the user chose for the book (kept in [coversDir], so the library
 * folder is never touched), the image beside the book, art embedded in its audio tags. Decoded
 * images are scaled down to what the screen needs and kept in a small in-memory cache.
 */
internal class LibraryArtStore(
    private val settings: SettingsHolder,
    private val coversDir: Path,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ArtStore {
    private val mutableVersion = MutableStateFlow(0)
    override val version: StateFlow<Int> = mutableVersion.asStateFlow()

    private val cache =
        object : LinkedHashMap<String, ImageBitmap>(CACHE_SIZE, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) =
                size > CACHE_SIZE
        }

    override suspend fun load(
        book: Book,
        maxPx: Int,
    ): ImageBitmap? =
        withContext(io) {
            val key = "${book.id}@$maxPx#${version.value}"
            synchronized(cache) { cache[key] }
                ?: bytesFor(book)?.let { decode(it, maxPx) }?.also {
                    synchronized(cache) {
                        cache[key] =
                            it
                    }
                }
        }

    override suspend fun setCustomArt(
        bookId: String,
        sourcePath: String,
    ) {
        withContext(io) {
            val source = Paths.get(sourcePath)
            val bytes =
                try {
                    Files.readAllBytes(source)
                } catch (e: java.io.IOException) {
                    throw ArtException("Cannot read ${source.fileName}.", e)
                }
            decode(bytes, SMALLEST_CHECK_PX)
                ?: throw ArtException("${source.fileName} is not an image the app can show.")
            Files.createDirectories(coversDir)
            deleteCustom(bookId)
            val extension =
                source.fileName
                    .toString()
                    .substringAfterLast('.', "img")
                    .lowercase()
            Files.copy(
                source,
                coversDir.resolve("$bookId.$extension"),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        mutableVersion.value += 1
    }

    override suspend fun clearCustomArt(bookId: String) {
        withContext(io) { deleteCustom(bookId) }
        mutableVersion.value += 1
    }

    private fun customFile(bookId: String): Path? =
        if (!Files.isDirectory(coversDir)) {
            null
        } else {
            Files.newDirectoryStream(coversDir, "$bookId.*").use { it.firstOrNull() }
        }

    private fun deleteCustom(bookId: String) {
        customFile(bookId)?.let(Files::deleteIfExists)
    }

    private fun bytesFor(book: Book): ByteArray? {
        val root =
            settings.settings.value
                ?.libraryRootPath
                ?.let(Paths::get)
        return customFile(book.id)?.let(Files::readAllBytes)
            ?: root?.let { BookArt.folderCover(it, book.folderPath) }?.let(Files::readAllBytes)
            ?: root?.let { BookArt.embedded(it, book.folderPath) }
    }

    // Skia throws a few unchecked types for undecodable data; art is optional.
    @Suppress("TooGenericExceptionCaught")
    private fun decode(
        bytes: ByteArray,
        maxPx: Int,
    ): ImageBitmap? =
        try {
            val image = Image.makeFromEncoded(bytes)
            val scale = maxPx.toFloat() / max(image.width, image.height)
            if (scale >= 1f) image.toComposeImageBitmap() else scaled(image, scale)
        } catch (e: Exception) {
            Napier.w("Cannot decode art", e)
            null
        }

    private fun scaled(
        image: Image,
        scale: Float,
    ): ImageBitmap {
        val width = (image.width * scale).roundToInt().coerceAtLeast(1)
        val height = (image.height * scale).roundToInt().coerceAtLeast(1)
        val surface = Surface.makeRasterN32Premul(width, height)
        surface.canvas.drawImageRect(
            image,
            Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
            Rect.makeWH(width.toFloat(), height.toFloat()),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR),
            null,
            true,
        )
        return surface.makeImageSnapshot().toComposeImageBitmap()
    }

    private companion object {
        const val SMALLEST_CHECK_PX = 64
    }
}
