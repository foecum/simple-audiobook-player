@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertTrue

class WaveformUiTest {
    @Test
    fun theWaveformShowsBelowTheControlsAtEveryWidth() {
        listOf(360 to 900, 800 to 900, 1400 to 900).forEach { (width, height) ->
            uiTest(width, height) {
                open("a")
                test.shows("waveform")
                val wave = test.bounds("waveform")
                assertTrue(
                    wave.left >= -0.5f && wave.right <= width + 0.5f,
                    "inside at $width: $wave",
                )
                assertTrue(wave.height >= 40f, "tall enough to read at $width")
                assertTrue(
                    wave.top > test.bounds("playPause").bottom - 1f,
                    "below the transport at $width",
                )
            }
        }
    }

    @Test
    fun itCannotBeClicked() =
        uiTest {
            open("a")
            test.shows("waveform")
            test.onNodeWithTag("waveform").assertHasNoClickAction()
            val before = models.player.state.value.positionMs
            test.onNodeWithTag("waveform").performClick()
            test.waitForIdle()
            kotlin.test.assertEquals(before, models.player.state.value.positionMs)
        }

    @Test
    fun itFollowsTheSameProgressAsTheSeekBar() =
        uiTest {
            open("a")
            test.shows("waveform")
            test.onNodeWithTag("waveform").assertContentDescriptionEquals("Waveform, 20% played")
            models.player.seekTo(50_000)
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching {
                    test
                        .onNodeWithTag(
                            "waveform",
                        ).assertContentDescriptionEquals("Waveform, 50% played")
                }.isSuccess
            }
            models.player.seekTo(100_000)
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching {
                    test
                        .onNodeWithTag(
                            "waveform",
                        ).assertContentDescriptionEquals("Waveform, 100% played")
                }.isSuccess
            }
        }

    @Test
    fun aNoteShowsWhileTheAudioIsAnalysedAndGoesWhenItIsReady() =
        uiTest {
            val gate = CompletableDeferred<Unit>()
            models.analyzer.gate = gate
            open("a")
            test.shows("waveformNote")
            gate.complete(Unit)
            test.hides("waveformNote")
            test.shows("waveform")
        }

    @Test
    fun aBookThatCannotBeAnalysedKeepsAQuietPlaceholderWithNoNote() =
        uiTest {
            models.analyzer.result = null
            open("a")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.analyzer.calls.isNotEmpty() }
            test.hides("waveformNote")
            test.shows("waveform")
        }

    @Test
    fun theImmersiveViewShowsItToo() =
        uiTest {
            open("a")
            test.tap("art")
            test.shows("immersive")
            test.shows("imm-waveform")
            test.onNodeWithTag("imm-waveform").assertHasNoClickAction()
            test
                .onNodeWithTag(
                    "imm-waveform",
                ).assertContentDescriptionEquals("Waveform, 20% played")
        }

    @Test
    fun withNoBookThereIsNoWaveform() =
        uiTest {
            test.hides("waveform")
        }
}
