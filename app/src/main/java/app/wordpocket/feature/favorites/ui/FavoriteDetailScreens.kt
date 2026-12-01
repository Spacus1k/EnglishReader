package app.wordpocket.feature.favorites.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.wordpocket.R
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.favorites.model.SavedWord
import app.wordpocket.feature.library.model.LibraryNote
import app.wordpocket.core.speech.AndroidSpeechEngine
import app.wordpocket.core.speech.EnglishSpeech
import app.wordpocket.feature.translation.ui.ExampleContent
import app.wordpocket.feature.translation.ui.GoogleTranslationAttribution

private data class DetailPronunciation(val ipa: String? = null, val loading: Boolean = true)

@Composable
internal fun SavedWordDetailScreen(word: SavedWord, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val app = context.applicationContext as WordPocketApp
    val pronunciation by produceState(DetailPronunciation(), app, word.item.word) {
        value = DetailPronunciation()
        value = DetailPronunciation(app.pronunciations.lookup(word.item.word), loading = false)
    }
    var actionMessage by remember(word.id) { mutableStateOf<String?>(null) }
    var speechMessage by remember(word.id) { mutableStateOf<String?>(null) }
    val messageHandler by rememberUpdatedState<(String?) -> Unit>({ speechMessage = it })
    val speaker = remember(context) { EnglishSpeech({ AndroidSpeechEngine(context) }) { messageHandler(it?.resolve(context)) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(speaker, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) speaker.stop() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); speaker.close() }
    }
    LaunchedEffect(word.item.word) { speaker.stop(); speechMessage = null }
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp).testTag("word-detail-screen")) {
        FavoriteDetailHeader(R.string.word_detail_title, onBack)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth().testTag("word-detail-heading"), verticalAlignment = Alignment.CenterVertically) {
                SelectionContainer(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(word.item.word, style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.testTag("word-detail-word"))
                }
                IconButton(onClick = { speaker.speak(word.item.word) },
                    modifier = Modifier.size(48.dp).testTag("word-detail-speak")) {
                    Icon(painterResource(R.drawable.ic_play),
                        contentDescription = stringResource(R.string.vocabulary_play_description, word.item.word),
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.word_translation_title), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer { Text(word.item.translation, style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("word-detail-translation")) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.word_pronunciation_title), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(when {
                    pronunciation.loading -> stringResource(R.string.pronunciation_loading)
                    pronunciation.ipa != null -> pronunciation.ipa!!
                    else -> stringResource(R.string.pronunciation_missing)
                }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("word-detail-pronunciation"))
            }
            speechMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("word-detail-speech-message")) }
            if (word.item.partOfSpeech.isNotBlank()) Text(word.item.partOfSpeech, style = MaterialTheme.typography.bodyMedium)
            if (word.item.provider == "mlkit") GoogleTranslationAttribution()
            if (word.item.provider == "google-online") Text(stringResource(R.string.source_unknown_translator),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ExampleContent(word.item.example, word.item.exampleTranslation)
            if (word.context.isNotBlank() && word.context != word.item.word) {
                HorizontalDivider()
                Text(stringResource(R.string.title_source_excerpt), style = MaterialTheme.typography.titleMedium)
                SelectionContainer { Text(word.context, modifier = Modifier.testTag("word-detail-context")) }
            }
            HorizontalDivider()
            FavoriteDetailAction(R.string.action_copy_word, R.drawable.ic_copy, "word-detail-copy") {
                actionMessage = context.getString(copyFavoriteText(context, word.item.word, R.string.word_detail_title, R.string.word_copied))
            }
            FavoriteDetailAction(R.string.action_share_word, R.drawable.ic_share, "word-detail-share") {
                speaker.stop()
                actionMessage = shareFavoriteText(context, wordShareText(word, pronunciation.ipa))?.let(context::getString)
            }
            actionMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("word-detail-action-message")) }
        }
    }
}

@Composable
internal fun SavedNoteDetailScreen(note: LibraryNote, busy: Boolean, openingBook: Boolean, error: String?, navigationError: String?,
    onBack: () -> Unit, onSave: (LibraryNote, String, () -> Unit) -> Unit, onClearErrors: () -> Unit, onOpenFragment: () -> Unit,
    @StringRes backDescription: Int = R.string.action_back_favorites, onDelete: (() -> Unit)? = null) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var editing by rememberSaveable(note.comment.id) { mutableStateOf(false) }
    var draft by rememberSaveable(note.comment.id) { mutableStateOf(note.comment.note) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var actionMessage by remember(note.comment.id) { mutableStateOf<String?>(null) }
    val blocked = busy || openingBook
    val dirty = editing && draft != note.comment.note
    val back = {
        if (!blocked) {
            if (dirty) confirmDiscard = true else onBack()
        }
    }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp).imePadding().testTag("note-detail-screen")) {
        FavoriteDetailHeader(R.string.note_detail_title, back, enabled = !blocked, backDescription = backDescription)
        if (blocked) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.note_book_chapter, note.book.title, note.comment.chapter + 1),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("note-detail-book"))
            if (note.book.author.isNotBlank()) Text(note.book.author, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.note_detail_title), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (editing) {
                OutlinedTextField(draft, onValueChange = { if (it.length <= 4000) draft = it }, enabled = !blocked,
                    label = { Text(stringResource(R.string.comment_note_label)) }, minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("note-draft"))
                Button(onClick = { focus.clearFocus(); onSave(note, draft) { editing = false } }, enabled = !blocked && draft.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("note-save")) {
                    Text(stringResource(if (busy) R.string.saving else R.string.action_save))
                }
                TextButton(onClick = { focus.clearFocus(); editing = false; draft = note.comment.note; onClearErrors() }, enabled = !blocked,
                    modifier = Modifier.fillMaxWidth().testTag("note-edit-cancel")) { Text(stringResource(R.string.action_cancel)) }
            } else {
                SelectionContainer { Text(note.comment.note, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.testTag("note-detail-comment")) }
                TextButton(onClick = { draft = note.comment.note; editing = true; onClearErrors() }, enabled = !blocked,
                    modifier = Modifier.testTag("note-detail-edit")) { Text(stringResource(R.string.action_edit_note)) }
            }
            HorizontalDivider()
            Text(stringResource(R.string.title_source_excerpt), style = MaterialTheme.typography.titleMedium)
            Card(Modifier.fillMaxWidth()) {
                SelectionContainer { Text(note.comment.excerpt, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(18.dp).testTag("note-excerpt")) }
            }
            FavoriteDetailAction(R.string.action_open_note_fragment, R.drawable.ic_library, "note-open-book",
                enabled = !blocked && !dirty, onClick = { focus.clearFocus(); onClearErrors(); onOpenFragment() })
            Text(stringResource(R.string.comment_storage_help), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!editing) {
                FavoriteDetailAction(R.string.action_copy_comment, R.drawable.ic_copy, "note-detail-copy", enabled = !blocked) {
                    actionMessage = context.getString(copyFavoriteText(context, note.comment.note, R.string.note_detail_title, R.string.comment_copied))
                }
                FavoriteDetailAction(R.string.action_share_comment, R.drawable.ic_share, "note-detail-share", enabled = !blocked) {
                    actionMessage = shareFavoriteText(context, context.getString(R.string.note_share_text,
                        note.comment.note, note.comment.excerpt,
                        context.getString(R.string.note_book_chapter, note.book.title, note.comment.chapter + 1)))?.let(context::getString)
                }
                if (onDelete != null) TextButton(onClick = { onClearErrors(); confirmDelete = true }, enabled = !blocked,
                    modifier = Modifier.fillMaxWidth().testTag("note-detail-delete")) {
                    Text(stringResource(R.string.action_delete_comment), color = MaterialTheme.colorScheme.error)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            navigationError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("note-navigation-error")) }
            actionMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("note-detail-action-message")) }
        }
    }
    if (confirmDiscard) AlertDialog(onDismissRequest = { confirmDiscard = false },
        title = { Text(stringResource(R.string.note_discard_title)) },
        text = { Text(stringResource(R.string.note_discard_message)) },
        confirmButton = { TextButton(onClick = { confirmDiscard = false; onBack() }, modifier = Modifier.testTag("note-discard-confirm")) {
            Text(stringResource(R.string.action_discard_changes))
        } }, dismissButton = { TextButton(onClick = { confirmDiscard = false }, modifier = Modifier.testTag("note-discard-cancel")) {
            Text(stringResource(R.string.action_cancel))
        } })
    if (confirmDelete && onDelete != null) AlertDialog(onDismissRequest = { if (!blocked) confirmDelete = false },
        title = { Text(stringResource(R.string.note_delete_title)) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.note_delete_message, note.comment.excerpt))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }, confirmButton = { TextButton(onClick = onDelete, enabled = !blocked, modifier = Modifier.testTag("note-delete-confirm")) {
            Text(stringResource(R.string.action_delete))
        } }, dismissButton = { TextButton(onClick = { confirmDelete = false }, enabled = !blocked) {
            Text(stringResource(R.string.action_cancel))
        } })
}

@Composable
internal fun FavoriteEntryUnavailableScreen(loading: Boolean, message: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        FavoriteDetailHeader(R.string.tab_favorites, onBack)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        else Text(message, modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun FavoriteDetailHeader(@StringRes title: Int, onBack: () -> Unit, enabled: Boolean = true,
    @StringRes backDescription: Int = R.string.action_back_favorites) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, enabled = enabled, modifier = Modifier.size(48.dp).testTag("favorite-detail-back")) {
            Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(backDescription))
        }
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 8.dp))
    }
}

@Composable
private fun FavoriteDetailAction(@StringRes label: Int, icon: Int, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(label), modifier = Modifier.weight(1f))
    }
}

internal fun wordShareText(word: SavedWord, pronunciation: String?): String =
    listOfNotNull(word.item.word, pronunciation?.takeIf { it.isNotBlank() }, word.item.translation).joinToString("\n")

@StringRes
private fun copyFavoriteText(context: Context, text: String, @StringRes label: Int, @StringRes success: Int): Int = try {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(label), text))
    success
} catch (_: Exception) { R.string.error_copy_text }

@StringRes
private fun shareFavoriteText(context: Context, text: String): Int? = try {
    val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    context.startActivity(Intent.createChooser(intent, null))
    null
} catch (_: Exception) { R.string.error_share_text }
