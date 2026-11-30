package sap.desktop.ui.library

import sap.desktop.platform.LibraryStatus

/** How the state of the library folder reads to the user. */
internal fun statusText(status: LibraryStatus): String =
    when (status) {
        LibraryStatus.NoRoot -> ""
        LibraryStatus.Scanning -> "Scanning…"
        is LibraryStatus.Synced ->
            if (status.problems == 0) "Up to date" else "Up to date · ${status.problems} unreadable"
        is LibraryStatus.RootUnavailable -> "Folder unavailable: ${status.message}"
        is LibraryStatus.Failed -> "Not watching for changes: ${status.message}"
    }
