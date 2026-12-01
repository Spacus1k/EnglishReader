package app.wordpocket.feature.favorites.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wordpocket.R
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.library.model.LibraryNote
import app.wordpocket.core.text.HasUserText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NotesState(
    val notes: List<LibraryNote> = emptyList(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
)

class NotesViewModel(application: Application) : AndroidViewModel(application) {
    private val store = (application as WordPocketApp).bookStore
    private val _state = MutableStateFlow(NotesState())
    val state = _state.asStateFlow()
    private var refreshJob: Job? = null
    private var refreshRevision = 0

    fun refresh() {
        if (_state.value.busy) return
        val revision = ++refreshRevision
        refreshJob?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        refreshJob = viewModelScope.launch {
            try {
                val notes = withContext(Dispatchers.IO) { store.notes() }
                _state.update { it.copy(notes = notes) }
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.update { it.copy(error = getApplication<Application>().getString(R.string.error_notes_load)) } }
            finally { if (revision == refreshRevision) _state.update { it.copy(loading = false) } }
        }
    }

    fun save(note: LibraryNote, draft: String, onSaved: () -> Unit) = change(R.string.error_comment_save, onSaved) {
        store.updateNote(note.book.id, note.comment.id, draft)
    }

    fun delete(note: LibraryNote, onDeleted: () -> Unit) = change(R.string.error_comment_delete, onDeleted) {
        store.deleteComment(note.book.id, note.comment.id)
    }

    fun clearError() { _state.update { it.copy(error = null) } }

    private fun change(errorResource: Int, onSuccess: () -> Unit, action: () -> Unit) {
        if (_state.value.busy) return
        ++refreshRevision
        refreshJob?.cancel()
        _state.update { it.copy(busy = true, loading = false, error = null) }
        viewModelScope.launch {
            try {
                val notes = withContext(Dispatchers.IO) { action(); store.notes() }
                _state.update { it.copy(notes = notes) }
                onSuccess()
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                val context = getApplication<Application>()
                _state.update { it.copy(error = if (error is HasUserText) error.userText.resolve(context)
                    else context.getString(errorResource)) }
            } finally { _state.update { it.copy(busy = false) } }
        }
    }
}
