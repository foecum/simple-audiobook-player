package sap.desktop.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sap.desktop.ui.art.ImagePicker
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/** An image chooser shown on the Swing event thread. */
internal class SwingImagePicker : ImagePicker {
    override suspend fun pick(startAt: String?): String? =
        withContext(Dispatchers.Main) {
            val chooser =
                JFileChooser(startAt?.let(::File)).apply {
                    dialogTitle = "Choose cover image"
                    fileFilter =
                        FileNameExtensionFilter(
                            "Images",
                            "png",
                            "jpg",
                            "jpeg",
                            "gif",
                            "bmp",
                            "webp",
                        )
                }
            if (chooser.showOpenDialog(null) ==
                JFileChooser.APPROVE_OPTION
            ) {
                chooser.selectedFile.absolutePath
            } else {
                null
            }
        }
}
