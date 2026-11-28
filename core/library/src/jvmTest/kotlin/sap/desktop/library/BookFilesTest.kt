package sap.desktop.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BookFilesTest {
    private val root: Path = Files.createTempDirectory("book-files")
    private val files = BookFiles(Dispatchers.Unconfined)

    @AfterTest
    fun cleanUp() {
        root.toFile().deleteRecursively()
    }

    @Test
    fun folderBookFilesComeInNaturalOrderWithDurations() =
        runTest {
            AudioFixtures.mp3(root.resolve("Dune/10.mp3"))
            AudioFixtures.mp3(root.resolve("Dune/2.mp3"))
            AudioFixtures.mp3(root.resolve("Dune/cover.jpg"))
            val resolved = files.resolve(root, "Dune")
            assertEquals(listOf("2.mp3", "10.mp3"), resolved.map { it.path.fileName.toString() })
            assertTrue(resolved.all { it.durationMs > 0 })
        }

    @Test
    fun filesCarryTheirTitleTag() =
        runTest {
            AudioFixtures.mp3(root.resolve("B/1.mp3"), tags = Tags(title = "Prologue"))
            AudioFixtures.mp3(root.resolve("B/2.mp3"))
            assertEquals(listOf("Prologue", null), files.resolve(root, "B").map { it.title })
        }

    @Test
    fun singleFileBookIsThatFile() =
        runTest {
            AudioFixtures.mp3(root.resolve("Single.mp3"))
            AudioFixtures.mp3(root.resolve("Other.mp3"))
            val resolved = files.resolve(root, "Single.mp3")
            assertEquals(listOf("Single.mp3"), resolved.map { it.path.fileName.toString() })
        }

    @Test
    fun anM4bNextToOtherFilesIsNotPartOfTheFolderBook() =
        runTest {
            AudioFixtures.mp3(root.resolve("Mix/a.mp3"))
            AudioFixtures.mp3(root.resolve("Mix/b.mp3"))
            AudioFixtures.mp3(root.resolve("Mix/Big.m4b"))
            val resolved = files.resolve(root, "Mix")
            assertEquals(listOf("a.mp3", "b.mp3"), resolved.map { it.path.fileName.toString() })
        }

    @Test
    fun unreadableFilesAreSkipped() =
        runTest {
            AudioFixtures.mp3(root.resolve("B/1.mp3"))
            AudioFixtures.corrupt(root.resolve("B/2.mp3"))
            assertEquals(
                listOf("1.mp3"),
                files.resolve(root, "B").map { it.path.fileName.toString() },
            )
        }

    @Test
    fun missingBookExplainsWhy() =
        runTest {
            val error = assertFailsWith<BookFilesException> { files.resolve(root, "Gone") }
            assertTrue(error.message!!.contains("Gone"))
        }

    @Test
    fun folderWithNoReadableAudioFails() =
        runTest {
            AudioFixtures.corrupt(root.resolve("B/1.mp3"))
            assertFailsWith<BookFilesException> { files.resolve(root, "B") }
        }
}
