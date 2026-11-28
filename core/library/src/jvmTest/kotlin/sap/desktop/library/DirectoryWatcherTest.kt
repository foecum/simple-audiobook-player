package sap.desktop.library

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Uses the real file system, so it waits on real time with generous timeouts. */
class DirectoryWatcherTest {
    private val root: Path = Files.createTempDirectory("watch")
    private val timeoutMs = 10_000L

    private fun <T> watching(block: suspend (Channel<Unit>) -> T): T =
        runBlocking(Dispatchers.Default) {
            val ready = CompletableDeferred<Unit>()
            val signals = Channel<Unit>(Channel.UNLIMITED)
            val job =
                DirectoryWatcher(Dispatchers.IO, onReady = { ready.complete(Unit) })
                    .changes(root)
                    .onEach { signals.send(it) }
                    .launchIn(this)
            try {
                withTimeout(timeoutMs) { ready.await() }
                withTimeout(timeoutMs * 3) { block(signals) }
            } finally {
                job.cancel()
            }
        }

    private suspend fun Channel<Unit>.await() = withTimeout(timeoutMs) { receive() }

    private suspend fun Channel<Unit>.drain() {
        delay(300)
        while (tryReceive().isSuccess) { /* discard */ }
    }

    @Test
    fun newAudioFileInWatchedFolderSignals() =
        watching { signals ->
            Files.createDirectories(root.resolve("Book"))
            signals.await()
            signals.drain()
            Files.write(root.resolve("Book/1.mp3"), byteArrayOf(1))
            signals.await()
        }

    @Test
    fun folderCreatedAfterStartIsWatchedToo() =
        watching { signals ->
            val dir = Files.createDirectories(root.resolve("New Book"))
            signals.await()
            signals.drain()
            Files.write(dir.resolve("1.mp3"), byteArrayOf(1))
            signals.await()
        }

    @Test
    fun deletingAFileSignals() =
        watching { signals ->
            val file = Files.write(root.resolve("a.mp3"), byteArrayOf(1))
            signals.await()
            signals.drain()
            Files.delete(file)
            signals.await()
        }

    @Test
    fun irrelevantAndHiddenFilesDoNotSignal() =
        watching { signals ->
            Files.write(root.resolve("download.part"), byteArrayOf(1))
            Files.write(root.resolve(".hidden.mp3"), byteArrayOf(1))
            signals.drain()
            assertTrue(signals.tryReceive().isFailure)
            Files.write(root.resolve("real.mp3"), byteArrayOf(1))
            signals.await()
        }

    @Test
    fun flowCompletesWhenRootDisappears() =
        runBlocking(Dispatchers.Default) {
            val sub = Files.createDirectory(root.resolve("sub"))
            val ready = CompletableDeferred<Unit>()
            val collected =
                launch {
                    DirectoryWatcher(Dispatchers.IO, onReady = { ready.complete(Unit) })
                        .changes(root)
                        .collect { }
                }
            withTimeout(timeoutMs) { ready.await() }
            Files.delete(sub)
            Files.delete(root)
            withTimeout(timeoutMs) { collected.join() }
            assertTrue(collected.isCompleted)
        }

    @Test
    fun missingRootFailsAsUnavailable() {
        runBlocking {
            assertFailsWith<LibraryRootUnavailableException> {
                DirectoryWatcher().changes(root.resolve("nope")).collect { }
            }
        }
    }

    @Test
    fun registryWatchesNestedFoldersAndSkipsHiddenOnes() {
        Files.createDirectories(root.resolve("a/b/c"))
        Files.createDirectories(root.resolve(".trash/x"))
        java.nio.file.FileSystems.getDefault().newWatchService().use { service ->
            val registry = WatchRegistry(service)
            registry.registerTree(root)
            registry.registerTree(root) // idempotent
            assertEquals(4, registry.size) // root, a, a/b, a/b/c
        }
    }

    @Test
    fun relevantNames() {
        assertTrue(DirectoryWatcher.isRelevantName("Chapter 1.MP3"))
        assertTrue(DirectoryWatcher.isRelevantName("cover.jpg"))
        assertTrue(DirectoryWatcher.isRelevantName("Some Folder"))
        assertTrue(!DirectoryWatcher.isRelevantName(".hidden"))
        assertTrue(!DirectoryWatcher.isRelevantName("notes.txt"))
    }
}
