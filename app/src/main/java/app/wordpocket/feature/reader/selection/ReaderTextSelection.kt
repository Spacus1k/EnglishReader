package app.wordpocket.feature.reader.selection

import app.wordpocket.feature.reader.comments.rangeIn
import app.wordpocket.feature.library.model.BookChapter

data class TextAnchor(val paragraph: Int, val offset: Int) : Comparable<TextAnchor> {
    override fun compareTo(other: TextAnchor): Int = compareValuesBy(this, other, TextAnchor::paragraph, TextAnchor::offset)
}

/** Build selected text from source offsets, never from the rendered/truncated page. */
fun textSelection(chapter: BookChapter, first: TextAnchor, last: TextAnchor): ReaderWordSelection? {
    if (first >= last || first.paragraph !in chapter.paragraphs.indices || last.paragraph !in chapter.paragraphs.indices) return null
    val paragraphs = chapter.paragraphs
    if (first.offset !in 0..paragraphs[first.paragraph].text.length || last.offset !in 0..paragraphs[last.paragraph].text.length) return null
    val selected = (first.paragraph..last.paragraph).joinToString("\n\n") { index ->
        val text = paragraphs[index].text
        text.substring(if (index == first.paragraph) first.offset else 0, if (index == last.paragraph) last.offset else text.length)
    }
    if (selected.isBlank() || selected.length > 4000) return null
    val context = if (first.paragraph == last.paragraph) {
        val text = paragraphs[first.paragraph].text
        val sentence = selectionAt(text, first.offset)?.sentence
        if (sentence != null && selected in sentence) sentence else
            text.substring((first.offset - 350).coerceAtLeast(0), (last.offset + 350).coerceAtMost(text.length)).take(1500)
    } else selected.take(1500)
    return ReaderWordSelection(ReaderSelection(selected, context), first.paragraph, first.offset, last.offset, last.paragraph)
}

fun ReaderWordSelection.rangeIn(paragraph: Int, fragmentStart: Int, fragmentLength: Int): IntRange? {
    if (paragraph !in this.paragraph..endParagraph) return null
    val start = if (paragraph == this.paragraph) (this.start - fragmentStart).coerceIn(0, fragmentLength) else 0
    val end = if (paragraph == endParagraph) (this.end - fragmentStart).coerceIn(0, fragmentLength) else fragmentLength
    return if (start < end) start until end else null
}
