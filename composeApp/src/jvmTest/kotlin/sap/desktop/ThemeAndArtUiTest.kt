@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import sap.desktop.model.Accent
import sap.desktop.model.Theme
import sap.desktop.ui.art.ArtException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemeAndArtUiTest {
    @Test
    fun theModeIsChosenFromTheThemeMenuAndSaved() =
        uiTest {
            test.tap("settingsButton")
            test.shows("settingsPage")
            test.tap("themeMode-DARK")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.theme == Theme.DARK }
            assertTrue(config.settings.updatedAt > 0, "a synced setting bumps updatedAt")
        }

    @Test
    fun anAccentIsChosenFromTheSwatches() =
        uiTest {
            test.tap("settingsButton")
            test.shows("settingsPage")
            test.tap("themeAccent-TEAL")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.accent == Accent.TEAL }
            test.tap("themeAccent-GLASS")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.accent == Accent.GLASS }
        }

    @Test
    fun theBackgroundTintIsAnOption() =
        uiTest {
            test.tap("settingsButton")
            test.shows("settingsPage")
            test.tap("themeAmbient")
            test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.ambientBackground }
        }

    @Test
    fun theAppStillWorksInEveryAccentAndMode() {
        Accent.entries.forEach { accent ->
            listOf(Theme.LIGHT, Theme.DARK).forEach { theme ->
                uiTest {
                    config.settings = config.settings.copy(accent = accent, theme = theme)
                    models.settings.updateSynced { it.copy(accent = accent, theme = theme) }
                    open("a")
                    test.shows("playPause")
                    test.shows("booksPane")
                }
            }
        }
    }

    @Test
    fun choosingAnImageUsesItAsTheBooksArt() =
        uiTest {
            open("a")
            models.imagePicker.answer = "/pictures/dune.png"
            test.tap("artMenu")
            test.tap("artChoose")
            test.waitUntil(
                timeoutMillis = WAIT_MS,
            ) { models.art.custom["a"] == "/pictures/dune.png" }
        }

    @Test
    fun cancellingTheChooserChangesNothing() =
        uiTest {
            open("a")
            models.imagePicker.answer = null
            test.tap("artMenu")
            test.tap("artChoose")
            test.waitForIdle()
            assertEquals(emptyMap(), models.art.custom)
        }

    @Test
    fun anImageThatCannotBeUsedShowsAMessageThatCanBeDismissed() =
        uiTest {
            open("a")
            models.art.failWith = ArtException("notes.txt is not an image the app can show.")
            models.imagePicker.answer = "/docs/notes.txt"
            test.tap("artMenu")
            test.tap("artChoose")
            test.shows("notice")
            test.onNode(hasText("notes.txt is not an image the app can show.")).assertExists()
            test.onNode(hasText("Dismiss")).performClick()
            test.hides("notice")
        }

    @Test
    fun goingBackToTheBooksOwnArtRemovesTheChosenOne() =
        uiTest {
            open("a")
            models.art.custom["a"] = "/pictures/dune.png"
            test.tap("artMenu")
            test.tap("artClear")
            test.waitUntil(timeoutMillis = WAIT_MS) { "a" !in models.art.custom }
        }
}
