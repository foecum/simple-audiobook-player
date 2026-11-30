package sap.desktop.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

/** A quiet panel at the foot of the chapter list: pause at the end of every chapter. */
@Composable
internal fun StopAtChapterEndSwitch(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(8.dp),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Pause at the end of each chapter",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = enabled,
                onCheckedChange = onChange,
                modifier = Modifier.testTag("stopAtChapterEnd"),
            )
        }
    }
}

/**
 * The chapters as rounded rows: the one playing is tinted with an accent bar and a thin line
 * showing how far through it you are. The list scrolls to keep the playing chapter in view.
 */
@Composable
internal fun ChapterList(
    state: ChapterUiState,
    onJumpTo: (Chapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.currentIndex) {
        if (state.currentIndex >=
            0
        ) {
            listState.animateScrollToItem((state.currentIndex - 1).coerceAtLeast(0))
        }
    }
    LazyColumn(
        modifier.fillMaxWidth().testTag("chapterList"),
        state = listState,
        contentPadding =
            androidx.compose.foundation.layout.PaddingValues(
                horizontal = 8.dp,
                vertical = 6.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(state.chapters, key = { _, chapter -> chapter.startMs }) { index, chapter ->
            val current = index == state.currentIndex
            ChapterRow(chapter, index, current, if (current) state.currentProgress else 0f) {
                onJumpTo(chapter)
            }
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: Chapter,
    index: Int,
    current: Boolean,
    progress: Float,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (current) colors.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("chapter-$index"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (current) colors.primary else Color.Transparent),
            )
            Text(
                chapterName(chapter, index),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
                color = if (current) colors.onPrimaryContainer else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                formatTime(chapter.startMs),
                style = MaterialTheme.typography.labelMedium,
                color = if (current) colors.onPrimaryContainer else colors.onSurfaceVariant,
            )
        }
        if (current) {
            LinearProgressIndicator(
                progress = { progress },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 14.dp,
                            top = 8.dp,
                        ).height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                trackColor = colors.primary.copy(alpha = 0.2f),
            )
        }
    }
}
