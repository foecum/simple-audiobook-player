package sap.desktop.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import sap.desktop.ui.player.ActionStrip
import sap.desktop.ui.player.ChapterActions
import sap.desktop.ui.player.PlayerActions
import sap.desktop.ui.player.PlayerData
import sap.desktop.ui.waveform.WaveformView

private val ONE_LINE_MIN_WIDTH = 900.dp

/**
 * The strip across the bottom of the wide layouts: the waveform, the speed, sleep timer,
 * bookmark, art and audio buttons, and the settings button. Narrower than 900 dp the waveform
 * gets a line of its own above the buttons.
 */
@Composable
internal fun BottomStrip(
    data: PlayerData,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    onOpenSettings: () -> Unit,
    ambient: Boolean,
) {
    Panel(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp), ambient) {
        BoxWithConstraints {
            val oneLine = maxWidth >= ONE_LINE_MIN_WIDTH
            val hasBook = data.state.book != null
            val wave = @Composable { m: Modifier ->
                if (hasBook) WaveformView(data.waveform, data.progress, m)
            }
            val buttons = @Composable { m: Modifier ->
                Row(
                    m,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (hasBook) {
                        ActionStrip(
                            data,
                            actions,
                            chapterActions,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    SettingsButton(onOpenSettings)
                }
            }
            if (oneLine) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    wave(Modifier.weight(1f).padding(end = 12.dp))
                    buttons(Modifier)
                }
            } else {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    wave(Modifier.fillMaxWidth())
                    buttons(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
internal fun SettingsButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = "Settings" }.testTag("settingsButton"),
    ) { Text("⚙") }
}
