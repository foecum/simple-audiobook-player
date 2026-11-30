package sap.desktop.platform

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FolderChoiceTest {
    private val root: Path = Files.createTempDirectory("folder-choice")

    @AfterTest
    fun cleanUp() {
        root.toFile().deleteRecursively()
    }

    private fun dir(name: String) = Files.createDirectories(root.resolve(name)).toFile()

    @Test
    fun anExistingSelectedFolderIsUsedAsItIs() {
        val picked = dir("Books/Fiction")
        assertEquals(picked, FolderChoice.resolve(picked, dir("Books")))
    }

    @Test
    fun aDoubledPathThatDoesNotExistFallsBackToTheFolderTheDialogShows() {
        val books = dir("Audiobooks")
        val doubled = books.resolve("Audiobooks")
        assertEquals(books, FolderChoice.resolve(doubled, books))
    }

    @Test
    fun anyOtherMissingSelectionAlsoFallsBackToTheCurrentFolder() {
        val books = dir("Audiobooks")
        assertEquals(books, FolderChoice.resolve(books.resolve("nope"), books))
        assertEquals(books, FolderChoice.resolve(null, books))
    }

    @Test
    fun aSelectedFileIsNotAFolder() {
        val books = dir("Audiobooks")
        val file = books.resolve("a.mp3").also { it.writeText("x") }
        assertEquals(books, FolderChoice.resolve(file, books))
    }

    @Test
    fun anExistingNestedFolderOfTheSameNameIsStillAllowed() {
        val outer = dir("Audiobooks")
        val inner = dir("Audiobooks/Audiobooks")
        assertEquals(inner, FolderChoice.resolve(inner, outer))
    }

    @Test
    fun nothingUsableGivesNull() {
        val gone = root.resolve("gone").toFile()
        assertNull(FolderChoice.resolve(gone, gone))
        assertNull(FolderChoice.resolve(null, null))
    }
}
