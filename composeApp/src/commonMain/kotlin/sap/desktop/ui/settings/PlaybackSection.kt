package sap.desktop.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import sap.desktop.model.Settings
import sap.desktop.playback.MAX_BOOST_DB
import sap.desktop.playback.MAX_SPEED
import sap.desktop.playback.MIN_SPEED
import sap.desktop.ui.formatSpeed
import sap.desktop.ui.player.snapSpeed
import kotlin.math.roundToLong

private const val SPEED_STEPS = 49 // 0.5x to 3x in steps of 0.05
private const val REWIND_MAX_S = 60f
private const val REWIND_STEPS = 11 // every 5 s
private const val THRESHOLD_MAX_S = 300f
private const val THRESHOLD_STEPS = 19 // every 15 s
private const val BOOST_STEPS = 11 // every 0.5 dB
private const val MS_PER_SECOND = 1_000f

/** Playback defaults, all shared between devices. */
@Composable
internal fun PlaybackSection(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingSlider(
            "Default speed for new books",
            settings.playbackSpeed,
            SliderSpec(
                "settingSpeed",
                MIN_SPEED..MAX_SPEED,
                SPEED_STEPS,
                { formatSpeed(snapSpeed(it)) },
            ),
        ) { v -> onChange { it.copy(playbackSpeed = snapSpeed(v)) } }
        SettingSlider(
            "Volume boost (loud audio can distort)",
            settings.volumeBoostDb,
            SliderSpec("settingBoost", 0f..MAX_BOOST_DB, BOOST_STEPS, ::boostLabel),
        ) { v -> onChange { it.copy(volumeBoostDb = v) } }
        SettingSlider(
            "Rewind on resume",
            settings.autoRewindMs / MS_PER_SECOND,
            SliderSpec(
                "settingRewind",
                0f..REWIND_MAX_S,
                REWIND_STEPS,
                { rewindLabel(secondsToMs(it)) },
            ),
        ) { v -> onChange { it.copy(autoRewindMs = secondsToMs(v)) } }
        SettingSlider(
            "…after a pause of at least",
            settings.autoRewindThresholdMs / MS_PER_SECOND,
            SliderSpec("settingThreshold", 0f..THRESHOLD_MAX_S, THRESHOLD_STEPS, {
                thresholdLabel(secondsToMs(it))
            }),
        ) { v -> onChange { it.copy(autoRewindThresholdMs = secondsToMs(v)) } }
        SettingSwitch(
            "Skip long silences",
            settings.skipSilence,
            "settingSkipSilence",
        ) { on -> onChange { it.copy(skipSilence = on) } }
        SettingSwitch(
            "Pause at the end of each chapter",
            settings.stopAtChapterEnd,
            "settingStopAtChapterEnd",
        ) { on -> onChange { it.copy(stopAtChapterEnd = on) } }
        OutlinedButton(
            onClick = { onChange(::withDefaultPlayback) },
            modifier = Modifier.testTag("playbackReset"),
        ) { Text("Reset playback to defaults") }
    }
}

private fun secondsToMs(seconds: Float): Long = (seconds * MS_PER_SECOND).roundToLong()

/** [settings] with every playback setting back at its first-launch value. */
internal fun withDefaultPlayback(settings: Settings): Settings {
    val defaults = Settings.default(settings.deviceId, settings.updatedAt)
    return settings.copy(
        playbackSpeed = defaults.playbackSpeed,
        autoRewindMs = defaults.autoRewindMs,
        autoRewindThresholdMs = defaults.autoRewindThresholdMs,
        skipSilence = defaults.skipSilence,
        volumeBoostDb = defaults.volumeBoostDb,
        stopAtChapterEnd = defaults.stopAtChapterEnd,
    )
}

/** What a slider covers and how its value reads. */
private class SliderSpec(
    val tag: String,
    val range: ClosedFloatingPointRange<Float>,
    val steps: Int,
    val format: (Float) -> String,
)

/** A slider that shows its value while dragging and saves when the drag ends. */
@Composable
private fun SettingSlider(
    label: String,
    value: Float,
    spec: SliderSpec,
    onCommit: (Float) -> Unit,
) {
    var shown by remember(value) { mutableFloatStateOf(value) }
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(spec.format(shown), modifier = Modifier.testTag("${spec.tag}-value"))
        }
        Slider(
            value = shown,
            onValueChange = { shown = it },
            onValueChangeFinished = { onCommit(shown) },
            valueRange = spec.range,
            steps = spec.steps,
            modifier = Modifier.testTag(spec.tag),
        )
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    tag: String,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Switch(checked = checked, onCheckedChange = onChecked, modifier = Modifier.testTag(tag))
        Text(label)
    }
}
