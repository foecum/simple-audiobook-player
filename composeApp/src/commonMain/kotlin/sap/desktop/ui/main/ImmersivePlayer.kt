package sap.desktop.ui.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sap.desktop.model.Book
import sap.desktop.ui.art.ArtImage
import sap.desktop.ui.art.tileColors
import sap.desktop.ui.player.ActionStrip
import sap.desktop.ui.player.ChapterActions
import sap.desktop.ui.player.PlayerActions
import sap.desktop.ui.player.PlayerData
import sap.desktop.ui.player.SeekRow
import sap.desktop.ui.player.TransportControls
import sap.desktop.ui.waveform.WaveformView

private val SIDE_BY_SIDE_MIN_WIDTH = 600.dp
private val CARD_MAX_WIDTH = 780.dp
private val BIG_ART = 280.dp
private const val SCRIM_ALPHA = 0.5f
private const val CARD_ALPHA = 0.9f
private val BACKDROP_BLUR = 40.dp

/**
 * The player filling the whole window over a blurred copy of the book's art. Escape, the back
 * button, or a click on the art closes it; playback carries on either way.
 */
@Composable
internal fun ImmersivePlayer(
    data: PlayerData,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    onClose: () -> Unit,
) {
    val book = data.state.book ?: return
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier
            .fillMaxSize()
            .testTag("immersive")
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val escape = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                if (escape) onClose()
                escape
            }.pointerInput(Unit) { detectTapGestures { } },
    ) {
        Backdrop(book, data.art)
        TextButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).testTag("immersiveClose"),
        ) {
            Text("‹ Back", color = Color.White)
        }
        BoxWithConstraints(Modifier.align(Alignment.Center).padding(16.dp)) {
            ImmersiveCard(data, actions, chapterActions, maxWidth, onClose)
        }
    }
}

@Composable
private fun ImmersiveCard(
    data: PlayerData,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    available: Dp,
    onClose: () -> Unit,
) {
    val book = data.state.book ?: return
    val wide = available >= SIDE_BY_SIDE_MIN_WIDTH
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = CARD_ALPHA),
        modifier = Modifier.widthIn(max = CARD_MAX_WIDTH),
    ) {
        val artSide = if (wide) BIG_ART else minOf(available - 48.dp, BIG_ART)
        if (wide) {
            Row(
                Modifier.padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ImmersiveArt(book, data.art, artSide, onClose)
                ImmersiveControls(data, actions, chapterActions, Modifier.weight(1f, fill = false))
            }
        } else {
            Column(
                Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ImmersiveArt(book, data.art, artSide, onClose)
                ImmersiveControls(data, actions, chapterActions, Modifier)
            }
        }
    }
}

@Composable
private fun Backdrop(
    book: Book,
    art: ImageBitmap?,
) {
    if (art != null) {
        Image(
            art,
            null,
            Modifier.fillMaxSize().blur(BACKDROP_BLUR),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(Modifier.fillMaxSize().background(tileColors(book.id).second))
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = SCRIM_ALPHA)))
}

@Composable
private fun ImmersiveArt(
    book: Book,
    art: ImageBitmap?,
    side: Dp,
    onClose: () -> Unit,
) {
    ArtImage(
        book,
        art,
        Modifier
            .size(
                side,
            ).clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClose)
            .testTag("imm-art"),
        initialSize = MaterialTheme.typography.displayLarge.fontSize,
    )
}

@Composable
private fun ImmersiveControls(
    data: PlayerData,
    actions: PlayerActions,
    chapterActions: ChapterActions,
    modifier: Modifier,
) {
    val (state, chapters) = data
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TitleBlock(state, chapters, prefix = "imm-")
        SeekRow(state, actions, prefix = "imm-")
        TransportControls(state, chapters, actions, chapterActions, prefix = "imm-")
        ActionStrip(state, chapters.hasChapters, actions, chapterActions, prefix = "imm-")
        WaveformView(
            data.waveform,
            data.progress,
            Modifier.padding(top = 8.dp),
            tag = "imm-waveform",
        )
    }
}
