package app.wordpocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.wordpocket.R
import app.wordpocket.reader.*
import kotlin.math.roundToInt

internal data class PageParagraphGeometry(val paragraph: Int, val sourceOffset: Int,
    val layout: TextLayoutResult, val rootPosition: Offset) {
    val rootBounds get() = Rect(rootPosition, androidx.compose.ui.geometry.Size(layout.size.width.toFloat(), layout.size.height.toFloat()))
}

enum class ReaderSelectionAction { TRANSLATE, CAMBRIDGE, COLLOCATIONS, COMMENT }

@Composable
internal fun ReaderSelectionOverlay(chapter: BookChapter, selection: ReaderWordSelection,
    geometry: Collection<PageParagraphGeometry>, pageRoot: Offset,
    onSelection: (ReaderWordSelection) -> Unit, onClear: () -> Unit,
    onAction: (ReaderSelectionAction) -> Unit) {
    val latestSelection by rememberUpdatedState(selection)
    val latestGeometry by rememberUpdatedState(geometry)
    val latestOnSelection by rememberUpdatedState(onSelection)
    var dragging by remember { mutableStateOf(false) }
    var measuredToolbarHeight by remember { mutableFloatStateOf(0f) }
    fun endpoint(start: Boolean): Pair<PageParagraphGeometry, Int>? {
        val paragraph = if (start) selection.paragraph else selection.endParagraph
        val offset = if (start) selection.start else selection.end - 1
        return geometry.firstOrNull { it.paragraph == paragraph && offset in it.sourceOffset until it.sourceOffset + it.layout.layoutInput.text.length }
            ?.let { it to offset - it.sourceOffset }
    }
    val start = endpoint(true) ?: return
    val end = endpoint(false) ?: return
    fun anchor(endpoint: Pair<PageParagraphGeometry, Int>, start: Boolean): Offset {
        val box = endpoint.first.layout.getBoundingBox(endpoint.second)
        return endpoint.first.rootPosition - pageRoot + Offset(if (start) box.left else box.right, box.bottom)
    }
    val startAnchor = anchor(start, true)
    val endAnchor = anchor(end, false)
    val color = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val handlePx = with(density) { 40.dp.toPx() }
        val toolbarWidth = (maxWidth - 16.dp).coerceAtMost(256.dp).coerceAtLeast(48.dp)
        val toolbarWidthPx = with(density) { toolbarWidth.toPx() }
        val toolbarHeight = if (measuredToolbarHeight > 0) measuredToolbarHeight else with(density) { 56.dp.toPx() }
        if (!dragging) {
            val y = if (startAnchor.y > toolbarHeight + handlePx) startAnchor.y - toolbarHeight - handlePx
                else (endAnchor.y + handlePx).coerceAtMost((heightPx - toolbarHeight).coerceAtLeast(0f))
            val x = ((startAnchor.x + endAnchor.x - toolbarWidthPx) / 2)
                .coerceIn(0f, (widthPx - toolbarWidthPx).coerceAtLeast(0f))
            Card(Modifier.offset { IntOffset(x.roundToInt(), y.coerceAtLeast(0f).roundToInt()) }
                .width(toolbarWidth)
                .onSizeChanged { measuredToolbarHeight = it.height.toFloat() }.testTag("reader-selection-actions")) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    SelectionActionIcon(R.drawable.ic_translate, "Перевести", "selection-translate") { onAction(ReaderSelectionAction.TRANSLATE) }
                    SelectionActionIcon(R.drawable.ic_dictionary, "Открыть Cambridge", "selection-cambridge") { onAction(ReaderSelectionAction.CAMBRIDGE) }
                    SelectionActionIcon(R.drawable.ic_collocations, "Сочетаемость в SKELL", "selection-collocations") { onAction(ReaderSelectionAction.COLLOCATIONS) }
                    SelectionActionIcon(R.drawable.ic_comment, "Комментарий", "selection-comment") { onAction(ReaderSelectionAction.COMMENT) }
                    SelectionActionIcon(R.drawable.ic_close, "Снять выделение", "selection-clear", onClear)
                }
            }
        }
        listOf(true to startAnchor, false to endAnchor).forEach { (isStart, anchor) ->
            val endpoint = if (isStart) start else end
            val character = endpoint.first.layout.getBoundingBox(endpoint.second)
            val textCenterRoot = endpoint.first.rootPosition + Offset(if (isStart) character.left else character.right, character.center.y)
            val latestCenter by rememberUpdatedState(textCenterRoot)
            Box(Modifier.offset {
                IntOffset((anchor.x - handlePx / 2).coerceIn(0f, (widthPx - handlePx).coerceAtLeast(0f)).roundToInt(),
                    anchor.y.coerceIn(0f, (heightPx - handlePx).coerceAtLeast(0f)).roundToInt())
            }.size(40.dp).testTag(if (isStart) "selection-start-handle" else "selection-end-handle")
                .semantics { contentDescription = if (isStart) "Начало выделения" else "Конец выделения" }
                .pointerInput(chapter, isStart) {
                    var pointer = Offset.Zero
                    detectDragGestures(onDragStart = { dragging = true; pointer = latestCenter },
                        onDragCancel = { dragging = false }, onDragEnd = { dragging = false }) { change, amount ->
                        change.consume()
                        pointer += amount
                        val target = latestGeometry.minByOrNull {
                            val bounds = it.rootBounds
                            when { pointer.y < bounds.top -> bounds.top - pointer.y
                                pointer.y > bounds.bottom -> pointer.y - bounds.bottom
                                else -> 0f }
                        } ?: return@detectDragGestures
                        val local = pointer - target.rootPosition
                        val length = target.layout.layoutInput.text.length
                        if (length == 0) return@detectDragGestures
                        val char = target.layout.getOffsetForPosition(local).coerceIn(0, length - 1)
                        val source = chapter.paragraphs[target.paragraph].text
                        val original = char + target.sourceOffset
                        val word = ENGLISH_WORD.findAll(source).firstOrNull { original in it.range }
                        val boundary = if (isStart) word?.range?.first ?: original else word?.range?.last?.plus(1) ?: original + 1
                        val offset = boundary.coerceIn(target.sourceOffset, target.sourceOffset + length)
                        val current = latestSelection
                        val first = if (isStart) TextAnchor(target.paragraph, offset) else TextAnchor(current.paragraph, current.start)
                        val last = if (isStart) TextAnchor(current.endParagraph, current.end) else TextAnchor(target.paragraph, offset)
                        textSelection(chapter, first, last)?.let(latestOnSelection)
                    }
                }) {
                Canvas(Modifier.fillMaxSize()) {
                    drawLine(color, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height / 2), strokeWidth = 2.dp.toPx())
                    drawCircle(color, radius = 8.dp.toPx(), center = Offset(size.width / 2, size.height / 2))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionActionIcon(drawable: Int, description: String, tag: String, onClick: () -> Unit) {
    TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(description) } }, state = rememberTooltipState()) {
        IconButton(onClick = onClick, modifier = Modifier.size(48.dp).testTag(tag)) {
            Icon(painterResource(drawable), contentDescription = description,
                modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}
