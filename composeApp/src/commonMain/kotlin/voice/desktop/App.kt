package voice.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

internal const val APP_TITLE: String = "Voice Desktop"

@Composable
internal fun App() {
    MaterialTheme {
        Text(APP_TITLE)
    }
}
