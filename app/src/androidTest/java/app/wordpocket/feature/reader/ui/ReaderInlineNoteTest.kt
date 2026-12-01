package app.wordpocket.feature.reader.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.feature.library.model.BookChapter
import app.wordpocket.feature.library.model.BookParagraph
import app.wordpocket.feature.reader.comments.ReaderComment
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.feature.reader.selection.ReaderWordSelection
import app.wordpocket.feature.reader.selection.TextAnchor
import app.wordpocket.feature.reader.selection.textSelection
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.wordpocket.core.ui.theme.WordPocketTheme

@RunWith(AndroidJUnit4::class)
class ReaderInlineNoteTest {
    @get:Rule val compose = createComposeRule()

    @Test fun noteScalesWithTextUsesMeasuredPlaceholderAndNeverEntersSelection() {
        val source = "Reading is fun. Then she left."
        val comment = ReaderComment(1, "book", 0, 0, 0, 0, 7, "Reading", "A note", 0)
        val rendered = readerParagraphText(source, 0, listOf(comment))
        val preferences = ReaderPreferences(fontSize = 22)
        val selection = mutableStateOf<ReaderWordSelection?>(null)
        val fontScale = mutableStateOf(1f)
        val opened = mutableListOf<Long>()
        var expectedHeight = 0f
        var measured: TextLayoutResult? = null
        compose.setContent {
            val deviceDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(deviceDensity.density, fontScale.value)) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                expectedHeight = with(density) { readerTextStyle(preferences, false).fontSize.toPx() }
                WordPocketTheme {
                    ReaderParagraph(BookParagraph(source), preferences, emptySet(),
                        onSelection = { selection.value = it }, selectedWord = selection.value,
                        onClearSelection = { selection.value = null }, comments = listOf(comment), renderedText = rendered,
                        onOpenComments = { comments -> opened.addAll(comments.map { it.id }) },
                        onGeometry = { layout, _ ->
                            measured = measurer.measure(rendered.text, readerTextStyle(preferences, false),
                                placeholders = rendered.placeholders, constraints = Constraints(maxWidth = layout.size.width))
                        })
                }
            }
        }
        val paragraph = compose.onNodeWithText(rendered.text.text)
        var result = layout(paragraph)
        var placeholder = result.placeholderRects.single()!!
        val initialHeight = placeholder.height
        assertEquals(expectedHeight, placeholder.height, 1f)
        assertEquals(1.1f, placeholder.width / placeholder.height, .05f)
        assertEquals(measured!!.placeholderRects, result.placeholderRects)
        assertEquals(measured!!.lineCount, result.lineCount)

        // Ordinary text taps do not select; tapping only the placeholder opens the note.
        paragraph.performTouchInput { click(result.getBoundingBox(rendered.displayCharacter(18)!!).center) }
        assertNull(selection.value)
        assertTrue(opened.isEmpty())
        paragraph.performTouchInput { click(placeholder.center) }
        assertEquals(listOf(1L), opened)
        compose.onNodeWithTag("reader-note-marker-1", useUnmergedTree = true).performClick()
        assertEquals(listOf(1L, 1L), opened)

        paragraph.performTouchInput { longClick(result.getBoundingBox(rendered.displayCharacter(19)!!).center) }
        assertEquals("Then", selection.value!!.translation.word)
        assertEquals(16, selection.value!!.start)
        assertEquals(20, selection.value!!.end)
        // Crossing the icon uses original text and keeps the same layout while controls are hidden.
        compose.runOnIdle {
            selection.value = textSelection(BookChapter("Test", listOf(BookParagraph(source))), TextAnchor(0, 0), TextAnchor(0, source.length))
        }
        assertEquals(source, selection.value!!.translation.word)
        assertEquals(placeholder, layout(paragraph).placeholderRects.single())
        compose.runOnIdle { selection.value = null; fontScale.value = 1.6f }
        result = layout(paragraph)
        placeholder = result.placeholderRects.single()!!
        assertEquals(expectedHeight, placeholder.height, 1f)
        assertTrue(placeholder.height > initialHeight * 1.5f)
        assertEquals(measured!!.placeholderRects, result.placeholderRects)
        assertEquals(measured!!.lineCount, result.lineCount)
        val glyph = compose.onNodeWithTag("reader-note-icon-1", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals(glyph.height, glyph.width, 1f)
        assertEquals(placeholder.height, glyph.height, 1f)
    }

    private fun layout(node: SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}
