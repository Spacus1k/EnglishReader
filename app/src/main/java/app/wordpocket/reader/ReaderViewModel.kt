package app.wordpocket.reader

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wordpocket.WordPocketApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReaderState(
    val library: List<LibraryBook> = emptyList(),
    val current: LibraryBook? = null,
    val book: EpubBook? = null,
    val position: ReadingPosition = ReadingPosition(),
    val preferences: ReaderPreferences = ReaderPreferences(),
    val busy: Boolean = true,
    val error: String? = null,
    val lastBookId: String? = null,
    val comments: List<ReaderComment> = emptyList(),
    val savingComment: Boolean = false,
)

class ReaderViewModel(application: Application) : AndroidViewModel(application) {
    private val store = (application as WordPocketApp).bookStore
    private val _state = MutableStateFlow(ReaderState())
    val state = _state.asStateFlow()

    init { viewModelScope.launch {
        try {
            val library = withContext(Dispatchers.IO) { store.library() }
            _state.value = _state.value.copy(library = library, preferences = store.settings(), lastBookId = store.lastBook(), busy = false)
        } catch (error: Exception) { handle(error) }
    } }

    fun import(uri: Uri) = action {
        val row = withContext(Dispatchers.IO) { store.import(uri) }
        val library = withContext(Dispatchers.IO) { store.library() }
        _state.value = _state.value.copy(library = library)
        openBook(row)
    }
    fun open(row: LibraryBook) = action { openBook(row) }
    fun refreshLibrary() = viewModelScope.launch {
        try {
            val library = withContext(Dispatchers.IO) { store.library() }
            _state.value = _state.value.copy(library = library)
        } catch (error: Exception) { handle(error) }
    }
    private suspend fun openBook(row: LibraryBook) {
        val book = withContext(Dispatchers.IO) { store.read(row.id) }
        val comments = withContext(Dispatchers.IO) { store.comments(row.id) }
        val saved = store.position(row.id)
        val chapter = saved.chapter.coerceIn(book.chapters.indices)
        val position = saved.copy(chapter = chapter, paragraph = saved.paragraph.coerceIn(book.chapters[chapter].paragraphs.indices))
        store.markOpened(row.id)
        _state.value = _state.value.copy(current = row, book = book, position = position, lastBookId = row.id, comments = comments)
    }
    fun closeBook() { _state.value = _state.value.copy(current = null, book = null, error = null, comments = emptyList()) }
    fun saveComment(chapter: Int, selection: ReaderWordSelection, note: String, onSaved: () -> Unit) {
        val bookId = _state.value.current?.id ?: return
        if (_state.value.savingComment) return
        _state.value = _state.value.copy(savingComment = true, error = null)
        viewModelScope.launch {
            try {
                val comments = withContext(Dispatchers.IO) {
                    store.saveComment(bookId, chapter, selection, note)
                    store.comments(bookId)
                }
                if (_state.value.current?.id == bookId) {
                    _state.value = _state.value.copy(comments = comments)
                    onSaved()
                }
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.value = _state.value.copy(error = "Не удалось сохранить комментарий. Попробуйте ещё раз.") }
            finally { _state.value = _state.value.copy(savingComment = false) }
        }
    }
    fun deleteComment(id: Long, onDeleted: () -> Unit = {}) {
        val bookId = _state.value.current?.id ?: return
        if (_state.value.savingComment) return
        _state.value = _state.value.copy(savingComment = true, error = null)
        viewModelScope.launch {
            try {
                val comments = withContext(Dispatchers.IO) { store.deleteComment(bookId, id); store.comments(bookId) }
                if (_state.value.current?.id == bookId) {
                    _state.value = _state.value.copy(comments = comments)
                    onDeleted()
                }
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.value = _state.value.copy(error = "Не удалось удалить комментарий.") }
            finally { _state.value = _state.value.copy(savingComment = false) }
        }
    }
    fun clearError() { _state.value = _state.value.copy(error = null) }
    fun chapter(index: Int) {
        val book = _state.value.book ?: return
        if (index !in book.chapters.indices) return
        _state.value = _state.value.copy(position = ReadingPosition(chapter = index))
        savePosition(ReadingPosition(chapter = index))
    }
    fun adjacentChapter(direction: Int) {
        val book = _state.value.book ?: return
        val index = _state.value.position.chapter + direction
        if (index !in book.chapters.indices) return
        val paragraphs = book.chapters[index].paragraphs
        val position = if (direction > 0) ReadingPosition(chapter = index)
            else ReadingPosition(chapter = index, paragraph = paragraphs.lastIndex, textOffset = paragraphs.last().text.lastIndex.coerceAtLeast(0))
        _state.value = _state.value.copy(position = position)
        savePosition(position)
    }
    fun savePosition(position: ReadingPosition) {
        val row = _state.value.current ?: return
        if (position.chapter != _state.value.position.chapter) return
        store.savePosition(row.id, position)
        _state.value = _state.value.copy(position = position)
    }
    fun settings(settings: ReaderPreferences) {
        store.saveSettings(settings)
        _state.value = _state.value.copy(preferences = settings)
    }
    fun delete(row: LibraryBook) = action {
        withContext(Dispatchers.IO) { store.delete(row.id) }
        val library = withContext(Dispatchers.IO) { store.library() }
        _state.value = _state.value.copy(library = library, lastBookId = store.lastBook())
    }
    private fun action(block: suspend () -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null)
            try { block() } catch (error: Exception) { handle(error) }
            finally { _state.value = _state.value.copy(busy = false) }
        }
    }
    private fun handle(error: Exception) {
        if (error is CancellationException) throw error
        _state.value = _state.value.copy(busy = false, error = if (error is EpubException) error.message
            else "Не удалось открыть или сохранить книгу. Проверьте файл и свободное место.")
    }
}
