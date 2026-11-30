package sap.desktop.ui.books

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.platform.LibraryStatus
import sap.desktop.ui.art.ArtStore

/** Search, shelves and the books themselves, as covers or as a list. */
@Composable
internal fun BooksPane(
    data: BooksPaneData,
    art: ArtStore,
    actions: LibraryActions,
    modifier: Modifier = Modifier,
) {
    val state = data.library
    Column(modifier.testTag("booksPane")) {
        if (data.showHeader) Header(actions.onOpenSettings)
        when {
            !state.loaded -> Unit
            state.rootPath == null -> ChooseFolderPrompt(actions.onChooseFolder)
            else -> {
                LibraryWarning(state.status, actions.onOpenSettings)
                TabsAndSearch(state, actions)
                Shelves(state, art, data.currentBookId, actions)
            }
        }
    }
}

@Composable
private fun Header(onOpenSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Library", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = onOpenSettings, modifier = Modifier.testTag("settingsButton")) {
            Text("⚙ Settings")
        }
    }
}

/** First run: the one place the folder is chosen outside Settings. */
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

/** Shown only when something is wrong with the library folder. */
@Composable
private fun LibraryWarning(
    status: LibraryStatus,
    onOpenSettings: () -> Unit,
) {
    val problem = status is LibraryStatus.RootUnavailable || status is LibraryStatus.Failed
    if (!problem) return
    Text(
        "Library folder unavailable. Open settings",
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.labelMedium,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenSettings)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("libraryWarning"),
    )
}
