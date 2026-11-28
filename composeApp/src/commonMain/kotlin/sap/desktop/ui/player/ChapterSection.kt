package sap.desktop.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.model.Chapter
import sap.desktop.ui.formatTime

/** "Chapter 3 of 12 · Title". */
internal fun chapterName(
    chapter: Chapter,
    index: Int,
): String = chapter.title ?: "Chapter ${index + 1}"

@Composable
internal fun ChapterLine(
    state: ChapterUiState,
    tag: String = "chapterLine",
) {
    val chapter = state.chapters.getOrNull(state.currentIndex) ?: return
    val position = "Chapter ${state.currentIndex + 1} of ${state.chapters.size}"
    Text(
        chapter.title?.let { "$position · $it" } ?: position,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
internal fun StopAtChapterEndSwitch(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = enabled,
            onCheckedChange = onChange,
            modifier = Modifier.testTag("stopAtChapterEnd"),
        )
        Text("Stop at the end of each chapter")
    }
}

@Composable
internal fun ChapterList(
    state: ChapterUiState,
    onJumpTo: (Chapter) -> Unit,
) {
    val highlight = MaterialTheme.colorScheme.secondaryContainer
    LazyColumn(Modifier.fillMaxWidth().testTag("chapterList")) {
        itemsIndexed(state.chapters, key = { _, chapter -> chapter.startMs }) { index, chapter ->
            val current = index == state.currentIndex
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (current) highlight else Color.Transparent)
                    .clickable { onJumpTo(chapter) }
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .testTag("chapter-$index"),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(chapterName(chapter, index), modifier = Modifier.weight(1f))
                Text(formatTime(chapter.startMs))
            }
        }
    }
}
