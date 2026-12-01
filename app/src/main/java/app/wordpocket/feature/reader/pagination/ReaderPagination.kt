package app.wordpocket.feature.reader.pagination

import app.wordpocket.feature.reader.model.ReadingPosition

// Display offsets include render-only inline notes; source offsets remain the saved book anchors.
data class PageFragment(val paragraph: Int, val start: Int, val end: Int,
    val displayStart: Int = start, val displayEnd: Int = end)
data class ReaderPage(val fragments: List<PageFragment>) {
    val anchor get() = fragments.first().let { ReadingPosition(paragraph = it.paragraph, textOffset = it.start) }
}
data class ParagraphLine(val start: Int, val end: Int, val height: Float,
    val displayStart: Int = start, val displayEnd: Int = end)
data class ParagraphLayout(val paragraph: Int, val lines: List<ParagraphLine>)

/** Pagination uses measured lines, never guesses a fixed number of characters per screen. */
fun paginate(layouts: List<ParagraphLayout>, availableHeight: Float, paragraphGap: Float): List<ReaderPage> {
    require(availableHeight > 0 && paragraphGap >= 0)
    val pages = mutableListOf<ReaderPage>()
    val fragments = mutableListOf<PageFragment>()
    var used = 0f
    fun flush() {
        if (fragments.isNotEmpty()) pages.add(ReaderPage(fragments.toList()))
        fragments.clear()
        used = 0f
    }
    for (layout in layouts) {
        var line = 0
        while (line < layout.lines.size) {
            val gap = if (fragments.isEmpty()) 0f else paragraphGap
            if (used + gap + layout.lines[line].height > availableHeight && fragments.isNotEmpty()) flush()
            if (fragments.isNotEmpty()) used += paragraphGap
            val first = line
            do {
                used += layout.lines[line].height
                line++
            } while (line < layout.lines.size && used + layout.lines[line].height <= availableHeight)
            fragments.add(PageFragment(layout.paragraph, layout.lines[first].start, layout.lines[line - 1].end,
                layout.lines[first].displayStart, layout.lines[line - 1].displayEnd))
            if (line < layout.lines.size) flush()
        }
    }
    flush()
    return pages
}

fun pageForPosition(pages: List<ReaderPage>, position: ReadingPosition): Int = pages.indexOfLast { page ->
    val anchor = page.anchor
    anchor.paragraph < position.paragraph || anchor.paragraph == position.paragraph && anchor.textOffset <= position.textOffset
}.coerceAtLeast(0)
