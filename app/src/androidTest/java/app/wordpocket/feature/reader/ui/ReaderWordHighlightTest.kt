package app.wordpocket.feature.reader.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.feature.library.model.BookParagraph
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.feature.reader.selection.ReaderWordSelection
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.wordpocket.core.ui.theme.WordPocketTheme

@RunWith(AndroidJUnit4::class)
class ReaderWordHighlightTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onlyLongPressedOccurrenceIsSelectedAndTapClearsSelectionKeepingVocabularyHighlights() {
        val source = "Reading is fun. Reading is useful."
        val selection = mutableStateOf<ReaderWordSelection?>(null)
        compose.setContent { WordPocketTheme {
            ReaderParagraph(BookParagraph(source), ReaderPreferences(), setOf("reading"),
                onSelection = { selection.value = it }, paragraphIndex = 4, selectedWord = selection.value,
                onClearSelection = { selection.value = null })
        } }
        val node = compose.onNodeWithText(source)
        val start = source.lastIndexOf("Reading")
        val position = layout(node).getBoundingBox(start + 2).center
        node.performTouchInput { click(position) }
        assertNull(selection.value)
        assertEquals(2, layout(node).layoutInput.text.spanStyles.size)
        node.performTouchInput { longClick(position) }
        val text = layout(node).layoutInput.text
        val selected = text.spanStyles.last()
        assertEquals(start until start + 7, selected.start until selected.end)
        assertEquals(.3f, selected.item.background.alpha, .01f)
        assertEquals(4, selection.value!!.paragraph)
        assertEquals("Reading is useful.", selection.value!!.translation.sentence)
        // Selection does not remove the existing vocabulary background.
        assertEquals(3, text.spanStyles.size)
        node.performTouchInput { click(position) }
        assertNull(selection.value)
        assertEquals(2, layout(node).layoutInput.text.spanStyles.size)
    }

    @Test fun pageFragmentUsesOriginalOffsetsAndLongPressKeepsTappedWord() {
        val source = "Reading is fun. Reading is useful."
        val start = source.lastIndexOf("Reading")
        val fragment = source.substring(start)
        val selection = mutableStateOf<ReaderWordSelection?>(null)
        compose.setContent { WordPocketTheme(darkTheme = true) {
            ReaderParagraph(BookParagraph(fragment), ReaderPreferences(theme = "dark"), emptySet(),
                onSelection = { selection.value = it }, contextText = source, contextOffset = start,
                paragraphIndex = 3, selectedWord = selection.value)
        } }
        val node = compose.onNodeWithText(fragment)
        val position = layout(node).getBoundingBox(2).center
        node.performTouchInput { longClick(position) }
        assertEquals(start, selection.value!!.start)
        assertEquals(start + 7, selection.value!!.end)
        assertEquals("Reading", selection.value!!.translation.word)
        assertEquals(listOf(0 until 7), layout(node).layoutInput.text.spanStyles
            .map { it.start until it.end })
        // An identical paragraph at another position must not be selected.
        compose.runOnIdle { selection.value = selection.value!!.copy(paragraph = 2, endParagraph = 2) }
        assertTrue(layout(node).layoutInput.text.spanStyles.isEmpty())
    }

    private fun layout(node: SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}
