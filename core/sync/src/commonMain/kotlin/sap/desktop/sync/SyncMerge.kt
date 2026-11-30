package sap.desktop.sync

import sap.desktop.model.Book
import sap.desktop.model.Bookmark
import sap.desktop.model.Progress
import sap.desktop.model.Settings
import kotlin.math.max

/**
 * The merge rules of AGENTS.md §6 for one entity: each function takes the local copy (or null)
 * and a remote one with the devices that wrote them, and returns what to store, or null when the
 * local copy already stands. Every rule is symmetric, so two devices that exchange their copies
 * end with the same result.
 */
public object SyncMerge {
    /**
     * Last write wins on `updatedAt`, a tie going to the smaller device id. A tombstone is just a
     * newer (or older) version of the book: a delete beats an older edit, and loses to a newer one.
     */
    public fun book(
        local: Book?,
        remote: Book,
        localDevice: String,
        remoteDevice: String,
    ): Book? =
        when {
            local == null -> remote
            remoteWins(remote.updatedAt, remoteDevice, local.updatedAt, localDevice) ->
                remote.takeIf {
                    it !=
                        local
                }
            else -> null
        }

    public fun bookmark(
        local: Bookmark?,
        remote: Bookmark,
        localDevice: String,
        remoteDevice: String,
    ): Bookmark? =
        when {
            local == null -> remote
            remoteWins(remote.updatedAt, remoteDevice, local.updatedAt, localDevice) ->
                remote.takeIf {
                    it !=
                        local
                }
            else -> null
        }

    /**
     * Two positions saved within [MergeRules.PROGRESS_WINDOW_MS] of each other were both "current",
     * so the further one is kept (a stale device never rewinds you); the speed and the timestamp
     * are the newer side's. Otherwise last write wins.
     */
    public fun progress(
        local: Progress?,
        remote: Progress,
        localDevice: String,
        remoteDevice: String,
    ): Progress? {
        if (local == null) return remote
        val remoteWins = remoteWins(remote.updatedAt, remoteDevice, local.updatedAt, localDevice)
        val winner = if (remoteWins) remote else local
        val merged =
            if (MergeRules.progressWithinWindow(local.updatedAt, remote.updatedAt)) {
                winner.copy(
                    positionMs = max(local.positionMs, remote.positionMs),
                    updatedAt = max(local.updatedAt, remote.updatedAt),
                )
            } else {
                winner
            }
        return merged.takeIf { it != local }
    }

    /** Last write wins; only the synced fields are taken, so local fields are never overwritten. */
    public fun settings(
        local: Settings,
        remote: Settings,
        localDevice: String,
        remoteDevice: String,
    ): Settings? {
        if (!remoteWins(remote.updatedAt, remoteDevice, local.updatedAt, localDevice)) return null
        return withSyncedFields(local, remote).takeIf { it != local }
    }

    /** [local] with every synced field taken from [remote] (`updatedAt` included). */
    public fun withSyncedFields(
        local: Settings,
        remote: Settings,
    ): Settings =
        local.copy(
            theme = remote.theme,
            playbackSpeed = remote.playbackSpeed,
            autoRewindMs = remote.autoRewindMs,
            autoRewindThresholdMs = remote.autoRewindThresholdMs,
            skipSilence = remote.skipSilence,
            volumeBoostDb = remote.volumeBoostDb,
            stopAtChapterEnd = remote.stopAtChapterEnd,
            accent = remote.accent,
            ambientBackground = remote.ambientBackground,
            updatedAt = remote.updatedAt,
        )

    private fun remoteWins(
        remoteAt: Long,
        remoteDevice: String,
        localAt: Long,
        localDevice: String,
    ): Boolean = MergeRules.aWins(remoteAt, remoteDevice, localAt, localDevice)
}
