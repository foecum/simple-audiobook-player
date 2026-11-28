package sap.desktop.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import sap.desktop.ui.formatTime

/** Seek bar with the position and the length underneath. [prefix] keeps test tags apart. */
@Composable
internal fun SeekRow(
    state: PlayerUiState,
    actions: PlayerActions,
    prefix: String = "",
) {
    val duration = state.playback.durationMs
    Slider(
        value = state.playback.positionMs.toFloat(),
        onValueChange = { actions.onSeek(it.toLong()) },
        onValueChangeFinished = actions.onSeekFinished,
        valueRange = 0f..(duration ?: 1L).toFloat(),
        enabled = duration != null,
        modifier = Modifier.fillMaxWidth().testTag("${prefix}seekBar"),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            formatTime(state.playback.positionMs),
            modifier = Modifier.testTag("${prefix}position"),
        )
        Text(duration?.let { formatTime(it) } ?: "")
    }
}

/** Previous chapter, skip back, play or pause, skip forward, next chapter. */
@Composable
internal fun TransportControls(
    state: PlayerUiState,
    chapters: ChapterUiState,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    prefix: String = "",
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chapters.hasChapters) {
            ControlButton(
                "⏮",
                "Previous chapter",
                "${prefix}previousChapter",
                true,
                chapterActions.onPrevious,
            )
        }
        ControlButton("−30", "Back 30 seconds", "${prefix}skipBack", true) {
            actions.onSkip(-PlayerActions.SKIP_MS)
        }
        FilledIconButton(
            onClick = actions.onTogglePlay,
            enabled = state.canPlay,
            modifier =
                Modifier
                    .size(64.dp)
                    .testTag("${prefix}playPause")
                    .semantics { contentDescription = if (state.isPlaying) "Pause" else "Play" },
        ) {
            Text(if (state.isPlaying) "⏸" else "▶", style = MaterialTheme.typography.titleLarge)
        }
        ControlButton("+30", "Forward 30 seconds", "${prefix}skipForward", true) {
            actions.onSkip(PlayerActions.SKIP_MS)
        }
        if (chapters.hasChapters) {
            val hasNext = chapters.currentIndex < chapters.chapters.lastIndex
            ControlButton(
                "⏭",
                "Next chapter",
                "${prefix}nextChapter",
                hasNext,
                chapterActions.onNext,
            )
        }
    }
}

@Composable
private fun ControlButton(
    label: String,
    description: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(tag).semantics { contentDescription = description },
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}
