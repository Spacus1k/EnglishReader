package app.wordpocket.reader

data class ReaderComment(val id: Long, val bookId: String, val chapter: Int, val paragraph: Int,
    val start: Int, val endParagraph: Int, val end: Int, val excerpt: String, val note: String, val updatedAt: Long)
