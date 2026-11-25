package app.wordpocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import app.wordpocket.reader.ReaderPreferences

@Composable
fun ReaderAppearanceControls(preferences: ReaderPreferences, onPreferences: (ReaderPreferences) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Размер: ${preferences.fontSize}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onPreferences(preferences.copy(fontSize = preferences.fontSize - 2)) },
                enabled = preferences.fontSize > 14) { Text("A−") }
            OutlinedButton(onClick = { onPreferences(preferences.copy(fontSize = preferences.fontSize + 2)) },
                enabled = preferences.fontSize < 32) { Text("A+") }
        }
        Text("Межстрочный интервал")
        Row { listOf(1.3f, 1.5f, 1.8f).forEach { spacing ->
            TextButton(onClick = { onPreferences(preferences.copy(lineSpacing = spacing)) }) {
                Text(if (preferences.lineSpacing == spacing) "✓ $spacing" else "$spacing")
            }
        } }
        Text("Тема читалки")
        listOf("system" to "Как в системе", "light" to "Светлая тема", "dark" to "Тёмная тема").forEach { (theme, name) ->
            TextButton(onClick = { onPreferences(preferences.copy(theme = theme)) }) {
                Text(if (preferences.theme == theme) "✓ $name" else name)
            }
        }
    }
}
