package sap.desktop.library

import io.github.aakira.napier.Napier
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Something the UI may want to show about the library watcher. */
public sealed interface WatchUpdate {
    public data class Synced(
        val report: SyncReport,
    ) : WatchUpdate

    /** The library folder cannot be read (e.g. unmounted). The watcher keeps retrying. */
    public data class RootUnavailable(
        val message: String,
    ) : WatchUpdate

    /** Watching could not be set up. The flow ends; the library is still synced once. */
    public data class WatchFailed(
        val message: String,
    ) : WatchUpdate
}

/** Anything that can bring the database in line with a library folder. */
public fun interface LibrarySync {
    public suspend fun sync(root: Path): SyncReport
}

/**
 * Keeps the database in sync with the library folder: one sync when collection starts, then a
 * sync after each burst of changes. Syncs never overlap. While the folder is unavailable it
 * retries with exponential backoff and resyncs when the folder returns.
 */
public class LibraryWatcher(
    private val sync: LibrarySync,
    private val source: ChangeSource = DirectoryWatcher(),
    private val quietPeriod: Duration = DEFAULT_QUIET_PERIOD,
    private val initialBackoff: Duration = DEFAULT_INITIAL_BACKOFF,
    private val maxBackoff: Duration = DEFAULT_MAX_BACKOFF,
) {
    public fun watch(root: Path): Flow<WatchUpdate> =
        flow {
            var backoff = initialBackoff
            while (true) {
                var healthy = syncOnce(root)
                if (healthy) {
                    backoff = initialBackoff
                    when (watchSession(root)) {
                        SessionEnd.WatchingFailed -> return@flow
                        SessionEnd.SourceEnded -> delay(initialBackoff)
                        SessionEnd.RootLost -> healthy = false
                    }
                }
                if (!healthy) {
                    delay(backoff)
                    backoff = (backoff * 2).coerceAtMost(maxBackoff)
                }
            }
        }

    private enum class SessionEnd { SourceEnded, RootLost, WatchingFailed }

    /** Returns true if the sync worked, false if the root was unavailable. */
    private suspend fun FlowCollector<WatchUpdate>.syncOnce(root: Path): Boolean =
        try {
            emit(WatchUpdate.Synced(sync.sync(root)))
            true
        } catch (e: LibraryRootUnavailableException) {
            Napier.w("Library folder unavailable: ${e.message}", e)
            emit(WatchUpdate.RootUnavailable(e.message.orEmpty()))
            false
        }

    @OptIn(FlowPreview::class)
    private suspend fun FlowCollector<WatchUpdate>.watchSession(root: Path): SessionEnd =
        try {
            val lost =
                source
                    .changes(root)
                    .debounce(quietPeriod)
                    .map { syncOnce(root) }
                    .firstOrNull { healthy -> !healthy }
            if (lost == null) SessionEnd.SourceEnded else SessionEnd.RootLost
        } catch (e: LibraryRootUnavailableException) {
            Napier.w("Library folder unavailable: ${e.message}", e)
            emit(WatchUpdate.RootUnavailable(e.message.orEmpty()))
            SessionEnd.RootLost
        } catch (e: WatchRegistrationException) {
            Napier.e("Library watching failed: ${e.message}", e)
            emit(WatchUpdate.WatchFailed(e.message.orEmpty()))
            SessionEnd.WatchingFailed
        }

    public companion object {
        public val DEFAULT_QUIET_PERIOD: Duration = 2.seconds
        public val DEFAULT_INITIAL_BACKOFF: Duration = 5.seconds
        public val DEFAULT_MAX_BACKOFF: Duration = 60.seconds
    }
}
