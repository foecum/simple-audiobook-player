package sap.desktop.ui.main

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How many panes fit. */
internal enum class LayoutMode {
    /** Chapters, player, books side by side. */
    THREE_PANE,

    /** Player (with chapters below it) and books. */
    TWO_PANE,

    /** One page at a time, with bottom navigation. */
    ONE_PANE,
}

internal val THREE_PANE_MIN_WIDTH: Dp = 1100.dp
internal val TWO_PANE_MIN_WIDTH: Dp = 720.dp

/** The layout for a window [width]. */
internal fun layoutFor(width: Dp): LayoutMode =
    when {
        width >= THREE_PANE_MIN_WIDTH -> LayoutMode.THREE_PANE
        width >= TWO_PANE_MIN_WIDTH -> LayoutMode.TWO_PANE
        else -> LayoutMode.ONE_PANE
    }

/** The pages of the one-pane layout. */
internal enum class Page { LIBRARY, PLAYING, CHAPTERS }
