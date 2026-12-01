package app.wordpocket.feature.reader.model

import app.wordpocket.feature.library.model.LibraryBook
import app.wordpocket.feature.library.model.LibraryBookDetails
import app.wordpocket.feature.library.model.EpubBook
import app.wordpocket.feature.reader.comments.ReaderComment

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
    val libraryDetails: Map<String, LibraryBookDetails> = emptyMap(),
)
