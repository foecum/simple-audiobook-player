package sap.desktop.library

import sap.desktop.model.Book

/** What a rescan changes in the database. */
public data class ReconcilePlan(
    val added: List<Book>,
    val updated: List<Book>,
    val removedIds: List<String>,
    /** The ids of books known to be on this device's disk after the plan is applied. */
    val seen: Set<String> = emptySet(),
) {
    val isEmpty: Boolean get() = added.isEmpty() && updated.isEmpty() && removedIds.isEmpty()
}

/**
 * Compares a scan with the stored books. A book's identity is its relative folder path, so a
 * rescan keeps the existing UUID (and with it progress and bookmarks). Unchanged books yield no
 * change, otherwise every launch would bump `updated_at` and flood sync.
 *
 * A book is only removed when its folder is missing *and* it was seen on this device before.
 * Books that arrived through sync from a device with a different library are not on this disk,
 * so their absence is not a deletion and must not become a tombstone.
 */
public class LibraryReconciler(
    private val newId: () -> String,
) {
    public fun plan(
        scanned: List<ScannedBook>,
        existing: List<Book>,
        nowMs: Long,
        seen: Set<String>? = null,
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
        val active = existing.filter { !it.deleted }
        // No history yet (a first run) means nothing is known to be here: books sync brought in
        // before the first scan finished must not be taken for deleted ones.
        val knownHere = seen.orEmpty()
        val removed = active.filter { it.folderPath !in scannedPaths && it.id in knownHere }
        val onDisk =
            scanned.mapNotNull { byPath[it.folderPath]?.id } + added.map { it.id }
        val removedIds = removed.map { it.id }
        return ReconcilePlan(added, updated, removedIds, knownHere + onDisk - removedIds.toSet())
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
