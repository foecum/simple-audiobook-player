package voice.desktop.database

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import voice.desktop.model.Chapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookRepositoryTest {
    private val clock = TestClock(1_000)

    @Test
    fun upsertStampsUpdatedAtAndIgnoresCallerValue() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book().copy(updatedAt = 999_999))
                assertEquals(1_000, db.books.get("b1")?.updatedAt)
                clock.now = 2_000
                db.books.upsert(book().copy(title = "New"))
                val stored = db.books.get("b1")
                assertEquals("New", stored?.title)
                assertEquals(2_000, stored?.updatedAt)
                assertEquals(1, stored?.addedAt)
            }
        }

    @Test
    fun setCompletedBumpsUpdatedAt() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                clock.now = 3_000
                db.books.setCompleted("b1", true)
                val stored = db.books.get("b1")
                assertTrue(stored?.completed == true)
                assertEquals(3_000, stored.updatedAt)
            }
        }

    @Test
    fun softDeleteKeepsTombstoneHidesFromListAndBumpsUpdatedAt() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book("a", "A"))
                db.books.upsert(book("b", "B"))
                clock.now = 5_000
                db.books.softDelete("a")

                assertEquals(
                    listOf("b"),
                    db.books
                        .observeActive()
                        .first()
                        .map { it.id },
                )
                val tombstone = db.books.get("a")
                assertTrue(tombstone?.deleted == true)
                assertEquals(5_000, tombstone.updatedAt)
                assertEquals(listOf("a"), db.books.changedSince(1_000).map { it.id })
            }
        }

    @Test
    fun upsertResurrectsSoftDeletedBook() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.books.softDelete("b1")
                db.books.upsert(book())
                assertFalse(db.books.get("b1")?.deleted ?: true)
            }
        }

    @Test
    fun mergeKeepsSuppliedTimestampAndDeletedFlag() =
        runTest {
            testDb(clock).use { db ->
                db.books.merge(book().copy(updatedAt = 77, deleted = true))
                val stored = db.books.get("b1")
                assertEquals(77, stored?.updatedAt)
                assertTrue(stored?.deleted == true)
            }
        }

    @Test
    fun purgingTombstonesCascadesToChildren() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.progress.save("b1", 500, 1.0f)
                db.bookmarks.save(bookmark())
                db.books.replaceChapters("b1", listOf(Chapter("b1", "One", 0)))
                clock.now = 2_000
                db.books.softDelete("b1")

                db.books.purgeTombstones(olderThanMs = 2_001)
                assertNull(db.books.get("b1"))
                assertNull(db.progress.get("b1"))
                assertNull(db.bookmarks.get("bm1"))
                assertTrue(db.books.chapters("b1").isEmpty())
            }
        }

    @Test
    fun purgeKeepsRecentTombstonesAndLiveBooks() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book("live"))
                db.books.upsert(book("dead"))
                clock.now = 2_000
                db.books.softDelete("dead")
                db.books.purgeTombstones(olderThanMs = 2_000)
                assertEquals("live", db.books.get("live")?.id)
                assertEquals("dead", db.books.get("dead")?.id)
            }
        }

    @Test
    fun replaceChaptersIsAtomicReplacement() =
        runTest {
            testDb(clock).use { db ->
                db.books.upsert(book())
                db.books.replaceChapters(
                    "b1",
                    listOf(Chapter("b1", "A", 0), Chapter("b1", "B", 100)),
                )
                db.books.replaceChapters("b1", listOf(Chapter("b1", null, 50)))
                assertEquals(listOf(50L), db.books.chapters("b1").map { it.startMs })
            }
        }
}
