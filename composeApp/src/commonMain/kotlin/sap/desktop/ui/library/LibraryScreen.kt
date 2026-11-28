package sap.desktop.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.model.Book
import sap.desktop.platform.LibraryStatus
import sap.desktop.ui.formatTime

@Composable
internal fun LibraryScreen(
    state: LibraryUiState,
    onChooseFolder: () -> Unit,
    onOpenBook: (Book) -> Unit,
) {
    when {
        !state.loaded -> Unit
        state.rootPath == null -> ChooseFolderPrompt(onChooseFolder)
        else -> LibraryContent(state, onChooseFolder, onOpenBook)
    }
}

@Composable
private fun ChooseFolderPrompt(onChooseFolder: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Choose the folder that holds your audiobooks.")
        Button(onClick = onChooseFolder, modifier = Modifier.testTag("chooseFolder")) {
            Text("Choose library folder")
        }
    }
}

@Composable
private fun LibraryContent(
    state: LibraryUiState,
    onChooseFolder: () -> Unit,
    onOpenBook: (Book) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(state.rootPath.orEmpty(), style = MaterialTheme.typography.labelMedium)
                Text(
                    statusText(state.status),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("libraryStatus"),
                )
            }
            TextButton(onClick = onChooseFolder) { Text("Change folder") }
        }
        HorizontalDivider()
        if (state.books.isEmpty()) {
            Text(
                emptyText(state.status),
                modifier = Modifier.padding(24.dp).testTag("emptyLibrary"),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize().testTag("bookList")) {
                items(state.books, key = { it.id }) { book -> BookRow(book, onOpenBook) }
            }
        }
    }
}

@Composable
private fun BookRow(
    book: Book,
    onOpenBook: (Book) -> Unit,
) {
    val duration = book.durationMs
    ListItem(
        headlineContent = { Text(book.title) },
        supportingContent = book.author?.let { author -> { Text(author) } },
        trailingContent = {
            Text(
                when {
                    book.completed -> "Finished"
                    duration != null -> formatTime(duration)
                    else -> ""
                },
            )
        },
        modifier = Modifier.clickable { onOpenBook(book) }.testTag("book-${book.id}"),
    )
}

private fun statusText(status: LibraryStatus): String =
    when (status) {
        LibraryStatus.NoRoot -> ""
        LibraryStatus.Scanning -> "Scanning…"
        is LibraryStatus.Synced ->
            if (status.problems == 0) "Up to date" else "Up to date · ${status.problems} unreadable"
        is LibraryStatus.RootUnavailable -> "Folder unavailable: ${status.message}"
        is LibraryStatus.Failed -> "Not watching for changes: ${status.message}"
    }

private fun emptyText(status: LibraryStatus): String =
    when (status) {
        LibraryStatus.Scanning -> "Looking for audiobooks…"
        is LibraryStatus.RootUnavailable -> "The library folder cannot be read right now."
        else -> "No audiobooks found in this folder."
    }
