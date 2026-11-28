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
                chooser.selectedFile.absolutePath
            } else {
                null
            }
        }
}
