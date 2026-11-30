package sap.desktop.library

import sap.desktop.database.BookRepository
import sap.desktop.database.Clock
import java.nio.file.Path
import kotlin.uuid.Uuid

/** Outcome of one library sync. */
public data class SyncReport(
    val added: Int,
    val updated: Int,
    val removed: Int,
    val problems: List<ScanProblem>,
)

/** Scans the library folder and brings the database in line with it. */
public class LibraryService(
    private val scanner: LibraryScanner,
    private val books: BookRepository,
    private val clock: Clock = Clock.System,
    private val reconciler: LibraryReconciler = LibraryReconciler { Uuid.random().toString() },
    private val seenBooks: SeenBooks = MemorySeenBooks(),
) : LibrarySync {
    /**
     * @throws LibraryRootUnavailableException if the folder cannot be read. Nothing is
     * deleted in that case, so an unmounted drive never wipes the library.
     */
    override suspend fun sync(root: Path): SyncReport {
        val scan = scanner.scan(root)
        val plan = reconciler.plan(scan.books, books.all(), clock.nowMs(), seenBooks.load())
        (plan.added + plan.updated).forEach { books.upsert(it) }
        plan.removedIds.forEach { books.softDelete(it) }
        seenBooks.save(plan.seen)
        return SyncReport(plan.added.size, plan.updated.size, plan.removedIds.size, scan.problems)
    }
}
