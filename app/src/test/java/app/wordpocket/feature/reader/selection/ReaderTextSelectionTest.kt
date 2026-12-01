package app.wordpocket.feature.reader.selection

import org.junit.Assert.*
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
import app.wordpocket.feature.reader.comments.rangeIn
import app.wordpocket.feature.library.model.BookParagraph
import app.wordpocket.feature.library.model.BookChapter

class ReaderTextSelectionTest {
    private val chapter = BookChapter("Test", listOf(BookParagraph("She made a decision. Another sentence."), BookParagraph("Then she left.")))

    @Test fun selectionUsesSourceRangeAndRealSentence() {
        val selected = textSelection(chapter, TextAnchor(0, 4), TextAnchor(0, 19))!!
        assertEquals("made a decision", selected.translation.word)
        assertEquals("She made a decision.", selected.translation.sentence)
        assertEquals(4 until 19, selected.rangeIn(0, 0, 38))
        assertEquals(0 until 9, selected.rangeIn(0, 10, 9))
        assertNull(selected.rangeIn(1, 0, 14))
    }

    @Test fun rangeCanExpandAcrossParagraphsAndShrinkAgain() {
        val selected = textSelection(chapter, TextAnchor(0, 21), TextAnchor(1, 8))!!
        assertEquals("Another sentence.\n\nThen she", selected.translation.word)
        assertEquals(1, selected.endParagraph)
        assertEquals(21 until 38, selected.rangeIn(0, 0, 38))
        assertEquals(0 until 8, selected.rangeIn(1, 0, 14))
        val narrowed = textSelection(chapter, TextAnchor(1, 5), TextAnchor(1, 8))!!
        assertEquals("she", narrowed.translation.word)
        assertEquals("Then she left.", narrowed.translation.sentence)
        assertNull(narrowed.rangeIn(0, 0, 38))
    }

    @Test fun crossedEmptyAndInvalidAnchorsAreRejected() {
        assertNull(textSelection(chapter, TextAnchor(1, 8), TextAnchor(0, 4)))
        assertNull(textSelection(chapter, TextAnchor(0, 4), TextAnchor(0, 4)))
        assertNull(textSelection(chapter, TextAnchor(0, -1), TextAnchor(0, 4)))
        assertNull(textSelection(chapter, TextAnchor(0, 0), TextAnchor(2, 4)))
        assertNull(textSelection(chapter, TextAnchor(0, 3), TextAnchor(0, 4)))
    }

    @Test fun websiteQueriesAreEncodedAndCannotChangeTheHostOrParameters() {
        val query = "make up one's mind &q=other# / привет"
        ReaderWebsite.entries.forEach { website ->
            val uri = URI(readerWebsiteUrl(website, query))
            assertEquals("https", uri.scheme)
            assertEquals(if (website == ReaderWebsite.CAMBRIDGE) "dictionary.cambridge.org" else "skell.sketchengine.eu", uri.host)
            val params = if (website == ReaderWebsite.CAMBRIDGE) uri.rawQuery else uri.rawFragment.substringAfter('?')
            val values = params.split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
            assertEquals(query, values[if (website == ReaderWebsite.CAMBRIDGE) "q" else "query"])
            assertEquals(if (website == ReaderWebsite.CAMBRIDGE) 1 else 3, values.size)
        }
    }

    @Test fun skellKeepsEntireSelectionIncludingParagraphBreaksRepeatedWordsAndLongText() {
        val selectedText = "made a decision.\n\nThen she made another decision & left. " + "word ".repeat(850)
        val uri = URI(readerWebsiteUrl(ReaderWebsite.COLLOCATIONS, selectedText))
        val values = uri.rawFragment.substringAfter('?').split('&').associate {
            it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
        assertEquals(selectedText, values["query"])
        assertEquals("wordsketch", values["f"])
        assertEquals("en", values["lang"])
    }
}
