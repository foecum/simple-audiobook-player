package sap.desktop.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.swing.JFileChooser

/** A folder chooser shown on the Swing event thread. */
internal class SwingFolderPicker : FolderPicker {
    override suspend fun pick(startAt: String?): String? =
        withContext(Dispatchers.Main) {
            val chooser =
                JFileChooser(startAt?.let(::File)).apply {
                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                    dialogTitle = "Choose library folder"
                }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                FolderChoice.resolve(chooser.selectedFile, chooser.currentDirectory)?.absolutePath
            } else {
                null
            }
        }
}

internal object FolderChoice {
    /**
     * The folder the user meant. Swing's chooser can answer with a path that does not exist: after
     * you open a folder, the name field may still hold that folder's own name, so "Open" returns
     * `Audiobooks/Audiobooks`. A [selected] folder that exists is used as it is; otherwise the
     * folder the dialog is showing ([currentDirectory]) is what the user was looking at.
     */
    fun resolve(
        selected: File?,
        currentDirectory: File?,
    ): File? =
        when {
            selected != null && selected.isDirectory -> selected
            currentDirectory != null && currentDirectory.isDirectory -> currentDirectory
            else -> null
        }
}
