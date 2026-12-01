package app.wordpocket.feature.reader.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.feature.reader.pagination.ParagraphLine
import app.wordpocket.feature.reader.pagination.ParagraphLayout
import app.wordpocket.feature.reader.pagination.paginate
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
class ReaderSpacingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun compactSpacingFitsMoreTextWithoutChangingSideMargins() = checkSpacing(1f)
    @Test fun largeFontStillFitsMeasuredParagraphsWithoutClippingOrSkipping() = checkSpacing(1.6f)

    private fun checkSpacing(fontScale: Float) {
        val chapter = BookChapter("Test", List(30) { BookParagraph("Paragraph $it for reading.") })
        val positions = mutableListOf<ReadingPosition>()
        var pixelsPerDp = 1f
        var expectedFooter = 24f
        compose.setContent {
            val density = LocalDensity.current
            pixelsPerDp = density.density
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                WordPocketTheme {
                    expectedFooter = with(LocalDensity.current) { (MaterialTheme.typography.bodySmall.lineHeight.toDp() + 4.dp).value }
                        .coerceAtLeast(24f)
                    ReaderPager(ReaderState(book = EpubBook("Test", "", listOf(chapter)), busy = false,
                        preferences = ReaderPreferences(fontSize = 14, readingMode = "horizontal", pageAnimation = "none")),
                        emptySet(), false, { positions.add(it) }, {}, {},
                        modifier = Modifier.width(320.dp).height(400.dp).testTag("spacing-pager"))
                }
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(chapter.paragraphs[0].text).fetchSemanticsNodes().isNotEmpty() }
        val page = compose.onNodeWithTag("reader-page")
        val pageBounds = page.getUnclippedBoundsInRoot()
        val pagerBounds = compose.onNodeWithTag("spacing-pager").getUnclippedBoundsInRoot()
        val first = compose.onNodeWithText(chapter.paragraphs[0].text)
        val second = compose.onNodeWithText(chapter.paragraphs[1].text)
        val firstBounds = first.getUnclippedBoundsInRoot()
        assertEquals(8f, (firstBounds.top - pageBounds.top).value, .1f)
        assertEquals(22f, (firstBounds.left - pageBounds.left).value, .1f)
        assertEquals(22f, (pageBounds.right - firstBounds.right).value, .1f)
        assertEquals(10f, (second.getUnclippedBoundsInRoot().top - firstBounds.bottom).value, .1f)
        assertEquals(expectedFooter, (pagerBounds.bottom - pageBounds.bottom).value, .5f)
        val numberResults = mutableListOf<TextLayoutResult>()
        val number = compose.onNodeWithTag("reader-progress")
        number.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(numberResults) }
        val numberLayout = numberResults.single()
        // Compose's String Text semantics recreates MultiParagraph at the parent's max width,
        // but keeps the original content-sized result. didOverflowWidth is a false positive here.
        assertFalse("Page number must fit vertically", numberLayout.didOverflowHeight)
        assertEquals("Page number must stay on one line", 1, numberLayout.lineCount)
        assertTrue("Page number must fit horizontally", numberLayout.getLineLeft(0) >= -.5f &&
            numberLayout.getLineRight(0) <= numberLayout.size.width + .5f)

        val results = mutableListOf<TextLayoutResult>()
        first.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val lineHeight = results.single().getLineBottom(0) - results.single().getLineTop(0)
        val layouts = chapter.paragraphs.indices.map { ParagraphLayout(it, listOf(ParagraphLine(0, chapter.paragraphs[it].text.length, lineHeight))) }
        val expected = paginate(layouts, (400f - expectedFooter - 16f) * pixelsPerDp, 10f * pixelsPerDp).first().fragments.size
        val oldCount = paginate(layouts, (400f - 32f - 44f) * pixelsPerDp, 18f * pixelsPerDp).first().fragments.size
        val displayed = compose.onAllNodes(hasText("Paragraph", substring = true)).fetchSemanticsNodes().size
        assertEquals("Pagination must use the same compact spacing as rendering", expected, displayed)
        assertTrue("Compact spacing must fit more paragraphs", displayed > oldCount)
        chapter.paragraphs.take(displayed).forEach { paragraph ->
            val bounds = compose.onNodeWithText(paragraph.text).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("Last line must fit above the bottom padding", bounds.bottom.value <= pageBounds.bottom.value - 8f + .5f)
        }
        page.performTouchInput { swipeLeft() }
        compose.onNodeWithText(chapter.paragraphs[displayed].text).assertIsDisplayed()
        compose.runOnIdle { assertEquals(displayed, positions.last().paragraph) }
        page.performTouchInput { swipeRight() }
        compose.onNodeWithText(chapter.paragraphs[0].text).assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, positions.last().paragraph) }
    }
}
