package app.wordpocket.feature.reader.ui

import androidx.compose.runtime.*
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import app.wordpocket.feature.reader.comments.ReaderComment
import app.wordpocket.feature.reader.pagination.ReaderPage
import app.wordpocket.feature.reader.pagination.ParagraphLine
import app.wordpocket.feature.reader.pagination.ParagraphLayout
import app.wordpocket.feature.reader.pagination.paginate
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.feature.library.model.BookChapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/** Measure only the open chapter; book progress does not require paginating other chapters. */
@Composable
internal fun rememberReaderChapterPages(chapter: BookChapter, comments: List<ReaderComment>,
    preferences: ReaderPreferences, measurer: TextMeasurer, width: Int, height: Float, gap: Float): List<ReaderPage> {
    // Editing note text does not change line wrapping; only unique marker endpoints matter.
    val noteAnchors = remember(comments) {
        comments.map { it.endParagraph to it.end }.distinct()
            .sortedWith(compareBy<Pair<Int, Int>>({ it.first }, { it.second }))
    }
    var pages by remember(chapter, width, height, gap, preferences.fontSize, preferences.lineSpacing, measurer, noteAnchors) {
        mutableStateOf<List<ReaderPage>>(emptyList())
    }
    LaunchedEffect(chapter, width, height, gap, preferences.fontSize, preferences.lineSpacing, measurer, noteAnchors) {
        pages = withContext(Dispatchers.Default) {
            val paragraphComments = comments.groupBy { it.endParagraph }
            val layouts = chapter.paragraphs.mapIndexed { index, paragraph ->
                ensureActive()
                val rendered = readerParagraphText(paragraph.text, index, paragraphComments[index].orEmpty())
                val result = measurer.measure(rendered.text, readerTextStyle(preferences, paragraph.heading),
                    placeholders = rendered.placeholders, constraints = Constraints(maxWidth = width), skipCache = true)
                ParagraphLayout(index, (0 until result.lineCount).map { line ->
                    val start = result.getLineStart(line)
                    val end = result.getLineEnd(line)
                    ParagraphLine(rendered.sourceBoundary(start), rendered.sourceBoundary(end),
                        // Compose rounds each rendered Text fragment up to whole pixels.
                        ceil(result.getLineBottom(line) - result.getLineTop(line)), start, end)
                })
            }
            paginate(layouts, height, gap)
        }
    }
    return pages
}
