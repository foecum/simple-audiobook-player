package sap.desktop.ui.player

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.unit.dp
import sap.desktop.model.Bookmark
import sap.desktop.playback.PlaybackState
import sap.desktop.playback.SleepTimerState
import sap.desktop.ui.formatTime

@Composable
internal fun PlayerScreen(
    state: PlayerUiState,
    chapters: ChapterUiState,
    bookmarks: List<Bookmark>,
    actions: PlayerActions,
    chapterActions: ChapterActions,
) {
    val book = state.book
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(
            onClick = actions.onBack,
            modifier = Modifier.testTag("back"),
        ) { Text("← Library") }
        if (book == null) return@Column
        Text(
            book.title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag("title"),
        )
        book.author?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        if (chapters.hasChapters) ChapterLine(chapters)
        Transport(state, chapters, actions, chapterActions)
        SleepTimerSection(state.sleepTimer, chapters.hasChapters, actions, chapterActions)
        if (chapters.hasChapters) {
            StopAtChapterEndSwitch(chapters.stopAtChapterEnd, chapterActions.onStopAtChapterEnd)
        }
        HorizontalDivider()
        ListTabs(chapters, bookmarks, actions, chapterActions)
    }
}

@Composable
private fun Transport(
    state: PlayerUiState,
    chapters: ChapterUiState,
    actions: PlayerActions,
    chapterActions: ChapterActions,
) {
    val duration = state.playback.durationMs
    Slider(
        value = state.playback.positionMs.toFloat(),
        onValueChange = { actions.onSeek(it.toLong()) },
        onValueChangeFinished = actions.onSeekFinished,
        valueRange = 0f..(duration ?: 1L).toFloat(),
        enabled = duration != null,
        modifier = Modifier.fillMaxWidth().testTag("seekBar"),
    )
    state.playback.error?.let { message ->
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("playerError"),
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatTime(state.playback.positionMs), modifier = Modifier.testTag("position"))
        Text(duration?.let { formatTime(it) } ?: "")
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chapters.hasChapters) {
            OutlinedButton(
                onClick = chapterActions.onPrevious,
                modifier = Modifier.testTag("previousChapter"),
            ) {
                Text("⏮ Chapter")
            }
        }
        Button(
            onClick = actions.onTogglePlay,
            enabled = state.canPlay,
            modifier = Modifier.testTag("playPause"),
        ) {
            val playing =
                state.playback.state.let {
                    it == PlaybackState.PLAYING ||
                        it == PlaybackState.FADING
                }
            Text(if (playing) "Pause" else "Play")
        }
        if (chapters.hasChapters) {
            OutlinedButton(
                onClick = chapterActions.onNext,
                enabled = chapters.currentIndex < chapters.chapters.lastIndex,
                modifier = Modifier.testTag("nextChapter"),
            ) {
                Text("Chapter ⏭")
            }
        }
    }
}

@Composable
private fun SleepTimerSection(
    timer: SleepTimerState,
    hasChapters: Boolean,
    actions: PlayerActions,
    chapterActions: ChapterActions,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var menuOpen by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("sleepTimer")) {
            Text("Sleep timer")
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            PlayerActions.SLEEP_TIMER_MINUTES.forEach { minutes ->
                DropdownMenuItem(
                    text = { Text("$minutes minutes") },
                    onClick = {
                        menuOpen = false
                        actions.onStartSleepTimer(minutes)
                    },
                    modifier = Modifier.testTag("sleepOption-$minutes"),
                )
            }
            if (hasChapters) {
                DropdownMenuItem(
                    text = { Text("End of chapter") },
                    onClick = {
                        menuOpen = false
                        chapterActions.onSleepAtChapterEnd()
                    },
                    modifier = Modifier.testTag("sleepOption-chapter"),
                )
            }
        }
        if (timer != SleepTimerState.Off) {
            Text(sleepText(timer), modifier = Modifier.testTag("sleepStatus"))
            TextButton(
                onClick = actions.onCancelSleepTimer,
                modifier = Modifier.testTag("sleepCancel"),
            ) {
                Text("Cancel")
            }
        }
    }
}

private fun sleepText(timer: SleepTimerState): String =
    when (timer) {
        SleepTimerState.Off -> ""
        is SleepTimerState.Running ->
            if (timer.atChapterEnd) {
                "Sleep at end of chapter (${formatTime(timer.remainingMs)})"
            } else {
                "Sleep in ${formatTime(timer.remainingMs)}"
            }
        SleepTimerState.Fading -> "Fading out…"
    }

@Composable
private fun ListTabs(
    chapters: ChapterUiState,
    bookmarks: List<Bookmark>,
    actions: PlayerActions,
    chapterActions: ChapterActions,
) {
    var tab by remember { mutableStateOf(if (chapters.hasChapters) 0 else 1) }
    if (chapters.hasChapters) {
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                modifier = Modifier.testTag("chaptersTab"),
            ) {
                Text("Chapters", modifier = Modifier.padding(12.dp))
            }
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                modifier = Modifier.testTag("bookmarksTab"),
            ) {
                Text("Bookmarks", modifier = Modifier.padding(12.dp))
            }
        }
    }
    if (chapters.hasChapters && tab == 0) {
        ChapterList(chapters, chapterActions.onJumpTo)
    } else {
        BookmarkSection(bookmarks, actions)
    }
}

@Composable
private fun BookmarkSection(
    bookmarks: List<Bookmark>,
    actions: PlayerActions,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Bookmarks", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(
            onClick = actions.onAddBookmark,
            modifier = Modifier.testTag("addBookmark"),
        ) {
            Text("Add bookmark")
        }
    }
    LazyColumn(Modifier.fillMaxWidth().testTag("bookmarkList")) {
        items(bookmarks, key = { it.id }) { bookmark ->
            Row(
                Modifier.fillMaxWidth().testTag("bookmark-${bookmark.id}"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    bookmark.label ?: formatTime(bookmark.positionMs),
                    modifier =
                        Modifier
                            .weight(1f)
                            .clickable { actions.onJumpToBookmark(bookmark) }
                            .padding(vertical = 8.dp),
                )
                TextButton(
                    onClick = { actions.onDeleteBookmark(bookmark) },
                    modifier = Modifier.testTag("deleteBookmark-${bookmark.id}"),
                ) {
                    Text("Delete")
                }
            }
        }
    }
}
