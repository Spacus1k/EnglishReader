package app.wordpocket.feature.reader.ui

import android.view.KeyEvent
import androidx.compose.ui.res.stringResource
import app.wordpocket.R
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.wordpocket.MainActivity
import app.wordpocket.feature.reader.comments.ReaderComment
import app.wordpocket.feature.reader.pagination.ReaderPage
import app.wordpocket.feature.reader.pagination.pageForPosition
import app.wordpocket.feature.reader.pagination.FoldPoint
import app.wordpocket.feature.reader.pagination.pageEdgeFold
import app.wordpocket.feature.reader.pagination.volumePageDirection
import app.wordpocket.feature.reader.pagination.ReaderBookProgress
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.feature.reader.model.ReaderState
import app.wordpocket.feature.reader.model.ReadingPosition
import app.wordpocket.feature.reader.selection.ReaderWordSelection
import app.wordpocket.feature.library.model.BookChapter
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// Pagination and rendering must share the same spacing, otherwise text can be clipped or skipped.
private val PageHorizontalPadding = 22.dp
private val PageVerticalPadding = 8.dp
private val PageParagraphGap = 10.dp
private val PageFooterHeight = 24.dp

@Composable
fun ReaderPager(state: ReaderState, savedWords: Set<String>, volumeEnabled: Boolean,
    onPosition: (ReadingPosition) -> Unit, onAdjacentChapter: (Int) -> Unit,
    onSelection: (ReaderWordSelection) -> Unit, modifier: Modifier = Modifier, selectedWord: ReaderWordSelection? = null,
    onClearSelection: () -> Unit = {}, onSelectionAction: (ReaderSelectionAction) -> Unit = {}, selectionHandles: Boolean = true,
    onOpenComments: (List<ReaderComment>) -> Unit = {}) {
    val chapterIndex = state.position.chapter
    val book = state.book!!
    val progress = remember(book) { ReaderBookProgress(book) }
    val chapter = book.chapters[chapterIndex]
    val comments = remember(state.comments, chapterIndex) { state.comments.filter { it.chapter == chapterIndex } }
    val paragraphTexts = remember(chapter, comments) {
        chapter.paragraphs.mapIndexed { index, paragraph -> readerParagraphText(paragraph.text, index, comments) }
    }
    val preferences = state.preferences
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // Keep the compact footer at normal scale, but never crop accessibility-sized progress text.
    val footerHeight = with(density) { MaterialTheme.typography.bodySmall.lineHeight.toDp() + 4.dp }
        .coerceAtLeast(PageFooterHeight)
    BoxWithConstraints(modifier) {
        // Compose rounds each padding/gap separately. Use the same integer pixels as the Column.
        val width = (constraints.maxWidth - with(density) { PageHorizontalPadding.roundToPx() } * 2).coerceAtLeast(1)
        val height = (constraints.maxHeight - with(density) {
            footerHeight.roundToPx() + PageVerticalPadding.roundToPx() * 2
        }).coerceAtLeast(1).toFloat()
        val gap = with(density) { PageParagraphGap.roundToPx().toFloat() }
        val pages = rememberReaderChapterPages(chapter, comments, preferences, measurer, width, height, gap)
        if (pages.isEmpty()) {
            Text(stringResource(R.string.reader_pages_preparing), modifier = Modifier.padding(horizontal = PageHorizontalPadding, vertical = PageVerticalPadding))
        } else key(chapterIndex, pages) {
            var index by remember(state.position) { mutableIntStateOf(pageForPosition(pages, state.position)) }
            // Reflow must not snap the saved anchor backwards to a new page start or alter its percentage.
            var readingPosition by remember(state.position) { mutableStateOf(state.position) }
            val percent = progress.percent(readingPosition)
            val latestPosition by rememberUpdatedState(onPosition)
            val scope = rememberCoroutineScope()
            var direction by remember { mutableIntStateOf(0) }
            var displacement by remember { mutableFloatStateOf(0f) }
            var settling by remember { mutableStateOf(false) }
            val vertical = preferences.readingMode == "vertical"
            val sheetWidth = with(density) { maxWidth.toPx() }
            val sheetHeight = with(density) { (maxHeight - footerHeight).toPx() }.coerceAtLeast(1f)
            val extent = if (vertical) sheetHeight else sheetWidth
            fun available(delta: Int) = if (delta > 0) index < pages.lastIndex || chapterIndex < state.book.chapters.lastIndex
                else index > 0 || chapterIndex > 0
            fun turn(delta: Int) {
                if (!available(delta)) return
                if (index + delta in pages.indices) {
                    index += delta
                    readingPosition = if (chapterIndex == book.chapters.lastIndex && index == pages.lastIndex) {
                        // Reaching the last page completes the book, including a final paragraph split over pages.
                        progress.endPosition()
                    } else pages[index].anchor.copy(chapter = chapterIndex)
                    latestPosition(readingPosition)
                } else onAdjacentChapter(delta)
            }
            fun settle(commit: Boolean) {
                if (settling || direction == 0) return
                settling = true
                scope.launch {
                    try {
                        if (preferences.pageAnimation != "none") {
                            val initialDisplacement = displacement
                            animate(0f, 1f, animationSpec = tween(220)) { value, _ ->
                                displacement = initialDisplacement + ((if (commit) -direction * extent else 0f) - initialDisplacement) * value
                            }
                        }
                        if (commit) turn(direction)
                    } finally { direction = 0; displacement = 0f; settling = false }
                }
            }
            fun volumeTurn(delta: Int) {
                if (!available(delta) || settling || direction != 0) return
                direction = delta
                settle(true)
            }
            val activity = LocalActivity.current as? MainActivity
            val latestTurn by rememberUpdatedState(::volumeTurn)
            DisposableEffect(activity, volumeEnabled, preferences.volumeKeys) {
                val handler: (KeyEvent) -> Boolean = { event ->
                    val delta = volumePageDirection(event.keyCode)
                    if (delta == null) false else {
                        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) latestTurn(delta)
                        true
                    }
                }
                if (volumeEnabled && preferences.volumeKeys) activity?.readerVolumeHandler = handler
                onDispose { if (activity?.readerVolumeHandler === handler) activity.readerVolumeHandler = null }
            }
            Column(Modifier.fillMaxSize()) {
                val geometry = remember(index, pages) { mutableStateMapOf<Int, PageParagraphGeometry>() }
                var pageRoot by remember { mutableStateOf(Offset.Zero) }
                val paper = MaterialTheme.colorScheme.surface
                val fold = if (direction != 0 && preferences.pageAnimation == "curl")
                    pageEdgeFold(sheetWidth, sheetHeight, vertical, direction, displacement) else null
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().testTag("reader-page")
                    .onGloballyPositioned { pageRoot = it.positionInRoot() }
                    .pointerInput(selectedWord) {
                        if (selectedWord != null) detectTapGestures { onClearSelection() }
                    }
                    .pointerInput(vertical, pages, index, preferences.pageAnimation, selectedWord != null) {
                        if (selectedWord != null) return@pointerInput
                        detectDragGestures(onDrag = { change, amount ->
                            if (!settling) {
                                val axis = if (vertical) amount.y else amount.x
                                val cross = if (vertical) amount.x else amount.y
                                if (direction == 0 && abs(axis) > abs(cross)) {
                                    val delta = if (axis < 0) 1 else -1
                                    if (available(delta)) {
                                        direction = delta
                                    }
                                }
                                if (direction != 0) {
                                    change.consume()
                                    displacement = (displacement + axis).coerceIn(
                                        if (direction > 0) -extent else 0f, if (direction > 0) 0f else extent)
                                }
                            }
                        }, onDragEnd = { settle(-displacement * direction > extent * .15f) }, onDragCancel = { settle(false) })
                    }) {
                    val next = index + direction
                    if (direction != 0 && preferences.pageAnimation != "none" && next in pages.indices) {
                        PageText(pages[next], chapter, paragraphTexts, preferences, savedWords, {}, Modifier.fillMaxSize().background(paper), comments = comments)
                    } else Box(Modifier.fillMaxSize().background(paper))
                    val offset = if (preferences.pageAnimation == "slide" && direction != 0) {
                        if (vertical) Offset(0f, displacement) else Offset(displacement, 0f)
                    } else Offset.Zero
                    PageText(pages[index], chapter, paragraphTexts, preferences, savedWords, onSelection,
                        Modifier.fillMaxSize().drawWithContent {
                            if (fold != null) clipPath(fold.stationary.asPath()) { this@drawWithContent.drawContent() }
                            else {
                                drawContext.canvas.save()
                                drawContext.canvas.translate(offset.x, offset.y)
                                drawContent()
                                drawContext.canvas.restore()
                            }
                        }.background(paper), selectedWord, onClearSelection, onGeometry = { paragraphGeometry ->
                             if (geometry[paragraphGeometry.paragraph] != paragraphGeometry) geometry[paragraphGeometry.paragraph] = paragraphGeometry
                            }, comments = comments, onOpenComments = if (direction == 0 && selectionHandles) onOpenComments else null)
                    if (fold != null && fold.flap.isNotEmpty()) Canvas(Modifier.fillMaxSize().testTag("reader-edge-turn")) {
                        val path = fold.flap.asPath()
                        drawPath(path, paper)
                        val crease = fold.crease.firstOrNull()
                        val progress = (-displacement * direction / extent).coerceIn(0f, 1f)
                        val edge = if (direction > 0) extent else 0f
                        val movingEdge = edge - direction * 2f * extent * progress
                        drawPath(path, Brush.linearGradient(listOf(Color.Black.copy(alpha = .2f), paper, paper),
                            start = if (vertical) Offset(0f, crease?.y ?: edge) else Offset(crease?.x ?: edge, 0f),
                            end = if (vertical) Offset(0f, movingEdge) else Offset(movingEdge, 0f)))
                    }
                    fold?.crease?.firstOrNull()?.let { edge ->
                        val edgeModifier = if (vertical) Modifier.offset { IntOffset(0, edge.y.roundToInt()) }.fillMaxWidth().height(2.dp)
                            else Modifier.offset { IntOffset(edge.x.roundToInt(), 0) }.fillMaxHeight().width(2.dp)
                        Canvas(edgeModifier.testTag("reader-page-edge")) {
                            drawRect(Color.Black.copy(alpha = .12f))
                        }
                    }
                    if (selectedWord != null && selectionHandles) ReaderSelectionOverlay(chapter, selectedWord,
                        geometry.values.toList(), pageRoot, onSelection, onClearSelection, onSelectionAction)
                }
                Box(Modifier.fillMaxWidth().height(footerHeight), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text(stringResource(R.string.reader_progress_percent, percent),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("reader-progress").padding(horizontal = 16.dp))
                }
            }
        }
    }
}

private fun List<FoldPoint>.asPath() = Path().apply {
    if (isNotEmpty()) { moveTo(first().x, first().y); drop(1).forEach { lineTo(it.x, it.y) }; close() }
}

@Composable
private fun PageText(page: ReaderPage, chapter: BookChapter, paragraphTexts: List<ReaderParagraphText>, preferences: ReaderPreferences, savedWords: Set<String>,
    onSelection: (ReaderWordSelection) -> Unit, modifier: Modifier, selectedWord: ReaderWordSelection? = null,
    onClearSelection: () -> Unit = {}, onGeometry: (PageParagraphGeometry) -> Unit = {},
    comments: List<ReaderComment> = emptyList(), onOpenComments: ((List<ReaderComment>) -> Unit)? = null) {
    Box(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = PageHorizontalPadding, vertical = PageVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(PageParagraphGap)) {
            page.fragments.forEach { fragment ->
                val original = chapter.paragraphs[fragment.paragraph]
                val rendered = remember(paragraphTexts, fragment) {
                    paragraphTexts[fragment.paragraph].slice(fragment.displayStart, fragment.displayEnd)
                }
                ReaderParagraph(original.copy(text = original.text.substring(rendered.sourceStart, rendered.sourceEnd)),
                    preferences, savedWords, onSelection, original.text, fragment.start, fragment.paragraph, selectedWord,
                    onGeometry = { layout, root ->
                        onGeometry(PageParagraphGeometry(fragment.paragraph, rendered.sourceStart, layout, root, rendered))
                    }, onClearSelection = onClearSelection, comments = comments, renderedText = rendered,
                    onOpenComments = onOpenComments)
            }
        }
    }
}
