package sap.desktop.ui.waveform

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

private val BAR_WIDTH = 3.dp
private val BAR_GAP = 2.dp
private val WAVE_HEIGHT = 56.dp
private const val UNPLAYED_ALPHA = 0.35f
private const val PLACEHOLDER_HEIGHT = 0.12f
private const val PERCENT = 100

/** How many of [count] bars are in the played part for a [progress] from 0 to 1. */
internal fun playedBars(
    count: Int,
    progress: Float,
): Int = (progress.coerceIn(0f, 1f) * count).roundToInt().coerceIn(0, count)

/**
 * The loudness of the book as bars, the heard part in the accent colour. It only shows: it takes
 * no clicks, so seeking stays with the seek bar. Until the waveform is ready it is a thin flat
 * line, with a note while the audio is being analysed.
 */
@Composable
internal fun WaveformView(
    state: WaveformUiState,
    progress: Float,
    modifier: Modifier = Modifier,
    tag: String = "waveform",
) {
    val played = MaterialTheme.colorScheme.primary
    val unplayed = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = UNPLAYED_ALPHA)
    val description = "Waveform, ${(progress.coerceIn(0f, 1f) * PERCENT).roundToInt()}% played"
    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(WAVE_HEIGHT)
                .testTag(tag)
                .clearAndSetSemantics { contentDescription = description },
        ) {
            val barPx = BAR_WIDTH.toPx()
            val step = barPx + BAR_GAP.toPx()
            val count = max(1, (size.width / step).toInt())
            val heights = state.waveform?.bars(count) ?: FloatArray(count) { PLACEHOLDER_HEIGHT }
            val playedCount = playedBars(count, progress)
            val offset = (size.width - count * step + BAR_GAP.toPx()) / 2
            for (i in 0 until count) {
                val h = size.height * heights[i]
                drawRoundRect(
                    color = if (i < playedCount) played else unplayed,
                    topLeft = Offset(offset + i * step, (size.height - h) / 2),
                    size = Size(barPx, h),
                    cornerRadius = CornerRadius(barPx / 2),
                )
            }
        }
        if (state.analysing) {
            Text(
                "Analysing audio…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("${tag}Note"),
            )
        }
    }
}
