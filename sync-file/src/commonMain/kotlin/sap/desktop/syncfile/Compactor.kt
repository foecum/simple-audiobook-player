package sap.desktop.syncfile

import sap.desktop.sync.ChangeSet
import sap.desktop.sync.CompactedState

/**
 * Folds many pushes into one [ChangeSet] per device: the newest version of every entity that
 * device wrote. Devices stay apart because an exact-tie conflict is decided by the writer.
 */
internal object Compactor {
    fun compact(
        sets: List<ChangeSet>,
        writtenAt: Long,
    ): CompactedState =
        CompactedState(
            writtenAt,
            sets.groupBy { it.deviceId }.toSortedMap().map { (device, own) -> fold(device, own) },
        )

    private fun fold(
        device: String,
        sets: List<ChangeSet>,
    ): ChangeSet =
        ChangeSet(
            books =
                sets.flatMap { it.books }.groupBy { it.id }.values.map { v ->
                    v.maxBy { it.updatedAt }
                },
            progress =
                sets.flatMap { it.progress }.groupBy { it.bookId }.values.map { v ->
                    v.maxBy { it.updatedAt }
                },
            bookmarks =
                sets.flatMap { it.bookmarks }.groupBy { it.id }.values.map { v ->
                    v.maxBy { it.updatedAt }
                },
            settings = sets.mapNotNull { it.settings }.maxByOrNull { it.updatedAt },
            deviceId = device,
            cursor = sets.maxOf { it.cursor },
        )
}
