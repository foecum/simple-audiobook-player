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

    private companion object {
        const val NOW = 42L
    }
}
