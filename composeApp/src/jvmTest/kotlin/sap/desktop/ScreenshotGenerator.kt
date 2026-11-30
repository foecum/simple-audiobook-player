@file:OptIn(ExperimentalTestApi::class)

package sap.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import sap.desktop.model.Accent
import sap.desktop.model.Book
import sap.desktop.model.Chapter
import sap.desktop.model.Theme
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

private const val HOUR = 3_600_000L

/**
 * Renders the pictures in `docs/images` from the real UI with a made-up library. It does nothing
 * unless SAP_SCREENSHOTS is set, so `check` never rewrites the images:
 * `SAP_SCREENSHOTS=1 ./gradlew :composeApp:jvmTest --tests '*ScreenshotGenerator*'`.
 */
class ScreenshotGenerator {
    private val out = File("../docs/images")

    private val titles =
        listOf(
            Triple("a", "Dune", "Frank Herbert") to (10 * HOUR + 40 * 60_000),
            Triple("b", "Emma", "Jane Austen") to (16 * HOUR),
            Triple("c", "The Hobbit", "J.R.R. Tolkien") to (11 * HOUR),
            Triple("d", "Neuromancer", "William Gibson") to (10 * HOUR + 30 * 60_000),
        )
    private val tints =
        mapOf(
            "a" to (Color(0xC2, 0x6A, 0x2E) to Color(0x3B, 0x1E, 0x0F)),
            "b" to (Color(0xE8, 0xA0, 0xB4) to Color(0x7A, 0x3B, 0x57)),
            "c" to (Color(0x6F, 0xA8, 0x6B) to Color(0x1F, 0x3D, 0x2B)),
            "d" to (Color(0x4F, 0xC3, 0xE0) to Color(0x2A, 0x1B, 0x5C)),
        )

    private fun cover(id: String): BufferedImage {
        val (top, bottom) = tints.getValue(id)
        val size = 480
        return BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB).also { image ->
            val g = image.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.paint = GradientPaint(0f, 0f, top, size.toFloat(), size.toFloat(), bottom)
            g.fillRect(0, 0, size, size)
            g.color = Color(255, 255, 255, 60)
            g.fillOval(size / 3, size / 8, size / 2, size / 2)
            g.color = Color(255, 255, 255, 35)
            g.fillOval(-size / 6, size / 2, size / 2, size / 2)
            g.dispose()
        }
    }

    private fun chapters(book: Book): List<Chapter> {
        val names =
            listOf("Opening", "The Desert", "The Spice", "Arrakeen", "The Sietch", "Water", "Storm")
        val step = (book.durationMs ?: HOUR) / names.size
        return names.mapIndexed { i, name -> Chapter(book.id, name, i * step) }
    }

    private fun UiEnv.dress() {
        runBlocking {
            titles.forEach { (info, duration) ->
                val (id, title, author) = info
                val old = db.books.get(id)
                db.books.upsert(
                    testBook(id, title, author, duration).copy(
                        addedAt =
                            old?.addedAt ?: 1,
                        completed = id == "c",
                    ),
                )
                models.art.images[id] = cover(id).toComposeImageBitmap()
            }
            db.progress.save("a", 3 * HOUR + 25 * 60_000, 1.25f)
            db.progress.save("b", 4 * HOUR + 10 * 60_000, 1.0f)
            db.progress.save("d", 40 * 60_000, 1.0f)
        }
        models.art.refresh()
    }

    private fun UiEnv.snap(name: String) {
        test.waitForIdle()
        Thread.sleep(600) // let covers and the waveform settle
        test.waitForIdle()
        out.mkdirs()
        ImageIO.write(test.onRoot().captureToImage().toAwtImage(), "png", File(out, "$name.png"))
    }

    private fun UiEnv.style(
        theme: Theme,
        accent: Accent,
    ) {
        models.settings.updateSynced {
            it.copy(
                theme = theme,
                accent = accent,
                ambientBackground = false,
            )
        }
        test.waitUntil(timeoutMillis = WAIT_MS) { config.settings.theme == theme }
    }

    private fun run(
        width: Int,
        height: Int,
        theme: Theme,
        accent: Accent,
        scene: UiEnv.() -> Unit,
    ) = uiTest(width, height, root = "/home/reader/Audiobooks", chapters = ::chapters) {
        dress()
        style(theme, accent)
        models.settings.updateLocal { it.copy(deviceId = "3f6c1c0e-8d52-4b7a-9a1e-2c5d7b94a6f1") }
        scene()
    }

    @Test
    fun generate() {
        assumeTrue(
            "Set SAP_SCREENSHOTS to render the images",
            System.getenv("SAP_SCREENSHOTS") != null,
        )
        run(1400, 860, Theme.LIGHT, Accent.PURPLE) {
            open("a")
            snap("main-light")
        }
        run(1400, 860, Theme.DARK, Accent.TEAL) {
            open("a")
            snap("main-dark")
        }
        run(420, 820, Theme.LIGHT, Accent.PURPLE) { snap("narrow-library") }
        run(1000, 760, Theme.DARK, Accent.CORAL) {
            open("a")
            test.tap("art")
            test.shows("immersive")
            snap("immersive")
        }
        run(800, 1900, Theme.LIGHT, Accent.BLUE) {
            test.tap("settingsButton")
            test.shows("settingsPage")
            test.onNodeWithTag("deviceId").performScrollTo()
            snap("settings")
        }
    }
}
