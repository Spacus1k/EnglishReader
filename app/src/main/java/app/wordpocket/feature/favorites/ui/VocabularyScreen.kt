package app.wordpocket.feature.favorites.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wordpocket.R
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.favorites.model.SavedWord
import app.wordpocket.feature.reader.comments.ReaderComment
import kotlinx.coroutines.launch

private val WordSelectionSaver = listSaver<Set<Long>, Long>(save = { it.toList() }, restore = { it.toSet() })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VocabularyScreen(words: List<SavedWord>, onDelete: (Set<Long>, () -> Unit) -> Unit, onTranslate: () -> Unit,
    message: String?, busy: Boolean, openingBook: Boolean, navigationError: String?,
    onClearNavigationError: () -> Unit, onOpenNote: (ReaderComment, () -> Unit) -> Unit,
    onDetailVisible: (Boolean) -> Unit,
    notesModel: NotesViewModel = viewModel()) {
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    val section = pager.currentPage
    var selectedIds by rememberSaveable(stateSaver = WordSelectionSaver) { mutableStateOf(emptySet<Long>()) }
    var pendingDeleteIds by rememberSaveable(stateSaver = WordSelectionSaver) { mutableStateOf(emptySet<Long>()) }
    var deletionAttempted by rememberSaveable { mutableStateOf(false) }
    var openedWordId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openedNoteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val listState = rememberSaveableStateHolder()
    val notesState by notesModel.state.collectAsStateWithLifecycle()
    val showingDetail = openedWordId != null || openedNoteId != null
    val detailVisibility by rememberUpdatedState(onDetailVisible)
    LaunchedEffect(showingDetail) {
        detailVisibility(showingDetail)
        if (!showingDetail) notesModel.refresh()
    }
    DisposableEffect(Unit) { onDispose { detailVisibility(false) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, notesModel) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) notesModel.refresh() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val switchingEnabled = !busy && !notesState.busy && !openingBook && pendingDeleteIds.isEmpty()
    val selectionMode = section == 0 && selectedIds.isNotEmpty()
    LaunchedEffect(words) {
        // Updates from other screens must not leave a deleted ID selected.
        val ids = words.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(ids)
        pendingDeleteIds = pendingDeleteIds.intersect(ids)
    }
    LaunchedEffect(pager.settledPage) {
        if (pager.settledPage == 1) { selectedIds = emptySet(); pendingDeleteIds = emptySet() }
    }
    fun switchTo(page: Int) {
        if (!switchingEnabled) return
        if (page == 1) { selectedIds = emptySet(); pendingDeleteIds = emptySet() }
        scope.launch { pager.animateScrollToPage(page) }
    }
    if (showingDetail) {
        val word = words.firstOrNull { it.id == openedWordId }
        val note = notesState.notes.firstOrNull { it.comment.id == openedNoteId }
        val back = { openedWordId = null; openedNoteId = null }
        when {
            word != null -> key(word.id) { SavedWordDetailScreen(word, onBack = back) }
            note != null -> key(note.comment.id) {
                SavedNoteDetailScreen(note, notesState.busy, openingBook, notesState.error, navigationError,
                    onBack = back, onSave = notesModel::save,
                    onClearErrors = { notesModel.clearError(); onClearNavigationError() },
                    onOpenFragment = { onOpenNote(note.comment, back) })
            }
            else -> FavoriteEntryUnavailableScreen(loading = openedNoteId != null && notesState.loading,
                message = if (openedNoteId != null) notesState.error ?: stringResource(R.string.error_note_missing)
                    else stringResource(R.string.error_word_missing), onBack = back)
        }
        return
    }
    BackHandler(selectionMode && pendingDeleteIds.isEmpty()) { if (!busy) selectedIds = emptySet() }
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        if (selectionMode) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp).testTag("vocabulary-selection-toolbar"),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedIds = emptySet() }, enabled = !busy, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.vocabulary_exit_selection))
                }
                Text(stringResource(R.string.vocabulary_selected_count, selectedIds.size),
                    style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                IconButton(onClick = { deletionAttempted = false; pendingDeleteIds = selectedIds.toSet() }, enabled = !busy,
                    modifier = Modifier.size(48.dp).testTag("vocabulary-delete-selected")) {
                    Icon(painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.vocabulary_delete_selected, selectedIds.size),
                        tint = MaterialTheme.colorScheme.error)
                }
            }
        } else Text(stringResource(R.string.tab_favorites),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp).testTag("main-screen-title"))
        SecondaryTabRow(selectedTabIndex = section) {
            Tab(selected = section == 0, onClick = { switchTo(0) }, enabled = switchingEnabled,
                text = { Text(stringResource(R.string.tab_words)) }, modifier = Modifier.testTag("collection-tab-vocabulary"))
            Tab(selected = section == 1, onClick = { switchTo(1) }, enabled = switchingEnabled,
                text = { Text(stringResource(R.string.tab_notes)) }, modifier = Modifier.testTag("collection-tab-notes"))
        }
        listState.SaveableStateProvider("favorites-lists") {
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth().testTag("favorites-pager"),
                beyondViewportPageCount = 1, userScrollEnabled = switchingEnabled) { page ->
                // Both lists retain their query and scroll position; only the visible page is interactive.
                val active = pager.currentPage == page && !pager.isScrollInProgress
                when (page) {
                    0 -> SavedVocabularyScreen(words, selectedIds,
                        onToggleSelection = { id -> selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id },
                        onStartSelection = { id -> selectedIds = selectedIds + id },
                        onOpenWord = { openedWordId = it.id },
                        onTranslate = onTranslate, message = message, busy = busy, active = active)
                    1 -> NotesScreen(notesState, openingBook, navigationError, notesModel::refresh,
                        onClearErrors = { notesModel.clearError(); onClearNavigationError() },
                        onDelete = notesModel::delete, onOpenNote = { openedNoteId = it.comment.id }, active = active)
                }
            }
        }
    }
    if (pendingDeleteIds.isNotEmpty()) {
        val confirmedWords = words.filter { it.id in pendingDeleteIds }
        AlertDialog(onDismissRequest = { if (!busy) pendingDeleteIds = emptySet() },
            title = { Text(stringResource(R.string.vocabulary_delete_selected_title, confirmedWords.size)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.vocabulary_delete_selected_message))
                    confirmedWords.forEach { Text(it.item.word, style = MaterialTheme.typography.bodyMedium) }
                    if (deletionAttempted) message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }, confirmButton = {
                TextButton(onClick = {
                    // Delete exactly the snapshot confirmed by the user, not the current search results.
                    deletionAttempted = true
                    onDelete(pendingDeleteIds.toSet()) { pendingDeleteIds = emptySet(); selectedIds = emptySet() }
                }, enabled = !busy && confirmedWords.isNotEmpty(), modifier = Modifier.testTag("vocabulary-delete-confirm")) {
                    Text(stringResource(if (busy) R.string.vocabulary_deleting else R.string.action_delete))
                }
            }, dismissButton = {
                TextButton(onClick = { pendingDeleteIds = emptySet() }, enabled = !busy) { Text(stringResource(R.string.action_cancel)) }
            })
    }
}

/** Shared bundled US dictionary; no network, guessed IPA or truncation of pronunciation variants. */
@Composable
internal fun VocabularyPronunciation(word: String, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as WordPocketApp
    val pronunciation by produceState<String?>(null, app, word) {
        value = null
        value = app.pronunciations.lookup(word)
    }
    pronunciation?.let { ipa ->
        val description = stringResource(R.string.vocabulary_pronunciation_description, ipa)
        Text(ipa, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.semantics { contentDescription = description })
    }
}
