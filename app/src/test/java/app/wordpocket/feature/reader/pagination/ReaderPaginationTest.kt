package app.wordpocket.feature.reader.pagination

import org.junit.Assert.*
import org.junit.Test
import app.wordpocket.feature.reader.model.ReadingPosition

class ReaderPaginationTest {
    @Test fun longParagraphSplitsAtMeasuredLinesWithoutLosingText() {
        val pages = paginate(listOf(ParagraphLayout(0, (0..9).map { ParagraphLine(it * 10, (it + 1) * 10, 20f) })), 60f, 10f)
        assertEquals(listOf(PageFragment(0, 0, 30), PageFragment(0, 30, 60), PageFragment(0, 60, 90), PageFragment(0, 90, 100)),
            pages.flatMap { it.fragments })
    }
    @Test fun paragraphGapCountsAgainstPageHeight() {
        val layouts = (0..2).map { ParagraphLayout(it, listOf(ParagraphLine(0, 10, 20f))) }
        assertEquals(listOf(2, 1), paginate(layouts, 50f, 10f).map { it.fragments.size })
    }
    @Test fun oversizedLineStillMakesProgress() {
        val pages = paginate(listOf(ParagraphLayout(0, listOf(ParagraphLine(0, 10, 100f), ParagraphLine(10, 20, 100f)))), 10f, 0f)
        assertEquals(2, pages.size)
    }
    @Test fun anchorRestoresAfterFontOrScreenSizeChange() {
        val lines = (0..9).map { ParagraphLine(it * 10, (it + 1) * 10, 20f) }
        val pages = paginate(listOf(ParagraphLayout(0, lines)), 40f, 0f)
        assertEquals(2, pageForPosition(pages, ReadingPosition(textOffset = 50)))
        assertEquals(0, pageForPosition(pages, ReadingPosition()))
        assertEquals(4, pageForPosition(pages, ReadingPosition(paragraph = 99)))
    }
}
