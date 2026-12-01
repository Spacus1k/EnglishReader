package app.wordpocket.feature.favorites.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wordpocket.R
import app.wordpocket.feature.library.model.LibraryNote

@Composable
internal fun NotesScreen(state: NotesState, openingBook: Boolean, navigationError: String?, onRefresh: () -> Unit,
    onClearErrors: () -> Unit, onDelete: (LibraryNote, () -> Unit) -> Unit,
    onOpenNote: (LibraryNote) -> Unit, active: Boolean = true) {
    var query by rememberSaveable { mutableStateOf("") }
    var pendingDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val pendingDelete = state.notes.firstOrNull { it.comment.id == pendingDeleteId }
    val filtered = remember(state.notes, query) {
        val term = query.trim()
        state.notes.filter { it.comment.note.contains(term, true) || it.comment.excerpt.contains(term, true) ||
            it.book.title.contains(term, true) || it.book.author.contains(term, true) }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("notes-list"), contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.loading || openingBook) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        item { Text(stringResource(R.string.notes_count, state.notes.size), style = MaterialTheme.typography.bodySmall) }
        item {
            OutlinedTextField(query, onValueChange = { query = it }, label = { Text(stringResource(R.string.notes_search)) },
                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("notes-search"))
        }
        if (pendingDelete == null) {
            state.error?.let { error -> item {
                Text(error, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRefresh, enabled = !state.busy) { Text(stringResource(R.string.action_retry)) }
            } }
            navigationError?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        }
        if (!state.loading && state.notes.isEmpty() && state.error == null) item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.notes_empty_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.notes_empty_help))
                }
            }
        }
        else if (!state.loading && state.notes.isNotEmpty() && filtered.isEmpty()) item {
            Text(stringResource(R.string.vocabulary_search_empty))
        }
        items(filtered, key = { it.comment.id }) { note ->
            Card(onClick = { onClearErrors(); onOpenNote(note) }, enabled = active && !state.busy && !openingBook,
                modifier = Modifier.fillMaxWidth().testTag("note-${note.comment.id}")) {
                Column(Modifier.padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(stringResource(R.string.note_book_chapter, note.book.title, note.comment.chapter + 1),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(top = 8.dp, end = 8.dp))
                        IconButton(onClick = { pendingDeleteId = note.comment.id; onClearErrors() },
                            enabled = active && !state.busy && !openingBook, modifier = Modifier.size(48.dp).testTag("note-delete-${note.comment.id}")) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.note_delete_description, note.book.title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(note.comment.excerpt, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp))
                    Text(note.comment.note, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 10.dp))
                }
            }
        }
    }
    pendingDelete?.takeIf { active }?.let { note ->
        AlertDialog(onDismissRequest = { if (!state.busy) pendingDeleteId = null },
            title = { Text(stringResource(R.string.note_delete_title)) }, text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.note_delete_message, note.comment.excerpt))
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }, confirmButton = {
                TextButton(onClick = { onDelete(note) { pendingDeleteId = null } }, enabled = !state.busy,
                    modifier = Modifier.testTag("note-delete-confirm")) { Text(stringResource(R.string.action_delete)) }
            }, dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }, enabled = !state.busy) { Text(stringResource(R.string.action_cancel)) }
            })
    }
}
