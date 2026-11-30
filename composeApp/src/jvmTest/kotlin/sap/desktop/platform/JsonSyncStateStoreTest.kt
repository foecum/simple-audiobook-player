package sap.desktop.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import sap.desktop.sync.SyncState
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class JsonSyncStateStoreTest {
    private val file = Files.createTempDirectory("state").resolve("sync-state.json")
    private val saved = SyncState(pulledCursor = 7, pushedThrough = 99, echoKeys = setOf("b:x@5"))

    private fun store() = JsonSyncStateStore(file, Dispatchers.Unconfined)

    @Test
    fun startsEmpty() =
        runTest {
            assertEquals(SyncState(), store().load())
        }

    @Test
    fun theSavedPositionSurvivesARestartForTheSameFolder() =
        runTest {
            val first = store()
            first.bindTo("/shared")
            first.save(saved)
            val second = store()
            second.bindTo("/shared")
            assertEquals(saved, second.load())
        }

    @Test
    fun aDifferentFolderStartsAgain() =
        runTest {
            val first = store()
            first.bindTo("/one")
            first.save(saved)
            val second = store()
            second.bindTo("/two")
            assertEquals(SyncState(), second.load())
        }

    @Test
    fun aDamagedFileMeansStartingAgain() =
        runTest {
            Files.writeString(file, "{ not json")
            val s = store()
            s.bindTo("/shared")
            assertEquals(SyncState(), s.load())
            s.save(saved)
            assertEquals(saved, s.load())
        }

    @Test
    fun beforeBindingItStartsFreshInsteadOfGuessingTheFolder() =
        runTest {
            val first = store()
            first.bindTo("/old")
            first.save(saved)
            assertEquals(SyncState(), store().load())
        }

    @Test
    fun bindingTheSameFolderAgainKeepsTheCurrentPosition() =
        runTest {
            val s = store()
            s.bindTo("/shared")
            s.save(saved)
            Files.writeString(file, "{ damaged meanwhile")
            s.bindTo("/shared")
            assertEquals(saved, s.load())
        }
}
