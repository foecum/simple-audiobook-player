package sap.desktop.platform

import kotlinx.coroutines.flow.Flow
import sap.desktop.model.Settings

/** Reads and writes the user's [Settings] in the platform's config location. */
internal interface ConfigStore {
    /** Settings from disk, or fresh defaults (saved immediately) on a first launch. */
    suspend fun load(): Settings

    suspend fun save(settings: Settings)
}

/** Lets the user choose a folder. */
internal fun interface FolderPicker {
    /** The chosen folder's absolute path, or null if the user cancelled. */
    suspend fun pick(startAt: String?): String?
}

/** Live status of the library folder, as far as the UI is concerned. */
internal sealed interface LibraryStatus {
    data object NoRoot : LibraryStatus

    data object Scanning : LibraryStatus

    data class Synced(
        val problems: Int,
    ) : LibraryStatus

    data class RootUnavailable(
        val message: String,
    ) : LibraryStatus

    data class Failed(
        val message: String,
    ) : LibraryStatus
}

/** Keeps the database in sync with a library folder and reports how that is going. */
internal fun interface LibraryStatusSource {
    fun statuses(rootPath: String): Flow<LibraryStatus>
}
