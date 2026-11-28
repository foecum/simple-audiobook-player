package sap.desktop.library

import sap.desktop.model.Book

/** What a rescan changes in the database. */
public data class ReconcilePlan(
    val added: List<Book>,
    val updated: List<Book>,
    val removedIds: List<String>,
) {
    val isEmpty: Boolean get() = added.isEmpty() && updated.isEmpty() && removedIds.isEmpty()
}

/**
 * Compares a scan with the stored books. A book's identity is its relative folder path, so a
 * rescan keeps the existing UUID (and with it progress and bookmarks). Unchanged books yield no
 * change, otherwise every launch would bump `updated_at` and flood sync.
 */
public class LibraryReconciler(
    private val newId: () -> String,
) {
    public fun plan(
        scanned: List<ScannedBook>,
        existing: List<Book>,
        nowMs: Long,
    ): ReconcilePlan {
        val byPath =
            existing
                .groupBy { it.folderPath }
                .mapValues { (_, books) -> books.firstOrNull { !it.deleted } ?: books.first() }
        val scannedPaths = scanned.map { it.folderPath }.toSet()

        val added = mutableListOf<Book>()
        val updated = mutableListOf<Book>()
        for (book in scanned) {
            val current = byPath[book.folderPath]
            when {
                current == null -> added += newBook(book, nowMs)
                current.deleted || differs(current, book) -> updated += merged(current, book)
            }
        }
        val removed = existing.filter { !it.deleted && it.folderPath !in scannedPaths }
        return ReconcilePlan(added, updated, removed.map { it.id })
    }

    private fun newBook(
        scanned: ScannedBook,
        nowMs: Long,
    ) = Book(
        id = newId(),
        folderPath = scanned.folderPath,
        title = scanned.title,
        author = scanned.author,
        coverPath = scanned.coverPath,
        durationMs = scanned.durationMs,
        addedAt = nowMs,
        completed = false,
        updatedAt = nowMs,
    )

    private fun merged(
        current: Book,
        scanned: ScannedBook,
    ) = current.copy(
        title = scanned.title,
        author = scanned.author,
        coverPath = scanned.coverPath,
        durationMs = scanned.durationMs,
        deleted = false,
    )

    private fun differs(
        current: Book,
        scanned: ScannedBook,
    ): Boolean =
        current.title != scanned.title ||
            current.author != scanned.author ||
            current.coverPath != scanned.coverPath ||
            current.durationMs != scanned.durationMs
}
