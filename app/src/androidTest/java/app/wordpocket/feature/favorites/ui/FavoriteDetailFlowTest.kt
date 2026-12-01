package app.wordpocket.feature.favorites.ui

import android.app.Activity
import android.app.Instrumentation
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.wordpocket.MainActivity
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.favorites.data.VocabularyDatabase
import app.wordpocket.feature.favorites.model.VocabularyItem
import app.wordpocket.feature.favorites.model.SavedWord
import app.wordpocket.feature.reader.model.ReadingPosition
import app.wordpocket.feature.reader.selection.TextAnchor
import app.wordpocket.feature.library.epub.createReaderTestBook
import app.wordpocket.feature.reader.selection.textSelection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import app.wordpocket.core.ui.theme.WordPocketTheme

@RunWith(AndroidJUnit4::class)
class FavoriteDetailFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as WordPocketApp

    @Test fun wordDetailsUseAllBundledPronunciationVariantsAndSpeakAction() {
        val word = SavedWord(1, VocabularyItem("reading", "чтение", "", "", ""), "", 0)
        val expected = runBlocking { app.pronunciations.lookup("reading") }!!
        compose.activity.setContent { WordPocketTheme { SavedWordDetailScreen(word, onBack = {}) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(expected).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("word-detail-pronunciation").assertTextEquals(expected)
        assertPlayIconAlignment()
        compose.onNodeWithText("Произнести").assertDoesNotExist()
        compose.onNodeWithTag("word-detail-speak").assertContentDescriptionEquals("Произнести «reading»")
        compose.onNodeWithTag("word-detail-speak").performClick()
        assertSharedText("word-detail-share", "reading\n$expected\nчтение")
    }

    @Test fun wordOpensAsScreenCopiesSharesAndReturnsToSearchAfterRecreation() {
        val source = "detail word ${UUID.randomUUID()}"
        val database = VocabularyDatabase(compose.activity)
        database.save(VocabularyItem(source, "полный перевод", "", "", "", "google-online"), "Original sentence")
        val word = database.words().first { it.item.word == source }
        runBlocking { app.repository.refreshWords() }
        try {
            compose.onNodeWithTag("navigation-vocabulary").performClick()
            compose.onNodeWithTag("vocabulary-search").performTextInput(source)
            compose.onNodeWithTag("vocabulary-word-${word.id}").performClick()
            compose.onNodeWithTag("word-detail-screen").assertIsDisplayed()
            compose.onNodeWithTag("main-navigation").assertDoesNotExist()
            compose.onNodeWithTag("favorites-pager").assertDoesNotExist()
            compose.onNodeWithTag("word-detail-word").assertTextEquals(source)
            assertPlayIconAlignment()
            compose.onNodeWithTag("word-detail-translation").assertTextEquals("полный перевод")
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Транскрипция не найдена").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("word-detail-speak").assertIsEnabled()
            compose.activityRule.scenario.recreate()
            compose.onNodeWithTag("word-detail-screen").assertIsDisplayed()
            compose.onNodeWithTag("word-detail-copy").performScrollTo().performClick()
            compose.runOnIdle { assertEquals(source, clipboardText()) }
            assertSharedText("word-detail-share", "$source\nполный перевод")
            compose.onNodeWithTag("favorite-detail-back").performClick()
            compose.onNodeWithTag("main-navigation").assertIsDisplayed()
            compose.onNodeWithTag("vocabulary-search").assertTextContains(source)
            compose.onNodeWithTag("vocabulary-word-${word.id}").performTouchInput { longClick() }
            compose.onNodeWithTag("vocabulary-selection-toolbar").assertIsDisplayed()
            compose.onNodeWithTag("vocabulary-word-${word.id}").performClick()
            compose.onNodeWithTag("word-detail-screen").assertDoesNotExist()
        } finally {
            database.delete(word.id)
            database.close()
            runBlocking { app.repository.refreshWords() }
        }
    }

    @Test fun commentScreenCopiesSharesEditsAndNavigatesToOriginalFragment() {
        val store = app.bookStore
        val file = createReaderTestBook(compose.activity, "Note detail ${UUID.randomUUID()}")
        val row = store.import(Uri.fromFile(file))
        val chapter = store.read(row.id).chapters[0]
        val paragraph = chapter.paragraphs.indexOfFirst { "reading" in it.text }
        val offset = chapter.paragraphs[paragraph].text.indexOf("reading")
        store.saveComment(row.id, 0, textSelection(chapter, TextAnchor(paragraph, offset), TextAnchor(paragraph, offset + 7))!!,
            "Комментарий для проверки")
        val comment = store.comments(row.id).single()
        val previousPosition = ReadingPosition(chapter = 1)
        store.savePosition(row.id, previousPosition)
        try {
            compose.onNodeWithTag("navigation-vocabulary").performClick()
            compose.onNodeWithTag("collection-tab-notes").performClick()
            compose.onNodeWithTag("notes-search").performTextInput(row.title)
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("note-${comment.id}").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("note-${comment.id}").performClick()
            compose.onNodeWithTag("note-detail-screen").assertIsDisplayed()
            compose.onNodeWithTag("main-navigation").assertDoesNotExist()
            compose.onNodeWithTag("note-detail-comment").assertTextEquals(comment.note)
            compose.onNodeWithTag("note-excerpt", useUnmergedTree = true).assertTextEquals("reading")
            assertEquals(previousPosition, store.position(row.id))
            compose.activityRule.scenario.recreate()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("note-detail-screen").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("note-detail-copy").performScrollTo().performClick()
            compose.runOnIdle { assertEquals(comment.note, clipboardText()) }
            assertSharedText("note-detail-share", "${comment.note}\n\n«reading»\n${row.title} · Раздел 1")
            compose.onNodeWithTag("favorite-detail-back").performClick()
            compose.onNodeWithTag("collection-tab-notes").assertIsSelected()
            compose.onNodeWithTag("notes-search").assertTextContains(row.title)
            compose.onNodeWithTag("note-${comment.id}").performClick()
            compose.onNodeWithTag("note-detail-edit").performScrollTo().performClick()
            compose.onNodeWithTag("note-draft").performTextReplacement("Изменённый комментарий")
            compose.onNodeWithTag("note-open-book").performScrollTo().assertIsNotEnabled()
            compose.activityRule.scenario.recreate()
            compose.onNodeWithTag("note-draft").performScrollTo().assertTextContains("Изменённый комментарий")
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("note-discard-confirm").assertIsDisplayed()
            compose.onNodeWithTag("note-discard-cancel").performClick()
            compose.onNodeWithTag("note-save").performScrollTo().performClick()
            compose.waitUntil(10_000) { store.comments(row.id).single().note == "Изменённый комментарий" }
            compose.onNodeWithTag("note-detail-comment").performScrollTo().assertTextEquals("Изменённый комментарий")
            compose.onNodeWithTag("note-open-book").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-progress").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("note-detail-screen").assertDoesNotExist()
            compose.onNodeWithTag("reader-book-title").assertTextEquals(row.title)
            assertEquals(0, store.position(row.id).chapter)
            // Pagination saves the page start, which can precede the comment's paragraph.
            // The inline note marker inserts a placeholder after "reading" in rendered text.
            compose.onNodeWithText("Hello world. I am reading", substring = true).assertIsDisplayed()
        } finally { store.delete(row.id); file.delete() }
    }

    @Test fun failedFragmentNavigationKeepsCommentScreenAndPreviousReadingPosition() {
        val store = app.bookStore
        val file = createReaderTestBook(compose.activity, "Missing note ${UUID.randomUUID()}")
        val row = store.import(Uri.fromFile(file))
        val chapter = store.read(row.id).chapters[0]
        val paragraph = chapter.paragraphs.indexOfFirst { "reading" in it.text }
        val offset = chapter.paragraphs[paragraph].text.indexOf("reading")
        store.saveComment(row.id, 0, textSelection(chapter, TextAnchor(paragraph, offset), TextAnchor(paragraph, offset + 7))!!,
            "Комментарий с удалённой привязкой")
        val comment = store.comments(row.id).single()
        val previousPosition = ReadingPosition(chapter = 1)
        store.savePosition(row.id, previousPosition)
        try {
            compose.onNodeWithTag("navigation-vocabulary").performClick()
            compose.onNodeWithTag("collection-tab-notes").performClick()
            compose.onNodeWithTag("notes-search").performTextInput(row.title)
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("note-${comment.id}").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("note-${comment.id}").performClick()
            store.deleteComment(row.id, comment.id)
            compose.onNodeWithTag("note-open-book").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("note-navigation-error").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("note-detail-screen").assertIsDisplayed()
            compose.onNodeWithTag("main-navigation").assertDoesNotExist()
            assertEquals(previousPosition, store.position(row.id))
            compose.onNodeWithTag("favorite-detail-back").performClick()
            compose.onNodeWithTag("main-navigation").assertIsDisplayed()
        } finally { store.delete(row.id); file.delete() }
    }

    private fun clipboardText(): String? = (compose.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .primaryClip?.getItemAt(0)?.text?.toString()

    private fun assertPlayIconAlignment() {
        val row = compose.onNodeWithTag("word-detail-heading").fetchSemanticsNode().boundsInRoot
        val word = compose.onNodeWithTag("word-detail-word").fetchSemanticsNode().boundsInRoot
        val play = compose.onNodeWithTag("word-detail-speak").fetchSemanticsNode().boundsInRoot
        assertEquals(row.right, play.right, 1f)
        assertEquals(row.center.y, play.center.y, 1f)
        assertEquals(word.center.y, play.center.y, 1f)
        assertTrue(play.left >= word.right)
    }

    private fun assertSharedText(tag: String, expected: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var shared: Intent? = null
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_CHOOSER) return null
                @Suppress("DEPRECATION")
                val send = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                shared = send
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            compose.onNodeWithTag(tag).performScrollTo().performClick()
            compose.runOnIdle {
                assertEquals(Intent.ACTION_SEND, shared?.action)
                assertEquals("text/plain", shared?.type)
                assertEquals(expected, shared?.getStringExtra(Intent.EXTRA_TEXT))
            }
        } finally { instrumentation.removeMonitor(monitor) }
    }
}
