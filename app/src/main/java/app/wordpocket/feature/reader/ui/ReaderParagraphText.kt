package app.wordpocket.feature.reader.ui

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.em
import app.wordpocket.feature.reader.comments.ReaderComment

internal val ReaderNotePlaceholder = Placeholder(1.1.em, 1.em, PlaceholderVerticalAlign.TextCenter)

internal data class InlineReaderNote(val key: String, val displayOffset: Int, val comments: List<ReaderComment>)

/** Render-only insertions. All stored anchors, selections and translations still use source offsets. */
class ReaderParagraphText internal constructor(
    internal val text: AnnotatedString,
    private val sourceBoundaries: IntArray,
    private val sourceCharacters: IntArray,
    internal val notes: List<InlineReaderNote>,
) {
    internal val sourceStart get() = sourceBoundaries.first()
    internal val sourceEnd get() = sourceBoundaries.last()
    internal val placeholders get() = notes.map {
        AnnotatedString.Range(ReaderNotePlaceholder, it.displayOffset, it.displayOffset + 1)
    }

    internal fun sourceBoundary(displayOffset: Int): Int = sourceBoundaries[displayOffset.coerceIn(0, text.length)]
    internal fun sourceCharacter(displayOffset: Int): Int? = sourceCharacters.getOrNull(displayOffset)?.takeIf { it >= 0 }

    internal fun displayCharacter(sourceOffset: Int): Int? {
        if (sourceOffset !in sourceStart until sourceEnd) return null
        var low = 0
        var high = text.length
        while (low < high) {
            val middle = (low + high) / 2
            if (sourceBoundaries[middle] < sourceOffset) low = middle + 1 else high = middle
        }
        while (low < text.length && sourceBoundaries[low] == sourceOffset) {
            if (sourceCharacters[low] == sourceOffset) return low
            low++
        }
        return null
    }

    /** Apply backgrounds only to real text, not to icons or their non-breaking joiners. */
    internal fun addSourceStyle(builder: AnnotatedString.Builder, style: SpanStyle, start: Int, end: Int) {
        val first = displayCharacter(maxOf(start, sourceStart)) ?: return
        val last = displayCharacter(minOf(end, sourceEnd) - 1) ?: return
        var runStart = first
        for (offset in first..last) {
            if (sourceCharacters[offset] < 0) {
                if (runStart < offset) builder.addStyle(style, runStart, offset)
                runStart = offset + 1
            }
        }
        if (runStart <= last) builder.addStyle(style, runStart, last + 1)
    }

    internal fun slice(start: Int, end: Int, trimEnd: Boolean = true): ReaderParagraphText {
        var visibleEnd = end
        // A newline ending a measured line must not create an extra blank line on the page.
        if (trimEnd) while (visibleEnd > start && text.text[visibleEnd - 1].isWhitespace()) visibleEnd--
        return ReaderParagraphText(text.subSequence(start, visibleEnd),
            sourceBoundaries.copyOfRange(start, visibleEnd + 1), sourceCharacters.copyOfRange(start, visibleEnd),
            notes.filter { it.displayOffset in start until visibleEnd }.map { it.copy(displayOffset = it.displayOffset - start) })
    }
}

internal fun readerParagraphText(source: String, paragraph: Int, comments: List<ReaderComment>, sourceStart: Int = 0): ReaderParagraphText {
    val sourceEnd = sourceStart + source.length
    val endings = comments.filter {
        it.endParagraph == paragraph && it.end > sourceStart && it.end <= sourceEnd
    }.groupBy { it.end }.toSortedMap()
    val boundaries = mutableListOf(sourceStart)
    val characters = mutableListOf<Int>()
    val notes = mutableListOf<InlineReaderNote>()
    val text = buildAnnotatedString {
        var cursor = sourceStart
        endings.forEach { (end, group) ->
            while (cursor < end) {
                append(source[cursor - sourceStart])
                characters.add(cursor++)
                boundaries.add(cursor)
            }
            // Keep a note attached to the preceding word when a line/page wraps.
            append('\u2060')
            characters.add(-1)
            boundaries.add(cursor)
            val key = "reader-note-${group.minOf { it.id }}"
            notes.add(InlineReaderNote(key, length, group.sortedBy { it.id }))
            appendInlineContent(key)
            characters.add(-1)
            boundaries.add(cursor)
        }
        while (cursor < sourceEnd) {
            append(source[cursor - sourceStart])
            characters.add(cursor++)
            boundaries.add(cursor)
        }
    }
    return ReaderParagraphText(text, boundaries.toIntArray(), characters.toIntArray(), notes)
}
