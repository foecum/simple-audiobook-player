package sap.desktop.sync

import io.github.aakira.napier.Napier

/**
 * The pull half of a sync: aligns book ids, then merges every entity of the pulled change sets
 * into this device's store with the rules in [SyncMerge].
 */
internal class PullMerger(
    private val store: SyncStore,
    private val settings: SyncSettings,
) {
    suspend fun apply(
        sets: List<ChangeSet>,
        device: String,
        applied: Applied,
    ): Int {
        if (sets.isEmpty()) return 0
        val ordered = sets.sortedWith(compareBy({ it.cursor }, { it.deviceId }))
        val plan = BookIdentity.plan(store.allBooks(), ordered.flatMap { it.books })
        plan.rekeyLocal.forEach { (old, canonical) -> store.rekeyBook(old, canonical) }
        var count = 0
        ordered.forEach { set -> count += mergeBooks(set, plan, device, applied) }
        ordered.forEach { set -> count += mergeProgress(set, plan, device, applied) }
        ordered.forEach { set -> count += mergeBookmarks(set, plan, device, applied) }
        ordered.forEach { set -> count += mergeSettings(set, device, applied) }
        return count
    }

    private suspend fun mergeBooks(
        set: ChangeSet,
        plan: IdentityPlan,
        device: String,
        applied: Applied,
    ): Int =
        set.books.map { it.copy(id = plan.canonical(it.id)) }.count { remote ->
            val result = SyncMerge.book(store.book(remote.id), remote, device, set.deviceId)
            result?.let {
                store.saveBook(it)
                applied += EchoKeys.of(it)
            } != null
        }

    private suspend fun mergeProgress(
        set: ChangeSet,
        plan: IdentityPlan,
        device: String,
        applied: Applied,
    ): Int =
        set.progress.map { it.copy(bookId = plan.canonical(it.bookId)) }.count { remote ->
            val result =
                if (knows(remote.bookId)) {
                    SyncMerge.progress(store.progress(remote.bookId), remote, device, set.deviceId)
                } else {
                    null
                }
            result?.let {
                store.saveProgress(it)
                // A blend of both sides (max position) is news to the others, so it is pushed.
                if (it == remote) applied += EchoKeys.of(it)
            } != null
        }

    private suspend fun mergeBookmarks(
        set: ChangeSet,
        plan: IdentityPlan,
        device: String,
        applied: Applied,
    ): Int =
        set.bookmarks.map { it.copy(bookId = plan.canonical(it.bookId)) }.count { remote ->
            val result =
                if (knows(remote.bookId)) {
                    SyncMerge.bookmark(store.bookmark(remote.id), remote, device, set.deviceId)
                } else {
                    null
                }
            result?.let {
                store.saveBookmark(it)
                applied += EchoKeys.of(it)
            } != null
        }

    private suspend fun mergeSettings(
        set: ChangeSet,
        device: String,
        applied: Applied,
    ): Int {
        val remote = set.settings ?: return 0
        val merged =
            SyncMerge.settings(settings.current(), remote, device, set.deviceId) ?: return 0
        settings.applyRemote(merged)
        applied += EchoKeys.settings(merged.updatedAt)
        return 1
    }

    /** Whether the entity's book is here; without it the entity cannot be stored. */
    private suspend fun knows(bookId: String): Boolean {
        val known = store.book(bookId) != null
        if (!known) Napier.w("Skipping an entity of unknown book $bookId")
        return known
    }
}
