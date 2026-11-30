@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import sap.desktop.model.SyncBackendType
import sap.desktop.sync.SyncResult
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncSettingsUiTest {
    private fun UiEnv.openSettings() {
        models.sync.start()
        test.tap("settingsButton")
        test.shows("settingsPage")
    }

    private fun UiEnv.scrollTap(tag: String) {
        test.shows(tag)
        test.onNodeWithTag(tag).performScrollTo()
        test.tap(tag)
    }

    private fun UiEnv.textShows(
        tag: String,
        text: String,
    ) = test.waitUntil(timeoutMillis = WAIT_MS) {
        runCatching { test.onNodeWithTag(tag).assertTextEquals(text) }.isSuccess
    }

    @Test
    fun syncIsOffByDefaultAndShowsNoFolderControls() =
        uiTest {
            openSettings()
            test.shows("syncOff")
            test.hides("syncNow")
            test.hides("syncPath")
            assertEquals(0, models.syncer.runs)
        }

    @Test
    fun turningItOnAsksForAFolderThenShowsItAndSyncs() =
        uiTest {
            openSettings()
            models.syncFolderPicker.answer = "/shared"
            scrollTap("syncFolderOn")
            test.shows("syncPath")
            textShows("syncPath", "/shared")
            textShows("syncStatus", "Up to date")
            assertEquals(SyncBackendType.FILE, config.settings.syncBackend)
            assertEquals(0L, config.settings.updatedAt, "the sync choice is device-local")
        }

    @Test
    fun syncNowRunsASync() =
        uiTest {
            config.settings =
                config.settings.copy(syncBackend = SyncBackendType.FILE, syncPath = "/shared")
            models.settings.updateLocal { config.settings }
            openSettings()
            test.shows("syncNow")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.syncer.runs >= 1 }
            val before = models.syncer.runs
            scrollTap("syncNow")
            test.waitUntil(timeoutMillis = WAIT_MS) { models.syncer.runs > before }
        }

    @Test
    fun aFailedSyncShowsItsReason() =
        uiTest {
            models.syncer.result = SyncResult.Failed("The sync folder is not available: /shared")
            config.settings =
                config.settings.copy(syncBackend = SyncBackendType.FILE, syncPath = "/shared")
            models.settings.updateLocal { config.settings }
            openSettings()
            textShows("syncStatus", "Could not sync: The sync folder is not available: /shared")
        }

    @Test
    fun turningItOffHidesTheFolderControls() =
        uiTest {
            config.settings =
                config.settings.copy(syncBackend = SyncBackendType.FILE, syncPath = "/shared")
            models.settings.updateLocal { config.settings }
            openSettings()
            test.shows("syncPath")
            scrollTap("syncOff")
            test.hides("syncPath")
            assertEquals(SyncBackendType.NONE, config.settings.syncBackend)
        }
}
