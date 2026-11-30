@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpeedAndAudioUiTest {
    @Test
    fun theSpeedChipShowsTheCurrentSpeed() =
        uiTest {
            open("a")
            test.shows("speed")
            test.onNodeWithTag("speed").assertTextEquals("1×")
        }

    @Test
    fun choosingAPresetChangesTheSpeedAndRemembersIt() =
        uiTest {
            open("a")
            test.tap("speed")
            test.tap("speedOption-1.5")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.player.state.value.speed == 1.5f }
            test.onNodeWithTag("speed").assertTextEquals("1.5×")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runBlocking { db.progress.get("a")?.speed } ==
                    1.5f
            }
            assertEquals(1.0f, config.settings.playbackSpeed, "the default for new books stays")
        }

    @Test
    fun theFineAdjustmentStepsBySmallAmounts() =
        uiTest {
            open("a")
            test.tap("speed")
            test.shows("speedPlus")
            test.tap("speedPlus")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.player.state.value.speed == 1.05f }
            test.onNodeWithTag("speedValue", useUnmergedTree = true).assertTextEquals("1.05×")
            test.tap("speedMinus")
            test.tap("speedMinus")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.player.state.value.speed == 0.95f }
        }

    @Test
    fun eachBookKeepsItsOwnSpeedAndNewBooksUseTheDefault() =
        uiTest {
            open("a")
            test.tap("speed")
            test.tap("speedOption-2")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runBlocking { db.progress.get("a")?.speed } ==
                    2.0f
            }
            test.tap("book-b")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.player.state.value.bookId == "b" }
            assertEquals(
                1.0f,
                models.player.state.value.speed,
                "a book never played starts at the default from Settings",
            )
            test.tap("speed")
            test.tap("speedOption-1.25")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runBlocking { db.progress.get("b")?.speed } ==
                    1.25f
            }
            test.tap("book-a")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.player.state.value.bookId == "a" }
            assertEquals(
                2.0f,
                models.player.state.value.speed,
                "going back restores the first book's speed",
            )
        }

    @Test
    fun theAudioMenuSetsTheBoost() =
        uiTest {
            open("a")
            test.tap("audioMenu")
            test.tap("boostOption-3")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.volumeBoostDb == 3f }
            test.waitUntil(
                timeoutMillis = WAIT_MS,
            ) { models.player is sap.desktop.playback.FakePlayer }
            assertEquals(3f, (models.player as sap.desktop.playback.FakePlayer).volumeBoostDb)
            test.tap("audioMenu")
            test.tap("boostOption-0")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.volumeBoostDb == 0f }
        }

    @Test
    fun skipSilenceIsTurnedOnAndOffFromTheAudioMenu() =
        uiTest {
            open("a")
            test.tap("audioMenu")
            test.tap("skipSilence")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.skipSilence }
            test.tap("audioMenu")
            test.tap("skipSilence")
            test.waitUntil(timeoutMillis = WAIT_MS) { !config.settings.skipSilence }
        }

    @Test
    fun theImmersiveViewHasTheSameControls() =
        uiTest {
            open("a")
            test.tap("art")
            test.shows("immersive")
            test.shows("imm-speed")
            test.shows("imm-audioMenu")
            test.tap("imm-speed")
            test.tap("imm-speedOption-1.75")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.player.state.value.speed == 1.75f }
        }

    @Test
    fun theNewButtonsStayInsideTheWindowAtEveryWidth() {
        listOf(360, 480, 900, 1400).forEach { width ->
            uiTest(width, 900) {
                open("a")
                val tags = listOf("speed", "audioMenu", "sleepTimer", "addBookmark", "artMenu")
                tags.forEach { tag ->
                    val r = test.bounds(tag)
                    assertTrue(
                        r.left >= -0.5f && r.right <= width + 0.5f,
                        "$tag spans ${r.left}..${r.right} at $width dp",
                    )
                    assertTrue(
                        r.width >= 40f && r.height >= 36f,
                        "$tag is ${r.width}x${r.height} at $width dp",
                    )
                }
            }
        }
    }
}
