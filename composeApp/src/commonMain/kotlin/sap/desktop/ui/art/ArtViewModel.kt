package sap.desktop.ui.art

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The image could not be used as art. The message is fit to show the user. */
internal class ArtException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Lets the user give a book their own art, or go back to the book's own. */
internal class ArtViewModel(
    val store: ArtStore,
    private val picker: ImagePicker,
    private val scope: CoroutineScope,
) {
    private val mutableNotice = MutableStateFlow<String?>(null)

    /** Why the last change failed, or null. */
    val notice: StateFlow<String?> = mutableNotice.asStateFlow()

    fun choose(bookId: String) {
        scope.launch {
            val image = picker.pick(null) ?: return@launch
            mutableNotice.value =
                try {
                    store.setCustomArt(bookId, image)
                    null
                } catch (e: ArtException) {
                    e.message
                }
        }
    }

    fun clear(bookId: String) {
        scope.launch {
            store.clearCustomArt(bookId)
            mutableNotice.value = null
        }
    }

    fun dismissNotice() {
        mutableNotice.value = null
    }
}
