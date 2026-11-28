package sap.desktop.ui.art

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow
import sap.desktop.model.Book

/** Finds and caches a book's art, and lets the user set their own. */
internal interface ArtStore {
    /** Changes whenever any book's art changes, so screens reload. */
    val version: StateFlow<Int>

    /** The book's art scaled to fit [maxPx], or null if it has none. */
    suspend fun load(
        book: Book,
        maxPx: Int,
    ): ImageBitmap?

    /**
     * Uses the image at [sourcePath] for [bookId]. The file is copied; the original is untouched.
     *
     * @throws ArtException if the file cannot be read as an image
     */
    suspend fun setCustomArt(
        bookId: String,
        sourcePath: String,
    )

    /** Goes back to the book's own art. */
    suspend fun clearCustomArt(bookId: String)
}

/** Lets the user choose an image file. */
internal fun interface ImagePicker {
    /** The chosen image's absolute path, or null if the user cancelled. */
    suspend fun pick(startAt: String?): String?
}

/** The book's art, loaded off the UI thread, or null while loading or if it has none. */
@Composable
internal fun rememberArt(
    store: ArtStore,
    book: Book?,
    maxPx: Int,
): ImageBitmap? {
    val version by store.version.collectAsState()
    return produceState<ImageBitmap?>(null, book?.id, version, maxPx) {
        value = book?.let { store.load(it, maxPx) }
    }.value
}

/** A book's art filling its box, or a coloured tile with its initial if it has none. */
@Composable
internal fun ArtImage(
    book: Book,
    art: ImageBitmap?,
    modifier: Modifier = Modifier,
    initialSize: TextUnit = 28.sp,
) {
    if (art != null) {
        Image(art, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        val colors = tileColors(book.id)
        Box(modifier.background(colors.first), contentAlignment = Alignment.Center) {
            Text(
                book.title
                    .trim()
                    .firstOrNull()
                    ?.uppercase() ?: "?",
                color = colors.second,
                fontSize = initialSize,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Placeholder-tile colours (background, text), chosen by the book's id so they stay put. */
@Suppress("MagicNumber") // Palette values.
internal fun tileColors(id: String): Pair<Color, Color> {
    val palette =
        listOf(
            Color(0xFFCECBF6) to Color(0xFF3C3489),
            Color(0xFF9FE1CB) to Color(0xFF085041),
            Color(0xFFF5C4B3) to Color(0xFF712B13),
            Color(0xFFFAC775) to Color(0xFF633806),
            Color(0xFFB5D4F4) to Color(0xFF0C447C),
            Color(0xFFF4C0D1) to Color(0xFF72243E),
        )
    return palette[(id.hashCode() and Int.MAX_VALUE) % palette.size]
}
