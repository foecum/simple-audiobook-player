package sap.desktop.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.ui.formatTime

@Composable
internal fun PlayerScreen(
    state: PlayerUiState,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    onBack: () -> Unit,
) {
    val book = state.book
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.testTag("back")) { Text("← Library") }
        if (book == null) return@Column
        Text(
            book.title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag("title"),
        )
        book.author?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        val duration = state.playback.durationMs
        Slider(
            value = state.playback.positionMs.toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            onValueChangeFinished = onSeekFinished,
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
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onTogglePlay,
                enabled = state.canPlay,
                modifier = Modifier.testTag("playPause"),
            ) {
                Text(if (state.isPlaying) "Pause" else "Play")
            }
        }
    }
}
