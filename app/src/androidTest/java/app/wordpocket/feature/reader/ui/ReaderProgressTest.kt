package app.wordpocket.feature.reader.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.feature.reader.comments.ReaderComment
import app.wordpocket.feature.reader.pagination.ReaderBookProgress
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.feature.reader.model.ReaderState
import app.wordpocket.feature.reader.model.ReadingPosition
import app.wordpocket.feature.library.model.BookParagraph
import app.wordpocket.feature.library.model.BookChapter
import app.wordpocket.feature.library.model.EpubBook
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.wordpocket.core.ui.theme.WordPocketTheme

@RunWith(AndroidJUnit4::class)
class ReaderProgressTest {
    @get:Rule val compose = createComposeRule()
    private val chapter = BookChapter("Test", List(40) { BookParagraph("Paragraph $it contains enough words for reading. ".repeat(3)) })

    @Test fun progressIsAnIndicatorAndTouchCannotNavigateOrOpenPopup() {
        val initial = ReadingPosition(paragraph = 15, textOffset = 20)
        val state = mutableStateOf(ReaderState(book = EpubBook("Test", "", listOf(chapter)), busy = false, position = initial))
        compose.setContent { WordPocketTheme {
            ReaderPager(state.value, emptySet(), false, { state.value = state.value.copy(position = it) }, {}, {},
                modifier = Modifier.width(320.dp).height(500.dp))
        } }
        waitForProgress()
        val before = percent()
        compose.onNodeWithTag("reader-progress").assertHasNoClickAction().performTouchInput { click() }
        compose.onNodeWithTag("reader-progress-jump-dialog").assertDoesNotExist()
        assertEquals(initial, state.value.position)
        assertEquals(before, percent(), .0)
    }

    @Test fun exactProgressAndAnchorStayStableAcrossFontSizeViewportAndNotes() {
        val book = EpubBook("Test", "", List(3) { chapter })
        val initial = ReadingPosition(chapter = 1, paragraph = 15, textOffset = 20)
        val state = mutableStateOf(ReaderState(book = book, busy = false, position = initial,
            preferences = ReaderPreferences(pageAnimation = "none", readingMode = "horizontal")))
        val height = mutableStateOf(500)
        compose.setContent { WordPocketTheme {
            ReaderPager(state.value, emptySet(), false, { state.value = state.value.copy(position = it) }, {}, {},
                modifier = Modifier.width(320.dp).height(height.value.dp))
        } }
        waitForProgress()
        val before = percent()
        compose.runOnIdle { state.value = state.value.copy(preferences = state.value.preferences.copy(fontSize = 32)) }
        waitForProgress()
        assertEquals(before, percent(), .0)
        assertEquals(initial, state.value.position)
        compose.runOnIdle { height.value = 450 }
        waitForProgress()
        assertEquals(before, percent(), .0)
        assertEquals(initial, state.value.position)
        compose.runOnIdle { state.value = state.value.copy(comments = listOf(
            ReaderComment(1, "book", 1, 0, 0, 0, 9, "Paragraph", "Note", 0))) }
        waitForProgress()
        assertEquals(before, percent(), .0)
        assertEquals(initial, state.value.position)
        compose.onNodeWithTag("reader-page").performTouchInput { swipeLeft() }
        assertTrue(percent() > before)
        compose.onNodeWithTag("reader-page-number").assertDoesNotExist()
    }

    @Test fun swipesCrossChaptersAndLastPageCompletesBookWithoutClickNavigation() {
        val book = EpubBook("Test", "", List(3) { chapter })
        val state = mutableStateOf(ReaderState(book = book, busy = false,
            position = ReadingPosition(paragraph = chapter.paragraphs.lastIndex, textOffset = chapter.paragraphs.last().text.lastIndex),
            preferences = ReaderPreferences(pageAnimation = "none", readingMode = "horizontal")))
        compose.setContent { WordPocketTheme {
            ReaderPager(state.value, emptySet(), false, { state.value = state.value.copy(position = it) },
                onAdjacentChapter = { delta ->
                    val next = state.value.position.chapter + delta
                    state.value = state.value.copy(position = if (delta > 0) ReadingPosition(chapter = next)
                        else ReadingPosition(chapter = next, paragraph = chapter.paragraphs.lastIndex,
                            textOffset = chapter.paragraphs.last().text.lastIndex))
                }, onSelection = {}, modifier = Modifier.width(320.dp).height(500.dp))
        } }
        waitForProgress()
        compose.onNodeWithTag("reader-page").performTouchInput { swipeLeft() }
        waitForProgress()
        assertEquals(1, state.value.position.chapter)
        assertEquals(100.0 / 3, percent(), .1)
        compose.onNodeWithTag("reader-page").performTouchInput { swipeRight() }
        waitForProgress()
        assertEquals(0, state.value.position.chapter)
        compose.runOnIdle { state.value = state.value.copy(position = ReaderBookProgress(book).endPosition()) }
        waitForProgress()
        compose.onNodeWithTag("reader-page").performTouchInput { swipeRight() }
        compose.onNodeWithTag("reader-page").performTouchInput { swipeLeft() }
        assertEquals(100.0, percent(), .1)
        assertEquals(ReaderBookProgress(book).endPosition(), state.value.position)
    }

    private fun waitForProgress() = compose.waitUntil(10_000) {
        compose.onAllNodesWithTag("reader-progress").fetchSemanticsNodes().isNotEmpty()
    }

    private fun percent() = compose.onNodeWithTag("reader-progress").fetchSemanticsNode()
        .config[SemanticsProperties.Text].single().text.removeSuffix("%").replace(',', '.').toDouble()
}
