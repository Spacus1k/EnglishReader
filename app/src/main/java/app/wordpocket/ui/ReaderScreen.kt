package app.wordpocket.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wordpocket.data.normalizedWord
import app.wordpocket.reader.BookParagraph
import app.wordpocket.reader.ENGLISH_WORD
import app.wordpocket.reader.LibraryBook
import app.wordpocket.reader.ReaderPreferences
import app.wordpocket.reader.ReaderSelection
import app.wordpocket.reader.ReaderWordSelection
import app.wordpocket.reader.ReaderState
import app.wordpocket.reader.ReaderViewModel
import app.wordpocket.reader.ReadingPosition
import app.wordpocket.reader.selectionAt
import app.wordpocket.reader.rangeIn
import app.wordpocket.reader.ReaderWebsite
import app.wordpocket.reader.ReaderComment
import app.wordpocket.reader.readerWebsiteUrl

@Composable
fun ReaderScreen(onSettings: () -> Unit, model: ReaderViewModel = viewModel(),
    translationModel: TranslateViewModel = viewModel(key = "reader-translation")) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.refreshLibrary() }
    val translation by translationModel.state.collectAsStateWithLifecycle()
    val words by translationModel.words.collectAsStateWithLifecycle()
    val savedWords = remember(words) { words.map { normalizedWord(it.item.word) }.toSet() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::import) }
    var selection by remember { mutableStateOf<ReaderWordSelection?>(null) }
    var showTranslation by remember { mutableStateOf(false) }
    var showTranslationDetails by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }
    var commentSelection by remember { mutableStateOf<ReaderWordSelection?>(null) }
    var commentChapter by remember { mutableStateOf(0) }
    var commentDraft by remember { mutableStateOf("") }
    var editingComment by remember { mutableStateOf<ReaderComment?>(null) }
    var collocationWords by remember { mutableStateOf<List<String>>(emptyList()) }
    var deleteBook by remember { mutableStateOf<LibraryBook?>(null) }
    val context = LocalContext.current
    val dark = when (state.preferences.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    fun dismissTranslation() { showTranslation = false; showTranslationDetails = false; translationModel.dismiss() }
    fun clearSelection() { dismissTranslation(); selection = null }
    fun editComment(picked: ReaderWordSelection, chapter: Int, existing: ReaderComment? = null) {
        model.clearError()
        commentSelection = picked; commentChapter = chapter; editingComment = existing; commentDraft = existing?.note.orEmpty()
    }
    fun openWebsite(website: ReaderWebsite, text: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(readerWebsiteUrl(website, text)))) }
        catch (_: ActivityNotFoundException) { Toast.makeText(context, "Установите браузер, чтобы открыть словарь.", Toast.LENGTH_LONG).show() }
        catch (_: SecurityException) { Toast.makeText(context, "Не удалось открыть браузер.", Toast.LENGTH_LONG).show() }
    }
    fun selectionAction(action: ReaderSelectionAction) {
        val picked = selection ?: return
        when (action) {
            ReaderSelectionAction.TRANSLATE -> {
                showTranslation = true; showTranslationDetails = false
                translationModel.translate(picked.translation.word, context = picked.translation.sentence)
            }
            ReaderSelectionAction.COMMENT -> editComment(picked, state.position.chapter, state.comments.firstOrNull {
                it.chapter == state.position.chapter && it.paragraph == picked.paragraph && it.start == picked.start &&
                    it.endParagraph == picked.endParagraph && it.end == picked.end
            })
            ReaderSelectionAction.CAMBRIDGE, ReaderSelectionAction.COLLOCATIONS -> {
                val website = if (action == ReaderSelectionAction.CAMBRIDGE) ReaderWebsite.CAMBRIDGE else ReaderWebsite.COLLOCATIONS
                val wordsInSelection = ENGLISH_WORD.findAll(picked.translation.word).map { it.value }.distinct().toList()
                if (website == ReaderWebsite.COLLOCATIONS && wordsInSelection.size > 1) collocationWords = wordsInSelection
                else openWebsite(website, picked.translation.word)
            }
        }
    }
    LaunchedEffect(state.current?.id) { clearSelection(); showComments = false; commentSelection = null; collocationWords = emptyList() }
    DisposableEffect(Unit) { onDispose { translationModel.dismiss() } }
    WordPocketTheme(darkTheme = dark) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("reader-loading"))
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
                val book = state.book
                if (book == null) {
                    LazyColumn(Modifier.fillMaxSize().widthIn(max = 720.dp), contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Text("Мои книги", style = MaterialTheme.typography.headlineSmall)
                            Text("EPUB без DRM. Книга сохраняется на телефоне; после импорта исходный файл не нужен.")
                            Button(onClick = { runCatching { picker.launch(arrayOf("application/epub+zip", "application/octet-stream", "application/zip")) } },
                                enabled = !state.busy) { Text("Открыть EPUB") }
                        }
                        if (state.library.isEmpty()) item {
                            Text("Добавьте первую книгу. Нажмите на слово, растяните выделение маркерами и выберите действие.")
                            Text("Первая версия показывает текст и заголовки. Иллюстрации, исходное оформление и PDF пока не поддерживаются.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        items(state.library, key = { it.id }) { row ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(row.title, style = MaterialTheme.typography.titleLarge)
                                    if (row.author.isNotBlank()) Text(row.author)
                                    Row {
                                        Button(onClick = { model.open(row) }, enabled = !state.busy) {
                                            Text(if (row.id == state.lastBookId) "Продолжить чтение" else "Читать книгу")
                                        }
                                        TextButton(onClick = { deleteBook = row }, enabled = !state.busy) { Text("Удалить") }
                                    }
                                }
                            }
                        }
                    }
                } else key(state.current!!.id) {
                    BookReadingContent(state, savedWords, { clearSelection(); model.chapter(it) }, model::savePosition,
                        { clearSelection(); model.settings(it) }, { clearSelection(); model.closeBook() },
                        { clearSelection(); model.adjacentChapter(it) },
                        selection == null && !showComments && commentSelection == null && collocationWords.isEmpty() && !state.busy, selection,
                        onSelection = { selection = it }, onClearSelection = ::clearSelection,
                        onSelectionAction = ::selectionAction,
                        selectionHandles = !showTranslation && !showComments && commentSelection == null && collocationWords.isEmpty(),
                        onComments = { showComments = true })
                }
            }
        }
        BackHandler(selection != null && !showTranslation && !showComments && commentSelection == null && collocationWords.isEmpty()) { clearSelection() }
        selection?.translation?.takeIf { showTranslation }?.let { picked ->
            if (!showTranslationDetails) {
                ReaderWordSheet(translation, savedWords, translationModel::save, ::dismissTranslation,
                    onDetails = { showTranslationDetails = true }, onRetry = translationModel::retry,
                    onAllowOnline = translationModel::allowOnline, onCancelOnline = translationModel::cancelOnlineConsent)
            } else {
                Dialog(onDismissRequest = ::dismissTranslation) {
                    Surface(shape = MaterialTheme.shapes.large) {
                        Column(Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Из книги", style = MaterialTheme.typography.labelLarge)
                            Text(picked.sentence, style = MaterialTheme.typography.bodyMedium)
                            if (picked.word != picked.sentence) TextButton(onClick = {
                                translationModel.translate(picked.sentence, context = picked.sentence)
                            }, enabled = !translation.loading && !translation.downloading) { Text("Перевести предложение") }
                            TranslationContent(translation, savedWords, translationModel::save, translationModel::retry,
                                onSettings = { dismissTranslation(); onSettings() }, onExplain = { translationModel.explain() }, onDownload = translationModel::downloadModel,
                                onOffline = translationModel::translateOffline,
                                onAllowOnline = translationModel::allowOnline, onCancelOnline = translationModel::cancelOnlineConsent)
                            TextButton(onClick = ::dismissTranslation) { Text("Вернуться к книге") }
                        }
                    }
                }
            }
        }
        if (showComments && state.book != null) ReaderCommentsDialog(state.comments, onDismiss = { showComments = false },
            onEdit = { comment ->
                val picked = ReaderWordSelection(ReaderSelection(comment.excerpt, comment.excerpt), comment.paragraph,
                    comment.start, comment.end, comment.endParagraph)
                editComment(picked, comment.chapter, comment)
            })
        if (collocationWords.isNotEmpty()) AlertDialog(onDismissRequest = { collocationWords = emptyList() },
            title = { Text("Сочетаемость в SKELL") }, text = {
                Column {
                    Text("SKELL ищет сочетания с отдельным словом. Выберите слово из выделенного фрагмента:")
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(collocationWords) { word -> TextButton(onClick = {
                            openWebsite(ReaderWebsite.COLLOCATIONS, word); collocationWords = emptyList()
                        }) { Text(word) } }
                    }
                }
            }, confirmButton = { TextButton(onClick = { collocationWords = emptyList() }) { Text("Отмена") } })
        commentSelection?.let { picked ->
            ReaderCommentEditor(picked.translation.word, commentDraft, state.savingComment, editingComment != null, state.error,
                onDraft = { commentDraft = it }, onDismiss = { if (!state.savingComment) commentSelection = null },
                onSave = { model.saveComment(commentChapter, picked, commentDraft) { commentSelection = null } },
                onDelete = { editingComment?.let { model.deleteComment(it.id) { commentSelection = null } } })
        }
        deleteBook?.let { row -> AlertDialog(onDismissRequest = { deleteBook = null }, title = { Text("Удалить книгу?") },
            text = { Text("Локальная копия «${row.title}», позиция чтения и комментарии будут удалены. Исходный EPUB и сохранённые слова останутся.") },
            confirmButton = { TextButton(onClick = { model.delete(row); deleteBook = null }) { Text("Удалить книгу") } },
            dismissButton = { TextButton(onClick = { deleteBook = null }) { Text("Отмена") } }) }
    }
}

@Composable
fun BookReadingContent(state: ReaderState, savedWords: Set<String>, onChapter: (Int) -> Unit,
    onPosition: (ReadingPosition) -> Unit, onPreferences: (ReaderPreferences) -> Unit, onClose: () -> Unit,
    onAdjacentChapter: (Int) -> Unit, volumeEnabled: Boolean, selectedWord: ReaderWordSelection?,
    onSelection: (ReaderWordSelection) -> Unit, onClearSelection: () -> Unit = {},
    onSelectionAction: (ReaderSelectionAction) -> Unit = {}, selectionHandles: Boolean = true,
    onComments: () -> Unit = {}) {
    val book = state.book ?: return
    val chapterIndex = state.position.chapter
    val chapter = book.chapters[chapterIndex]
    BackHandler { onClose() }
    var showContents by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onClose) { Text("Библиотека") }
            TextButton(onClick = { showContents = true }) { Text("Разделы") }
            TextButton(onClick = { showSettings = true }) { Text("Вид текста") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
            TextButton(onClick = onComments, modifier = Modifier.testTag("reader-comments")) { Text("Комментарии (${state.comments.size})") }
        }
        Text("${chapterIndex + 1}/${book.chapters.size} · ${chapter.title}", style = MaterialTheme.typography.bodySmall,
            maxLines = 2, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        key(chapterIndex) {
            ReaderPager(state, savedWords, volumeEnabled && !showContents && !showSettings,
                onPosition, onAdjacentChapter, onSelection, Modifier.weight(1f).fillMaxWidth(), selectedWord,
                onClearSelection, onSelectionAction, selectionHandles && !showContents && !showSettings)
        }
    }
    if (showContents) AlertDialog(onDismissRequest = { showContents = false }, title = { Text("Разделы книги") }, text = {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(book.chapters.size) { index -> TextButton(onClick = { onChapter(index); showContents = false }) {
                Text("${index + 1}. ${book.chapters[index].title}")
            } }
        }
    }, confirmButton = { TextButton(onClick = { showContents = false }) { Text("Закрыть") } })
    if (showSettings) AlertDialog(onDismissRequest = { showSettings = false }, title = { Text("Вид текста") }, text = {
        ReaderAppearanceControls(state.preferences, onPreferences)
    }, confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Готово") } })
}

@Composable
fun ReaderParagraph(paragraph: BookParagraph, preferences: ReaderPreferences, savedWords: Set<String>,
    onSelection: (ReaderWordSelection) -> Unit, contextText: String = paragraph.text, contextOffset: Int = 0,
    paragraphIndex: Int = 0, selectedWord: ReaderWordSelection? = null,
    onGeometry: ((TextLayoutResult, Offset) -> Unit)? = null, onClearSelection: () -> Unit = {}) {
    var layout by remember(paragraph.text) { mutableStateOf<TextLayoutResult?>(null) }
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    val highlight = MaterialTheme.colorScheme.primaryContainer
    val selectionColor = MaterialTheme.colorScheme.primary.copy(alpha = .3f)
    val text = remember(paragraph.text, savedWords, highlight, selectionColor, selectedWord, paragraphIndex, contextOffset) { buildAnnotatedString {
        append(paragraph.text)
        ENGLISH_WORD.findAll(paragraph.text).forEach { match -> if (normalizedWord(match.value) in savedWords) {
            addStyle(SpanStyle(background = highlight), match.range.first, match.range.last + 1)
        } }
        selectedWord?.rangeIn(paragraphIndex, contextOffset, paragraph.text.length)?.let {
            addStyle(SpanStyle(background = selectionColor), it.first, it.last + 1)
        }
    } }
    Text(text, style = androidx.compose.ui.text.TextStyle.Default,
        fontFamily = FontFamily.Serif, fontWeight = if (paragraph.heading) FontWeight.Bold else FontWeight.Normal,
        fontSize = (preferences.fontSize + if (paragraph.heading) 3 else 0).sp,
        lineHeight = (preferences.fontSize * preferences.lineSpacing).sp, onTextLayout = { layout = it; onGeometry?.invoke(it, rootPosition) },
        modifier = Modifier.fillMaxWidth().onGloballyPositioned {
            rootPosition = it.positionInRoot()
            layout?.let { result -> onGeometry?.invoke(result, rootPosition) }
        }.pointerInput(paragraph.text, onSelection, contextText, contextOffset, paragraphIndex) {
            fun pick(position: androidx.compose.ui.geometry.Offset): ReaderWordSelection? {
                val result = layout ?: return null
                val offset = result.getOffsetForPosition(position)
                if (offset !in paragraph.text.indices || !result.getBoundingBox(offset).contains(position)) return null
                val originalOffset = contextOffset + offset
                val picked = selectionAt(contextText, originalOffset) ?: return null
                val range = ENGLISH_WORD.findAll(contextText).first { originalOffset in it.range }.range
                val start = range.first.coerceAtLeast(contextOffset)
                val end = (range.last + 1).coerceAtMost(contextOffset + paragraph.text.length)
                return ReaderWordSelection(picked.copy(word = contextText.substring(start, end)), paragraphIndex, start, end)
            }
            detectTapGestures(onTap = { position -> pick(position)?.let(onSelection) ?: onClearSelection() },
                onLongPress = { position -> pick(position)?.let(onSelection) })
        })
}
