package sap.desktop.sync

import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.model.Progress

/** Entities taken from another device during one sync. */
internal class Applied {
    val keys = mutableSetOf<String>()

    operator fun plusAssign(key: String) {
        keys += key
    }
}

/** `kind:id@updatedAt` names for an entity version, to tell what came from elsewhere. */
internal object EchoKeys {
    fun of(book: Book) = "b:${book.id}@${book.updatedAt}"

    fun of(progress: Progress) = "p:${progress.bookId}@${progress.updatedAt}"

    fun of(bookmark: Bookmark) = "m:${bookmark.id}@${bookmark.updatedAt}"

    fun settings(updatedAt: Long) = "s:settings@$updatedAt"

    fun timestampOf(key: String): Long = key.substringAfterLast('@').toLong()
}
