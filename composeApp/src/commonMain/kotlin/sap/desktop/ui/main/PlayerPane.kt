package sap.desktop.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sap.desktop.ui.art.ArtImage
import sap.desktop.ui.player.ActionStrip
import sap.desktop.ui.player.ChapterActions
import sap.desktop.ui.player.ChapterLine
import sap.desktop.ui.player.ChapterUiState
import sap.desktop.ui.player.PlayerActions
import sap.desktop.ui.player.PlayerData
import sap.desktop.ui.player.PlayerUiState
import sap.desktop.ui.player.SeekRow
import sap.desktop.ui.player.TransportControls
import sap.desktop.ui.waveform.WaveformView

private val MAX_ART = 300.dp

/** The main player: art, title, seek bar, controls and the buttons under them. */
@Composable
internal fun PlayerPane(
    data: PlayerData,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    modifier: Modifier = Modifier,
    below: @Composable () -> Unit = {},
) {
    val (state, chapters, art) = data
    val book = state.book
    Column(
        modifier.testTag("playerPane").verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (book == null) {
            Text(
                "Pick a book from your library to start listening.",
                Modifier.padding(24.dp).testTag("emptyPlayer"),
            )
            return@Column
        }
        BoxWithConstraints(Modifier.padding(bottom = 12.dp)) {
            val side = if (maxWidth < MAX_ART) maxWidth else MAX_ART
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                ArtImage(
                    book,
                    art,
                    Modifier
                        .padding(10.dp)
                        .size(side - 20.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = actions.onOpenImmersive)
                        .testTag("art"),
                    initialSize = MaterialTheme.typography.displayLarge.fontSize,
                )
            }
        }
        TitleBlock(state, chapters)
        SeekRow(state, actions)
        TransportControls(state, chapters, actions, chapterActions)
        data.notice?.let { Notice(it, actions.onDismissNotice) }
        below()
    }
}

/** Title, author, and the chapter line. Long text wraps to two lines, then truncates. */
@Composable
internal fun TitleBlock(
    state: PlayerUiState,
    chapters: ChapterUiState,
    prefix: String = "",
) {
    val book = state.book ?: return
    Text(
        book.title,
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("${prefix}title"),
    )
    book.author?.let {
        Text(
            it,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (chapters.hasChapters) ChapterLine(chapters, "${prefix}chapterLine")
    state.playback.error?.let { message ->
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("${prefix}playerError"),
        )
    }
}

@Composable
private fun Notice(
    message: String,
    onDismiss: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("notice")) {
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f, fill = false),
        )
        TextButton(onClick = onDismiss) { Text("Dismiss") }
    }
}

/** The buttons and waveform that sit under the player when there is no bottom strip. */
@Composable
internal fun PlayerExtras(
    data: PlayerData,
    actions: PlayerActions,
    chapterActions: ChapterActions,
) {
    if (data.state.book == null) return
    ActionStrip(data, actions, chapterActions, modifier = Modifier.fillMaxWidth())
    WaveformView(data.waveform, data.progress, Modifier.padding(top = 12.dp))
}
