package app.wordpocket.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.wordpocket.R
import androidx.compose.ui.unit.dp
import app.wordpocket.feature.reader.model.ReaderPreferences

@Composable
fun ReaderAppearanceControls(preferences: ReaderPreferences, onPreferences: (ReaderPreferences) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.reader_font_size, preferences.fontSize))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onPreferences(preferences.copy(fontSize = preferences.fontSize - 2)) },
                enabled = preferences.fontSize > 14) { Text(stringResource(R.string.action_font_smaller)) }
            OutlinedButton(onClick = { onPreferences(preferences.copy(fontSize = preferences.fontSize + 2)) },
                enabled = preferences.fontSize < 32) { Text(stringResource(R.string.action_font_larger)) }
        }
        Text(stringResource(R.string.reader_line_spacing))
        Row { listOf(1.3f, 1.5f, 1.8f).forEach { spacing ->
            TextButton(onClick = { onPreferences(preferences.copy(lineSpacing = spacing)) }) {
                Text(stringResource(if (preferences.lineSpacing == spacing) R.string.selected_spacing else R.string.spacing_value, spacing))
            }
        } }
        Text(stringResource(R.string.reader_theme))
        listOf("system" to R.string.theme_system, "light" to R.string.theme_light, "dark" to R.string.theme_dark).forEach { (theme, label) ->
            val name = stringResource(label)
            TextButton(onClick = { onPreferences(preferences.copy(theme = theme)) }) {
                Text(if (preferences.theme == theme) stringResource(R.string.selected_option, name) else name)
            }
        }
    }
}
