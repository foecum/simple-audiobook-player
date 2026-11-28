package sap.desktop.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroupingAndOrderTest {
    @Test
    fun naturalOrderSortsNumbersNumerically() {
        val sorted =
            listOf("10.mp3", "2.mp3", "Chapter 1.mp3", "chapter 02.mp3", "1.mp3")
                .sortedWith(NaturalOrder)
        assertEquals(
            listOf("1.mp3", "2.mp3", "10.mp3", "Chapter 1.mp3", "chapter 02.mp3"),
            sorted,
        )
    }

    @Test
    fun folderWithManyFilesIsOneBookInNaturalOrder() {
        val groups = BookGrouping.group(listOf("10.mp3", "2.mp3", "1.mp3"), isRoot = false)
        assertEquals(listOf(BookGroup(listOf("1.mp3", "2.mp3", "10.mp3"), false)), groups)
    }

    @Test
    fun folderWithOneFileIsAFolderBookEvenForM4b() {
        val groups = BookGrouping.group(listOf("book.m4b"), isRoot = false)
        assertEquals(listOf(BookGroup(listOf("book.m4b"), isSingleFile = false)), groups)
    }

    @Test
    fun m4bBesideOtherFilesIsItsOwnBook() {
        val groups = BookGrouping.group(listOf("a.m4b", "1.mp3", "2.mp3"), isRoot = false)
        assertEquals(
            listOf(
                BookGroup(listOf("a.m4b"), isSingleFile = true),
                BookGroup(listOf("1.mp3", "2.mp3"), isSingleFile = false),
            ),
            groups,
        )
    }

    @Test
    fun everyFileAtTheRootIsItsOwnBook() {
        val groups = BookGrouping.group(listOf("b.mp3", "a.mp3"), isRoot = true)
        assertEquals(listOf("a.mp3", "b.mp3"), groups.map { it.files.single() })
        assertEquals(true, groups.all { it.isSingleFile })
    }

    @Test
    fun noAudioMeansNoBooks() {
        assertEquals(emptyList(), BookGrouping.group(emptyList(), isRoot = false))
    }

    @Test
    fun coverPicksConventionalNamesFirst() {
        assertEquals("Cover.PNG", CoverPicker.pick(listOf("a.jpg", "Cover.PNG", "folder.jpg")))
        assertEquals("folder.jpg", CoverPicker.pick(listOf("a.jpg", "folder.jpg")))
        assertEquals("a.jpg", CoverPicker.pick(listOf("b.jpg", "a.jpg")))
        assertNull(CoverPicker.pick(listOf("notes.txt")))
        assertNull(CoverPicker.pick(emptyList()))
    }
}
