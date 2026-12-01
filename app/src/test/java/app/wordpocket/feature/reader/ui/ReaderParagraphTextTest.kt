package app.wordpocket.feature.reader.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import app.wordpocket.feature.reader.comments.ReaderComment
import org.junit.Assert.*
import org.junit.Test

class ReaderParagraphTextTest {
    private fun comment(id: Long, end: Int, paragraph: Int = 0) =
        ReaderComment(id, "book", 0, 0, 0, paragraph, end, "excerpt", "note", 0)

    @Test fun insertedNotesNeverChangeSourceCharactersOrBoundaries() {
        val source = "Reading is fun. Then she left."
        val rendered = readerParagraphText(source, 0, listOf(comment(1, 7), comment(2, 15)))
        assertEquals(source.length + 4, rendered.text.length)
        source.indices.forEach { offset ->
            val display = rendered.displayCharacter(offset)!!
            assertEquals(source[offset], rendered.text.text[display])
            assertEquals(offset, rendered.sourceCharacter(display)!!)
            assertEquals(offset, rendered.sourceBoundary(display))
        }
        rendered.notes.forEach { note ->
            assertNull(rendered.sourceCharacter(note.displayOffset))
            assertNull(rendered.sourceCharacter(note.displayOffset - 1))
            assertEquals(note.comments.single().end, rendered.sourceBoundary(note.displayOffset))
            assertEquals(note.comments.single().end, rendered.sourceBoundary(note.displayOffset + 1))
        }
        assertEquals(source.length, rendered.sourceEnd)
    }

    @Test fun backgroundsExcludeInlineControlsAndContinueBeyondThem() {
        val source = "Reading is fun."
        val rendered = readerParagraphText(source, 0, listOf(comment(1, 7)))
        val text = buildAnnotatedString {
            append(rendered.text)
            rendered.addSourceStyle(this, SpanStyle(background = Color.Yellow), 0, source.length)
        }
        assertEquals(listOf(0 until 7, 9 until rendered.text.length), text.spanStyles.map { it.start until it.end })
    }

    @Test fun pageSlicesKeepExactMappingsAndOnlyTheirOwnNote() {
        val source = "Reading is fun.\nThen she left."
        val rendered = readerParagraphText(source, 0, listOf(comment(1, 7), comment(2, source.length)))
        val split = rendered.displayCharacter(source.indexOf("Then"))!!
        val first = rendered.slice(0, split)
        val second = rendered.slice(split, rendered.text.length)
        assertEquals("Reading is fun.", source.substring(first.sourceStart, first.sourceEnd))
        assertEquals(source.indexOf("Then"), second.sourceStart)
        assertEquals(1L, first.notes.single().comments.single().id)
        assertEquals(2L, second.notes.single().comments.single().id)
        assertEquals(second.sourceStart, second.sourceCharacter(0)!!)
        assertNull(second.sourceCharacter(second.notes.single().displayOffset))
    }

    @Test fun sharedEndpointGetsOneIconAndMultiParagraphNoteOnlyAppearsAtEnd() {
        val comments = listOf(comment(2, 5, paragraph = 1), comment(1, 5, paragraph = 1))
        assertTrue(readerParagraphText("First paragraph", 0, comments).notes.isEmpty())
        val rendered = readerParagraphText("Final paragraph", 1, comments)
        assertEquals(listOf(1L, 2L), rendered.notes.single().comments.map { it.id })
        assertEquals(1, rendered.placeholders.size)
    }

    @Test fun unannotatedTextHasIdentityMappingAndInvalidEndpointsAreIgnored() {
        val source = "Reading"
        val rendered = readerParagraphText(source, 0, listOf(comment(1, -1), comment(2, 100)), sourceStart = 10)
        assertEquals(source, rendered.text.text)
        assertTrue(rendered.notes.isEmpty())
        assertEquals(10, rendered.sourceStart)
        assertEquals(17, rendered.sourceEnd)
        assertEquals(0, rendered.displayCharacter(10)!!)
    }
}
