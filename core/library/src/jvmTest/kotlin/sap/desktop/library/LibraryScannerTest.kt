package sap.desktop.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryScannerTest {
    private val root: Path = Files.createTempDirectory("library")
    private val scanner = LibraryScanner(Dispatchers.Unconfined)

    @Test
    fun multiFileBookIsOneBookInNaturalOrderWithTagsAndDuration() =
        runTest {
            AudioFixtures.mp3(
                root.resolve("Dune/10.mp3"),
                tags = Tags(album = "Dune", albumArtist = "Herbert"),
            )
            AudioFixtures.mp3(root.resolve("Dune/2.mp3"), tags = Tags(album = "Dune"))

            val book = scanner.scan(root).books.single()
            assertEquals("Dune", book.folderPath)
            assertEquals(listOf("2.mp3", "10.mp3"), book.files)
            assertEquals("Dune", book.title)
            assertEquals("Herbert", book.author)
            val expected = 2 * 100 * AudioFixtures.FRAME_MS
            assertTrue(
                kotlin.math.abs(book.durationMs!! - expected) < 200,
                "was ${book.durationMs}",
            )
        }

    @Test
    fun titleFallsBackToTitleTagThenFolderName() =
        runTest {
            AudioFixtures.mp3(
                root.resolve("a/1.mp3"),
                tags = Tags(title = "Tag Title", artist = "Someone"),
            )
            AudioFixtures.mp3(root.resolve("My Folder/1.mp3"))

            val books = scanner.scan(root).books.associateBy { it.folderPath }
            assertEquals("Tag Title", books.getValue("a").title)
            assertEquals("Someone", books.getValue("a").author)
            assertEquals("My Folder", books.getValue("My Folder").title)
            assertNull(books.getValue("My Folder").author)
        }

    @Test
    fun nestedFoldersGiveRelativeSlashPathsAndContainersAreNotBooks() =
        runTest {
            AudioFixtures.mp3(root.resolve("Author/Series/Book One/1.mp3"))
            AudioFixtures.mp3(root.resolve("Author/Book Two/1.mp3"))

            val paths = scanner.scan(root).books.map { it.folderPath }
            assertEquals(listOf("Author/Book Two", "Author/Series/Book One"), paths.sorted())
            assertTrue(paths.none { it.startsWith("/") || root.toString() in it })
        }

    @Test
    fun rootLevelFileIsASingleFileBookAndWavIsReadable() =
        runTest {
            AudioFixtures.wav(root.resolve("Short Story.wav"))

            val book = scanner.scan(root).books.single()
            assertEquals("Short Story.wav", book.folderPath)
            assertEquals("Short Story", book.title)
            assertEquals(1000, book.durationMs)
        }

    @Test
    fun coverIsDiscoveredRelativeToTheBookFolder() =
        runTest {
            AudioFixtures.mp3(root.resolve("b/1.mp3"))
            Files.write(root.resolve("b/Cover.jpg"), byteArrayOf(1))
            Files.write(root.resolve("b/other.png"), byteArrayOf(1))
            AudioFixtures.mp3(root.resolve("c/1.mp3"))

            val books = scanner.scan(root).books.associateBy { it.folderPath }
            assertEquals("Cover.jpg", books.getValue("b").coverPath)
            assertNull(books.getValue("c").coverPath)
        }

    @Test
    fun corruptFileIsSkippedReportedAndBookLosesDuration() =
        runTest {
            AudioFixtures.mp3(root.resolve("b/1.mp3"))
            AudioFixtures.corrupt(root.resolve("b/2.mp3"))

            val result = scanner.scan(root)
            val book = result.books.single()
            assertEquals(listOf("1.mp3"), book.files)
            assertNull(book.durationMs)
            assertEquals(listOf("b/2.mp3"), result.problems.map { it.path })
        }

    @Test
    fun folderOfOnlyCorruptFilesYieldsNoBook() =
        runTest {
            AudioFixtures.corrupt(root.resolve("b/book.m4b"))

            val result = scanner.scan(root)
            assertTrue(result.books.isEmpty())
            assertEquals(1, result.problems.size)
        }

    @Test
    fun hiddenFoldersAndNonAudioAreIgnored() =
        runTest {
            AudioFixtures.mp3(root.resolve(".trash/1.mp3"))
            Files.write(root.resolve("notes.txt"), byteArrayOf(1))
            assertTrue(scanner.scan(root).books.isEmpty())
        }

    @Test
    fun missingRootThrows() =
        runTest {
            assertFailsWith<LibraryRootUnavailableException> { scanner.scan(root.resolve("nope")) }
        }
}
