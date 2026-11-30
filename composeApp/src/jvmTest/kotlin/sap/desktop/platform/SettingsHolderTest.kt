package sap.desktop.platform

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import sap.desktop.FakeConfigStore
import sap.desktop.database.Clock
import sap.desktop.playback.AutoRewind
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsHolderTest {
    @Test
    fun exposesTheLoadedAutoRewindValues() =
        runTest(UnconfinedTestDispatcher()) {
            val config = FakeConfigStore()
            config.settings =
                config.settings.copy(autoRewindMs = 3_000, autoRewindThresholdMs = 7_000)
            assertEquals(
                AutoRewind(7_000, 3_000),
                SettingsHolder(config, backgroundScope).autoRewind(),
            )
        }

    @Test
    fun usesDefaultsBeforeTheSettingsHaveLoaded() =
        runTest {
            val holder = SettingsHolder(FakeConfigStore(), backgroundScope)
            assertEquals(AutoRewind.DEFAULT, holder.autoRewind())
        }

    @Test
    fun stopAtChapterEndStartsFromTheSavedSetting() =
        runTest(UnconfinedTestDispatcher()) {
            val config = FakeConfigStore()
            config.settings = config.settings.copy(stopAtChapterEnd = true)
            val holder = SettingsHolder(config, backgroundScope)
            assertEquals(true, holder.stopAtChapterEnd())
            assertEquals(true, holder.stopAtChapterEndFlow.value)
        }

    @Test
    fun changingStopAtChapterEndTakesEffectAtOnceAndIsSaved() =
        runTest(UnconfinedTestDispatcher()) {
            val config = FakeConfigStore()
            val holder = SettingsHolder(config, backgroundScope, Clock { 99L })
            holder.setStopAtChapterEnd(true)
            assertEquals(true, holder.stopAtChapterEnd())
            assertEquals(true, config.settings.stopAtChapterEnd)
            assertEquals(99L, config.settings.updatedAt)
        }

    @Test
    fun syncedChangesBumpUpdatedAtAndLocalOnesDoNot() =
        runTest(UnconfinedTestDispatcher()) {
            val config = FakeConfigStore()
            val holder = SettingsHolder(config, backgroundScope, Clock { 500L })
            holder.updateLocal { it.copy(libraryView = sap.desktop.model.LibraryView.LIST) }
            assertEquals(0L, config.settings.updatedAt)
            holder.updateSynced { it.copy(accent = sap.desktop.model.Accent.TEAL) }
            assertEquals(500L, config.settings.updatedAt)
            assertEquals(sap.desktop.model.Accent.TEAL, holder.settings.value?.accent)
            assertEquals(sap.desktop.model.LibraryView.LIST, holder.settings.value?.libraryView)
        }

    @Test
    fun successiveChangesAllSurvive() =
        runTest(UnconfinedTestDispatcher()) {
            val config = FakeConfigStore()
            val holder = SettingsHolder(config, backgroundScope)
            holder.updateLocal { it.copy(libraryRootPath = "/books") }
            holder.updateSynced { it.copy(theme = sap.desktop.model.Theme.DARK) }
            holder.updateSynced { it.copy(ambientBackground = true) }
            assertEquals("/books", config.settings.libraryRootPath)
            assertEquals(sap.desktop.model.Theme.DARK, config.settings.theme)
            assertEquals(true, config.settings.ambientBackground)
        }

    @Test
    fun settingsAreNullUntilLoaded() =
        runTest {
            val holder = SettingsHolder(FakeConfigStore(), backgroundScope)
            assertEquals(null, holder.settings.value)
        }

    @Test
    fun remoteSettingsReplaceTheSyncedFieldsAndKeepTheLocalOnes() =
        runTest(UnconfinedTestDispatcher()) {
            val config = FakeConfigStore()
            config.settings = config.settings.copy(libraryRootPath = "/mine", updatedAt = 5)
            val holder = SettingsHolder(config, backgroundScope)
            holder.applyRemote(
                config.settings.copy(
                    theme = sap.desktop.model.Theme.DARK,
                    updatedAt = 50,
                    libraryRootPath = "/theirs",
                    deviceId = "other",
                ),
            )
            assertEquals(sap.desktop.model.Theme.DARK, config.settings.theme)
            assertEquals(50, config.settings.updatedAt)
            assertEquals("/mine", config.settings.libraryRootPath)
            assertEquals(holder.settings.value, config.settings)
        }
}
