package app.wordpocket.feature.reader.selection

import java.text.BreakIterator
import java.util.Locale

data class ReaderSelection(val word: String, val sentence: String)

/** Exact range in original paragraphs, with an exclusive end offset. */
data class ReaderWordSelection(val translation: ReaderSelection, val paragraph: Int, val start: Int, val end: Int,
    val endParagraph: Int = paragraph)

/** Keep apostrophes and hyphens inside English words, but never translate punctuation taps. */
val ENGLISH_WORD = Regex("[A-Za-z]+(?:['’\\-][A-Za-z]+)*")

fun selectionAt(text: String, offset: Int): ReaderSelection? {
    if (offset !in text.indices) return null
    val word = ENGLISH_WORD.findAll(text).firstOrNull { offset in it.range } ?: return null
    val sentences = BreakIterator.getSentenceInstance(Locale.ENGLISH).apply { setText(text) }
    val start = sentences.preceding(word.range.first + 1).let { if (it == BreakIterator.DONE) 0 else it }
    val end = sentences.following(word.range.last).let { if (it == BreakIterator.DONE) text.length else it }
    // A damaged book may contain a single enormous "sentence". Bound the context around the tapped word.
    val boundedStart = maxOf(start, word.range.first - 700)
    val boundedEnd = minOf(end, word.range.last + 701)
    return ReaderSelection(word.value, text.substring(boundedStart, boundedEnd).trim())
}
