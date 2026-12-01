package app.wordpocket.feature.translation.ui

import app.wordpocket.R
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.wordpocket.feature.favorites.model.VocabularyItem
import app.wordpocket.feature.favorites.model.normalizedWord
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.translation.model.TranslateState

@Composable
fun TranslationContent(
    state: TranslateState,
    savedWords: Set<String>,
    onSave: (VocabularyItem) -> Unit,
    onRetry: () -> Unit,
    onSettings: () -> Unit,
    onDownload: (Boolean) -> Unit,
    onOffline: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        if (state.source.isNotBlank()) SelectionContainer {
            Text(state.source, style = MaterialTheme.typography.headlineSmall)
        }
        if (state.loading) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(when (state.engine) {
                    TranslationEngine.LOCAL -> stringResource(R.string.translation_loading_local)
                    TranslationEngine.GOOGLE_ONLINE -> stringResource(R.string.translation_loading_online)
                })
            }
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            if (!state.needsModel) OutlinedButton(onClick = onRetry, enabled = !state.downloading && !state.loading) { Text(stringResource(R.string.action_retry)) }
            TextButton(onClick = onSettings) { Text(stringResource(R.string.title_translation_settings)) }
        }
        if (state.needsModel) ModelDownloadContent(state.downloading, onDownload)
        if (state.engine == TranslationEngine.GOOGLE_ONLINE && onOffline != null) {
            OutlinedButton(onClick = onOffline, enabled = !state.loading && !state.downloading) { Text(stringResource(R.string.action_translate_offline)) }
        }
        state.result?.let { result ->
            val translation = result.translation
            HorizontalDivider()
            SelectionContainer {
                Text(translation.translation, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (translation.partOfSpeech.isNotBlank()) {
                Text(translation.partOfSpeech, style = MaterialTheme.typography.labelLarge)
            }
            ExampleContent(translation.example, translation.exampleTranslation)
            val saved = normalizedWord(translation.source) in savedWords
            Button(onClick = { onSave(translation.asVocabularyItem(result.engine.provider)) }, enabled = !saved && !state.saving) {
                Text(stringResource(if (saved) R.string.word_already_saved else if (translation.vocabulary.isEmpty()) R.string.action_save_expression else R.string.action_save_passage))
            }
            if (translation.vocabulary.isNotEmpty()) {
                Text(stringResource(R.string.translation_vocabulary_title), style = MaterialTheme.typography.titleMedium)
                translation.vocabulary.forEach { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.word, style = MaterialTheme.typography.titleMedium)
                            Text(item.translation)
                            if (item.partOfSpeech.isNotBlank()) Text(item.partOfSpeech, style = MaterialTheme.typography.labelMedium)
                            ExampleContent(item.example, item.exampleTranslation)
                            val itemSaved = normalizedWord(item.word) in savedWords
                            TextButton(onClick = { onSave(item) }, enabled = !itemSaved && !state.saving) {
                                Text(stringResource(if (itemSaved) R.string.word_in_vocabulary else R.string.action_save_word))
                            }
                        }
                    }
                }
            }
            if (result.engine == TranslationEngine.LOCAL) GoogleTranslationAttribution()
            Text(when {
                result.engine == TranslationEngine.LOCAL && result.fromCache -> stringResource(R.string.source_local_cached)
                result.engine == TranslationEngine.LOCAL -> stringResource(R.string.source_local)
                result.engine == TranslationEngine.GOOGLE_ONLINE && result.fromCache -> stringResource(R.string.source_online_cached_local)
                else -> stringResource(R.string.source_online_experimental)
            },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
fun ExampleContent(example: String, translation: String) {
    if (example.isNotBlank()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.saved_example), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Column {
            Text(example, style = MaterialTheme.typography.bodyMedium)
            if (translation.isNotBlank()) Text(translation, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }
    }
}
