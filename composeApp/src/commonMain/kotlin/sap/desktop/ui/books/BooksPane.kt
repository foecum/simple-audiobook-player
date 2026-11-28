package sap.desktop.ui.books

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sap.desktop.model.LibraryView
import sap.desktop.platform.LibraryStatus
import sap.desktop.ui.art.ArtStore
import sap.desktop.ui.library.LibraryUiState

private const val PILL_PERCENT = 50

/** Search, shelves and the books themselves, as covers or as a list. */
@Composable
internal fun BooksPane(
    state: LibraryUiState,
    art: ArtStore,
    currentBookId: String?,
    actions: LibraryActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier.testTag("booksPane")) {
        when {
            !state.loaded -> Unit
            state.rootPath == null -> ChooseFolderPrompt(actions.onChooseFolder)
            else -> {
                FolderHeader(state, actions.onChooseFolder)
                SearchAndView(state, actions)
                ShelfTabs(state.tab, actions.onTab)
                Shelves(state, art, currentBookId, actions)
            }
        }
    }
}

@Composable
private fun ChooseFolderPrompt(onChooseFolder: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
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
private fun FolderHeader(
    state: LibraryUiState,
    onChooseFolder: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                state.rootPath.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
            Text(
                statusText(state.status),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("libraryStatus"),
            )
        }
        TextButton(
            onClick = onChooseFolder,
            modifier = Modifier.testTag("changeFolder"),
        ) { Text("Change") }
    }
}

@Composable
private fun SearchAndView(
    state: LibraryUiState,
    actions: LibraryActions,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = actions.onQuery,
            placeholder = { Text("Search") },
            singleLine = true,
            shape = RoundedCornerShape(PILL_PERCENT),
            modifier = Modifier.weight(1f).testTag("searchField"),
        )
        ViewToggle("▦", "viewThumbnails", state.view == LibraryView.THUMBNAILS) {
            actions.onView(LibraryView.THUMBNAILS)
        }
        ViewToggle(
            "☰",
            "viewList",
            state.view == LibraryView.LIST,
        ) { actions.onView(LibraryView.LIST) }
    }
}

@Composable
private fun ViewToggle(
    glyph: String,
    tag: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
        Text(
            glyph,
            color =
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShelfTabs(
    selected: ShelfTab,
    onTab: (ShelfTab) -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ShelfTab.entries.forEach { tab ->
            FilterChip(
                selected = tab == selected,
                onClick = { onTab(tab) },
                label = { Text(tab.label(), maxLines = 1) },
                modifier = Modifier.testTag("tab-$tab"),
            )
        }
    }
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
