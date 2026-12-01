package app.wordpocket.feature.reader.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wordpocket.WordPocketApp
import app.wordpocket.R
import app.wordpocket.core.text.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.wordpocket.feature.library.model.LibraryBookDetails
import app.wordpocket.feature.library.epub.EpubException
import app.wordpocket.feature.reader.selection.TextAnchor
import app.wordpocket.feature.reader.selection.textSelection
import app.wordpocket.feature.reader.selection.ReaderWordSelection
import app.wordpocket.feature.reader.comments.ReaderComment
import app.wordpocket.feature.library.model.LibraryBook
import app.wordpocket.feature.reader.model.ReadingPosition
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.feature.reader.model.ReaderState

class ReaderViewModel(application: Application) : AndroidViewModel(application) {
    private val store = (application as WordPocketApp).bookStore
    private val _state = MutableStateFlow(ReaderState())
    val state = _state.asStateFlow()
    private var libraryDetailsJob: Job? = null

    private fun loadLibraryDetails(library: List<LibraryBook>) {
        libraryDetailsJob?.cancel()
        libraryDetailsJob = viewModelScope.launch {
            val details = withContext(Dispatchers.IO) {
                buildMap<String, LibraryBookDetails> {
                    library.forEach { row ->
                        ensureActive()
                        try { put(row.id, store.libraryDetails(row.id)) }
                        catch (error: CancellationException) { throw error }
                        catch (_: Exception) { /* A damaged book must not hide the rest of the library. */ }
                    }
                }
            }
            val visibleIds = _state.value.library.map { it.id }.toSet()
            _state.value = _state.value.copy(libraryDetails = details.filterKeys { it in visibleIds })
        }
    }

    init { viewModelScope.launch {
        try {
            val library = withContext(Dispatchers.IO) { store.library() }
            _state.value = _state.value.copy(library = library, preferences = store.settings(), lastBookId = store.lastBook(), busy = false)
            loadLibraryDetails(library)
        } catch (error: Exception) { handle(error) }
    } }

    fun import(uri: Uri) = action {
        val row = withContext(Dispatchers.IO) { store.import(uri) }
        val library = withContext(Dispatchers.IO) { store.library() }
        _state.value = _state.value.copy(library = library)
        loadLibraryDetails(library)
        openBook(row)
    }
    fun open(row: LibraryBook) = action { openBook(row) }
    fun openComment(comment: ReaderComment, onOpened: () -> Unit) = action {
        val row = withContext(Dispatchers.IO) { store.library().firstOrNull { it.id == comment.bookId } }
            ?: throw EpubException(UiText(R.string.error_note_missing))
        openBook(row, comment)
        onOpened()
    }
    fun refreshLibrary() = viewModelScope.launch {
        try {
            val library = withContext(Dispatchers.IO) { store.library() }
            _state.value = _state.value.copy(library = library, lastBookId = store.lastBook())
            loadLibraryDetails(library)
        } catch (error: Exception) { handle(error) }
    }
    private suspend fun openBook(row: LibraryBook, comment: ReaderComment? = null) {
        val book = withContext(Dispatchers.IO) { store.read(row.id) }
        val comments = withContext(Dispatchers.IO) { store.comments(row.id) }
        val saved = store.position(row.id)
        val chapter = saved.chapter.coerceIn(book.chapters.indices)
        val position = if (comment == null) {
            saved.copy(chapter = chapter, paragraph = saved.paragraph.coerceIn(book.chapters[chapter].paragraphs.indices))
        } else {
            if (comments.none { it.id == comment.id }) throw EpubException(UiText(R.string.error_note_missing))
            val content = book.chapters.getOrNull(comment.chapter)
                ?: throw EpubException(UiText(R.string.error_book_chapter_missing))
            if (textSelection(content, TextAnchor(comment.paragraph, comment.start),
                    TextAnchor(comment.endParagraph, comment.end))?.translation?.word != comment.excerpt) {
                throw EpubException(UiText(R.string.error_book_excerpt_missing))
            }
            ReadingPosition(chapter = comment.chapter, paragraph = comment.paragraph, textOffset = comment.start)
        }
        // Only commit navigation after checking the book and anchor; failed navigation leaves reading intact.
        if (comment != null) store.savePosition(row.id, position)
        store.markOpened(row.id)
        _state.value = _state.value.copy(current = row, book = book, position = position, lastBookId = row.id, comments = comments)
    }
    fun refreshComments() = viewModelScope.launch {
        val bookId = _state.value.current?.id ?: return@launch
        try {
            val comments = withContext(Dispatchers.IO) { store.comments(bookId) }
            if (_state.value.current?.id == bookId) _state.value = _state.value.copy(comments = comments)
        } catch (error: CancellationException) { throw error }
        catch (_: Exception) { _state.value = _state.value.copy(error = getApplication<Application>().getString(R.string.error_notes_load)) }
    }
    fun closeBook() {
        _state.value = _state.value.copy(current = null, book = null, error = null, comments = emptyList())
        loadLibraryDetails(_state.value.library)
    }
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
            catch (_: Exception) { _state.value = _state.value.copy(error = getApplication<Application>().getString(R.string.error_comment_save)) }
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
            catch (_: Exception) { _state.value = _state.value.copy(error = getApplication<Application>().getString(R.string.error_comment_delete)) }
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
        loadLibraryDetails(library)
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
        val context = getApplication<Application>()
        _state.value = _state.value.copy(busy = false, error = if (error is EpubException) error.userText.resolve(context)
            else context.getString(R.string.error_book_action))
    }
}
