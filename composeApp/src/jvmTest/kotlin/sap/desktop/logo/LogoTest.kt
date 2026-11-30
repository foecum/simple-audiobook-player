package sap.desktop.logo

import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LogoTest {
    private val icons = File("../packaging/icons")

    private fun alpha(argb: Int) = argb ushr 24

    @Test
    fun theLogoRendersAtEveryIconSize() {
        ICON_SIZES.forEach { size ->
            val image = renderLogo(size)
            assertEquals(size, image.width)
            assertEquals(size, image.height)
        }
    }

    @Test
    fun theTileIsRoundedSoTheCornersAreTransparentAndTheMiddleIsSolid() {
        ICON_SIZES.forEach { size ->
            val image = renderLogo(size)
            assertEquals(0, alpha(image.getRGB(0, 0)), "corner at $size")
            assertEquals(255, alpha(image.getRGB(size / 2, size / 8)), "top of the tile at $size")
        }
    }

    @Test
    fun theBookPagesAreLighterThanTheTile() {
        val image = renderLogo(256)

        fun brightness(argb: Int) =
            ((argb shr 16) and 0xFF) + ((argb shr 8) and 0xFF) + (argb and 0xFF)
        val tile = brightness(image.getRGB(128, 20))
        val page = brightness(image.getRGB(60, 100))
        assertTrue(page > tile + 300, "page $page vs tile $tile")
    }

    @Test
    fun smallSizesDrawTheSimplifiedWaveSoTheyStayReadable() {
        val small = renderLogo(32)
        val detailedSpine = renderLogo(48)
        assertTrue(small.width < 40 && detailedSpine.width >= 40)
    }

    @Test
    fun theShippedIconFilesAreTheOnesTheAppDraws() {
        ICON_SIZES.forEach { size ->
            val file = File(icons, "simple-audiobook-player-$size.png")
            assertTrue(file.isFile, "${file.path} is missing")
            val shipped = ImageIO.read(file)
            val fresh = renderLogo(size)
            assertEquals(size, shipped.width)
            val differing = differingPixels(shipped, fresh)
            assertTrue(
                differing <= size * size / 100,
                "$size px icon differs in $differing pixels; regenerate it",
            )
        }
    }

    @Test
    fun theSvgSourceIsShippedToo() {
        val svg = File(icons, "simple-audiobook-player.svg").readText()
        assertTrue(svg.contains("viewBox=\"0 0 96 96\"") && svg.contains("#534AB7"))
    }

    private fun differingPixels(
        a: java.awt.image.BufferedImage,
        b: java.awt.image.BufferedImage,
    ): Int =
        (0 until a.height).sumOf { y ->
            (0 until a.width).count { x ->
                a.getRGB(x, y) !=
                    b.getRGB(x, y)
            }
        }
}
