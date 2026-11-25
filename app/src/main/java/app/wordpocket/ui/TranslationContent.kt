package app.wordpocket.ui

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
import app.wordpocket.data.VocabularyItem
import app.wordpocket.data.normalizedWord
import app.wordpocket.data.TranslationEngine

@Composable
fun TranslationContent(
    state: TranslateState,
    savedWords: Set<String>,
    onSave: (VocabularyItem) -> Unit,
    onRetry: () -> Unit,
    onSettings: () -> Unit,
    onExplain: () -> Unit,
    onDownload: (Boolean) -> Unit,
    onOffline: (() -> Unit)? = null,
    onAllowOnline: (() -> Unit)? = null,
    onCancelOnline: (() -> Unit)? = null,
) {
    OnlineTranslationConsent(state, onAllowOnline, onCancelOnline)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        if (state.source.isNotBlank()) SelectionContainer {
            Text(state.source, style = MaterialTheme.typography.headlineSmall)
        }
        if (state.loading) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(when (state.engine) {
                    TranslationEngine.LOCAL -> "Переводим на телефоне…"
                    TranslationEngine.GOOGLE_ONLINE -> "Неизвестный переводчик переводит…"
                    TranslationEngine.GEMINI -> "Gemini готовит объяснение…"
                })
            }
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            if (!state.needsModel) OutlinedButton(onClick = onRetry, enabled = !state.downloading && !state.loading) { Text("Повторить") }
            TextButton(onClick = onSettings) { Text(if (state.engine == TranslationEngine.GEMINI) "Настройки Gemini" else "Настройки перевода") }
        }
        if (state.needsModel) ModelDownloadContent(state.downloading, onDownload)
        if (state.engine == TranslationEngine.GOOGLE_ONLINE && onOffline != null) {
            OutlinedButton(onClick = onOffline, enabled = !state.loading && !state.downloading) { Text("Перевести офлайн") }
        }
        if (state.result == null && !state.loading) {
            OutlinedButton(onClick = onExplain, enabled = !state.downloading) { Text("Перевести через Gemini") }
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
                Text(if (saved) "Уже в словаре" else if (translation.vocabulary.isEmpty()) "Сохранить слово / выражение" else "Сохранить весь фрагмент")
            }
            if (saved && result.engine == TranslationEngine.GEMINI) TextButton(
                onClick = { onSave(translation.asVocabularyItem()) }, enabled = !state.saving,
            ) { Text("Обновить слово объяснением Gemini") }
            if (translation.vocabulary.isNotEmpty()) {
                Text("Слова из фрагмента", style = MaterialTheme.typography.titleMedium)
                translation.vocabulary.forEach { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.word, style = MaterialTheme.typography.titleMedium)
                            Text(item.translation)
                            if (item.partOfSpeech.isNotBlank()) Text(item.partOfSpeech, style = MaterialTheme.typography.labelMedium)
                            ExampleContent(item.example, item.exampleTranslation)
                            val itemSaved = normalizedWord(item.word) in savedWords
                            TextButton(onClick = { onSave(item) }, enabled = !itemSaved && !state.saving) {
                                Text(if (itemSaved) "В словаре" else "Сохранить слово")
                            }
                        }
                    }
                }
            }
            if (result.engine == TranslationEngine.LOCAL) GoogleTranslationAttribution()
            Text(when {
                result.engine == TranslationEngine.LOCAL && result.fromCache -> "Офлайн-перевод ML Kit · из кеша"
                result.engine == TranslationEngine.LOCAL -> "Офлайн-перевод ML Kit · текст не отправляется в облако"
                result.engine == TranslationEngine.GOOGLE_ONLINE && result.fromCache -> "Неизвестный переводчик · из локального кеша"
                result.engine == TranslationEngine.GOOGLE_ONLINE -> "Неизвестный переводчик · онлайн · эксперимент"
                result.fromCache -> "Объяснение Gemini · из локального кеша"
                else -> "Перевод Gemini · может содержать ошибки"
            },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (result.engine != TranslationEngine.GEMINI) {
                Text(if (state.context.isBlank()) "Подробные значения и примеры доступны отдельно. По нажатию текст будет отправлен в Gemini с вашим ключом."
                    else "По нажатию выбранный текст и предложение из книги будут отправлены в Gemini с вашим ключом для объяснения значения.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onExplain, enabled = !state.loading) { Text("Объяснить подробнее через Gemini") }
            } else TextButton(onClick = onRetry, enabled = !state.loading) { Text("Объяснить заново через Gemini") }
        }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
fun ExampleContent(example: String, translation: String) {
    if (example.isNotBlank()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Пример, созданный Gemini", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Column {
            Text(example, style = MaterialTheme.typography.bodyMedium)
            if (translation.isNotBlank()) Text(translation, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }
    }
}
