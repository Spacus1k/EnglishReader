package app.wordpocket.feature.reader.pagination

import app.wordpocket.feature.library.model.EpubBook
import app.wordpocket.feature.reader.model.ReadingPosition

/** Book-wide progress in source-text characters, independent of page layouts and inline note icons. */
internal class ReaderBookProgress(book: EpubBook) {
    private val paragraphs = book.chapters.mapIndexed { chapter, content ->
        content.paragraphs.mapIndexed { paragraph, text ->
            ReadingPosition(chapter = chapter, paragraph = paragraph) to text.text.length
        }
    }.flatten()
    private val offsets = paragraphs.runningFold(0L) { count, paragraph -> count + paragraph.second }
    private val indices = paragraphs.mapIndexed { index, paragraph ->
        (paragraph.first.chapter to paragraph.first.paragraph) to index
    }.toMap()
    private val total = offsets.last()

    fun percent(position: ReadingPosition): Double {
        val index = indices[position.chapter to position.paragraph] ?: return 0.0
        if (total == 0L) return 0.0
        val offset = offsets[index] + position.textOffset.coerceIn(0, paragraphs[index].second)
        return (offset.toDouble() * 100 / total).coerceIn(0.0, 100.0)
    }

    fun endPosition(): ReadingPosition {
        val last = paragraphs.lastOrNull { it.second > 0 } ?: return paragraphs.firstOrNull()?.first ?: ReadingPosition()
        return last.first.copy(textOffset = last.second)
    }
}
