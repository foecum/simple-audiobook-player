package sap.desktop

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import sap.desktop.model.Book
import sap.desktop.model.Settings
import sap.desktop.platform.ConfigStore
import sap.desktop.platform.FolderPicker
import sap.desktop.platform.LibraryStatus
import sap.desktop.platform.LibraryStatusSource

fun testBook(
    id: String,
    title: String = "Title $id",
    author: String? = "Author",
    durationMs: Long? = 60_000,
) = Book(id, "folder/$id", title, author, null, durationMs, 1, false, 1)

internal class FakeConfigStore(
    root: String? = null,
) : ConfigStore {
    var settings: Settings = Settings.default("device", 0).copy(libraryRootPath = root)

    override suspend fun load(): Settings = settings

    override suspend fun save(settings: Settings) {
        this.settings = settings
    }
}

internal class FakeFolderPicker(
    var answer: String? = null,
) : FolderPicker {
    var startedAt: String? = null

    override suspend fun pick(startAt: String?): String? {
        startedAt = startAt
        return answer
    }
}

internal class FakeStatusSource(
    private val status: Flow<LibraryStatus> = flowOf(LibraryStatus.Synced(0)),
) : LibraryStatusSource {
    val watched = mutableListOf<String>()
    val latest = MutableStateFlow<String?>(null)

    override fun statuses(rootPath: String): Flow<LibraryStatus> {
        watched += rootPath
        latest.value = rootPath
        return status
    }
}
