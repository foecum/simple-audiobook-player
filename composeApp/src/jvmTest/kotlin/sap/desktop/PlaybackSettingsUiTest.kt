@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import sap.desktop.model.LibraryView
import sap.desktop.model.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlaybackSettingsUiTest {
    private fun UiEnv.openSettings() {
        test.tap("settingsButton")
        test.shows("settingsPage")
    }

    private fun UiEnv.slide(
        tag: String,
        value: Float,
    ) {
        test.onNodeWithTag(tag).performScrollTo()
        test.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
    }

    private fun UiEnv.scrollTap(tag: String) {
        test.onNodeWithTag(tag).performScrollTo()
        test.tap(tag)
    }

    private fun UiEnv.until(condition: () -> Boolean) =
        test.waitUntil(timeoutMillis = WAIT_MS) {
            condition()
        }

    @Test
    fun theDefaultSpeedIsSavedAndShown() =
        uiTest {
            openSettings()
            slide("settingSpeed", 1.5f)
            until { config.settings.playbackSpeed == 1.5f }
            assertTrue(config.settings.updatedAt > 0, "it is a shared setting")
            test.onNodeWithTag("settingSpeed-value").assertTextEquals("1.5×")
        }

    @Test
    fun theVolumeBoostIsSavedAndReachesTheAudioMenuState() =
        uiTest {
            openSettings()
            slide("settingBoost", 3f)
            until { config.settings.volumeBoostDb == 3f }
            until { models.audio.state.value.boostDb == 3f }
            test.onNodeWithTag("settingBoost-value").assertTextEquals("+3 dB")
        }

    @Test
    fun autoRewindAndItsThresholdAreSavedInMilliseconds() =
        uiTest {
            openSettings()
            slide("settingRewind", 30f)
            until { config.settings.autoRewindMs == 30_000L }
            slide("settingThreshold", 60f)
            until { config.settings.autoRewindThresholdMs == 60_000L }
            test.onNodeWithTag("settingRewind-value").assertTextEquals("30 s")
            test.onNodeWithTag("settingThreshold-value").assertTextEquals("1 min")
        }

    @Test
    fun rewindZeroTurnsItOff() =
        uiTest {
            openSettings()
            slide("settingRewind", 0f)
            until { config.settings.autoRewindMs == 0L }
            test.onNodeWithTag("settingRewind-value").assertTextEquals("Off")
        }

    @Test
    fun theSwitchesSaveSkipSilenceAndStopAtChapterEnd() =
        uiTest {
            openSettings()
            scrollTap("settingSkipSilence")
            until { config.settings.skipSilence }
            until { models.audio.state.value.skipSilence }
            scrollTap("settingStopAtChapterEnd")
            until { config.settings.stopAtChapterEnd }
            scrollTap("settingStopAtChapterEnd")
            until { !config.settings.stopAtChapterEnd }
        }

    @Test
    fun resetPutsOnlyThePlaybackSettingsBack() =
        uiTest {
            models.settings.updateSynced {
                it.copy(
                    playbackSpeed = 2f,
                    autoRewindMs = 5_000,
                    autoRewindThresholdMs = 90_000,
                    skipSilence = true,
                    volumeBoostDb = 4f,
                    stopAtChapterEnd = true,
                    libraryRootPath = "/keep",
                )
            }
            until { config.settings.playbackSpeed == 2f }
            openSettings()
            scrollTap("playbackReset")
            until { config.settings.playbackSpeed == 1f }
            val defaults = Settings.default("x", 0)
            assertEquals(defaults.autoRewindMs, config.settings.autoRewindMs)
            assertEquals(defaults.autoRewindThresholdMs, config.settings.autoRewindThresholdMs)
            assertEquals(false, config.settings.skipSilence)
            assertEquals(0f, config.settings.volumeBoostDb)
            assertEquals(false, config.settings.stopAtChapterEnd)
            assertEquals("/keep", config.settings.libraryRootPath)
        }

    @Test
    fun sectionsSayWhetherTheyAreSharedOrLocal() =
        uiTest {
            openSettings()
            listOf("Appearance", "Playback").forEach {
                test.onNodeWithTag("scope-$it").assertTextEquals("Shared with your other devices")
            }
            listOf("Library", "Sync", "This device").forEach {
                test.onNodeWithTag("scope-$it").assertTextEquals("This device only")
            }
        }

    @Test
    fun theLibraryViewIsChosenHereAndStaysLocal() =
        uiTest {
            openSettings()
            scrollTap("libraryView-LIST")
            until { config.settings.libraryView == LibraryView.LIST }
            assertEquals(0L, config.settings.updatedAt, "the view is device-local")
        }

    @Test
    fun theDeviceIdIsShownAndCannotBeEdited() =
        uiTest {
            openSettings()
            test.onNodeWithTag("deviceId").performScrollTo()
            test.onNodeWithTag("deviceId").assertTextEquals(config.settings.deviceId)
            test
                .onNodeWithTag(
                    "deviceId",
                ).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.EditableText))
        }

    @Test
    fun theWholePageStaysInsideTheWindowAtEveryWidth() {
        listOf(360, 480, 800, 1400).forEach { width ->
            uiTest(width, 800) {
                openSettings()
                listOf(
                    "settingSpeed",
                    "settingBoost",
                    "settingRewind",
                    "settingThreshold",
                    "settingSkipSilence",
                    "playbackReset",
                    "libraryView-LIST",
                    "deviceId",
                ).forEach { tag ->
                    test.onNodeWithTag(tag).performScrollTo()
                    val r = test.bounds(tag)
                    assertTrue(
                        r.left >= -0.5f && r.right <= width + 0.5f,
                        "$tag is off-screen at $width dp",
                    )
                }
            }
        }
    }
}
