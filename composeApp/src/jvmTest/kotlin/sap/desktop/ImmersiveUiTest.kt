@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import kotlin.test.Test
import kotlin.test.assertTrue

class ImmersiveUiTest {
    private fun UiEnv.openImmersive() {
        open("a")
        test.tap("art")
        test.shows("immersive")
    }

    @Test
    fun clickingTheArtCoversTheWholeAppAndShowsTheControls() {
        listOf(1400 to 800, 800 to 800, 400 to 800).forEach { (width, height) ->
            uiTest(width, height) {
                openImmersive()
                test.onNodeWithTag("imm-title").assertTextEquals("Dune")
                test.shows("imm-seekBar")
                test.shows("imm-playPause")
                test.shows("imm-skipBack")
                val overlay = test.bounds("immersive")
                assertTrue(
                    overlay.width >= width - 1f && overlay.height >= height - 1f,
                    "covers $width x $height",
                )
                val controls = test.bounds("imm-playPause")
                assertTrue(
                    controls.left >= 0f && controls.right <= width + 0.5f,
                    "play button inside at $width",
                )
            }
        }
    }

    @Test
    fun playPauseWorksFromTheImmersiveView() =
        uiTest {
            openImmersive()
            test.onNodeWithTag("imm-playPause").assertContentDescriptionEquals("Play")
            test.tap("imm-playPause")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.playerModel.state.value.isPlaying }
        }

    @Test
    fun theBackButtonReturnsToTheDefaultScreenAndPlaybackContinues() =
        uiTest {
            openImmersive()
            test.tap("imm-playPause")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.playerModel.state.value.isPlaying }
            test.tap("immersiveClose")
            test.hides("immersive")
            test.shows("playerPane")
            assertTrue(models.playerModel.state.value.isPlaying)
        }

    @Test
    fun escapeClosesIt() =
        uiTest {
            openImmersive()
            test.onNodeWithTag("immersive").performKeyInput { pressKey(Key.Escape) }
            test.hides("immersive")
        }

    @Test
    fun clickingTheArtAgainClosesIt() =
        uiTest {
            openImmersive()
            test.tap("imm-art")
            test.hides("immersive")
        }

    @Test
    fun theImmersiveViewShowsTheChapterAndFollowsThePosition() =
        uiTest {
            openImmersive()
            test.shows("imm-chapterLine")
            test.onNodeWithTag("imm-position").assertTextEquals("0:20")
            models.player.seekTo(45_000)
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching {
                    test
                        .onNodeWithTag(
                            "imm-position",
                        ).assertTextEquals("0:45")
                }.isSuccess
            }
        }

    @Test
    fun withNothingLoadedThereIsNoArtToClick() =
        uiTest {
            test.hides("art")
            test.hides("immersive")
        }

    @Test
    fun itAlsoWorksInTheNarrowOnePaneLayout() =
        uiTest(400, 800) {
            open("a")
            test.tap("art")
            test.shows("immersive")
            test.tap("immersiveClose")
            test.hides("immersive")
            test.shows("playerPane")
        }
}
