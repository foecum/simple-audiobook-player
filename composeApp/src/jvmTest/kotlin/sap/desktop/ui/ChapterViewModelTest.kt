package sap.desktop.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import sap.desktop.FakeConfigStore
import sap.desktop.database.AppDatabase
import sap.desktop.database.Clock
import sap.desktop.database.DatabaseFactory
import sap.desktop.model.Chapter
import sap.desktop.platform.RepositoryProgressSink
import sap.desktop.platform.SettingsHolder
import sap.desktop.playback.FakePlayer
import sap.desktop.playback.ProgressRecorder
import sap.desktop.testBook
import sap.desktop.ui.player.ChapterUiState
import sap.desktop.ui.player.ChapterViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChapterViewModelTest {
    private val db: AppDatabase = DatabaseFactory.inMemory(Clock.System, Dispatchers.Unconfined)
    private val config = FakeConfigStore("/lib")

    @AfterTest
    fun close() = db.close()

    private class Setup(
        val player: FakePlayer,
        val chapters: ChapterViewModel,
    )

    private suspend fun TestScope.setup(): Setup {
        db.books.upsert(testBook("a", durationMs = 100_000))
        val player =
            FakePlayer(
                backgroundScope,
                tickMs = 100,
                chaptersOf = {
                    listOf(
                        Chapter(it.id, "One", 0),
                        Chapter(it.id, "Two", 30_000),
                        Chapter(it.id, null, 70_000),
                    )
                },
            )
        val recorder =
            ProgressRecorder(player, RepositoryProgressSink(db.progress, db.books), backgroundScope)
        recorder.start()
        val settings = SettingsHolder(config, backgroundScope, Clock { NOW })
        player.load(testBook("a", durationMs = 100_000))
        return Setup(player, ChapterViewModel(player, recorder, settings, backgroundScope))
    }

    private suspend fun ChapterViewModel.await(condition: (ChapterUiState) -> Boolean) =
        withTimeout(WAIT_MS) { state.first(condition) }

    @Test
    fun exposesTheChaptersAndWhichOneIsCurrent() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            assertEquals(
                listOf("One", "Two", null),
                s.chapters.state.value.chapters
                    .map { it.title },
            )
            assertEquals(0, s.chapters.state.value.currentIndex)
            s.player.seekTo(45_000)
            assertEquals(1, s.chapters.await { it.currentIndex == 1 }.currentIndex)
            assertTrue(s.chapters.state.value.hasChapters)
        }

    @Test
    fun nextGoesToTheFollowingChapterAndSavesProgress() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.chapters.next()
            assertEquals(30_000, s.player.state.value.positionMs)
            assertEquals(30_000, db.progress.get("a")?.positionMs)
        }

    @Test
    fun nextInTheLastChapterDoesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.player.seekTo(90_000)
            s.chapters.next()
            assertEquals(90_000, s.player.state.value.positionMs)
        }

    @Test
    fun previousRestartsTheChapterOrGoesBack() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.player.seekTo(75_000)
            s.chapters.previous()
            assertEquals(70_000, s.player.state.value.positionMs)
            s.player.seekTo(71_000)
            s.chapters.previous()
            assertEquals(30_000, s.player.state.value.positionMs)
        }

    @Test
    fun jumpToSeeksToTheChapterStart() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.chapters.jumpTo(s.chapters.state.value.chapters[2])
            assertEquals(70_000, s.player.state.value.positionMs)
        }

    @Test
    fun stopAtChapterEndIsSavedWithAFreshTimestamp() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            assertFalse(s.chapters.state.value.stopAtChapterEnd)
            s.chapters.setStopAtChapterEnd(true)
            assertTrue(s.chapters.await { it.stopAtChapterEnd }.stopAtChapterEnd)
            assertTrue(config.settings.stopAtChapterEnd)
            assertEquals(NOW, config.settings.updatedAt)
        }

    @Test
    fun aBookWithOneChapterHasNoChapterControls() =
        runTest(UnconfinedTestDispatcher()) {
            val player =
                FakePlayer(backgroundScope, chaptersOf = { listOf(Chapter(it.id, "Only", 0)) })
            val recorder =
                ProgressRecorder(
                    player,
                    RepositoryProgressSink(db.progress, db.books),
                    backgroundScope,
                )
            val vm =
                ChapterViewModel(
                    player,
                    recorder,
                    SettingsHolder(config, backgroundScope),
                    backgroundScope,
                )
            player.load(testBook("a"))
            assertFalse(vm.state.value.hasChapters)
        }

    @Test
    fun exposesHowFarThroughTheCurrentChapterYouAre() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.player.seekTo(15_000)
            assertEquals(0.5f, s.chapters.await { it.currentProgress == 0.5f }.currentProgress)
            s.player.seekTo(30_000)
            assertEquals(
                0f,
                s.chapters
                    .await {
                        it.currentIndex == 1 && it.currentProgress == 0f
                    }.currentProgress,
            )
        }

    @Test
    fun theLastChapterProgressRunsToTheEndOfTheBook() =
        runTest(UnconfinedTestDispatcher()) {
            val s = setup()
            s.player.seekTo(85_000)
            assertEquals(
                0.5f,
                s.chapters
                    .await {
                        it.currentIndex == 2 && it.currentProgress == 0.5f
                    }.currentProgress,
            )
        }

    private companion object {
        const val WAIT_MS = 5_000L
        const val NOW = 4_242L
    }
}
