@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import sap.desktop.model.Accent
import sap.desktop.model.Theme
import sap.desktop.platform.LibraryStatus
import sap.desktop.ui.settings.APP_VERSION
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsPageUiTest {
    private fun UiEnv.openSettings() {
        test.tap("settingsButton")
        test.shows("settingsPage")
    }

    @Test
    fun theMainScreenHasNoFolderOrThemeControls() =
        uiTest {
            test.shows("booksPane")
            test.hides("changeFolder")
            test.hides("themeMenuButton")
            test.hides("libraryPath")
            test.hides("libraryStatus")
            test.hides("settingsPage")
        }

    @Test
    fun theGearOpensSettingsAndBackReturns() =
        uiTest {
            openSettings()
            test.shows("settingsBack")
            test.tap("settingsBack")
            test.hides("settingsPage")
            test.shows("booksPane")
        }

    @Test
    fun escapeClosesSettings() =
        uiTest {
            openSettings()
            test.onNodeWithTag("settingsPage").performKeyInput { pressKey(Key.Escape) }
            test.hides("settingsPage")
        }

    @Test
    fun showsTheLibraryFolderAndItsStatus() =
        uiTest {
            openSettings()
            test.onNodeWithTag("libraryPath").assertTextEquals("/lib")
            test.onNodeWithTag("libraryStatus").assertTextEquals("Up to date")
        }

    @Test
    fun changingTheFolderSavesItAndShowsIt() =
        uiTest {
            openSettings()
            models.folderPicker.answer = "/more-books"
            test.tap("changeFolder")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                config.settings.libraryRootPath ==
                    "/more-books"
            }
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching {
                    test
                        .onNodeWithTag(
                            "libraryPath",
                        ).assertTextEquals("/more-books")
                }.isSuccess
            }
            assertEquals(0L, config.settings.updatedAt, "the folder is device-local, not synced")
        }

    @Test
    fun cancellingTheFolderChooserChangesNothing() =
        uiTest {
            openSettings()
            models.folderPicker.answer = null
            test.tap("changeFolder")
            test.waitForIdle()
            assertEquals("/lib", config.settings.libraryRootPath)
        }

    @Test
    fun theStatusFollowsTheWatcher() =
        uiTest {
            openSettings()
            models.status.current.value = LibraryStatus.RootUnavailable("not mounted")
            test.waitUntil(timeoutMillis = WAIT_MS) {
                runCatching {
                    test
                        .onNodeWithTag(
                            "libraryStatus",
                        ).assertTextEquals("Folder unavailable: not mounted")
                }.isSuccess
            }
        }

    @Test
    fun theModeIsChosenHereAndSaved() =
        uiTest {
            openSettings()
            test.tap("themeMode-DARK")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.theme == Theme.DARK }
            assertTrue(config.settings.updatedAt > 0, "a synced setting bumps updatedAt")
            test.tap("themeMode-LIGHT")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.theme == Theme.LIGHT }
        }

    @Test
    fun theAccentAndTheCoverTintAreChosenHere() =
        uiTest {
            openSettings()
            test.tap("themeAccent-TEAL")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.accent == Accent.TEAL }
            test.tap("themeAmbient")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.ambientBackground }
            test.tap("themeAmbient")
            test.waitUntil(timeoutMillis = WAIT_MS) { !config.settings.ambientBackground }
        }

    @Test
    fun aboutShowsTheLogoAndTheVersion() =
        uiTest {
            openSettings()
            test.shows("aboutLogo")
            test.onNodeWithTag("appVersion").assertTextEquals("Version $APP_VERSION")
        }

    @Test
    fun playbackKeepsGoingWhileSettingsAreOpen() =
        uiTest {
            open("a")
            test.tap("playPause")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.playerModel.state.value.isPlaying }
            openSettings()
            test.tap("settingsBack")
            test.hides("settingsPage")
            assertTrue(models.playerModel.state.value.isPlaying)
        }

    @Test
    fun theSettingsPageFitsAtEveryWidth() {
        listOf(360, 480, 800, 1400).forEach { width ->
            uiTest(width, 800) {
                openSettings()
                listOf(
                    "settingsBack",
                    "changeFolder",
                    "themeMode-DARK",
                    "themeAmbient",
                    "aboutLogo",
                ).forEach { tag ->
                    test.onNodeWithTag(tag).assertExists()
                    val r = test.bounds(tag)
                    assertTrue(
                        r.left >= -0.5f && r.right <= width + 0.5f,
                        "$tag is off-screen at $width dp",
                    )
                }
            }
        }
    }

    @Test
    fun anUnreadableLibraryShowsAWarningThatOpensSettings() =
        uiTest {
            test.shows("booksPane")
            test.hides("libraryWarning")
            models.status.current.value = LibraryStatus.RootUnavailable("not mounted")
            test.shows("libraryWarning")
            test.tap("libraryWarning")
            test.shows("settingsPage")
        }

    @Test
    fun theWarningGoesAwayWhenTheFolderComesBack() =
        uiTest {
            models.status.current.value = LibraryStatus.RootUnavailable("not mounted")
            test.shows("libraryWarning")
            models.status.current.value = LibraryStatus.Synced(0)
            test.hides("libraryWarning")
        }
}
