@file:Suppress("MagicNumber") // Drawing coordinates of the logo, on a 96 x 96 grid.

package sap.desktop.ui.logo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp

private const val GRID = 96f
private val TILE = Color(0xFF534AB7)
private val PAGES = Color(0xFFEEEDFE)
private val SPINE = Color(0xFFAFA9EC)

/** Below this size the wave is two thick bars, so it stays readable as an icon. */
private const val DETAILED_FROM_PX = 40f

/** The app's logo: an open book with a sound wave, in a rounded purple tile. */
@Composable
internal fun AppLogo(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(size)) { drawAppLogo(this.size.minDimension) }
}

/** Draws the logo filling a square of [side] pixels at the origin. */
internal fun DrawScope.drawAppLogo(side: Float) {
    val k = side / GRID

    fun p(v: Float) = v * k
    drawRoundRect(TILE, Offset(p(4f), p(4f)), Size(p(88f), p(88f)), CornerRadius(p(22f)))
    val pages =
        Path().apply {
            moveTo(p(48f), p(72f))
            cubicTo(p(38f), p(63f), p(26f), p(61f), p(15f), p(63f))
            lineTo(p(15f), p(33f))
            cubicTo(p(26f), p(31f), p(38f), p(33f), p(48f), p(42f))
            cubicTo(p(58f), p(33f), p(70f), p(31f), p(81f), p(33f))
            lineTo(p(81f), p(63f))
            cubicTo(p(70f), p(61f), p(58f), p(63f), p(48f), p(72f))
            close()
        }
    drawPath(pages, PAGES)
    val detailed = side >= DETAILED_FROM_PX
    if (detailed) drawLine(SPINE, Offset(p(48f), p(42f)), Offset(p(48f), p(72f)), p(2f))
    val bars =
        if (detailed) {
            listOf(
                30f to (50f to 56f),
                38f to (45f to 61f),
                58f to (45f to 61f),
                66f to (50f to 56f),
            )
        } else {
            listOf(34f to (47f to 59f), 62f to (47f to 59f))
        }
    val width = if (detailed) 4f else 8f
    bars.forEach { (x, y) ->
        drawLine(
            TILE,
            Offset(p(x), p(y.first)),
            Offset(p(x), p(y.second)),
            p(width),
            StrokeCap.Round,
        )
    }
}

/** The logo as a [Painter], for the window icon. */
internal class LogoPainter : Painter() {
    override val intrinsicSize: Size = Size(256f, 256f)

    override fun DrawScope.onDraw() {
        drawAppLogo(size.minDimension)
    }
}
