package sap.desktop.database

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import sap.desktop.model.Progress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

fun bookmark(
    id: String = "bm1",
    positionMs: Long = 100,
) = sap.desktop.model.Bookmark(id, "b1", positionMs, "label", 1, 0)

class ProgressAndBookmarkTest {
    private val clock = TestClock(1_000)

    @Test
    fun progressSaveStampsUpdatedAtEveryTime() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.progress.save("b1", 100, 1.5f)
                assertEquals(Progress("b1", 100, 1.5f, 1_000), db.progress.get("b1"))
                clock.now = 4_000
                db.progress.save("b1", 200, 1.5f)
                assertEquals(4_000, db.progress.get("b1")?.updatedAt)
            }
        }

    @Test
    fun observeAllListsEveryBooksProgressAndUpdates() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book("b1"))
                db.books.upsert(book("b2"))
                assertEquals(emptyList(), db.progress.observeAll().first())
                db.progress.save("b1", 100, 1.0f)
                db.progress.save("b2", 200, 1.0f)
                assertEquals(
                    setOf("b1", "b2"),
                    db.progress
                        .observeAll()
                        .first()
                        .map { it.bookId }
                        .toSet(),
                )
                db.progress.save("b1", 500, 1.0f)
                assertEquals(
                    500,
                    db.progress
                        .observeAll()
                        .first()
                        .single { it.bookId == "b1" }
                        .positionMs,
                )
            }
        }

    @Test
    fun progressMergeKeepsRemoteTimestamp() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.progress.merge(Progress("b1", 300, 1.0f, 55))
                assertEquals(55, db.progress.get("b1")?.updatedAt)
            }
        }

    @Test
    fun progressForUnknownBookViolatesForeignKey() =
        runTest {
            testDb(clock).use { db ->
                assertFailsWith<Exception> { db.progress.save("missing", 1, 1.0f) }
            }
        }

    @Test
    fun bookmarkSoftDeleteHidesItAndBumpsUpdatedAt() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.bookmarks.save(bookmark("x", 200))
                db.bookmarks.save(bookmark("y", 100))
                assertEquals(
                    listOf("y", "x"),
                    db.bookmarks
                        .observeForBook("b1")
                        .first()
                        .map { it.id },
                )

                clock.now = 9_000
                db.bookmarks.softDelete("x")
                assertEquals(
                    listOf("y"),
                    db.bookmarks
                        .observeForBook("b1")
                        .first()
                        .map { it.id },
                )
                val tombstone = db.bookmarks.get("x")
                assertTrue(tombstone?.deleted == true)
                assertEquals(9_000, tombstone.updatedAt)
            }
        }

    @Test
    fun bookmarkSaveStampsUpdatedAtAndKeepsCreatedAt() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.bookmarks.save(bookmark())
                clock.now = 2_500
                db.bookmarks.save(bookmark().copy(label = "edited", createdAt = 999))
                val stored = db.bookmarks.get("bm1")
                assertEquals("edited", stored?.label)
                assertEquals(2_500, stored?.updatedAt)
                assertEquals(1, stored?.createdAt)
            }
        }

    @Test
    fun bookmarkMergeKeepsRemoteState() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.bookmarks.merge(bookmark().copy(updatedAt = 33, deleted = true))
                val stored = db.bookmarks.get("bm1")
                assertEquals(33, stored?.updatedAt)
                assertTrue(stored?.deleted == true)
            }
        }

    @Test
    fun allForBookListsTombstonesToo() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.bookmarks.save(bookmark("live"))
                db.bookmarks.save(bookmark("gone"))
                db.bookmarks.softDelete("gone")
                assertEquals(
                    setOf("live", "gone"),
                    db.bookmarks
                        .allForBook("b1")
                        .map { it.id }
                        .toSet(),
                )
            }
        }

    @Test
    fun removeMergedDropsTheBookAndCascades() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book("b1"))
                db.progress.save("b1", 5, 1f)
                db.bookmarks.save(bookmark("m1"))
                db.books.removeMerged("b1")
                assertEquals(null, db.books.get("b1"))
                assertEquals(null, db.progress.get("b1"))
                assertEquals(null, db.bookmarks.get("m1"))
            }
        }
}
