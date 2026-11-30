package sap.desktop.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import sap.desktop.model.Book
import sap.desktop.model.Settings
import sap.desktop.ui.art.ArtImage
import sap.desktop.ui.art.rememberArt
import sap.desktop.ui.books.BooksPane
import sap.desktop.ui.books.BooksPaneData
import sap.desktop.ui.player.PlayerData
import sap.desktop.ui.settings.SettingsActions
import sap.desktop.ui.settings.SettingsScreen
import sap.desktop.ui.settings.SyncActions

private val SIDE_PANE_WIDTH = 340.dp
private val CHAPTERS_PANE_WIDTH = 250.dp
private val EMBEDDED_CHAPTERS_HEIGHT = 320.dp
private const val AMBIENT_ALPHA = 0.35f
private const val PANEL_ALPHA = 0.78f
private val AMBIENT_BLUR = 48.dp
private const val ART_PX = 640

/** The whole window: top bar, the panes that fit the width, and the immersive player on top. */
@Composable
internal fun MainScreen(app: AppViewModels) {
    val player by app.player.state.collectAsState()
    val chapters by app.chapters.state.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val notice by app.artChooser.notice.collectAsState()
    val waveform by app.waveform.state.collectAsState()
    val audio by app.audio.state.collectAsState()
    val art = rememberArt(app.art, player.book, ART_PX)
    val data = PlayerData(player, chapters, art, notice, waveform, audio)
    val ambient = settings?.ambientBackground == true && art != null
    var immersive by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            if (ambient && art != null) {
                Image(
                    art,
                    null,
                    Modifier.fillMaxSize().blur(AMBIENT_BLUR),
                    contentScale = ContentScale.Crop,
                    alpha = AMBIENT_ALPHA,
                )
            }
            Layout(app, data, ambient, { settingsOpen = true }) { immersive = true }
            AnimatedVisibility(
                visible = immersive && player.book != null,
                enter = fadeIn() + scaleIn(initialScale = 0.92f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f),
            ) {
                ImmersivePlayer(
                    data,
                    playerActions(app) { immersive = true },
                    chapterActions(app),
                ) {
                    immersive = false
                }
            }
            if (settingsOpen) SettingsPage(app, settings) { settingsOpen = false }
        }
    }
}

/** The settings page over the whole window. */
@Composable
private fun SettingsPage(
    app: AppViewModels,
    settings: Settings?,
    onBack: () -> Unit,
) {
    val library by app.library.state.collectAsState()
    val syncStatus by app.sync.status.collectAsState()
    SettingsScreen(
        settings,
        library,
        syncStatus,
        SettingsActions(
            onBack = onBack,
            onChooseFolder = app.library::chooseFolder,
            onChange = app.settings::updateSynced,
            onChangeLocal = app.settings::updateLocal,
            sync =
                SyncActions(
                    onSetEnabled = app.sync::setEnabled,
                    onChooseFolder = app.sync::chooseFolder,
                    onSyncNow = app.sync::syncNow,
                ),
        ),
    )
}

/** The panes, each as a function of the space it is given. */
private class Panes(
    val chapters: @Composable (Modifier) -> Unit,
    val player: @Composable (Modifier, @Composable () -> Unit) -> Unit,
    val books: @Composable (Modifier) -> Unit,
)

@Composable
private fun Layout(
    app: AppViewModels,
    data: PlayerData,
    ambient: Boolean,
    openSettings: () -> Unit,
    openImmersive: () -> Unit,
) {
    val library by app.library.state.collectAsState()
    val bookmarks by app.bookmarks.state.collectAsState()
    var page by remember { mutableStateOf(Page.LIBRARY) }
    val actions = playerActions(app, openImmersive)
    val chapterActions = chapterActions(app)
    val libraryActions = libraryActions(app, openSettings) { page = Page.PLAYING }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val mode = layoutFor(maxWidth)
        val panes =
            Panes(
                chapters = { m ->
                    ChaptersPane(data.chapters, bookmarks, actions, chapterActions, m)
                },
                player = { m, below -> PlayerPane(data, actions, chapterActions, m, below) },
                books = { m ->
                    val pane =
                        BooksPaneData(
                            library,
                            data.state.book?.id,
                            showHeader =
                                mode == LayoutMode.ONE_PANE,
                        )
                    BooksPane(pane, app.art, libraryActions, m)
                },
            )
        Column(Modifier.fillMaxSize().testTag("layout-$mode")) {
            Box(Modifier.weight(1f)) {
                when (mode) {
                    LayoutMode.THREE_PANE -> ThreePanes(panes, ambient)
                    LayoutMode.TWO_PANE -> TwoPanes(panes, ambient)
                    LayoutMode.ONE_PANE ->
                        Panel(Modifier.fillMaxSize().padding(8.dp), ambient) {
                            when (page) {
                                Page.LIBRARY -> panes.books(Modifier.fillMaxSize())
                                Page.PLAYING ->
                                    panes.player(Modifier.fillMaxSize()) {
                                        PlayerExtras(data, actions, chapterActions)
                                    }
                                Page.CHAPTERS -> panes.chapters(Modifier.fillMaxSize())
                            }
                        }
                }
            }
            if (mode == LayoutMode.ONE_PANE) {
                val book = data.state.book
                if (book != null && page != Page.PLAYING) {
                    CompactBar(book, data.art, data.state.isPlaying, actions.onTogglePlay) {
                        page =
                            Page.PLAYING
                    }
                }
                BottomNavigation(page) { page = it }
            } else {
                BottomStrip(data, actions, chapterActions, openSettings, ambient)
            }
        }
    }
}

@Composable
private fun ThreePanes(
    panes: Panes,
    ambient: Boolean,
) {
    val tall = Modifier.fillMaxHeight()
    Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Panel(tall.width(CHAPTERS_PANE_WIDTH), ambient) { panes.chapters(Modifier.fillMaxSize()) }
        Panel(tall.weight(1f), ambient) { panes.player(Modifier.fillMaxSize()) {} }
        Panel(tall.width(SIDE_PANE_WIDTH), ambient) { panes.books(Modifier.fillMaxSize()) }
    }
}

@Composable
private fun TwoPanes(
    panes: Panes,
    ambient: Boolean,
) {
    val tall = Modifier.fillMaxHeight()
    Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Panel(tall.weight(1f), ambient) {
            panes.player(Modifier.fillMaxSize()) {
                panes.chapters(Modifier.fillMaxWidth().height(EMBEDDED_CHAPTERS_HEIGHT))
            }
        }
        Panel(tall.width(SIDE_PANE_WIDTH), ambient) { panes.books(Modifier.fillMaxSize()) }
    }
}

@Composable
internal fun Panel(
    modifier: Modifier,
    ambient: Boolean,
    content: @Composable () -> Unit,
) {
    val color = MaterialTheme.colorScheme.surfaceContainerLow
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = if (ambient) color.copy(alpha = PANEL_ALPHA) else color,
        content = content,
    )
}

@Composable
private fun CompactBar(
    book: Book,
    art: ImageBitmap?,
    playing: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    Surface(
        onClick = onOpen,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().testTag("compactBar"),
    ) {
        Row(
            Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtImage(book, art, Modifier.height(40.dp).width(40.dp).background(Color.Transparent))
            Text(book.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = onToggle, modifier = Modifier.testTag("compactPlayPause")) {
                Text(if (playing) "Pause" else "Play")
            }
        }
    }
}

@Composable
private fun BottomNavigation(
    page: Page,
    onPage: (Page) -> Unit,
) {
    NavigationBar {
        listOf(
            Triple(Page.LIBRARY, "▦", "Library"),
            Triple(Page.PLAYING, "▶", "Playing"),
            Triple(Page.CHAPTERS, "☰", "Chapters"),
        ).forEach { (target, glyph, label) ->
            NavigationBarItem(
                selected = page == target,
                onClick = { onPage(target) },
                icon = { Text(glyph) },
                label = { Text(label) },
                modifier = Modifier.testTag("nav-$target"),
            )
        }
    }
}
