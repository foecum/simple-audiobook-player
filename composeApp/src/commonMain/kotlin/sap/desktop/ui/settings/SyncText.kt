package sap.desktop.ui.settings

import sap.desktop.platform.SyncStatus

/** A sentence for the sync status line. */
internal fun syncStatusText(status: SyncStatus): String =
    when (status) {
        SyncStatus.Off -> "Sync is off"
        is SyncStatus.Syncing -> "Syncing…"
        is SyncStatus.Idle -> if (status.lastAtMs == null) "Waiting to sync" else "Up to date"
        is SyncStatus.Failed -> "Could not sync: ${status.message}"
    }
