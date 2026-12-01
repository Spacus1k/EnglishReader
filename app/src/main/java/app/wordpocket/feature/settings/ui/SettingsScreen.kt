package app.wordpocket.feature.settings.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.R
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import app.wordpocket.app.MainViewModel
import app.wordpocket.feature.settings.model.SettingsState
import app.wordpocket.feature.translation.ui.ModelDownloadContent
import app.wordpocket.feature.translation.ui.GoogleTranslationAttribution

@Composable
internal fun SettingsScreen(state: SettingsState, model: MainViewModel, preferences: ReaderPreferences,
    onPreferences: (ReaderPreferences) -> Unit) {
    var category by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    BackHandler(enabled = category != null) { category = null }
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        val current = category
        if (current == null) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SettingsCategory.entries.forEach { destination ->
                    Card(onClick = { category = destination },
                        modifier = Modifier.fillMaxWidth().testTag("settings-category-${destination.name.lowercase()}")) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(destination.title), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(destination.description), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { category = null }) { Text(stringResource(R.string.action_back_settings)) }
                Text(stringResource(current.title), style = MaterialTheme.typography.titleLarge)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (current) {
                    SettingsCategory.TRANSLATION -> TranslationSettingsContent(state, model)
                    SettingsCategory.INTERFACE -> InterfaceSettingsContent(preferences, onPreferences)
                    SettingsCategory.READING -> ReadingSettingsContent(preferences, onPreferences)
                }
            }
        }
    }
}

private enum class SettingsCategory(@StringRes val title: Int, @StringRes val description: Int) {
    TRANSLATION(R.string.category_translation, R.string.category_translation_description),
    INTERFACE(R.string.category_interface, R.string.category_interface_description),
    READING(R.string.category_reading, R.string.category_reading_description),
}

@Composable
private fun ReadingSettingsContent(preferences: ReaderPreferences, onPreferences: (ReaderPreferences) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.reading_mode), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.reading_swipe_help))
        listOf("vertical" to R.string.reading_vertical, "horizontal" to R.string.reading_horizontal).forEach { (mode, label) ->
            val name = stringResource(label)
            OutlinedButton(onClick = { onPreferences(preferences.copy(readingMode = mode)) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (preferences.readingMode == mode) stringResource(R.string.selected_option, name) else name)
            }
        }
        Text(stringResource(if (preferences.readingMode == "vertical") R.string.reading_vertical_help
            else R.string.reading_horizontal_help), style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.reading_volume_keys), modifier = Modifier.weight(1f))
            Switch(checked = preferences.volumeKeys, onCheckedChange = { onPreferences(preferences.copy(volumeKeys = it)) },
                modifier = Modifier.testTag("reading-volume-keys"))
        }
        Text(stringResource(R.string.reading_volume_keys_help),
            style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text(stringResource(R.string.reading_animation), style = MaterialTheme.typography.titleLarge)
        listOf("none" to R.string.animation_none, "slide" to R.string.animation_slide, "curl" to R.string.animation_edge_turn).forEach { (animation, label) ->
            val name = stringResource(label)
            OutlinedButton(onClick = { onPreferences(preferences.copy(pageAnimation = animation)) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (preferences.pageAnimation == animation) stringResource(R.string.selected_option, name) else name)
            }
        }
        Text(stringResource(R.string.animation_edge_turn_help),
            style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.settings_auto_save), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun InterfaceSettingsContent(preferences: ReaderPreferences, onPreferences: (ReaderPreferences) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.reader_appearance_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.reader_appearance_help))
        ReaderAppearanceControls(preferences, onPreferences)
    }
}

@Composable
private fun TranslationSettingsContent(state: SettingsState, model: MainViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.refreshLocalModel() }
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.quick_translation_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.quick_translation_help))
        Text(stringResource(R.string.quick_translation_method), style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { model.selectQuickEngine(TranslationEngine.LOCAL) }, enabled = !state.busy && !state.loading,
            modifier = Modifier.fillMaxWidth().testTag("translation-engine-local")) {
            Text(stringResource(if (state.quickEngine == TranslationEngine.LOCAL) R.string.quick_translation_local_selected else R.string.quick_translation_local))
        }
        OutlinedButton(onClick = { model.selectQuickEngine(TranslationEngine.GOOGLE_ONLINE) }, enabled = !state.busy && !state.loading,
            modifier = Modifier.fillMaxWidth().testTag("translation-engine-online")) {
            Text(stringResource(if (state.quickEngine == TranslationEngine.GOOGLE_ONLINE) R.string.quick_translation_online_selected else R.string.quick_translation_online))
        }
        Text(stringResource(R.string.quick_translation_online_disclosure),
            style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.quick_translation_source_disclosure),
            style = MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(when (state.localModelReady) {
                    true -> R.string.local_model_ready_title
                    false -> R.string.local_model_missing_title
                    null -> R.string.local_model_checking
                }), style = MaterialTheme.typography.titleMedium)
                if (state.localModelReady == true) Text(stringResource(R.string.local_translation_ready_help))
                else ModelDownloadContent(state.downloading, model::downloadLocalModel)
            }
        }
        GoogleTranslationAttribution()
        TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://cloud.google.com/translate"))) } }) {
            Text(stringResource(R.string.action_google_translate_about))
        }
        HorizontalDivider()
        if (state.busy) CircularProgressIndicator()
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.privacy_storage_help), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = model::clearCache, enabled = !state.busy) { Text(stringResource(R.string.action_clear_translation_cache)) }
        Text(stringResource(R.string.google_translation_warning), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.google_translation_disclaimer),
            style = MaterialTheme.typography.bodySmall)
    }
}
