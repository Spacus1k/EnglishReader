package app.wordpocket.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wordpocket.R
import app.wordpocket.data.TranslationEngine
import app.wordpocket.data.VocabularyItem
import app.wordpocket.data.normalizedWord
import app.wordpocket.WordPocketApp

private data class PronunciationState(val ipa: String? = null, val loading: Boolean = true)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderWordSheet(state: TranslateState, savedWords: Set<String>, onSave: (VocabularyItem) -> Unit,
    onDismiss: () -> Unit, onDetails: () -> Unit, onRetry: () -> Unit,
    onAllowOnline: (() -> Unit)? = null, onCancelOnline: (() -> Unit)? = null) {
    val result = state.result
    val saved = normalizedWord(result?.translation?.source ?: state.source) in savedWords
    val app = LocalContext.current.applicationContext as WordPocketApp
    val pronunciation by produceState(PronunciationState(), state.source) {
        value = PronunciationState()
        value = PronunciationState(app.pronunciations.lookup(state.source), loading = false)
    }
    val sheetColor = readerSheetColor(MaterialTheme.colorScheme.surface)
    val contentColor = readerSheetContentColor(MaterialTheme.colorScheme.surface)
    // Keep the page underneath unchanged. The compact height is a minimum, not a content cap.
    // Navigation bars are outside that minimum; large text and model/retry hints can grow the sheet.
    val height = (LocalConfiguration.current.screenHeightDp.dp * .15f).coerceAtLeast(120.dp)
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null, contentWindowInsets = { WindowInsets(0) },
        containerColor = sheetColor, contentColor = contentColor, tonalElevation = 0.dp,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = .12f)) {
        Column(Modifier.fillMaxWidth().testTag("reader-word-sheet")
            .navigationBarsPadding().heightIn(min = height).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(Modifier.heightIn(min = 48.dp).fillMaxWidth().testTag("reader-sheet-translation-row"), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f).testTag("reader-sheet-details").clickable(onClickLabel = "Подробный перевод", onClick = onDetails),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.source, modifier = Modifier.weight(.4f).testTag("reader-sheet-word"),
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("—", color = contentColor.copy(alpha = .7f))
                    Text(when {
                        result != null -> result.translation.translation
                        state.downloading -> "Скачиваем модель…"
                        state.loading -> "Переводим…"
                        state.needsModel -> "Скачать модель"
                        else -> "Нет перевода"
                    }, modifier = Modifier.weight(.6f).testTag("reader-sheet-translation"),
                        color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = {
                    result?.let { onSave(it.translation.asVocabularyItem(it.engine.provider)) }
                }, enabled = result != null && !saved && !state.saving && !state.loading && !state.downloading,
                    modifier = Modifier.size(48.dp).testTag("reader-sheet-save").semantics {
                        contentDescription = if (saved) "Уже в словаре" else "Добавить слово в словарь"
                    }) {
                    if (state.saving) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    else Icon(painterResource(if (saved) R.drawable.ic_check else R.drawable.ic_add),
                        contentDescription = null, modifier = Modifier.size(24.dp))
                }
            }
            Text(when {
                pronunciation.loading -> "Ищем транскрипцию…"
                pronunciation.ipa != null -> "IPA · US  ${pronunciation.ipa}"
                else -> "Транскрипция не найдена"
            }, style = MaterialTheme.typography.bodyMedium, color = contentColor.copy(alpha = .85f),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().testTag("reader-sheet-pronunciation").padding(bottom = 8.dp))
            // TODO before release: restore GoogleTranslationAttribution beside local results.
            if (state.engine == TranslationEngine.GOOGLE_ONLINE || result?.engine == TranslationEngine.GOOGLE_ONLINE) {
                Text(if (result?.fromCache == true) "Неизвестный переводчик · из кеша" else "Неизвестный переводчик · онлайн",
                    style = MaterialTheme.typography.bodySmall)
            }
            state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            if (!state.loading && !state.downloading && result == null) {
                Text(if (state.needsModel) "Нажмите, чтобы настроить офлайн-перевод" else "Повторить перевод",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("reader-sheet-retry").clickable {
                        if (state.needsModel) onDetails() else onRetry()
                    }.padding(vertical = 12.dp))
            }
        }
    }
    OnlineTranslationConsent(state, onAllowOnline, onCancelOnline)
}
