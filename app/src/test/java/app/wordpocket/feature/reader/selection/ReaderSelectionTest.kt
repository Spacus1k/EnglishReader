package app.wordpocket.feature.reader.selection

import org.junit.Assert.*
import org.junit.Test

class ReaderSelectionTest {
    @Test fun extractsWordWithItsRealSentence() {
        val text = "Hello world. I am reading a book. It is interesting."
        assertEquals(ReaderSelection("reading", "I am reading a book."), selectionAt(text, text.indexOf("reading") + 3))
    }
    @Test fun keepsContractionsAndHyphenatedWords() {
        assertEquals("don't", selectionAt("I don't know.", 4)?.word)
        assertEquals("well-known", selectionAt("A well-known book.", 8)?.word)
    }
    @Test fun punctuationWhitespaceAndNonEnglishTapsDoNotTranslate() {
        assertNull(selectionAt("Hello, world!", 5))
        assertNull(selectionAt("Hello world", 5))
        assertNull(selectionAt("привет", 2))
        assertNull(selectionAt("Hello", -1))
        assertNull(selectionAt("Hello", 5))
    }
    @Test fun oneWordAndLastWordAreHandled() {
        assertEquals(ReaderSelection("hello", "hello"), selectionAt("hello", 4))
        assertEquals("world", selectionAt("Hello world", 10)?.word)
    }
    @Test fun longContextIsBoundedAroundTheWord() {
        val text = "a ".repeat(1000) + "target " + "b ".repeat(1000)
        val picked = selectionAt(text, 2003)!!
        assertEquals("target", picked.word)
        assertTrue(picked.sentence.length <= 1500)
        assertTrue(picked.sentence.contains("target"))
    }
}
