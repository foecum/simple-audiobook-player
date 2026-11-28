package sap.desktop.ui.books

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.model.LibraryView
import sap.desktop.platform.LibraryStatus
import sap.desktop.ui.art.ArtStore
import sap.desktop.ui.library.LibraryUiState

private val MIN_TILE_WIDTH = 120.dp

@Composable
internal fun Shelves(
    state: LibraryUiState,
    art: ArtStore,
    currentBookId: String?,
    actions: LibraryActions,
) {
    val empty = emptyMessage(state)
    if (empty != null) {
        Text(empty.first, Modifier.padding(24.dp).testTag(empty.second))
        return
    }
    val columns =
        if (state.view ==
            LibraryView.THUMBNAILS
        ) {
            GridCells.Adaptive(MIN_TILE_WIDTH)
        } else {
            GridCells.Fixed(1)
        }
    LazyVerticalGrid(
        columns = columns,
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().testTag("bookList"),
    ) {
        state.sections.forEach { section -> shelf(state, section, art, currentBookId, actions) }
    }
}

private fun LazyGridScope.shelf(
    state: LibraryUiState,
    section: BookSection,
    art: ArtStore,
    currentBookId: String?,
    actions: LibraryActions,
) {
    val showHeader = state.tab == ShelfTab.ALL
    val collapsed =
        showHeader &&
            section.shelf == Shelf.COMPLETED &&
            !state.completedExpanded &&
            state.query.isBlank()
    if (showHeader) {
        item(key = "shelf-${section.shelf}", span = { GridItemSpan(maxLineSpan) }) {
            ShelfHeader(section, collapsed, actions.onToggleCompleted)
        }
    }
    if (collapsed) return
    items(section.entries.size, key = { section.entries[it].book.id }) { index ->
        val entry = section.entries[index]
        val selected = entry.book.id == currentBookId
        if (state.view == LibraryView.THUMBNAILS) {
            BookTile(entry, art, selected) { actions.onOpen(entry.book) }
        } else {
            BookRow(entry, art, selected) { actions.onOpen(entry.book) }
        }
    }
}

@Composable
private fun ShelfHeader(
    section: BookSection,
    collapsed: Boolean,
    onToggleCompleted: () -> Unit,
) {
    val toggles = section.shelf == Shelf.COMPLETED
    Row(
        Modifier
            .fillMaxWidth()
            .let { if (toggles) it.clickable(onClick = onToggleCompleted) else it }
            .padding(top = 8.dp)
            .testTag("shelf-${section.shelf}"),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "${section.shelf.label()} · ${section.entries.size}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (toggles) {
            Text(
                if (collapsed) "Show" else "Hide",
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** The message (and its test tag) when there is nothing to list, or null. */
private fun emptyMessage(state: LibraryUiState): Pair<String, String>? =
    when {
        state.totalBooks == 0 && state.status == LibraryStatus.Scanning ->
            "Looking for audiobooks…" to
                "emptyLibrary"
        state.totalBooks == 0 && state.status is LibraryStatus.RootUnavailable ->
            "The library folder cannot be read right now." to "emptyLibrary"
        state.totalBooks == 0 -> "No audiobooks found in this folder." to "emptyLibrary"
        state.sections.isEmpty() && state.query.isNotBlank() ->
            "No books match “${state.query.trim()}”." to
                "noResults"
        state.sections.isEmpty() -> "Nothing here yet." to "emptyShelf"
        else -> null
    }

internal fun ShelfTab.label(): String =
    when (this) {
        ShelfTab.ALL -> "All"
        ShelfTab.IN_PROGRESS -> "In progress"
        ShelfTab.NOT_STARTED -> "Not started"
        ShelfTab.COMPLETED -> "Completed"
    }

private fun Shelf.label(): String =
    when (this) {
        Shelf.IN_PROGRESS -> "In progress"
        Shelf.NOT_STARTED -> "Not started"
        Shelf.COMPLETED -> "Completed"
    }
