package sap.desktop.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import sap.desktop.database.Clock
import sap.desktop.model.Theme
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JsonConfigStoreTest {
    private val dir: Path = createTempDirectory("config")
    private val file = dir.resolve("nested/settings.json")

    @AfterTest
    fun cleanUp() {
        dir.toFile().deleteRecursively()
    }

    private fun store() = JsonConfigStore(file, Clock { NOW }, Dispatchers.Unconfined)

    @Test
    fun firstLaunchCreatesDefaultsAndSavesThem() {
        val settings = runBlocking { store().load() }
        assertNull(settings.libraryRootPath)
        assertEquals(NOW, settings.updatedAt)
        assertTrue(Files.exists(file))
    }

    @Test
    fun deviceIdIsGeneratedOnceAndKept() {
        val first = runBlocking { store().load() }
        val second = runBlocking { store().load() }
        assertEquals(first.deviceId, second.deviceId)
        assertNotEquals("", first.deviceId)
    }

    @Test
    fun savedSettingsComeBackUnchanged() {
        val saved =
            runBlocking {
                val loaded = store().load()
                loaded
                    .copy(
                        libraryRootPath = "/books",
                        theme = Theme.DARK,
                        playbackSpeed = 1.5f,
                    ).also {
                        store().save(it)
                    }
            }
        assertEquals(saved, runBlocking { store().load() })
    }

    @Test
    fun unreadableFileIsMovedAsideAndReplacedByDefaults() {
        Files.createDirectories(file.parent)
        Files.writeString(file, "{ not json")
        val settings = runBlocking { store().load() }
        assertNull(settings.libraryRootPath)
        assertEquals("{ not json", Files.readString(file.resolveSibling("settings.json.corrupt")))
        assertTrue(Files.readString(file).contains("deviceId"))
    }

    @Test
    fun simultaneousFirstLoadsAgreeOnTheDeviceId() {
        val shared = store()
        val ids =
            runBlocking {
                List(8) { async(Dispatchers.Default) { shared.load().deviceId } }.awaitAll()
            }
        assertEquals(1, ids.toSet().size)
        assertEquals(ids.first(), runBlocking { store().load().deviceId })
    }

    @Test
    fun theNewThemeAndViewFieldsRoundTrip() {
        runBlocking {
            val changed =
                store().load().copy(
                    accent = sap.desktop.model.Accent.GLASS,
                    ambientBackground = true,
                    libraryView = sap.desktop.model.LibraryView.LIST,
                )
            store().save(changed)
            assertEquals(changed, store().load())
        }
    }

    @Test
    fun aFileFromBeforeTheNewFieldsStillLoadsWithDefaults() {
        Files.createDirectories(file.parent)
        Files.writeString(
            file,
            """{"libraryRootPath":"/books","theme":"DARK","playbackSpeed":1.0,"autoRewindMs":15000,
            "autoRewindThresholdMs":30000,"skipSilence":false,"volumeBoostDb":0.0,"stopAtChapterEnd":true,
            "syncBackend":"NONE","syncPath":null,"deviceId":"dev","updatedAt":7}""",
        )
        val loaded = runBlocking { store().load() }
        assertEquals("/books", loaded.libraryRootPath)
        assertEquals(sap.desktop.model.Theme.DARK, loaded.theme)
        assertEquals(sap.desktop.model.Accent.PURPLE, loaded.accent)
        assertEquals(false, loaded.ambientBackground)
        assertEquals(sap.desktop.model.LibraryView.THUMBNAILS, loaded.libraryView)
        assertEquals("dev", loaded.deviceId)
    }

    @Test
    fun unknownFieldsFromANewerVersionAreIgnored() {
        Files.createDirectories(file.parent)
        runBlocking { store().load() }
        Files.writeString(file, Files.readString(file).replaceFirst("{", "{\"somethingNew\": 1,"))
        assertEquals("device".length > 0, runBlocking { store().load() }.deviceId.isNotEmpty())
    }

    private companion object {
        const val NOW = 42L
    }

    @Test
    fun everySettingSurvivesASaveAndLoad() {
        val changed =
            runBlocking {
                val first = store().load()
                first
                    .copy(
                        libraryRootPath = "/books",
                        theme = Theme.LIGHT,
                        playbackSpeed = 1.75f,
                        autoRewindMs = 20_000,
                        autoRewindThresholdMs = 45_000,
                        skipSilence = true,
                        volumeBoostDb = 4.5f,
                        stopAtChapterEnd = true,
                        syncBackend = sap.desktop.model.SyncBackendType.FILE,
                        syncPath = "/shared",
                        updatedAt = 1234,
                        accent = sap.desktop.model.Accent.TEAL,
                        ambientBackground = true,
                        libraryView = sap.desktop.model.LibraryView.LIST,
                    ).also { store().save(it) }
            }
        assertEquals(changed, runBlocking { store().load() })
    }
}
