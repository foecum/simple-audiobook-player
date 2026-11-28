package sap.desktop.platform

import sap.desktop.database.BookRepository
import sap.desktop.database.ProgressRepository
import sap.desktop.playback.ProgressSink

/** Stores listening progress in the database. */
internal class RepositoryProgressSink(
    private val progress: ProgressRepository,
    private val books: BookRepository,
) : ProgressSink {
    override suspend fun save(
        bookId: String,
        positionMs: Long,
        speed: Float,
    ) = progress.save(bookId, positionMs, speed)

    override suspend fun markCompleted(bookId: String) = books.setCompleted(bookId, true)
}
