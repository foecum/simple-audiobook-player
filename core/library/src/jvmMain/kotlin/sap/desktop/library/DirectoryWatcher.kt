package sap.desktop.library

import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.FileSystems
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_DELETE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.StandardWatchEventKinds.OVERFLOW
import java.nio.file.WatchEvent
import java.nio.file.WatchKey
import java.nio.file.WatchService
import java.nio.file.attribute.BasicFileAttributes

/** Emits a signal whenever something under a folder changes in a way that may affect books. */
public fun interface ChangeSource {
    /**
     * @throws LibraryRootUnavailableException (when collected) if [root] is not a directory.
     * @throws WatchRegistrationException (when collected) if the OS refuses to watch it.
     */
    public fun changes(root: Path): Flow<Unit>
}

/** The OS could not watch the library, e.g. the inotify watch limit was reached. */
public class WatchRegistrationException(
    message: String,
    cause: Throwable,
) : RuntimeException(message, cause)

/**
 * [ChangeSource] on `java.nio.file.WatchService`. inotify is not recursive, so every directory
 * under the root is registered, and new directories are registered as they appear. The flow
 * completes when the root itself disappears.
 */
public class DirectoryWatcher internal constructor(
    private val io: CoroutineDispatcher,
    private val onReady: () -> Unit,
) : ChangeSource {
    public constructor(io: CoroutineDispatcher = Dispatchers.IO) : this(io, onReady = {})

    override fun changes(root: Path): Flow<Unit> =
        flow {
            if (!Files.isDirectory(root)) throw LibraryRootUnavailableException(root.toString())
            FileSystems.getDefault().newWatchService().use { service ->
                val registry = WatchRegistry(service)
                withContext(io) { registry.registerTree(root) }
                onReady()
                while (true) {
                    val key = runInterruptible(io) { service.take() }
                    val outcome = withContext(io) { process(key, registry) }
                    if (outcome.relevant) emit(Unit)
                    if (!key.reset() && key.watchable() == root) {
                        Napier.w("Watched library folder disappeared: $root")
                        emit(Unit)
                        return@flow
                    }
                }
            }
        }

    private class Outcome(
        val relevant: Boolean,
    )

    private fun process(
        key: WatchKey,
        registry: WatchRegistry,
    ): Outcome {
        val dir = key.watchable() as Path
        var relevant = false
        for (event in key.pollEvents()) {
            relevant = handle(dir, event, registry) || relevant
        }
        return Outcome(relevant)
    }

    private fun handle(
        dir: Path,
        event: WatchEvent<*>,
        registry: WatchRegistry,
    ): Boolean {
        if (event.kind() == OVERFLOW) {
            Napier.w("File events were lost; re-registering and rescanning")
            registry.registerTree(registry.root ?: dir)
            return true
        }
        val path = dir.resolve(event.context() as Path)
        val isNewDirectory =
            event.kind() == ENTRY_CREATE && Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
        if (isNewDirectory) registry.registerTree(path)
        return isNewDirectory || isRelevantName(path.fileName.toString())
    }

    internal companion object {
        /** Audio, images and extension-less names (folders) matter; hidden entries do not. */
        fun isRelevantName(name: String): Boolean =
            !name.startsWith(".") &&
                (AudioFormats.isAudio(name) || AudioFormats.isImage(name) || '.' !in name)
    }
}

/** Registers directory trees with a [WatchService]. */
internal class WatchRegistry(
    private val service: WatchService,
) {
    var root: Path? = null
        private set
    private val registered = mutableSetOf<Path>()

    val size: Int get() = registered.size

    /** Registers [start] and every non-hidden directory below it. Safe to call repeatedly. */
    fun registerTree(start: Path) {
        if (root == null) root = start
        try {
            Files.walkFileTree(
                start,
                object : SimpleFileVisitor<Path>() {
                    override fun preVisitDirectory(
                        dir: Path,
                        attrs: BasicFileAttributes,
                    ): FileVisitResult {
                        if (dir != start && dir.fileName.toString().startsWith(".")) {
                            return FileVisitResult.SKIP_SUBTREE
                        }
                        register(dir)
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(
                        file: Path,
                        exc: IOException,
                    ) = FileVisitResult.CONTINUE // vanished while walking; the rescan covers it
                },
            )
        } catch (e: NoSuchFileException) {
            Napier.d("Folder vanished before it could be watched: ${e.file}")
        }
    }

    private fun register(dir: Path) {
        try {
            dir.register(service, ENTRY_CREATE, ENTRY_DELETE, ENTRY_MODIFY)
            registered.add(dir)
        } catch (e: NoSuchFileException) {
            Napier.d("Folder vanished before it could be watched: ${e.file}")
        } catch (e: IOException) {
            throw WatchRegistrationException(registrationMessage(dir, e), e)
        }
    }

    private fun registrationMessage(
        dir: Path,
        e: IOException,
    ): String {
        val hint =
            if (e.message.orEmpty().contains("limit", ignoreCase = true)) {
                " The system's watch limit was reached; raise fs.inotify.max_user_watches."
            } else {
                ""
            }
        return "Cannot watch folder $dir: ${e.message}.$hint"
    }
}
