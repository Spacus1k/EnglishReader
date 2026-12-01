package app.wordpocket.feature.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.wordpocket.R
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.favorites.model.VocabularyItem
import app.wordpocket.feature.favorites.model.normalizedWord
import app.wordpocket.core.speech.AndroidSpeechEngine
import app.wordpocket.core.speech.EnglishSpeech
import app.wordpocket.feature.translation.model.TranslateState
import app.wordpocket.core.ui.theme.readerSheetColor
import app.wordpocket.core.ui.theme.readerSheetContentColor
import app.wordpocket.feature.translation.ui.GoogleTranslationAttribution

private data class PronunciationState(val ipa: String? = null, val loading: Boolean = true)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderWordSheet(state: TranslateState, savedWords: Set<String>, onSave: (VocabularyItem) -> Unit,
    onDismiss: () -> Unit, onDetails: () -> Unit, onRetry: () -> Unit, onSpeak: ((String) -> Unit)? = null) {
    val result = state.result
    val saved = normalizedWord(result?.translation?.source ?: state.source) in savedWords
    val context = LocalContext.current
    val app = context.applicationContext as WordPocketApp
    val pronunciation by produceState(PronunciationState(), state.source) {
        value = PronunciationState()
        value = PronunciationState(app.pronunciations.lookup(state.source), loading = false)
    }
    var speechMessage by remember(state.source) { mutableStateOf<String?>(null) }
    val messageHandler by rememberUpdatedState<(String?) -> Unit>({ speechMessage = it })
    val speaker = remember(context) { EnglishSpeech({ AndroidSpeechEngine(context) }) { messageHandler(it?.resolve(context)) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(speaker, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) speaker.stop() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); speaker.close() }
    }
    LaunchedEffect(state.source) { speaker.stop() }
    val sheetColor = readerSheetColor(MaterialTheme.colorScheme.surface)
    val contentColor = readerSheetContentColor(MaterialTheme.colorScheme.surface)
    val maxHeight = (LocalConfiguration.current.screenHeightDp.dp * .85f).coerceAtLeast(180.dp)
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = null, contentWindowInsets = { WindowInsets(0) },
        containerColor = sheetColor, contentColor = contentColor, tonalElevation = 0.dp,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = .32f)) {
        Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).testTag("reader-word-sheet").navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 32.dp, height = 4.dp).background(contentColor.copy(alpha = .18f), RoundedCornerShape(2.dp))
                    .testTag("reader-sheet-drag-handle"))
            }
            // Only the text area scrolls; both actions remain above system navigation.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 12.dp).testTag("reader-sheet-body"),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.fillMaxWidth().testTag("reader-sheet-details")
                    .clickable(onClickLabel = stringResource(R.string.action_translation_details), onClick = onDetails), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.source, modifier = Modifier.fillMaxWidth().testTag("reader-sheet-word"),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
                    Text(when {
                        pronunciation.loading -> stringResource(R.string.pronunciation_loading)
                        pronunciation.ipa != null -> stringResource(R.string.pronunciation_us, pronunciation.ipa!!)
                        else -> stringResource(R.string.pronunciation_missing)
                    }, style = MaterialTheme.typography.bodyMedium, color = contentColor.copy(alpha = .7f),
                        modifier = Modifier.fillMaxWidth().testTag("reader-sheet-pronunciation"))
                    Text(when {
                        result != null -> result.translation.translation
                        state.downloading -> stringResource(R.string.local_model_downloading)
                        state.loading -> stringResource(R.string.translation_loading)
                        state.needsModel -> stringResource(R.string.action_download_model)
                        else -> stringResource(R.string.translation_missing)
                    }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("reader-sheet-translation"),
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                // TODO before release: restore GoogleTranslationAttribution beside local results.
                if (state.engine == TranslationEngine.GOOGLE_ONLINE || result?.engine == TranslationEngine.GOOGLE_ONLINE) {
                    Text(stringResource(if (result?.fromCache == true) R.string.source_online_cached else R.string.source_online),
                        style = MaterialTheme.typography.bodySmall, color = contentColor.copy(alpha = .65f))
                }
                state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                speechMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("reader-sheet-speech-message")) }
                if (!state.loading && !state.downloading && result == null) {
                    Text(stringResource(if (state.needsModel) R.string.action_setup_offline_translation else R.string.action_retry_translation),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("reader-sheet-retry").clickable {
                            if (state.needsModel) onDetails() else onRetry()
                        }.padding(vertical = 12.dp))
                }
            }
            val speakAction: @Composable () -> Unit = {
                OutlinedButton(onClick = { if (onSpeak != null) onSpeak(state.source) else speaker.speak(state.source) },
                    enabled = state.source.isNotBlank(), shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("reader-sheet-speak")) {
                    Icon(painterResource(R.drawable.ic_speak), contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_speak), style = MaterialTheme.typography.bodyLarge)
                }
            }
            val saveAction: @Composable () -> Unit = {
                val description = stringResource(if (saved) R.string.word_already_saved else R.string.action_add_word)
                TextButton(onClick = { result?.let { onSave(it.translation.asVocabularyItem(it.engine.provider)) } },
                    enabled = result != null && !saved && !state.saving && !state.loading && !state.downloading,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("reader-sheet-save").semantics {
                        contentDescription = description
                    }) {
                    Text(stringResource(when { saved -> R.string.word_saved; state.saving -> R.string.saving; else -> R.string.action_save }),
                        style = MaterialTheme.typography.bodyLarge)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 16.dp)
                .testTag("reader-sheet-actions")) {
                if (maxWidth / LocalDensity.current.fontScale < 280.dp) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        speakAction()
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { saveAction() }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        speakAction(); saveAction()
                    }
                }
            }
        }
    }
}
