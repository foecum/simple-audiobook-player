package sap.desktop.ui.books

import sap.desktop.model.Book
import sap.desktop.model.Progress

/** The shelves a book can be on. */
internal enum class Shelf { IN_PROGRESS, NOT_STARTED, COMPLETED }

/** What the books list can show. */
internal enum class ShelfTab(
    val shelf: Shelf?,
) {
    ALL(null),
    IN_PROGRESS(Shelf.IN_PROGRESS),
    NOT_STARTED(Shelf.NOT_STARTED),
    COMPLETED(Shelf.COMPLETED),
}

internal data class BookEntry(
    val book: Book,
    /** How far through the book you are, 0 to 1. */
    val fraction: Float,
)

internal data class BookSection(
    val shelf: Shelf,
    val entries: List<BookEntry>,
)

/**
 * Sorts [books] onto shelves and applies the search [query] (title or author, ignoring case).
 * Finished books are Completed; the rest are In progress if they have saved progress past the
 * start, otherwise Not started. In progress is newest listening first, Not started newest added
 * first, Completed most recently finished first. Empty shelves are left out.
 */
internal fun groupBooks(
    books: List<Book>,
    progress: Map<String, Progress>,
    query: String,
): List<BookSection> {
    val needle = query.trim()
    val matching = books.filter { needle.isEmpty() || it.matches(needle) }

    fun entry(book: Book): BookEntry {
        val position = progress[book.id]?.positionMs ?: 0
        val length = book.durationMs ?: 0
        val fraction =
            when {
                book.completed -> 1f
                length <= 0 -> 0f
                else -> (position.toFloat() / length).coerceIn(0f, 1f)
            }
        return BookEntry(book, fraction)
    }

    fun lastActivity(book: Book) = progress[book.id]?.updatedAt ?: book.updatedAt
    val (done, open) = matching.partition { it.completed }
    val (started, fresh) = open.partition { (progress[it.id]?.positionMs ?: 0) > 0 }
    return listOf(
        BookSection(Shelf.IN_PROGRESS, started.sortedByDescending(::lastActivity).map(::entry)),
        BookSection(Shelf.NOT_STARTED, fresh.sortedByDescending { it.addedAt }.map(::entry)),
        BookSection(Shelf.COMPLETED, done.sortedByDescending(::lastActivity).map(::entry)),
    ).filter { it.entries.isNotEmpty() }
}

private fun Book.matches(needle: String): Boolean =
    title.contains(needle, ignoreCase = true) || author?.contains(needle, ignoreCase = true) == true

/**
 * The book to pick up where you left off: of the books that are not finished, the one with the
 * most recently saved listening position past the start. A finished book is never chosen,
 * because opening one starts it over.
 */
internal fun lastListened(
    books: List<Book>,
    progress: List<Progress>,
): Book? {
    val byBook = progress.filter { it.positionMs > 0 }.associateBy { it.bookId }
    return books
        .filter { !it.completed }
        .mapNotNull { book -> byBook[book.id]?.let { book to it.updatedAt } }
        .maxByOrNull { it.second }
        ?.first
}
