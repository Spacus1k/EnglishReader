package app.wordpocket.feature.reader.pagination

import org.junit.Assert.*
import org.junit.Test
import app.wordpocket.feature.library.model.BookParagraph
import app.wordpocket.feature.library.model.BookChapter
import app.wordpocket.feature.library.model.EpubBook
import app.wordpocket.feature.reader.model.ReadingPosition

class ReaderBookProgressTest {
    private val book = EpubBook("Test", "", listOf(
        BookChapter("Short", listOf(BookParagraph("a".repeat(100)))),
        BookChapter("Long", listOf(BookParagraph("b".repeat(200)), BookParagraph("c".repeat(700))))))

    @Test fun progressUsesTextLengthsNotChapterOrPageCounts() {
        val progress = ReaderBookProgress(book)
        assertEquals(0.0, progress.percent(ReadingPosition()), .001)
        assertEquals(10.0, progress.percent(ReadingPosition(chapter = 1)), .001)
        assertEquals(30.0, progress.percent(ReadingPosition(chapter = 1, paragraph = 1)), .001)
        assertEquals(42.5, progress.percent(ReadingPosition(chapter = 1, paragraph = 1, textOffset = 125)), .001)
        assertEquals(100.0, progress.percent(ReadingPosition(chapter = 1, paragraph = 1, textOffset = 700)), .001)
    }

    @Test fun endAnchorCompletesTheBook() {
        val progress = ReaderBookProgress(book)
        assertEquals(ReadingPosition(chapter = 1, paragraph = 1, textOffset = 700), progress.endPosition())
        assertEquals(100.0, progress.percent(progress.endPosition()), .0)
    }

    @Test fun emptyParagraphsAndChaptersDoNotConsumeProgress() {
        val progress = ReaderBookProgress(EpubBook("Test", "", listOf(BookChapter("Empty", emptyList()),
            BookChapter("Text", listOf(BookParagraph(""), BookParagraph("hello"), BookParagraph(""))),
            BookChapter("Empty", emptyList()))))
        assertEquals(0.0, progress.percent(ReadingPosition(chapter = 1, paragraph = 1)), .0)
        assertEquals(ReadingPosition(chapter = 1, paragraph = 1, textOffset = 5), progress.endPosition())
        val empty = ReaderBookProgress(EpubBook("Empty", "", emptyList()))
        assertEquals(0.0, empty.percent(ReadingPosition()), .0)
        assertEquals(ReadingPosition(), empty.endPosition())
    }

    @Test fun offsetsAreClampedAndUnknownAnchorsDoNotCrash() {
        val progress = ReaderBookProgress(book)
        assertEquals(0.0, progress.percent(ReadingPosition(textOffset = -1)), .0)
        assertEquals(10.0, progress.percent(ReadingPosition(textOffset = Int.MAX_VALUE)), .0)
        assertEquals(0.0, progress.percent(ReadingPosition(chapter = 99)), .0)
    }
}
