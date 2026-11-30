package sap.desktop.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.model.Book
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LibraryServiceTest {
    private val root: Path = Files.createTempDirectory("library")
    private var now = 1_000L
    private val clock = Clock { now }
    private val db: AppDatabase = DatabaseFactory.inMemory(clock, Dispatchers.Unconfined)
    private val service = LibraryService(LibraryScanner(Dispatchers.Unconfined), db.books, clock)

    @Test
    fun firstSyncAddsBooks() =
        runTest {
            AudioFixtures.mp3(root.resolve("A/1.mp3"), tags = Tags(album = "A"))
            val report = service.sync(root)
            assertEquals(1, report.added)
            assertEquals(
                "A",
                db.books
                    .all()
                    .single()
                    .title,
            )
        }

    @Test
    fun unchangedRescanWritesNothing() =
        runTest {
            AudioFixtures.mp3(root.resolve("A/1.mp3"))
            service.sync(root)
            val before = db.books.all().single()
            now = 9_000

            val report = service.sync(root)
            assertEquals(SyncReport(0, 0, 0, emptyList()), report)
            assertEquals(before, db.books.all().single())
        }

    @Test
    fun rescanKeepsIdAndProgressWhenMetadataChanges() =
        runTest {
            AudioFixtures.mp3(root.resolve("A/1.mp3"), tags = Tags(album = "Old"))
            service.sync(root)
            val id =
                db.books
                    .all()
                    .single()
                    .id
            db.progress.save(id, 500, 1.0f)

            AudioFixtures.mp3(root.resolve("A/1.mp3"), tags = Tags(album = "New"))
            val report = service.sync(root)
            assertEquals(1, report.updated)
            assertEquals(
                id,
                db.books
                    .all()
                    .single()
                    .id,
            )
            assertEquals("New", db.books.get(id)?.title)
            assertEquals(500, db.progress.get(id)?.positionMs)
        }

    @Test
    fun vanishedFolderBecomesTombstoneAndReappearingRevivesIt() =
        runTest {
            val file = AudioFixtures.mp3(root.resolve("A/1.mp3"))
            service.sync(root)
            val id =
                db.books
                    .all()
                    .single()
                    .id

            Files.delete(file)
            assertEquals(1, service.sync(root).removed)
            assertTrue(db.books.get(id)?.deleted == true)

            AudioFixtures.mp3(root.resolve("A/1.mp3"))
            assertEquals(1, service.sync(root).updated)
            assertEquals(false, db.books.get(id)?.deleted)
        }

    @Test
    fun unavailableRootDeletesNothing() =
        runTest {
            AudioFixtures.mp3(root.resolve("A/1.mp3"))
            service.sync(root)

            assertFailsWith<LibraryRootUnavailableException> {
                service.sync(
                    root.resolve("unmounted"),
                )
            }
            assertEquals(
                false,
                db.books
                    .all()
                    .single()
                    .deleted,
            )
        }

    @Test
    fun aBookFromAnotherDeviceSurvivesAScanThatDoesNotHaveIt() =
        runTest {
            AudioFixtures.mp3(root.resolve("A/1.mp3"))
            service.sync(root)
            db.books.upsert(Book("far", "Elsewhere", "Far", null, null, null, 1, false, 1))
            val report = service.sync(root)
            assertEquals(0, report.removed)
            assertEquals(2, db.books.all().count { !it.deleted })
        }

    @Test
    fun aBookDeletedFromDiskHereIsStillRemoved() =
        runTest {
            AudioFixtures.mp3(root.resolve("A/1.mp3"))
            AudioFixtures.mp3(root.resolve("B/1.mp3"))
            service.sync(root)
            root.resolve("B").toFile().deleteRecursively()
            assertEquals(1, service.sync(root).removed)
        }

    @Test
    fun theSeenListSurvivesARestart() =
        runTest {
            val file = Files.createTempDirectory("seen").resolve("seen-books.txt")
            val first =
                LibraryService(
                    LibraryScanner(Dispatchers.Unconfined),
                    db.books,
                    clock,
                    seenBooks = FileSeenBooks(file, Dispatchers.Unconfined),
                )
            AudioFixtures.mp3(root.resolve("A/1.mp3"))
            first.sync(root)
            db.books.upsert(Book("far", "Elsewhere", "Far", null, null, null, 1, false, 1))
            val second =
                LibraryService(
                    LibraryScanner(Dispatchers.Unconfined),
                    db.books,
                    clock,
                    seenBooks = FileSeenBooks(file, Dispatchers.Unconfined),
                )
            assertEquals(0, second.sync(root).removed)
            assertTrue(Files.readAllLines(file).none { it == "far" })
        }
}
