package sap.desktop.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sap.desktop.model.Bookmark
import sap.desktop.ui.TabItem
import sap.desktop.ui.UnderlineTabs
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
        UnderlineTabs(
            items =
                listOf(
                    TabItem("Chapters", "chaptersTab"),
                    TabItem("Bookmarks", "bookmarksTab"),
                ),
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (tab == 0) {
            if (chapters.hasChapters) {
                ChapterList(chapters, chapterActions.onJumpTo, Modifier.weight(1f))
                StopAtChapterEndSwitch(chapters.stopAtChapterEnd, chapterActions.onStopAtChapterEnd)
            } else {
                EmptyNote("This book has no chapters.", "noChapters")
            }
        } else {
            BookmarkList(bookmarks, actions)
        }
    }
}

@Composable
private fun EmptyNote(
    text: String,
    tag: String,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(20.dp).testTag(tag),
    )
}

@Composable
private fun BookmarkList(
    bookmarks: List<Bookmark>,
    actions: PlayerActions,
) {
    if (bookmarks.isEmpty()) {
        EmptyNote("No bookmarks yet. Press Bookmark while listening to add one.", "noBookmarks")
        return
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("bookmarkList"),
        contentPadding =
            androidx.compose.foundation.layout.PaddingValues(
                horizontal = 8.dp,
                vertical = 6.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(bookmarks, key = { it.id }) { bookmark ->
            BookmarkRow(
                bookmark,
                { actions.onJumpToBookmark(bookmark) },
            ) { actions.onDeleteBookmark(bookmark) }
        }
    }
}

@Composable
private fun BookmarkRow(
    bookmark: Bookmark,
    onJump: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onJump)
            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("bookmark-${bookmark.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            "⚑",
            color = colors.primary,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            bookmark.label ?: formatTime(bookmark.positionMs),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onDelete)
                .semantics { contentDescription = "Delete bookmark" }
                .testTag("deleteBookmark-${bookmark.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Text("✕", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}
