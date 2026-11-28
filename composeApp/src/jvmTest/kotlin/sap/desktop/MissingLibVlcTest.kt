package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import sap.desktop.ui.MissingLibVlcScreen
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MissingLibVlcTest {
    @Test
    fun showsTheInstallCommandAndQuits() =
        runComposeUiTest {
            var quit = false
            setContent {
                MissingLibVlcScreen("sudo apt install libvlc-dev vlc-plugin-base") {
                    quit =
                        true
                }
            }
            onNodeWithTag(
                "installHint",
            ).assertTextEquals("sudo apt install libvlc-dev vlc-plugin-base")
            onNodeWithTag("quit").performClick()
            assertTrue(quit)
        }
}
