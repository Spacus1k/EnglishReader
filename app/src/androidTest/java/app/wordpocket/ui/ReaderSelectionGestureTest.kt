package app.wordpocket.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.reader.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderSelectionGestureTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tapShowsActionsAndBothHandlesExpandAndShrinkWithoutPageTurn() {
        val first = "She made a decision."
        val second = "Then she left."
        val chapter = BookChapter("Test", listOf(BookParagraph(first), BookParagraph(second)) +
            List(20) { BookParagraph("Extra paragraph for another page. ".repeat(4)) })
        val selection = mutableStateOf<ReaderWordSelection?>(null)
        val actions = mutableListOf<ReaderSelectionAction>()
        compose.setContent { WordPocketTheme {
            ReaderPager(ReaderState(book = EpubBook("Test", "", listOf(chapter)), busy = false,
                preferences = ReaderPreferences(pageAnimation = "none")), emptySet(), false,
                onPosition = {}, onAdjacentChapter = { fail("A handle must not turn the page") },
                onSelection = { selection.value = it }, selectedWord = selection.value,
                onClearSelection = { selection.value = null }, onSelectionAction = { actions.add(it) })
        } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(first).fetchSemanticsNodes().isNotEmpty() }
        val paragraph = compose.onNodeWithText(first)
        paragraph.performTouchInput { click(layout(paragraph).getBoundingBox(6).center) }
        compose.onNodeWithTag("reader-selection-actions").assertIsDisplayed()
        assertEquals("made", selection.value!!.translation.word)
        assertTrue(actions.isEmpty())
        assertIconToolbar()
        compose.onNodeWithTag("selection-cambridge").performTouchInput { longClick() }
        compose.onNodeWithText("Открыть Cambridge").assertIsDisplayed()
        assertTrue("Holding an icon must only show its tooltip", actions.isEmpty())
        assertEquals("made", selection.value!!.translation.word)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Открыть Cambridge").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("selection-cambridge").performClick()
        compose.onNodeWithTag("selection-collocations").performClick()
        compose.onNodeWithTag("selection-comment").performClick()
        compose.onNodeWithTag("selection-translate").performClick()
        assertEquals(listOf(ReaderSelectionAction.CAMBRIDGE, ReaderSelectionAction.COLLOCATIONS,
            ReaderSelectionAction.COMMENT, ReaderSelectionAction.TRANSLATE), actions)

        dragHandle(false, paragraph, 16)
        assertEquals("made a decision", selection.value!!.translation.word)
        dragHandle(false, compose.onNodeWithText(second), 6)
        assertEquals("made a decision.\n\nThen she", selection.value!!.translation.word)
        dragHandle(false, paragraph, 6)
        assertEquals("made", selection.value!!.translation.word)
        dragHandle(true, paragraph, 1)
        assertEquals("She made", selection.value!!.translation.word)
        dragHandle(true, paragraph, 6)
        assertEquals("made", selection.value!!.translation.word)
        val initialPage = compose.onNodeWithTag("reader-page-number").fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
        assertTrue(initialPage.startsWith("1/"))
        compose.onNodeWithTag("reader-page").performTouchInput { swipeUp(startY = height * .95f, endY = height * .7f) }
        compose.onNodeWithTag("reader-page-number").assertTextEquals(initialPage)
        compose.onNodeWithTag("selection-clear").performClick()
        compose.onNodeWithTag("selection-start-handle").assertDoesNotExist()
        compose.onNodeWithTag("reader-selection-actions").assertDoesNotExist()
        assertNull(selection.value)
    }

    @Test fun wrappedTextLargeFontAndLastLineKeepBothHandlesAndMenuWithinPage() {
        val text = "Reading is fun. ".repeat(35)
        val chapter = BookChapter("Test", listOf(BookParagraph(text)))
        val selection = mutableStateOf<ReaderWordSelection?>(null)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                WordPocketTheme(darkTheme = true) {
                    ReaderPager(ReaderState(book = EpubBook("Test", "", listOf(chapter)), busy = false,
                        preferences = ReaderPreferences(pageAnimation = "none")), emptySet(), false,
                        onPosition = {}, onAdjacentChapter = {}, onSelection = { selection.value = it }, selectedWord = selection.value,
                        onClearSelection = { selection.value = null })
                }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Reading", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        val paragraph = compose.onNode(hasText("Reading", substring = true))
        val result = layout(paragraph)
        val last = ENGLISH_WORD.findAll(result.layoutInput.text.text).last()
        paragraph.performTouchInput { click(result.getBoundingBox(last.range.first + 1).center) }
        assertEquals(last.value, selection.value!!.translation.word)
        assertIconToolbar()
        val page = compose.onNodeWithTag("reader-page").fetchSemanticsNode().boundsInRoot
        listOf("selection-start-handle", "selection-end-handle", "reader-selection-actions").forEach { tag ->
            val node = compose.onNodeWithTag(tag)
            node.assertIsDisplayed()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue("$tag is outside the page", bounds.top >= page.top && bounds.bottom <= page.bottom &&
                bounds.left >= page.left && bounds.right <= page.right)
        }
        compose.onNodeWithTag("selection-clear").performScrollTo().performClick()
        paragraph.performTouchInput { click(result.getBoundingBox(2).center) }
        val target = ENGLISH_WORD.findAll(result.layoutInput.text.text).first { it.range.first > result.getLineEnd(0) && it.value == "fun" }
        dragHandle(false, paragraph, target.range.first + 1)
        assertEquals(text.substring(0, target.range.last + 1), selection.value!!.translation.word)
        compose.onNodeWithTag("selection-translate").performScrollTo().assertIsDisplayed()
    }

    private fun assertIconToolbar() {
        compose.onNodeWithTag("reader-selection-actions").assertHeightIsEqualTo(56.dp).assertWidthIsEqualTo(256.dp)
        val toolbar = compose.onNodeWithTag("reader-selection-actions").fetchSemanticsNode().boundsInRoot
        listOf("selection-translate" to "Перевести", "selection-cambridge" to "Открыть Cambridge",
            "selection-collocations" to "Сочетаемость в SKELL", "selection-comment" to "Комментарий",
            "selection-clear" to "Снять выделение").forEach { (tag, description) ->
            val node = compose.onNodeWithTag(tag)
            node.assertIsDisplayed().assertHasClickAction().assertContentDescriptionEquals(description)
                .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue("$tag is outside the toolbar", bounds.top >= toolbar.top && bounds.bottom <= toolbar.bottom &&
                bounds.left >= toolbar.left && bounds.right <= toolbar.right)
            compose.onNodeWithText(description).assertDoesNotExist()
        }
    }

    private fun dragHandle(start: Boolean, paragraph: SemanticsNodeInteraction, char: Int) {
        val tag = if (start) "selection-start-handle" else "selection-end-handle"
        val handle = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val page = compose.onNodeWithTag("reader-page")
        val pageBounds = page.fetchSemanticsNode().boundsInRoot
        val targetBox = layout(paragraph).getBoundingBox(char)
        val target = paragraph.fetchSemanticsNode().boundsInRoot.topLeft + targetBox.center
        // Handles track the character's edge/line centre, not the finger below the text.
        val from = handle.center
        val delta = target - Offset(from.x, handle.top - targetBox.height / 2)
        page.performTouchInput {
            down(from - pageBounds.topLeft)
            (1..12).forEach { step -> moveTo(from - pageBounds.topLeft + delta * (step / 12f), delayMillis = 24) }
            up()
        }
        compose.waitForIdle()
    }

    private fun layout(node: SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }
}
