package app.wordpocket.feature.reader.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.feature.reader.model.ReaderState
import app.wordpocket.feature.library.model.BookParagraph
import app.wordpocket.feature.library.model.BookChapter
import app.wordpocket.feature.library.model.EpubBook
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.wordpocket.core.ui.theme.WordPocketTheme

@RunWith(AndroidJUnit4::class)
class ReaderPageEdgeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun horizontalTurnMovesFullHeightEdgeAndIgnoresFingerHeight() = checkEdge(vertical = false)
    @Test fun verticalTurnMovesFullWidthEdgeAndIgnoresFingerWidth() = checkEdge(vertical = true)

    private fun checkEdge(vertical: Boolean) {
        val chapter = BookChapter("Test", List(45) { BookParagraph("Paragraph $it contains enough words for reading. ".repeat(3)) })
        compose.setContent { WordPocketTheme {
            ReaderPager(ReaderState(book = EpubBook("Test", "", listOf(chapter)), busy = false,
                preferences = ReaderPreferences(readingMode = if (vertical) "vertical" else "horizontal", pageAnimation = "curl")),
                emptySet(), false, {}, {}, {}, modifier = Modifier.fillMaxSize())
        } }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-progress").fetchSemanticsNodes().isNotEmpty() }
        val first = number()
        val page = compose.onNodeWithTag("reader-page")
        page.performTouchInput {
            down(Offset(width * .85f, height * .85f))
            moveTo(if (vertical) Offset(width * .83f, height * .55f) else Offset(width * .55f, height * .83f))
        }
        compose.onNodeWithTag("reader-fold").assertDoesNotExist()
        compose.onNodeWithTag("reader-edge-turn").assertIsDisplayed()
        val bounds = page.getUnclippedBoundsInRoot()
        val edge = compose.onNodeWithTag("reader-page-edge").getUnclippedBoundsInRoot()
        if (vertical) {
            assertEquals(bounds.left, edge.left)
            assertEquals(bounds.right, edge.right)
        } else {
            assertEquals(bounds.top, edge.top)
            assertEquals(bounds.bottom, edge.bottom)
        }
        // Move only along the edge: it must stay straight and at the same page-turn progress.
        page.performTouchInput {
            moveTo(if (vertical) Offset(width * .2f, height * .55f) else Offset(width * .55f, height * .2f))
        }
        assertEquals(edge, compose.onNodeWithTag("reader-page-edge").getUnclippedBoundsInRoot())
        page.performTouchInput { up() }
        compose.waitUntil(5_000) { number() != first }
        compose.onNodeWithTag("reader-edge-turn").assertDoesNotExist()
        val second = number()
        page.performTouchInput {
            down(Offset(width * .8f, height * .8f))
            moveTo(if (vertical) Offset(width * .8f, height * .74f) else Offset(width * .74f, height * .8f))
            up()
        }
        compose.onNodeWithTag("reader-progress").assertTextEquals(second)
        page.performTouchInput { if (vertical) swipeDown() else swipeRight() }
        compose.waitUntil(5_000) { number() == first }
        compose.onNodeWithTag("reader-edge-turn").assertDoesNotExist()
    }

    private fun number() = compose.onNodeWithTag("reader-progress").fetchSemanticsNode()
        .config[SemanticsProperties.Text].single().text
}
