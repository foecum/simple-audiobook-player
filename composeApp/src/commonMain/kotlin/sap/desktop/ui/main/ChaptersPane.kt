package sap.desktop.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sap.desktop.model.Bookmark
import sap.desktop.ui.formatTime
import sap.desktop.ui.player.ChapterActions
import sap.desktop.ui.player.ChapterList
import sap.desktop.ui.player.ChapterUiState
import sap.desktop.ui.player.PlayerActions
import sap.desktop.ui.player.StopAtChapterEndSwitch

/** Chapters and bookmarks of the open book, as two tabs. */
@Composable
internal fun ChaptersPane(
    chapters: ChapterUiState,
    bookmarks: List<Bookmark>,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableStateOf(0) }
    Column(modifier.testTag("chaptersPane")) {
        TabRow(
            selectedTabIndex = tab,
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
        ) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                modifier = Modifier.testTag("chaptersTab"),
            ) {
                Text("Chapters", Modifier.padding(12.dp))
            }
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                modifier = Modifier.testTag("bookmarksTab"),
            ) {
                Text("Bookmarks", Modifier.padding(12.dp))
            }
        }
        if (tab == 0) {
            if (chapters.hasChapters) {
                StopAtChapterEndSwitch(chapters.stopAtChapterEnd, chapterActions.onStopAtChapterEnd)
                ChapterList(chapters, chapterActions.onJumpTo)
            } else {
                Text("This book has no chapters.", Modifier.padding(16.dp).testTag("noChapters"))
            }
        } else {
            BookmarkList(bookmarks, actions)
        }
    }
}

@Composable
private fun BookmarkList(
    bookmarks: List<Bookmark>,
    actions: PlayerActions,
) {
    if (bookmarks.isEmpty()) {
        Text("No bookmarks yet.", Modifier.padding(16.dp).testTag("noBookmarks"))
        return
    }
    LazyColumn(Modifier.fillMaxSize().testTag("bookmarkList")) {
        items(bookmarks, key = { it.id }) { bookmark ->
            Row(
                Modifier.fillMaxWidth().testTag("bookmark-${bookmark.id}"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    bookmark.label ?: formatTime(bookmark.positionMs),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .weight(
                                1f,
                            ).clickable { actions.onJumpToBookmark(bookmark) }
                            .padding(12.dp),
                )
                TextButton(onClick = {
                    actions.onDeleteBookmark(bookmark)
                }, modifier = Modifier.testTag("deleteBookmark-${bookmark.id}")) {
                    Text("Delete")
                }
            }
        }
    }
}
