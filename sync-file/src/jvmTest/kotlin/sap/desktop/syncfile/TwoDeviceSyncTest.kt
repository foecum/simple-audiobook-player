package sap.desktop.syncfile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.model.Settings
import sap.desktop.model.Theme
import sap.desktop.sync.DatabaseSyncStore
import sap.desktop.sync.SyncEngine
import sap.desktop.sync.SyncMerge
import sap.desktop.sync.SyncResult
import sap.desktop.sync.SyncSettings
import sap.desktop.sync.SyncState
import sap.desktop.sync.SyncStateStore
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val SECOND = 1_000L
private const val HOUR = 3_600_000L

/** Two real databases and engines syncing through a real folder. */
class TwoDeviceSyncTest {
    private val folder = Files.createTempDirectory("shared-sync")
    private var now = 1_000_000_000_000L

    private inner class Peer(
        val name: String,
    ) {
        val db: AppDatabase = DatabaseFactory.inMemory(Clock { now }, Dispatchers.Unconfined)
        var settings: Settings = Settings.default(name, 0)
        private var saved = SyncState()
        val engine =
            SyncEngine(
                DatabaseSyncStore(db),
                object : SyncSettings {
                    override suspend fun current() = settings

                    override suspend fun applyRemote(remote: Settings) {
                        settings = SyncMerge.withSyncedFields(settings, remote)
                    }
                },
                FileSyncBackend(folder, name, { now }, Dispatchers.Unconfined),
                object : SyncStateStore {
                    override suspend fun load() = saved

                    override suspend fun save(state: SyncState) {
                        saved = state
                    }
                },
            ) { now }

        suspend fun sync() = assertIs<SyncResult.Success>(engine.sync())

        suspend fun addBook(
            id: String,
            folderPath: String = "f-$id",
        ) = db.books.upsert(Book(id, folderPath, "T$id", null, null, 1000, now, false, now))
    }

    private val a = Peer("devA")
    private val b = Peer("devB")

    @Test
    fun aNewBookWithProgressAndABookmarkReachesTheOtherDevice() =
        runTest {
            a.addBook("x")
            now += SECOND
            a.db.progress.save("x", 42_000, 1.25f)
            a.db.bookmarks.save(Bookmark("m", "x", 7_000, "here", now, now))
            a.sync()
            b.sync()
            assertEquals(
                "Tx",
                b.db.books
                    .get("x")
                    ?.title,
            )
            assertEquals(
                42_000,
                b.db.progress
                    .get("x")
                    ?.positionMs,
            )
            assertEquals(
                "here",
                b.db.bookmarks
                    .get("m")
                    ?.label,
            )
        }

    @Test
    fun progressMadeLaterOnTheOtherDeviceWins() =
        runTest {
            a.addBook("x")
            a.db.progress.save("x", 10_000, 1f)
            a.sync()
            b.sync()
            now += 10 * 60 * SECOND
            b.db.progress.save("x", 90_000, 1f)
            b.sync()
            a.sync()
            assertEquals(
                90_000,
                a.db.progress
                    .get("x")
                    ?.positionMs,
            )
        }

    @Test
    fun bothListeningAtTheSameTimeKeepsTheFurtherPosition() =
        runTest {
            a.addBook("x")
            a.sync()
            b.sync()
            now += 10 * SECOND
            a.db.progress.save("x", 500_000, 1f)
            now += 5 * SECOND
            b.db.progress.save("x", 120_000, 1f)
            repeat(2) {
                a.sync()
                b.sync()
            }
            assertEquals(
                500_000,
                a.db.progress
                    .get("x")
                    ?.positionMs,
            )
            assertEquals(
                500_000,
                b.db.progress
                    .get("x")
                    ?.positionMs,
            )
            assertEquals(a.db.progress.get("x"), b.db.progress.get("x"))
        }

    @Test
    fun aDeletedBookmarkDisappearsOnTheOtherDevice() =
        runTest {
            a.addBook("x")
            a.db.bookmarks.save(Bookmark("m", "x", 1, null, now, now))
            a.sync()
            b.sync()
            now += SECOND
            b.db.bookmarks.softDelete("m")
            b.sync()
            a.sync()
            assertTrue(
                a.db.bookmarks
                    .get("m")
                    ?.deleted == true,
            )
        }

    @Test
    fun aSyncedSettingTravelsAndALocalOneStays() =
        runTest {
            a.settings =
                a.settings.copy(theme = Theme.DARK, updatedAt = now, libraryRootPath = "/a")
            b.settings = b.settings.copy(libraryRootPath = "/b")
            a.sync()
            b.sync()
            assertEquals(Theme.DARK, b.settings.theme)
            assertEquals("/b", b.settings.libraryRootPath)
        }

    @Test
    fun theSameLibraryScannedOnBothDevicesBecomesOneBookKeepingBothSidesData() =
        runTest {
            a.addBook("id-a", folderPath = "Dune")
            b.addBook("id-b", folderPath = "Dune")
            now += SECOND
            a.db.progress.save("id-a", 30_000, 1f)
            b.db.bookmarks.save(Bookmark("m", "id-b", 5_000, "mine", now, now))
            repeat(2) {
                a.sync()
                b.sync()
            }
            listOf(a, b).forEach { peer ->
                val books =
                    peer.db.books
                        .all()
                        .filter { !it.deleted }
                assertEquals(listOf("id-a"), books.map { it.id }, peer.name)
                assertEquals(
                    30_000,
                    peer.db.progress
                        .get("id-a")
                        ?.positionMs,
                    peer.name,
                )
                assertEquals(
                    "id-a",
                    peer.db.bookmarks
                        .get("m")
                        ?.bookId,
                    peer.name,
                )
            }
        }

    @Test
    fun aDeviceOfflineAcrossCompactionCatchesUp() =
        runTest {
            a.addBook("x")
            repeat(25) { i ->
                now += 2 * HOUR
                a.db.progress.save("x", i * 1_000L, 1f)
                a.sync()
            }
            assertNotNull(
                Files.list(folder).use { s ->
                    s
                        .filter {
                            it.fileName.toString() ==
                                "state.json"
                        }.findFirst()
                        .orElse(null)
                },
            )
            b.sync()
            assertEquals(
                24_000,
                b.db.progress
                    .get("x")
                    ?.positionMs,
            )
            now += 3 * HOUR
            a.db.bookmarks.save(Bookmark("late", "x", 1, null, now, now))
            a.sync()
            b.sync()
            assertEquals(
                "late",
                b.db.bookmarks
                    .get("late")
                    ?.id,
            )
        }

    @Test
    fun aFolderThatDisappearsIsAFailureNotACrash() =
        runTest {
            val gone = Peer("devC")
            folder.toFile().deleteRecursively()
            assertIs<SyncResult.Failed>(gone.engine.sync())
        }

    @Test
    fun renamingABookKeepsTheFurtherPositionAndTellsTheAppFirst() =
        runTest {
            val db = DatabaseFactory.inMemory(Clock { now }, Dispatchers.Unconfined)
            val told = mutableListOf<Pair<String, Boolean>>()
            val store =
                DatabaseSyncStore(db, {}) { old, new ->
                    told += "$old>$new" to (db.books.get(old) != null)
                }
            db.books.upsert(Book("b", "Dune", "Dune", null, null, 1000, now, false, now))
            db.books.upsert(Book("a", "Dune", "Dune", null, null, 1000, now, false, now))
            db.progress.save("b", 5 * 3_600_000L, 1f)
            now += SECOND
            db.progress.save("a", 600_000L, 1f)
            store.rekeyBook("b", "a")
            assertEquals(5 * 3_600_000L, db.progress.get("a")?.positionMs, "nobody is rewound")
            assertEquals(listOf("b>a" to true), told, "told while the old row still existed")
            assertEquals(null, db.books.get("b"))
        }

    @Test
    fun theNewestStampCoversEveryTable() =
        runTest {
            val db = DatabaseFactory.inMemory(Clock { now }, Dispatchers.Unconfined)
            val store = DatabaseSyncStore(db)
            assertEquals(0L, store.newestStamp())
            db.books.upsert(Book("x", "X", "X", null, null, 1000, now, false, now))
            now += HOUR
            db.bookmarks.save(Bookmark("m", "x", 1, null, now, now))
            assertEquals(now, store.newestStamp())
        }
}
