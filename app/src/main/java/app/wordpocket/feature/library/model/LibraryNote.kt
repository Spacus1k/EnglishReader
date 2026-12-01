package app.wordpocket.feature.library.model

import app.wordpocket.feature.reader.comments.ReaderComment

/** A comment with its book context for the shared Notes section. */
data class LibraryNote(val comment: ReaderComment, val book: LibraryBook)
