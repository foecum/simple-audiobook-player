package sap.desktop.ui

import sap.desktop.model.Book
import sap.desktop.model.Progress
import sap.desktop.ui.books.Shelf
import sap.desktop.ui.books.groupBooks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookGroupsTest {
    @Suppress("LongParameterList")
    private fun book(
        id: String,
        title: String = id,
        author: String? = null,
        added: Long = 0,
        completed: Boolean = false,
        updated: Long = 0,
        duration: Long? = 100,
    ) = Book(id, id, title, author, null, duration, added, completed, updated)

    private fun progress(
        id: String,
        position: Long,
        at: Long,
    ) = id to Progress(id, position, 1f, at)

    private fun ids(
        sections: List<sap.desktop.ui.books.BookSection>,
        shelf: Shelf,
    ) = sections.firstOrNull { it.shelf == shelf }?.entries?.map { it.book.id }

    @Test
    fun booksWithoutProgressAreNotStartedNewestAddedFirst() {
        val sections =
            groupBooks(
                listOf(book("a", added = 1), book("b", added = 3), book("c", added = 2)),
                emptyMap(),
                "",
            )
        assertEquals(listOf("b", "c", "a"), ids(sections, Shelf.NOT_STARTED))
        assertEquals(listOf(Shelf.NOT_STARTED), sections.map { it.shelf })
    }

    @Test
    fun aBookWithProgressPastTheStartIsInProgressMostRecentlyListenedFirst() {
        val progress =
            mapOf(progress("a", 10, at = 5), progress("b", 20, at = 9), progress("c", 30, at = 7))
        val sections = groupBooks(listOf(book("a"), book("b"), book("c")), progress, "")
        assertEquals(listOf("b", "c", "a"), ids(sections, Shelf.IN_PROGRESS))
    }

    @Test
    fun progressAtZeroDoesNotCountAsStarted() {
        val sections = groupBooks(listOf(book("a")), mapOf(progress("a", 0, at = 5)), "")
        assertEquals(listOf("a"), ids(sections, Shelf.NOT_STARTED))
    }

    @Test
    fun finishedBooksAreCompletedMostRecentFirstEvenWithProgress() {
        val progress = mapOf(progress("a", 100, at = 5), progress("b", 100, at = 9))
        val sections =
            groupBooks(
                listOf(
                    book("a", completed = true),
                    book("b", completed = true),
                    book("c", completed = true, updated = 7),
                ),
                progress,
                "",
            )
        assertEquals(listOf("b", "c", "a"), ids(sections, Shelf.COMPLETED))
        assertEquals(listOf(Shelf.COMPLETED), sections.map { it.shelf })
    }

    @Test
    fun shelvesComeInOrderAndEmptyOnesAreLeftOut() {
        val books = listOf(book("done", completed = true), book("new"), book("going"))
        val sections = groupBooks(books, mapOf(progress("going", 5, at = 1)), "")
        assertEquals(
            listOf(Shelf.IN_PROGRESS, Shelf.NOT_STARTED, Shelf.COMPLETED),
            sections.map {
                it.shelf
            },
        )
    }

    @Test
    fun searchMatchesTitleOrAuthorIgnoringCase() {
        val books =
            listOf(
                book("a", "Dune", "Frank Herbert"),
                book("b", "Emma", "Jane Austen"),
                book("c", "Hobbit", null),
            )
        assertEquals(listOf("a"), ids(groupBooks(books, emptyMap(), "dUn"), Shelf.NOT_STARTED))
        assertEquals(listOf("b"), ids(groupBooks(books, emptyMap(), "austen"), Shelf.NOT_STARTED))
        assertEquals(
            listOf("a", "b", "c").sorted(),
            ids(groupBooks(books, emptyMap(), "  "), Shelf.NOT_STARTED)?.sorted(),
        )
        assertTrue(groupBooks(books, emptyMap(), "zzz").isEmpty())
    }

    @Test
    fun searchAppliesAcrossShelves() {
        val books =
            listOf(
                book("a", "Dune", completed = true),
                book("b", "Dune Messiah"),
                book("c", "Emma"),
            )
        val sections = groupBooks(books, emptyMap(), "dune")
        assertEquals(listOf("b"), ids(sections, Shelf.NOT_STARTED))
        assertEquals(listOf("a"), ids(sections, Shelf.COMPLETED))
    }

    @Test
    fun theFractionIsHowFarThroughTheBookYouAre() {
        val sections =
            groupBooks(
                listOf(
                    book("a", duration = 200),
                    book("b", duration = null),
                    book("c", completed = true),
                ),
                mapOf(progress("a", 50, 1), progress("b", 50, 1)),
                "",
            )
        val fractions = sections.flatMap { it.entries }.associate { it.book.id to it.fraction }
        assertEquals(0.25f, fractions["a"])
        assertEquals(0f, fractions["b"])
        assertEquals(1f, fractions["c"])
    }

    @Test
    fun theFractionNeverExceedsOne() {
        val sections =
            groupBooks(listOf(book("a", duration = 100)), mapOf(progress("a", 500, 1)), "")
        assertEquals(
            1f,
            sections
                .single()
                .entries
                .single()
                .fraction,
        )
    }

    private fun p(
        id: String,
        position: Long,
        at: Long,
    ) = Progress(id, position, 1f, at)

    @Test
    fun lastListenedIsTheMostRecentlySavedPosition() {
        val books = listOf(book("a"), book("b"), book("c"))
        val result =
            sap.desktop.ui.books.lastListened(
                books,
                listOf(p("a", 5, 10), p("b", 5, 30), p("c", 5, 20)),
            )
        assertEquals("b", result?.id)
    }

    @Test
    fun lastListenedNeverPicksAFinishedBook() {
        val books = listOf(book("a"), book("b", completed = true))
        val result =
            sap.desktop.ui.books
                .lastListened(books, listOf(p("a", 5, 10), p("b", 5, 99)))
        assertEquals("a", result?.id)
    }

    @Test
    fun lastListenedIgnoresBooksNotStartedAndRowsWithoutAPosition() {
        val books = listOf(book("a"), book("b"))
        assertEquals(
            null,
            sap.desktop.ui.books
                .lastListened(books, listOf(p("a", 0, 99))),
        )
        assertEquals(
            null,
            sap.desktop.ui.books
                .lastListened(books, emptyList()),
        )
        assertEquals(
            null,
            sap.desktop.ui.books
                .lastListened(emptyList(), listOf(p("a", 5, 1))),
        )
    }

    @Test
    fun lastListenedIgnoresProgressOfBooksNoLongerInTheLibrary() {
        assertEquals(
            null,
            sap.desktop.ui.books
                .lastListened(listOf(book("a")), listOf(p("gone", 5, 99))),
        )
    }
}
