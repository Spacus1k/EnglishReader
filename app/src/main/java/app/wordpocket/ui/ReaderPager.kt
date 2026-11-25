package app.wordpocket.ui

import android.view.KeyEvent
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wordpocket.MainActivity
import app.wordpocket.reader.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
fun ReaderPager(state: ReaderState, savedWords: Set<String>, volumeEnabled: Boolean,
    onPosition: (ReadingPosition) -> Unit, onAdjacentChapter: (Int) -> Unit,
    onSelection: (ReaderWordSelection) -> Unit, modifier: Modifier = Modifier, selectedWord: ReaderWordSelection? = null,
    onClearSelection: () -> Unit = {}, onSelectionAction: (ReaderSelectionAction) -> Unit = {}, selectionHandles: Boolean = true) {
    val chapterIndex = state.position.chapter
    val chapter = state.book!!.chapters[chapterIndex]
    val preferences = state.preferences
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val padding = 22.dp
    val footerHeight = 32.dp
    BoxWithConstraints(modifier) {
        val width = with(density) { (maxWidth - padding * 2).roundToPx() }.coerceAtLeast(1)
        val height = with(density) { (maxHeight - footerHeight - padding * 2).toPx() }.coerceAtLeast(1f)
        val gap = with(density) { 18.dp.toPx() }
        var pages by remember(chapter, width, height, preferences.fontSize, preferences.lineSpacing, density) {
            mutableStateOf<List<ReaderPage>>(emptyList())
        }
        LaunchedEffect(chapter, width, height, preferences.fontSize, preferences.lineSpacing, density) {
            pages = withContext(Dispatchers.Default) {
                val layouts = chapter.paragraphs.mapIndexed { index, paragraph ->
                    ensureActive()
                    val result = measurer.measure(paragraph.text, TextStyle(fontFamily = FontFamily.Serif,
                        fontWeight = if (paragraph.heading) FontWeight.Bold else FontWeight.Normal,
                        fontSize = (preferences.fontSize + if (paragraph.heading) 3 else 0).sp,
                        lineHeight = (preferences.fontSize * preferences.lineSpacing).sp),
                        constraints = Constraints(maxWidth = width), skipCache = true)
                    ParagraphLayout(index, (0 until result.lineCount).map { line ->
                        ParagraphLine(result.getLineStart(line), result.getLineEnd(line),
                            result.getLineBottom(line) - result.getLineTop(line))
                    })
                }
                paginate(layouts, height, gap)
            }
        }
        if (pages.isEmpty()) {
            Text("Подготавливаем страницы…", modifier = Modifier.padding(padding))
        } else key(pages) {
            var index by remember { mutableIntStateOf(pageForPosition(pages, state.position)) }
            val currentPosition = pages[index].anchor.copy(chapter = chapterIndex)
            val latestPosition by rememberUpdatedState(onPosition)
            LaunchedEffect(index) { latestPosition(currentPosition) }
            val scope = rememberCoroutineScope()
            var direction by remember { mutableIntStateOf(0) }
            var finger by remember { mutableStateOf(Offset.Zero) }
            var corner by remember { mutableStateOf(Offset.Zero) }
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
                    latestPosition(pages[index].anchor.copy(chapter = chapterIndex))
                } else onAdjacentChapter(delta)
            }
            fun settle(commit: Boolean) {
                if (settling || direction == 0) return
                settling = true
                scope.launch {
                    try {
                        if (preferences.pageAnimation != "none") {
                            val start = finger
                            val end = if (!commit) corner else if (vertical)
                                Offset(corner.x, if (direction > 0) -sheetHeight else sheetHeight * 2)
                            else Offset(if (direction > 0) -sheetWidth else sheetWidth * 2, corner.y)
                            val initialDisplacement = displacement
                            animate(0f, 1f, animationSpec = tween(220)) { value, _ ->
                                finger = start + (end - start) * value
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
                corner = if (vertical) Offset(sheetWidth, if (delta > 0) sheetHeight else 0f)
                    else Offset(if (delta > 0) sheetWidth else 0f, sheetHeight)
                finger = corner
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
                    pageFold(sheetWidth, sheetHeight, FoldPoint(corner.x, corner.y), FoldPoint(finger.x, finger.y)) else null
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().testTag("reader-page")
                    .onGloballyPositioned { pageRoot = it.positionInRoot() }
                    .pointerInput(selectedWord) {
                        if (selectedWord != null) detectTapGestures { onClearSelection() }
                    }
                    .pointerInput(vertical, pages, index, preferences.pageAnimation, selectedWord != null) {
                        if (selectedWord != null) return@pointerInput
                        var start = Offset.Zero
                        detectDragGestures(onDragStart = { start = it }, onDrag = { change, amount ->
                            if (!settling) {
                                val axis = if (vertical) amount.y else amount.x
                                val cross = if (vertical) amount.x else amount.y
                                if (direction == 0 && abs(axis) > abs(cross)) {
                                    val delta = if (axis < 0) 1 else -1
                                    if (available(delta)) {
                                        direction = delta
                                        corner = if (vertical) Offset(if (start.x > sheetWidth / 2) sheetWidth else 0f,
                                            if (delta > 0) sheetHeight else 0f)
                                        else Offset(if (delta > 0) sheetWidth else 0f, if (start.y > sheetHeight / 2) sheetHeight else 0f)
                                    }
                                }
                                if (direction != 0) {
                                    change.consume()
                                    displacement += axis
                                    finger = Offset(change.position.x.coerceIn(-sheetWidth, sheetWidth * 2),
                                        change.position.y.coerceIn(-sheetHeight, sheetHeight * 2))
                                }
                            }
                        }, onDragEnd = { settle(-displacement * direction > extent * .15f) }, onDragCancel = { settle(false) })
                    }) {
                    val next = index + direction
                    if (direction != 0 && preferences.pageAnimation != "none" && next in pages.indices) {
                        PageText(pages[next], chapter, preferences, savedWords, {}, Modifier.fillMaxSize().background(paper))
                    } else Box(Modifier.fillMaxSize().background(paper))
                    val offset = if (preferences.pageAnimation == "slide" && direction != 0) {
                        if (vertical) Offset(0f, displacement) else Offset(displacement, 0f)
                    } else Offset.Zero
                    PageText(pages[index], chapter, preferences, savedWords, onSelection,
                        Modifier.fillMaxSize().drawWithContent {
                            if (fold != null) clipPath(fold.stationary.asPath()) { this@drawWithContent.drawContent() }
                            else {
                                drawContext.canvas.save()
                                drawContext.canvas.translate(offset.x, offset.y)
                                drawContent()
                                drawContext.canvas.restore()
                            }
                        }.background(paper), selectedWord, onClearSelection) { paragraphGeometry ->
                            if (geometry[paragraphGeometry.paragraph] != paragraphGeometry) geometry[paragraphGeometry.paragraph] = paragraphGeometry
                        }
                    if (fold != null && fold.flap.isNotEmpty()) Canvas(Modifier.fillMaxSize().testTag("reader-fold")) {
                        val path = fold.flap.asPath()
                        drawPath(path, paper)
                        drawPath(path, Brush.linearGradient(listOf(Color.Black.copy(alpha = .2f), paper, paper),
                            start = Offset(corner.x, corner.y), end = finger))
                        if (fold.crease.size >= 2) {
                            val a = fold.crease.first(); val b = fold.crease.last()
                            drawLine(Color.Black.copy(alpha = .12f), Offset(a.x, a.y), Offset(b.x, b.y), 8f)
                        }
                    }
                    if (selectedWord != null && selectionHandles) ReaderSelectionOverlay(chapter, selectedWord,
                        geometry.values.toList(), pageRoot, onSelection, onClearSelection, onSelectionAction)
                }
                Box(Modifier.fillMaxWidth().height(footerHeight), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text("${index + 1}/${pages.size}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("reader-page-number"))
                }
            }
        }
    }
}

private fun List<FoldPoint>.asPath() = Path().apply {
    if (isNotEmpty()) { moveTo(first().x, first().y); drop(1).forEach { lineTo(it.x, it.y) }; close() }
}

@Composable
private fun PageText(page: ReaderPage, chapter: BookChapter, preferences: ReaderPreferences, savedWords: Set<String>,
    onSelection: (ReaderWordSelection) -> Unit, modifier: Modifier, selectedWord: ReaderWordSelection? = null,
    onClearSelection: () -> Unit = {}, onGeometry: (PageParagraphGeometry) -> Unit = {}) {
    Column(modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        page.fragments.forEach { fragment ->
            val original = chapter.paragraphs[fragment.paragraph]
            ReaderParagraph(original.copy(text = original.text.substring(fragment.start, fragment.end).trimEnd()),
                preferences, savedWords, onSelection, original.text, fragment.start, fragment.paragraph, selectedWord,
                onGeometry = { layout, root -> onGeometry(PageParagraphGeometry(fragment.paragraph, fragment.start, layout, root)) },
                onClearSelection = onClearSelection)
        }
    }
}
