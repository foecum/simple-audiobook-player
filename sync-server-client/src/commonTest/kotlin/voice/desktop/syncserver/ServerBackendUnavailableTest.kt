package voice.desktop.syncserver

import kotlin.test.Test
import kotlin.test.assertTrue

class ServerBackendUnavailableTest {
    @Test
    fun messageTellsUserWhatToDo() {
        assertTrue(ServerBackendUnavailable().message.orEmpty().contains("file-based"))
    }
}
