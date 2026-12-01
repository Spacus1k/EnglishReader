package app.wordpocket.feature.reader.comments

data class ReaderComment(val id: Long, val bookId: String, val chapter: Int, val paragraph: Int,
    val start: Int, val endParagraph: Int, val end: Int, val excerpt: String, val note: String, val updatedAt: Long)

/** Intersect the source anchor with a rendered fragment, including continuations on another page. */
fun ReaderComment.rangeIn(paragraph: Int, fragmentStart: Int, fragmentLength: Int): IntRange? {
    if (paragraph !in this.paragraph..endParagraph || fragmentLength <= 0) return null
    val start = if (paragraph == this.paragraph) (this.start - fragmentStart).coerceIn(0, fragmentLength) else 0
    val end = if (paragraph == endParagraph) (this.end - fragmentStart).coerceIn(0, fragmentLength) else fragmentLength
    return if (start < end) start until end else null
}
