package sap.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.playback.FakePlayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The app at different window widths: which panes show, and that nothing falls off-screen. */
@OptIn(ExperimentalTestApi::class)
class ResponsiveLayoutTest {
    private fun assertInside(
        env: UiEnv,
        width: Int,
        tags: List<String>,
    ) {
        tags.forEach { tag ->
            val r = env.test.bounds(tag)
            assertTrue(
                r.left >= -0.5f && r.right <= width + 0.5f,
                "$tag spans ${r.left}..${r.right} in a $width dp window",
            )
            assertTrue(r.width > 0 && r.height > 0, "$tag has no size")
        }
    }

    @Test
    fun threePanesFromElevenHundred() {
        listOf(1100, 1280, 1600, 1920).forEach { width ->
            uiTest(width, 800) {
                test.shows("layout-THREE_PANE")
                open("a")
                listOf("chaptersPane", "playerPane", "booksPane").forEach { test.shows(it) }
                assertInside(
                    this,
                    width,
                    listOf(
                        "chaptersPane",
                        "playerPane",
                        "booksPane",
                        "playPause",
                        "seekBar",
                        "searchButton",
                    ),
                )
            }
        }
    }

    @Test
    fun twoPanesBetweenSevenTwentyAndElevenNinetyNine() {
        listOf(720, 900, 1099).forEach { width ->
            uiTest(width, 900) {
                test.shows("layout-TWO_PANE")
                open("a")
                listOf("playerPane", "booksPane", "chaptersPane").forEach { test.shows(it) }
                assertInside(
                    this,
                    width,
                    listOf("playerPane", "booksPane", "playPause", "searchButton", "waveform"),
                )
                // The books pane keeps its width and the player gets the rest.
                assertTrue(test.bounds("playerPane").width > test.bounds("booksPane").width)
            }
        }
    }

    @Test
    fun onePaneBelowSevenTwenty() {
        listOf(360, 480, 600, 719).forEach { width ->
            uiTest(width, 800) {
                test.shows("layout-ONE_PANE")
                test.shows("booksPane")
                test.hides("playerPane")
                assertInside(
                    this,
                    width,
                    listOf(
                        "booksPane",
                        "searchButton",
                        "nav-LIBRARY",
                        "nav-PLAYING",
                        "nav-CHAPTERS",
                    ),
                )
                open("a")
                test.shows("playerPane")
                test.hides("booksPane")
                assertInside(
                    this,
                    width,
                    listOf(
                        "playerPane",
                        "playPause",
                        "seekBar",
                        "skipBack",
                        "skipForward",
                        "waveform",
                    ),
                )
                test.tap("nav-CHAPTERS")
                test.shows("chaptersPane")
                test.hides("playerPane")
            }
        }
    }

    @Test
    fun theCompactBarKeepsPlaybackReachableOnOtherPages() =
        uiTest(400, 800) {
            open("a")
            test.tap("playPause")
            test.tap("nav-LIBRARY")
            test.shows("compactBar")
            test.tap("compactPlayPause")
            test.tap("nav-PLAYING")
            test.hides("compactBar")
            test.onNodeWithTag("playPause").assertContentDescriptionEquals("Play")
        }

    @Test
    fun controlsAreBigEnoughToHitAtEveryWidth() {
        listOf(360, 600, 900, 1400).forEach { width ->
            uiTest(width, 900) {
                open("a")
                listOf(
                    "playPause",
                    "skipBack",
                    "skipForward",
                    "previousChapter",
                    "nextChapter",
                ).forEach { tag ->
                    val r = test.bounds(tag)
                    assertTrue(
                        r.width >= 40f && r.height >= 40f,
                        "$tag is ${r.width}x${r.height} at $width dp",
                    )
                }
            }
        }
    }

    @Test
    fun playingTogglesAtEveryWidth() {
        listOf(360, 800, 1400).forEach { width ->
            uiTest(width, 900) {
                open("a")
                test.onNodeWithTag("playPause").assertContentDescriptionEquals("Play")
                test.tap("playPause")
                test.waitUntil(timeoutMillis = WAIT_MS) {
                    runCatching {
                        test
                            .onNodeWithTag(
                                "playPause",
                            ).assertContentDescriptionEquals("Pause")
                    }.isSuccess
                }
            }
        }
    }

    @Test
    fun aVeryLongTitleStaysInsideTheWindowAtTheNarrowestWidth() =
        uiTest(360, 800) {
            val long =
                "An Extraordinarily Long Audiobook Title That Goes On And On Forever " +
                    "Without Ever Stopping, Volume One"
            db.books.upsert(
                testBook(
                    "z",
                    long,
                    "A Very Long Author Name That Also Keeps Going For Quite A While",
                ),
            )
            open("z")
            assertInside(this, 360, listOf("title", "playPause"))
        }

    @Test
    fun aVeryLongChapterNameStaysInsideTheChaptersPane() =
        uiTest(1400, 800, chapters = { b ->
            listOf(
                sap.desktop.model.Chapter(
                    b.id,
                    "A chapter title that is much too long to fit in a narrow pane at all",
                    0,
                ),
                sap.desktop.model.Chapter(b.id, "Short", 30_000),
            )
        }) {
            open("a")
            test.shows("chapter-0")
            assertInside(this, 1400, listOf("chapter-0", "chapterLine"))
            assertTrue(test.bounds("chapter-0").right <= test.bounds("chaptersPane").right + 0.5f)
        }

    @Test
    fun resizingKeepsPlaybackSearchAndTheOpenBook() {
        runDesktopComposeUiTest(1400, 900) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val dbThread =
                java.util.concurrent.Executors
                    .newSingleThreadExecutor()
            val db = DatabaseFactory.inMemory(Clock.System, dbThread.asCoroutineDispatcher())
            try {
                kotlinx.coroutines.runBlocking {
                    db.books.upsert(testBook("a", "Dune"))
                    db.books.upsert(testBook("b", "Emma"))
                }
                val app =
                    AppModels(db, scope, "/lib", FakePlayer(scope, chaptersOf = ::threeChapters))
                var width by mutableStateOf(1400)
                setContent { Box(Modifier.requiredSize(width.dp, 900.dp)) { app.Content() } }
                shows("layout-THREE_PANE")
                shows("book-a")
                tap("book-a")
                shows("title")
                tap("playPause")
                tap("searchButton")
                onNodeWithTag("searchField").performTextInput("emm")
                waitUntil(timeoutMillis = WAIT_MS) { app.library.state.value.query == "emm" }

                width = 500
                shows("layout-ONE_PANE")
                shows("playerPane")
                assertEquals("a", app.player.state.value.bookId)
                assertTrue(app.playerModel.state.value.isPlaying)

                width = 1400
                shows("layout-THREE_PANE")
                assertEquals("emm", app.library.state.value.query)
                assertTrue(app.playerModel.state.value.isPlaying)
                shows("playerPane")
            } finally {
                setContent {}
                scope.cancel()
                dbThread.shutdown()
                dbThread.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS)
                db.close()
            }
        }
    }

    @Test
    fun noPanesOverlapInTheWideLayout() =
        uiTest(1400, 800) {
            open("a")
            val left = test.bounds("chaptersPane")
            val mid = test.bounds("playerPane")
            val right = test.bounds("booksPane")
            assertTrue(left.right <= mid.left + 0.5f, "chapters overlaps the player")
            assertTrue(mid.right <= right.left + 0.5f, "player overlaps the books")
        }
}
