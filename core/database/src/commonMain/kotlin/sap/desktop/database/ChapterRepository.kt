package sap.desktop.database

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import sap.desktop.db.SapDatabase
import sap.desktop.model.Chapter

/** Chapters of a book. They carry no `updated_at`; they are re-derived from the audio files. */
public class ChapterRepository internal constructor(
    private val db: SapDatabase,
    private val io: CoroutineDispatcher,
) {
    public suspend fun forBook(bookId: String): List<Chapter> =
        withContext(io) {
            db.chapterQueries
                .selectForBook(bookId)
                .executeAsList()
                .map { it.toModel() }
        }

    /** Replaces all chapters of [bookId] atomically. The book must already exist. */
    public suspend fun replace(
        bookId: String,
        chapters: List<Chapter>,
    ): Unit =
        withContext(io) {
            db.transaction {
                db.chapterQueries.deleteForBook(bookId)
                chapters.forEach { db.chapterQueries.insert(bookId, it.title, it.startMs) }
            }
        }
}
