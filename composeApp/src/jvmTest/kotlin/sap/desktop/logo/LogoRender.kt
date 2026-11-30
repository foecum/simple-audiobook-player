package sap.desktop.logo

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import sap.desktop.ui.logo.drawAppLogo
import java.awt.image.BufferedImage

/** The icon sizes shipped in `packaging/icons`. */
internal val ICON_SIZES = listOf(16, 32, 48, 64, 128, 256, 512)

/** The logo drawn by the app's own code at [px] by [px]. */
internal fun renderLogo(px: Int): BufferedImage {
    val bitmap = ImageBitmap(px, px)
    CanvasDrawScope().draw(
        Density(1f),
        LayoutDirection.Ltr,
        Canvas(bitmap),
        Size(px.toFloat(), px.toFloat()),
    ) {
        drawAppLogo(px.toFloat())
    }
    return bitmap.toAwtImage()
}
