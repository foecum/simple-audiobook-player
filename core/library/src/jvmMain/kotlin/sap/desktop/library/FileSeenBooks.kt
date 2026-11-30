package sap.desktop.library

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Stores the ids as a text file, one per line, replaced atomically on every save. */
public class FileSeenBooks(
    private val file: Path,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : SeenBooks {
    override suspend fun load(): Set<String>? =
        withContext(io) {
            if (Files.exists(
                    file,
                )
            ) {
                Files.readAllLines(file).filter { it.isNotBlank() }.toSet()
            } else {
                null
            }
        }

    override suspend fun save(ids: Set<String>) {
        withContext(io) {
            file.parent?.let { Files.createDirectories(it) }
            val temp = file.resolveSibling(file.fileName.toString() + ".tmp")
            Files.write(temp, ids.sorted())
            Files.move(
                temp,
                file,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }
    }
}
