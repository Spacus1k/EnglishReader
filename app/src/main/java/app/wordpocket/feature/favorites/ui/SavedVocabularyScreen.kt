package app.wordpocket.feature.favorites.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.wordpocket.R
import app.wordpocket.feature.favorites.model.SavedWord
import app.wordpocket.core.speech.AndroidSpeechEngine
import app.wordpocket.core.speech.EnglishSpeech

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SavedVocabularyScreen(words: List<SavedWord>, selectedIds: Set<Long>, onToggleSelection: (Long) -> Unit,
    onStartSelection: (Long) -> Unit, onOpenWord: (SavedWord) -> Unit, onTranslate: () -> Unit,
    message: String?, busy: Boolean, active: Boolean = true) {
    var query by rememberSaveable { mutableStateOf("") }
    val selectionMode = selectedIds.isNotEmpty()
    val context = LocalContext.current
    var speechMessage by remember { mutableStateOf<String?>(null) }
    val messageHandler by rememberUpdatedState<(String?) -> Unit>({ speechMessage = it })
    val speaker = remember(context) { EnglishSpeech({ AndroidSpeechEngine(context) }) { messageHandler(it?.resolve(context)) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(speaker, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) speaker.stop() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); speaker.close() }
    }
    LaunchedEffect(selectionMode) { if (selectionMode) { speaker.stop(); speechMessage = null } }
    LaunchedEffect(active) { if (!active) { speaker.stop(); speechMessage = null } }
    val filtered = remember(words, query) {
        words.filter { it.item.word.contains(query.trim(), ignoreCase = true) || it.item.translation.contains(query.trim(), ignoreCase = true) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(R.string.vocabulary_count, words.size), style = MaterialTheme.typography.bodySmall) }
        item { OutlinedTextField(query, onValueChange = { query = it }, label = { Text(stringResource(R.string.vocabulary_search)) },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("vocabulary-search")) }
        message?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }
        speechMessage?.let { item { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("vocabulary-speech-message")) } }
        if (words.isEmpty()) item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.vocabulary_empty_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.vocabulary_empty_help))
                    Text(stringResource(R.string.external_translation_help), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onTranslate) { Text(stringResource(R.string.action_try_translation)) }
                }
            }
        }
        else if (filtered.isEmpty()) item { Text(stringResource(R.string.vocabulary_search_empty)) }
        items(filtered, key = { it.id }) { word ->
            val picked = word.id in selectedIds
            Card(modifier = Modifier.fillMaxWidth().testTag("vocabulary-word-${word.id}")
                .semantics { if (selectionMode) selected = picked }
                .combinedClickable(enabled = !busy && active,
                    onClickLabel = stringResource(when {
                        !selectionMode -> R.string.vocabulary_open_description
                        picked -> R.string.vocabulary_deselect_description
                        else -> R.string.vocabulary_select_description
                    }),
                    onLongClickLabel = stringResource(R.string.vocabulary_select_description),
                    onLongClick = { speaker.stop(); onStartSelection(word.id) },
                    onClick = { if (selectionMode) onToggleSelection(word.id) else { speaker.stop(); onOpenWord(word) } }),
                colors = if (picked) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer) else CardDefaults.cardColors()) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(word.item.word, style = MaterialTheme.typography.titleLarge)
                        VocabularyPronunciation(word.item.word, Modifier.testTag("vocabulary-pronunciation-${word.id}"))
                        Text(word.item.translation, color = MaterialTheme.colorScheme.primary)
                        if (word.item.partOfSpeech.isNotBlank()) Text(word.item.partOfSpeech, style = MaterialTheme.typography.bodySmall)
                    }
                    if (selectionMode) {
                        // No separate click target in selection mode: tapping this area also toggles the row.
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_play), contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .38f), modifier = Modifier.size(24.dp))
                        }
                    } else IconButton(onClick = { speaker.speak(word.item.word) }, enabled = !busy && active,
                        modifier = Modifier.size(48.dp).testTag("vocabulary-play-${word.id}")) {
                        Icon(painterResource(R.drawable.ic_play),
                            contentDescription = stringResource(R.string.vocabulary_play_description, word.item.word),
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}
