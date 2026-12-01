package app.wordpocket.feature.reader.ui

import androidx.compose.ui.res.stringResource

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.core.view.ViewCompat
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wordpocket.feature.favorites.model.normalizedWord
import app.wordpocket.R
import app.wordpocket.feature.library.model.BookParagraph
import app.wordpocket.feature.reader.selection.ENGLISH_WORD
import app.wordpocket.feature.library.model.LibraryBook
import app.wordpocket.feature.library.model.LibraryNote
import app.wordpocket.feature.reader.model.ReaderPreferences
import app.wordpocket.feature.reader.model.ReaderState
import app.wordpocket.feature.reader.selection.ReaderSelection
import app.wordpocket.feature.reader.selection.ReaderWordSelection
import app.wordpocket.feature.reader.model.ReadingPosition
import app.wordpocket.feature.reader.selection.selectionAt
import app.wordpocket.feature.reader.comments.rangeIn
import app.wordpocket.feature.reader.selection.rangeIn
import app.wordpocket.feature.reader.selection.ReaderWebsite
import app.wordpocket.feature.reader.comments.ReaderComment
import app.wordpocket.feature.reader.selection.readerWebsiteUrl
import app.wordpocket.feature.settings.ui.ReaderAppearanceControls
import app.wordpocket.feature.translation.ui.TranslateViewModel
import app.wordpocket.feature.translation.ui.TranslationContent
import app.wordpocket.core.ui.theme.WordPocketTheme
import app.wordpocket.feature.favorites.ui.SavedNoteDetailScreen
import app.wordpocket.feature.favorites.ui.FavoriteEntryUnavailableScreen
import app.wordpocket.feature.library.ui.ReaderLibrary

@Composable
fun ReaderScreen(onSettings: () -> Unit, model: ReaderViewModel = viewModel(),
    translationModel: TranslateViewModel = viewModel(key = "reader-translation"),
    fullscreen: Boolean = false, onFullscreen: (Boolean) -> Unit = {}) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.refreshLibrary(); model.refreshComments() }
    val translation by translationModel.state.collectAsStateWithLifecycle()
    val words by translationModel.words.collectAsStateWithLifecycle()
    val savedWords = remember(words) { words.map { normalizedWord(it.item.word) }.toSet() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::import) }
    var selection by remember { mutableStateOf<ReaderWordSelection?>(null) }
    var showTranslation by remember { mutableStateOf(false) }
    var showTranslationDetails by remember { mutableStateOf(false) }
    var showComments by rememberSaveable(state.current?.id) { mutableStateOf(false) }
    var commentGroupIds by rememberSaveable(state.current?.id) { mutableStateOf<List<Long>?>(null) }
    var detailCommentId by rememberSaveable(state.current?.id) { mutableStateOf<Long?>(null) }
    var commentSelection by remember { mutableStateOf<ReaderWordSelection?>(null) }
    var commentChapter by remember { mutableStateOf(0) }
    var commentDraft by remember { mutableStateOf("") }
    var editingComment by remember { mutableStateOf<ReaderComment?>(null) }
    var deleteBook by remember { mutableStateOf<LibraryBook?>(null) }
    val context = LocalContext.current
    val dark = when (state.preferences.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    fun dismissTranslation() { showTranslation = false; showTranslationDetails = false; translationModel.dismiss() }
    fun clearSelection() { dismissTranslation(); selection = null }
    fun editComment(picked: ReaderWordSelection, chapter: Int, existing: ReaderComment? = null) {
        model.clearError()
        commentSelection = picked; commentChapter = chapter; editingComment = existing; commentDraft = existing?.note.orEmpty()
    }
    fun openExistingComment(comment: ReaderComment) {
        model.clearError()
        clearSelection()
        detailCommentId = comment.id
    }
    fun openPageComments(comments: List<ReaderComment>) {
        if (state.busy || state.savingComment || comments.isEmpty()) return
        clearSelection()
        if (comments.size == 1) openExistingComment(comments.single()) else {
            commentGroupIds = comments.map { it.id }
            showComments = true
        }
    }
    fun openWebsite(website: ReaderWebsite, text: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(readerWebsiteUrl(website, text)))) }
        catch (_: ActivityNotFoundException) { Toast.makeText(context, R.string.error_browser_missing, Toast.LENGTH_LONG).show() }
        catch (_: SecurityException) { Toast.makeText(context, R.string.error_browser_open, Toast.LENGTH_LONG).show() }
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
                openWebsite(website, picked.translation.word)
            }
        }
    }
    LaunchedEffect(state.current?.id) { clearSelection(); commentSelection = null }
    DisposableEffect(Unit) { onDispose { translationModel.dismiss() } }
    WordPocketTheme(darkTheme = dark) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                if (detailCommentId == null && state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("reader-loading"))
                if (detailCommentId == null) state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
                val book = state.book
                if (detailCommentId != null && state.current != null) {
                    val comment = state.comments.firstOrNull { it.id == detailCommentId }
                    val back = { detailCommentId = null; model.clearError() }
                    if (comment == null) FavoriteEntryUnavailableScreen(false, stringResource(R.string.error_note_missing), back)
                    else key(comment.id) {
                        SavedNoteDetailScreen(LibraryNote(comment, state.current!!), state.savingComment, state.busy,
                            state.error, navigationError = null, onBack = back,
                            onSave = { note, draft, onSaved ->
                                val anchor = note.comment
                                val picked = ReaderWordSelection(ReaderSelection(anchor.excerpt, anchor.excerpt), anchor.paragraph,
                                    anchor.start, anchor.end, anchor.endParagraph)
                                model.saveComment(anchor.chapter, picked, draft, onSaved)
                            }, onClearErrors = model::clearError,
                            onOpenFragment = { model.openComment(comment) { showComments = false; commentGroupIds = null; detailCommentId = null } },
                            backDescription = if (showComments) R.string.action_back_comments else R.string.action_return_to_book,
                            onDelete = { model.deleteComment(comment.id, back) })
                    }
                } else if (book == null) {
                    ReaderLibrary(state, onAdd = {
                        runCatching { picker.launch(arrayOf("application/epub+zip", "application/octet-stream", "application/zip")) }
                    }, onOpen = model::open, onDelete = { deleteBook = it })
                } else key(state.current!!.id) {
                    BookReadingContent(state, savedWords, { clearSelection(); model.chapter(it) }, model::savePosition,
                        { clearSelection(); model.settings(it) }, { clearSelection(); model.closeBook() },
                        { clearSelection(); model.adjacentChapter(it) },
                        selection == null && !showComments && commentSelection == null && !state.busy, selection,
                        onSelection = { selection = it }, onClearSelection = ::clearSelection,
                        onSelectionAction = ::selectionAction,
                        selectionHandles = !showTranslation && !showComments && commentSelection == null,
                        onComments = { commentGroupIds = null; showComments = true }, fullscreen = fullscreen,
                         onFullscreen = { clearSelection(); onFullscreen(it) }, onOpenComments = ::openPageComments)
                }
            }
        }
        BackHandler(detailCommentId == null && selection != null && !showTranslation && !showComments && commentSelection == null) { clearSelection() }
        selection?.translation?.takeIf { showTranslation }?.let { picked ->
            if (!showTranslationDetails) {
                ReaderWordSheet(translation, savedWords, translationModel::save, ::dismissTranslation,
                    onDetails = { showTranslationDetails = true }, onRetry = translationModel::retry)
            } else {
                Dialog(onDismissRequest = ::dismissTranslation) {
                    Surface(shape = MaterialTheme.shapes.large) {
                        Column(Modifier.heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.reader_source_title), style = MaterialTheme.typography.labelLarge)
                            Text(picked.sentence, style = MaterialTheme.typography.bodyMedium)
                            if (picked.word != picked.sentence) TextButton(onClick = {
                                translationModel.translate(picked.sentence, context = picked.sentence)
                            }, enabled = !translation.loading && !translation.downloading) { Text(stringResource(R.string.action_translate_sentence)) }
                            TranslationContent(translation, savedWords, translationModel::save, translationModel::retry,
                                onSettings = { dismissTranslation(); onSettings() }, onDownload = translationModel::downloadModel,
                                onOffline = translationModel::translateOffline)
                            TextButton(onClick = ::dismissTranslation) { Text(stringResource(R.string.action_return_to_book)) }
                        }
                    }
                }
            }
        }
        if (detailCommentId == null && showComments && state.book != null && commentSelection == null) ReaderCommentsDialog(
            state.comments.filter { comment -> commentGroupIds?.contains(comment.id) ?: true },
            onDismiss = { showComments = false; commentGroupIds = null }, onOpen = ::openExistingComment,
            titleResource = if (commentGroupIds != null) R.string.reader_notes_here else R.string.comments_title,
            enabled = !state.busy && !state.savingComment)
        commentSelection?.let { picked ->
            ReaderCommentEditor(picked.translation.word, commentDraft, state.savingComment, editingComment != null, state.error,
                onDraft = { commentDraft = it }, onDismiss = { if (!state.savingComment) commentSelection = null },
                onSave = { model.saveComment(commentChapter, picked, commentDraft) { commentSelection = null } },
                onDelete = { editingComment?.let { model.deleteComment(it.id) { commentSelection = null } } })
        }
        deleteBook?.let { row -> AlertDialog(onDismissRequest = { deleteBook = null }, title = { Text(stringResource(R.string.delete_book_title)) },
            text = { Text(stringResource(R.string.delete_book_message, row.title)) },
            confirmButton = { TextButton(onClick = { model.delete(row); deleteBook = null }) { Text(stringResource(R.string.action_delete_book)) } },
            dismissButton = { TextButton(onClick = { deleteBook = null }) { Text(stringResource(R.string.action_cancel)) } }) }
    }
}

@Composable
fun BookReadingContent(state: ReaderState, savedWords: Set<String>, onChapter: (Int) -> Unit,
    onPosition: (ReadingPosition) -> Unit, onPreferences: (ReaderPreferences) -> Unit, onClose: () -> Unit,
    onAdjacentChapter: (Int) -> Unit, volumeEnabled: Boolean, selectedWord: ReaderWordSelection?,
    onSelection: (ReaderWordSelection) -> Unit, onClearSelection: () -> Unit = {},
    onSelectionAction: (ReaderSelectionAction) -> Unit = {}, selectionHandles: Boolean = true,
    onComments: () -> Unit = {}, fullscreen: Boolean = false, onFullscreen: (Boolean) -> Unit = {},
    onOpenComments: (List<ReaderComment>) -> Unit = {}) {
    val book = state.book ?: return
    val chapterIndex = state.position.chapter
    val chapter = book.chapters[chapterIndex]
    BackHandler { onClose() }
    var showContents by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ReaderHeader(book.title, stringResource(R.string.reader_chapter_header, chapterIndex + 1, book.chapters.size, chapter.title), state.comments.size,
            showMenu, { showMenu = it }, onClose, { showContents = true }, { showSettings = true }, onComments,
            fullscreen, onFullscreen)
        ReaderPager(state, savedWords, volumeEnabled && !showMenu && !showContents && !showSettings,
            onPosition, onAdjacentChapter, onSelection, Modifier.weight(1f).fillMaxWidth(), selectedWord,
            onClearSelection, onSelectionAction, selectionHandles && !showMenu && !showContents && !showSettings,
            onOpenComments = onOpenComments)
    }
    if (showContents) AlertDialog(onDismissRequest = { showContents = false }, title = { Text(stringResource(R.string.reader_contents_title)) }, text = {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(book.chapters.size) { index -> TextButton(onClick = { onChapter(index); showContents = false }) {
                Text(stringResource(R.string.reader_chapter_entry, index + 1, book.chapters[index].title))
            } }
        }
    }, confirmButton = { TextButton(onClick = { showContents = false }) { Text(stringResource(R.string.action_close)) } })
    if (showSettings) AlertDialog(onDismissRequest = { showSettings = false }, title = { Text(stringResource(R.string.reader_text_appearance)) }, text = {
        ReaderAppearanceControls(state.preferences, onPreferences)
    }, confirmButton = { TextButton(onClick = { showSettings = false }) { Text(stringResource(R.string.action_done)) } })
}

@Composable
internal fun ReaderHeader(bookTitle: String, chapterLabel: String, commentCount: Int,
    expanded: Boolean, onExpanded: (Boolean) -> Unit, onLibrary: () -> Unit,
    onChapters: () -> Unit, onAppearance: () -> Unit, onComments: () -> Unit,
    fullscreen: Boolean = false, onFullscreen: (Boolean) -> Unit = {}) {
    val density = LocalDensity.current
    val view = LocalView.current
    // Observe cutout inset changes, but avoid only the physical hole, not the entire top strip.
    val cutoutTop = WindowInsets.displayCutout.getTop(density)
    val cutouts = if (fullscreen && cutoutTop > 0) ViewCompat.getRootWindowInsets(view)?.displayCutout?.boundingRects
        .orEmpty().map { Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) } else emptyList()
    var titleBounds by remember { mutableStateOf(Rect.Zero) }
    val safeTitle = safeReaderTitleBounds(titleBounds, cutouts, with(density) { 8.dp.toPx() })
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
        .testTag("reader-header"), verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(1f).onGloballyPositioned {
            val origin = it.positionInWindow()
            titleBounds = Rect(origin.x, origin.y, origin.x + it.size.width, origin.y + it.size.height)
        }) {
            val start = with(density) { (safeTitle.left - titleBounds.left).coerceAtLeast(0f).toDp() }
            val end = with(density) { (titleBounds.right - safeTitle.right).coerceAtLeast(0f).toDp() }
            Column(Modifier.fillMaxWidth().padding(start = start, end = end).padding(top = 4.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(chapterLabel, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().testTag("reader-chapter-title"))
                Text(bookTitle, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().testTag("reader-book-title"))
            }
        }
        Box {
            IconButton(onClick = { onExpanded(!expanded) }, modifier = Modifier.size(48.dp).testTag("reader-menu-button")) {
                Icon(painterResource(R.drawable.ic_menu), contentDescription = stringResource(R.string.reader_menu_description), modifier = Modifier.size(24.dp))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { onExpanded(false) }, modifier = Modifier.testTag("reader-menu")) {
                DropdownMenuItem(text = { Text(stringResource(R.string.reader_library)) }, modifier = Modifier.testTag("reader-menu-library"),
                    leadingIcon = { ReaderMenuIcon(R.drawable.ic_library, "reader-menu-library-icon") },
                    onClick = { onExpanded(false); onLibrary() })
                DropdownMenuItem(text = { Text(stringResource(R.string.reader_chapters)) }, modifier = Modifier.testTag("reader-menu-chapters"),
                    leadingIcon = { ReaderMenuIcon(R.drawable.ic_chapters, "reader-menu-chapters-icon") },
                    onClick = { onExpanded(false); onChapters() })
                DropdownMenuItem(text = { Text(stringResource(R.string.reader_text_appearance)) }, modifier = Modifier.testTag("reader-menu-appearance"),
                    leadingIcon = { ReaderMenuIcon(R.drawable.ic_text_appearance, "reader-menu-appearance-icon") },
                    onClick = { onExpanded(false); onAppearance() })
                DropdownMenuItem(text = { Text(stringResource(R.string.reader_comments_count, commentCount)) }, modifier = Modifier.testTag("reader-comments"),
                    leadingIcon = { ReaderMenuIcon(R.drawable.ic_comment, "reader-comments-icon") },
                    onClick = { onExpanded(false); onComments() })
                DropdownMenuItem(text = { Text(stringResource(if (fullscreen) R.string.action_collapse else R.string.action_expand)) },
                    modifier = Modifier.testTag("reader-menu-fullscreen"),
                    leadingIcon = { ReaderMenuIcon(if (fullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
                        "reader-menu-fullscreen-icon") },
                    onClick = { onExpanded(false); onFullscreen(!fullscreen) })
            }
        }
    }
}

@Composable
private fun ReaderMenuIcon(resource: Int, tag: String) {
    Icon(painterResource(resource), contentDescription = null, modifier = Modifier.size(24.dp).testTag(tag))
}

@Composable
fun ReaderParagraph(paragraph: BookParagraph, preferences: ReaderPreferences, savedWords: Set<String>,
    onSelection: (ReaderWordSelection) -> Unit, contextText: String = paragraph.text, contextOffset: Int = 0,
    paragraphIndex: Int = 0, selectedWord: ReaderWordSelection? = null,
    onGeometry: ((TextLayoutResult, Offset) -> Unit)? = null, onClearSelection: () -> Unit = {},
    comments: List<ReaderComment> = emptyList(), renderedText: ReaderParagraphText? = null,
    onOpenComments: ((List<ReaderComment>) -> Unit)? = null) {
    val rendered = renderedText ?: remember(paragraph.text, paragraphIndex, contextOffset, comments) {
        readerParagraphText(paragraph.text, paragraphIndex, comments, contextOffset)
    }
    var layout by remember(rendered) { mutableStateOf<TextLayoutResult?>(null) }
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    // Callback/highlight changes must not cancel a press, including after selection appears.
    val latestOnSelection by rememberUpdatedState(onSelection)
    val latestOnClearSelection by rememberUpdatedState(onClearSelection)
    val latestOnOpenComments by rememberUpdatedState(onOpenComments)
    val hasSelection by rememberUpdatedState(selectedWord != null)
    val highlight = MaterialTheme.colorScheme.primaryContainer
    val selectionColor = MaterialTheme.colorScheme.primary.copy(alpha = .3f)
    val commentColor = readerCommentHighlight(MaterialTheme.colorScheme.surface)
    val text = remember(rendered, paragraph.text, savedWords, highlight, selectionColor, selectedWord, paragraphIndex, contextOffset, comments, commentColor) { buildAnnotatedString {
        append(rendered.text)
        ENGLISH_WORD.findAll(paragraph.text).forEach { match -> if (normalizedWord(match.value) in savedWords) {
            rendered.addSourceStyle(this, SpanStyle(background = highlight),
                rendered.sourceStart + match.range.first, rendered.sourceStart + match.range.last + 1)
        } }
        comments.forEach { comment -> comment.rangeIn(paragraphIndex, rendered.sourceStart, paragraph.text.length)?.let { range ->
            rendered.addSourceStyle(this, SpanStyle(background = commentColor),
                rendered.sourceStart + range.first, rendered.sourceStart + range.last + 1)
        } }
        selectedWord?.rangeIn(paragraphIndex, rendered.sourceStart, paragraph.text.length)?.let {
            rendered.addSourceStyle(this, SpanStyle(background = selectionColor),
                rendered.sourceStart + it.first, rendered.sourceStart + it.last + 1)
        }
    } }
    Text(text, style = readerTextStyle(preferences, paragraph.heading),
        inlineContent = readerNoteInlineContent(rendered, visible = selectedWord == null, onOpen = onOpenComments),
        onTextLayout = { layout = it; onGeometry?.invoke(it, rootPosition) },
        modifier = Modifier.fillMaxWidth().onGloballyPositioned {
            rootPosition = it.positionInRoot()
            layout?.let { result -> onGeometry?.invoke(result, rootPosition) }
        }.pointerInput(rendered, contextText, paragraphIndex) {
            fun pick(position: androidx.compose.ui.geometry.Offset): ReaderWordSelection? {
                val result = layout ?: return null
                if (result.placeholderRects.any { it?.contains(position) == true }) return null
                val nearest = result.getOffsetForPosition(position)
                // The closest caret can be AFTER the touched character (right half of a glyph).
                // Check its neighbours, but still reject whitespace outside the actual text.
                val offset = listOf(nearest, nearest - 1, nearest + 1).firstOrNull {
                    it in rendered.text.indices && result.getBoundingBox(it).contains(position)
                } ?: return null
                val originalOffset = rendered.sourceCharacter(offset) ?: return null
                val picked = selectionAt(contextText, originalOffset) ?: return null
                val range = ENGLISH_WORD.findAll(contextText).first { originalOffset in it.range }.range
                val start = range.first.coerceAtLeast(rendered.sourceStart)
                val end = (range.last + 1).coerceAtMost(rendered.sourceEnd)
                return ReaderWordSelection(picked.copy(word = contextText.substring(start, end)), paragraphIndex, start, end)
            }
            detectTapGestures(onTap = { position ->
                val note = if (!hasSelection && latestOnOpenComments != null) layout?.placeholderRects
                    ?.indexOfFirst { it?.contains(position) == true }?.takeIf { it >= 0 }?.let { rendered.notes.getOrNull(it) }
                    else null
                if (note != null) latestOnOpenComments?.invoke(note.comments) else latestOnClearSelection()
            },
                onLongPress = { position -> pick(position)?.let(latestOnSelection) })
        })
}
