package sap.desktop.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sap.desktop.ui.art.ArtImage
import sap.desktop.ui.art.ArtStore
import sap.desktop.ui.art.rememberArt

private const val THUMBNAIL_PX = 256
private const val ROW_ART_PX = 96
private const val CAPTION_ALPHA = 0.6f
private const val SUBTLE_ALPHA = 0.8f

/** A cover tile with a frosted caption band: title and author, and a thin progress line. */
@Composable
internal fun BookTile(
    entry: BookEntry,
    art: ArtStore,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val book = entry.book
    val image = rememberArt(art, book, THUMBNAIL_PX)
    val shape = RoundedCornerShape(16.dp)
    val ring = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .border(if (selected) 3.dp else 0.dp, ring, shape)
            .clickable(onClick = onClick)
            .testTag("book-${book.id}"),
    ) {
        ArtImage(
            book,
            image,
            Modifier.fillMaxSize(),
            initialSize = MaterialTheme.typography.displaySmall.fontSize,
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = CAPTION_ALPHA))
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                book.title,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (book.completed) "Finished" else book.author.orEmpty(),
                color = Color.White.copy(alpha = SUBTLE_ALPHA),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.fraction > 0f && !book.completed) {
                LinearProgressIndicator(progress = {
                    entry.fraction
                }, modifier = Modifier.fillMaxWidth().height(3.dp))
            }
        }
    }
}

/** A compact list row: small cover, title, and author or progress. */
@Composable
internal fun BookRow(
    entry: BookEntry,
    art: ArtStore,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val book = entry.book
    val image = rememberArt(art, book, ROW_ART_PX)
    val shape = RoundedCornerShape(10.dp)
    val tint = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tint)
            .clickable(onClick = onClick)
            .padding(8.dp)
            .testTag("book-${book.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtImage(book, image, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f)) {
            Text(
                book.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.fraction > 0f && !book.completed) {
                LinearProgressIndicator(progress = {
                    entry.fraction
                }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp))
            } else {
                val subtitle = if (book.completed) "Finished" else book.author.orEmpty()
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
