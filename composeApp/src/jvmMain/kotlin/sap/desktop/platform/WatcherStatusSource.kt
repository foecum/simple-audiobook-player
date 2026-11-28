package sap.desktop.platform

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import sap.desktop.library.LibraryWatcher
import sap.desktop.library.WatchUpdate
import java.nio.file.Paths

/** Reports on a [LibraryWatcher] watching the chosen folder. */
internal class WatcherStatusSource(
    private val watcher: LibraryWatcher,
) : LibraryStatusSource {
    override fun statuses(rootPath: String): Flow<LibraryStatus> =
        watcher.watch(Paths.get(rootPath)).map { update ->
            when (update) {
                is WatchUpdate.Synced -> LibraryStatus.Synced(update.report.problems.size)
                is WatchUpdate.RootUnavailable -> LibraryStatus.RootUnavailable(update.message)
                is WatchUpdate.WatchFailed -> LibraryStatus.Failed(update.message)
            }
        }
}
