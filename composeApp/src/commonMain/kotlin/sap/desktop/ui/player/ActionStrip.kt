package sap.desktop.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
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
import sap.desktop.ui.formatSpeed
import sap.desktop.ui.formatTime

/** Sleep timer, bookmark and art buttons. [prefix] keeps test tags apart. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActionStrip(
    data: PlayerData,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    prefix: String = "",
    modifier: Modifier = Modifier,
) {
    val state = data.state
    val hasChapters = data.chapters.hasChapters
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SpeedButton(data.audio, actions, prefix)
        SleepTimerButton(hasChapters, actions, chapterActions, prefix)
        AudioButton(data.audio, actions, prefix)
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
private fun SpeedButton(
    audio: AudioUiState,
    actions: PlayerActions,
    prefix: String,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.testTag("${prefix}speed")) {
        Text(formatSpeed(audio.speed))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        PlayerActions.SPEED_PRESETS.forEach { preset ->
            val label = formatSpeed(preset)
            DropdownMenuItem(
                text = { Text(if (preset == audio.speed) "✓ $label" else label) },
                onClick = {
                    open = false
                    actions.onSpeed(preset)
                },
                modifier = Modifier.testTag("${prefix}speedOption-${label.removeSuffix("×")}"),
            )
        }
        DropdownMenuItem(
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { actions.onNudgeSpeed(-PlayerActions.SPEED_STEP) },
                        modifier = Modifier.testTag("${prefix}speedMinus"),
                    ) { Text("−0.05") }
                    Text(
                        formatSpeed(audio.speed),
                        modifier = Modifier.testTag("${prefix}speedValue"),
                    )
                    TextButton(
                        onClick = { actions.onNudgeSpeed(PlayerActions.SPEED_STEP) },
                        modifier = Modifier.testTag("${prefix}speedPlus"),
                    ) { Text("+0.05") }
                }
            },
            onClick = {},
        )
    }
}

@Composable
private fun AudioButton(
    audio: AudioUiState,
    actions: PlayerActions,
    prefix: String,
) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = {
        open = true
    }, modifier = Modifier.testTag("${prefix}audioMenu")) { Text("Audio") }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        Text("Volume boost", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        PlayerActions.BOOST_STEPS_DB.forEach { db ->
            val label = if (db == 0) "Off" else "+$db dB"
            DropdownMenuItem(
                text = { Text(if (db.toFloat() == audio.boostDb) "✓ $label" else label) },
                onClick = {
                    open = false
                    actions.onBoost(db.toFloat())
                },
                modifier = Modifier.testTag("${prefix}boostOption-$db"),
            )
        }
        Text(
            "Above +3 dB loud audio can distort.",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        DropdownMenuItem(
            text = { Text("Skip long silences") },
            leadingIcon = { Checkbox(checked = audio.skipSilence, onCheckedChange = null) },
            onClick = {
                open = false
                actions.onSkipSilence(!audio.skipSilence)
            },
            modifier = Modifier.testTag("${prefix}skipSilence"),
        )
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
