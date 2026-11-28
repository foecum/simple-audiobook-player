package sap.desktop.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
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
import sap.desktop.playback.SleepTimerState
import sap.desktop.ui.formatTime

/** Sleep timer, bookmark and art buttons. [prefix] keeps test tags apart. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActionStrip(
    state: PlayerUiState,
    hasChapters: Boolean,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    prefix: String = "",
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SleepTimerButton(hasChapters, actions, chapterActions, prefix)
        OutlinedButton(
            onClick = actions.onAddBookmark,
            modifier = Modifier.testTag("${prefix}addBookmark"),
        ) {
            Text("Bookmark")
        }
        if (prefix.isEmpty()) ArtButton(actions)
        if (state.sleepTimer != SleepTimerState.Off) {
            Text(sleepText(state.sleepTimer), modifier = Modifier.testTag("${prefix}sleepStatus"))
            TextButton(
                onClick = actions.onCancelSleepTimer,
                modifier = Modifier.testTag("${prefix}sleepCancel"),
            ) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun SleepTimerButton(
    hasChapters: Boolean,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    prefix: String,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = {
        open = true
    }, modifier = Modifier.testTag("${prefix}sleepTimer")) { Text("Sleep timer") }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        PlayerActions.SLEEP_TIMER_MINUTES.forEach { minutes ->
            DropdownMenuItem(
                text = { Text("$minutes minutes") },
                onClick = {
                    open = false
                    actions.onStartSleepTimer(minutes)
                },
                modifier = Modifier.testTag("${prefix}sleepOption-$minutes"),
            )
        }
        if (hasChapters) {
            DropdownMenuItem(
                text = { Text("End of chapter") },
                onClick = {
                    open = false
                    chapterActions.onSleepAtChapterEnd()
                },
                modifier = Modifier.testTag("${prefix}sleepOption-chapter"),
            )
        }
    }
}

@Composable
private fun ArtButton(actions: PlayerActions) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true },
        modifier = Modifier.testTag("artMenu"),
    ) { Text("Art") }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        DropdownMenuItem(
            text = { Text("Choose image…") },
            onClick = {
                open = false
                actions.onChooseArt()
            },
            modifier = Modifier.testTag("artChoose"),
        )
        DropdownMenuItem(
            text = { Text("Use the book's own art") },
            onClick = {
                open = false
                actions.onClearArt()
            },
            modifier = Modifier.testTag("artClear"),
        )
    }
}

internal fun sleepText(timer: SleepTimerState): String =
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
