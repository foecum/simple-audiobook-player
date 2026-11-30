package sap.desktop.sync

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Brings this device and a [SyncBackend] into line: pulls what other devices wrote and merges it
 * (SyncMerge), then pushes what changed here. One sync at a time. A failure of the backend leaves
 * the position (cursors) where it was, so the next sync simply tries again; merging is idempotent,
 * so nothing is lost and nothing is applied twice.
 *
 * Deletes made by the library scanner are not pushed (SYNC.md): a book whose folder is missing on
 * this device may be present on another. Deleted bookmarks, which only a user can cause, are.
 */
public class SyncEngine(
    private val store: SyncStore,
    private val settings: SyncSettings,
    private val backend: SyncBackend,
    private val state: SyncStateStore,
    private val nowMs: () -> Long,
) {
    private val running = Mutex()

    // The engine is the boundary between the app and storage and network code that may throw
    // anything; a failed sync is reported to the user and retried, never fatal.
    @Suppress("TooGenericExceptionCaught")
    public suspend fun sync(): SyncResult =
        running.withLock {
            try {
                run()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Napier.w("Sync failed", e)
                SyncResult.Failed(e.message ?: e::class.simpleName ?: "Sync failed")
            }
        }

    private suspend fun run(): SyncResult {
        val device = settings.current().deviceId
        val before = state.load()
        val pulled =
            (before.pulledCursor?.let { backend.pull(it) } ?: backend.snapshot()).getOrElse {
                return SyncResult.Failed(it.message ?: "Could not read the sync folder")
            }
        val applied = Applied()
        val pulledCount =
            PullMerger(store, settings).apply(
                pulled.changeSets.filter {
                    it.deviceId !=
                        device
                },
                device,
                applied,
            )
        val cursor = maxOf(before.pulledCursor ?: Long.MIN_VALUE, pulled.cursor)
        // Merging is idempotent, so the pull position can be saved before the push succeeds.
        state.save(before.copy(pulledCursor = cursor, echoKeys = before.echoKeys + applied.keys))

        val pushed = push(device, before.pushedThrough, before.echoKeys + applied.keys)
        if (pushed.error != null) return SyncResult.Failed(pushed.error)
        state.save(
            SyncState(
                pulledCursor = cursor,
                pushedThrough = pushed.through,
                echoKeys =
                    (before.echoKeys + applied.keys).filterTo(mutableSetOf()) {
                        EchoKeys.timestampOf(it) >
                            pushed.through
                    },
            ),
        )
        return SyncResult.Success(pulledCount, pushed.count, nowMs())
    }

    // ---- pushing ----

    private class PushOutcome(
        val count: Int,
        val through: Long,
        val error: String? = null,
    )

    private suspend fun push(
        device: String,
        since: Long,
        echoKeys: Set<String>,
    ): PushOutcome {
        val changes = store.changesSince(since)
        val ownSettings = settings.current()
        val books = changes.books.filter { !it.deleted && EchoKeys.of(it) !in echoKeys }
        val progress = changes.progress.filter { EchoKeys.of(it) !in echoKeys }
        val bookmarks = changes.bookmarks.filter { EchoKeys.of(it) !in echoKeys }
        val settingsChanged =
            ownSettings.updatedAt > since && EchoKeys.settings(ownSettings.updatedAt) !in echoKeys

        // Everything local up to here is now either sent or deliberately not sent.
        val through =
            listOfNotNull(
                since,
                changes.books.filter { EchoKeys.of(it) !in echoKeys }.maxOfOrNull { it.updatedAt },
                progress.maxOfOrNull { it.updatedAt },
                bookmarks.maxOfOrNull { it.updatedAt },
                ownSettings.updatedAt.takeIf { settingsChanged },
            ).max()

        val referenced =
            (progress.map { it.bookId } + bookmarks.map { it.bookId })
                .toSet()
                .filter { id -> books.none { it.id == id } }
                .mapNotNull { store.book(it) }
                .filter { !it.deleted }
        val set =
            ChangeSet(
                books = books + referenced,
                progress = progress,
                bookmarks = bookmarks,
                settings = ownSettings.takeIf { settingsChanged },
                deviceId = device,
                cursor = nowMs(),
            )
        if (set.isEmpty) return PushOutcome(0, through)
        backend.push(set).onFailure {
            return PushOutcome(
                0,
                since,
                it.message ?: "Could not write to the sync folder",
            )
        }
        return PushOutcome(
            books.size + progress.size + bookmarks.size + (if (settingsChanged) 1 else 0),
            through,
        )
    }
}
