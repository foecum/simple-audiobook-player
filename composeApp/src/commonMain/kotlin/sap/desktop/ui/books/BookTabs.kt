package sap.desktop.ui.books

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import sap.desktop.model.LibraryView
import sap.desktop.ui.TabItem
import sap.desktop.ui.UnderlineTabs
import sap.desktop.ui.library.LibraryUiState

private val PILL_HEIGHT = 34.dp
private val ICON_SIZE = 16.dp
private const val SOFT_ALPHA = 0.12f
private const val LENS_RADIUS = 0.34f
private const val LENS_CENTER = 0.42f
private const val HANDLE_START = 0.72f
private const val HANDLE_END = 0.92f

/**
 * The row above the shelves: underlined tabs (All, In progress, New, Done), a round search
 * button, and the thumbnails/list toggle. The search button opens a compact one-line field in
 * place of the tabs.
 */
@Composable
internal fun TabsAndSearch(
    state: LibraryUiState,
    actions: LibraryActions,
) {
    var searching by remember { mutableStateOf(state.query.isNotEmpty()) }
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (searching) {
            SearchField(state.query, actions.onQuery, Modifier.weight(1f)) {
                actions.onQuery("")
                searching = false
            }
        } else {
            UnderlineTabs(
                items = ShelfTab.entries.map { TabItem(it.shortLabel(), "tab-$it", it.label()) },
                selected = state.tab.ordinal,
                onSelect = { actions.onTab(ShelfTab.entries[it]) },
                modifier = Modifier.weight(1f),
            )
            RoundButton("Search", "searchButton") { searching = true }
        }
        ViewToggle(state.view, actions.onView)
    }
}

@Composable
private fun RoundButton(
    description: String,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(PILL_HEIGHT)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = SOFT_ALPHA))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        MagnifierIcon(MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        modifier
            .height(PILL_HEIGHT)
            .clip(RoundedCornerShape(PILL_HEIGHT))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = SOFT_ALPHA))
            .padding(start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MagnifierIcon(MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    "Search",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle =
                    MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("searchField"),
            )
        }
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
                .semantics {
                    contentDescription =
                        "Close search"
                }.testTag("searchClose"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "✕",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A small magnifying glass, drawn so it needs no icon font. */
@Composable
private fun MagnifierIcon(color: Color) {
    Canvas(Modifier.size(ICON_SIZE)) {
        val stroke = 2.dp.toPx()
        val radius = size.minDimension * LENS_RADIUS
        val center = Offset(size.width * LENS_CENTER, size.height * LENS_CENTER)
        drawCircle(color, radius, center, style = Stroke(stroke))
        val from = Offset(center.x + radius * HANDLE_START, center.y + radius * HANDLE_START)
        drawLine(
            color,
            from,
            Offset(size.width * HANDLE_END, size.height * HANDLE_END),
            stroke,
            StrokeCap.Round,
        )
    }
}

@Composable
private fun ViewToggle(
    view: LibraryView,
    onView: (LibraryView) -> Unit,
) {
    val next = if (view == LibraryView.THUMBNAILS) LibraryView.LIST else LibraryView.THUMBNAILS
    Box(
        Modifier
            .size(PILL_HEIGHT)
            .clip(CircleShape)
            .clickable { onView(next) }
            .semantics {
                contentDescription =
                    if (next == LibraryView.LIST) "Show as list" else "Show as covers"
            }.testTag(if (next == LibraryView.LIST) "viewList" else "viewThumbnails"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (view ==
                LibraryView.THUMBNAILS
            ) {
                "☰"
            } else {
                "▦"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun ShelfTab.shortLabel(): String =
    when (this) {
        ShelfTab.ALL -> "All"
        ShelfTab.IN_PROGRESS -> "In progress"
        ShelfTab.NOT_STARTED -> "New"
        ShelfTab.COMPLETED -> "Done"
    }
