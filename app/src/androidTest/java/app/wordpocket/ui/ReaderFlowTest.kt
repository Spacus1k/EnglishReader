package app.wordpocket.ui

import android.net.Uri
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.wordpocket.MainActivity
import app.wordpocket.WordPocketApp
import app.wordpocket.data.LOCAL_CACHE_KEY
import app.wordpocket.data.Translation
import app.wordpocket.data.VocabularyDatabase
import app.wordpocket.reader.createReaderTestBook
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun epubWordTapSavesRealSentenceAndReadingPosition() {
        val preferences = (compose.activity.application as WordPocketApp).repository.translationPreferences
        preferences.select(app.wordpocket.data.TranslationEngine.LOCAL)
        val store = (compose.activity.application as WordPocketApp).bookStore
        val file = createReaderTestBook(compose.activity, "Reader UI ${java.util.UUID.randomUUID()}")
        val row = store.import(Uri.fromFile(file))
        val database = VocabularyDatabase(compose.activity)
        database.cache(Translation("reading", "чтение", "", "", "", emptyList()), LOCAL_CACHE_KEY)
        database.cache(Translation("reading a book", "читаю книгу", "", "", "", emptyList()), LOCAL_CACHE_KEY)
        database.cache(Translation("I am reading a book.", "Я читаю книгу.", "", "", "", emptyList()), LOCAL_CACHE_KEY)
        try {
            compose.onNodeWithText("Словарь").performClick()
            compose.onNodeWithText("Читать", useUnmergedTree = true).performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(row.title).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Читать книгу").performClick()
            compose.onNodeWithTag("main-navigation").assertDoesNotExist()
            compose.onNodeWithTag("main-screen-title").assertDoesNotExist()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-page-number").fetchSemanticsNodes().isNotEmpty() }
            val paragraph = compose.onNodeWithText("Hello world. I am reading a book.")
            paragraph.assertIsDisplayed()
            compose.onNodeWithTag("settings-loading").assertDoesNotExist()
            compose.onNodeWithTag("reader-loading").assertDoesNotExist()
            val layouts = mutableListOf<TextLayoutResult>()
            paragraph.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val position = layouts.single().getBoundingBox("Hello world. I am ".length + 2).center
            paragraph.performTouchInput { click(position) }
            compose.onNodeWithTag("reader-word-sheet").assertDoesNotExist()
            compose.onNodeWithTag("selection-start-handle").assertIsDisplayed()
            compose.onNodeWithTag("selection-end-handle").assertIsDisplayed()
            compose.onNodeWithTag("selection-translate").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("чтение").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("reader-word-sheet").assertIsDisplayed()
            compose.onNodeWithTag("reader-sheet-word", useUnmergedTree = true).assertTextEquals("reading")
            compose.waitUntil(5_000) { compose.onAllNodesWithText("IPA · US  /ˈɹɛdɪŋ/, /ˈɹidɪŋ/").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("reader-sheet-save").performClick()
            compose.waitUntil(10_000) { database.words().any { it.item.word == "reading" } }
            assertEquals("I am reading a book.", database.words().first { it.item.word == "reading" }.context)
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Уже в словаре").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("reader-sheet-save").assertIsNotEnabled()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-word-sheet").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("reader-selection-actions").assertIsDisplayed()
            val handle = compose.onNodeWithTag("selection-end-handle").fetchSemanticsNode().boundsInRoot
            val page = compose.onNodeWithTag("reader-page")
            val pageBounds = page.fetchSemanticsNode().boundsInRoot
            val targetBox = layouts.single().getBoundingBox("Hello world. I am reading a ".length + 1)
            val target = paragraph.fetchSemanticsNode().boundsInRoot.topLeft + targetBox.center
            val delta = target - Offset(handle.center.x, handle.top - targetBox.height / 2)
            page.performTouchInput {
                down(handle.center - pageBounds.topLeft)
                (1..12).forEach { step -> moveTo(handle.center - pageBounds.topLeft + delta * (step / 12f), delayMillis = 24) }
                up()
            }
            compose.onNodeWithTag("selection-collocations").performClick()
            compose.onNodeWithText("Сочетаемость в SKELL").assertIsDisplayed()
            compose.onNodeWithText("book", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText("Отмена").performClick()
            compose.onNodeWithTag("selection-translate").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("читаю книгу").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("reader-sheet-word", useUnmergedTree = true).assertTextEquals("reading a book")
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader-word-sheet").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("selection-clear").performClick()
            paragraph.performTouchInput { longClick(position) }
            compose.onNodeWithTag("selection-translate").performClick()
            compose.onNodeWithTag("reader-sheet-word", useUnmergedTree = true).performClick()
            compose.onNodeWithText("Перевести предложение").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Я читаю книгу.").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Вернуться к книге").performScrollTo().performClick()
            compose.onNodeWithTag("selection-comment").performClick()
            compose.onNodeWithTag("comment-excerpt").assertTextEquals("reading")
            compose.onNodeWithTag("comment-draft").performTextInput("Заметка из книги")
            compose.onNodeWithTag("comment-save").performClick()
            compose.waitUntil(5_000) { store.comments(row.id).size == 1 }
            compose.onNodeWithTag("selection-clear").performClick()
            compose.onNodeWithTag("reader-comments").performClick()
            compose.onNodeWithText("Заметка из книги").assertIsDisplayed()
            val commentId = store.comments(row.id).single().id
            compose.onNodeWithTag("comment-edit-$commentId").performClick()
            compose.onNodeWithTag("comment-draft").performTextReplacement("Изменённая заметка")
            compose.onNodeWithTag("comment-save").performClick()
            compose.waitUntil(5_000) { store.comments(row.id).single().note == "Изменённая заметка" }
            compose.onNodeWithText("Закрыть").performClick()
            compose.onNodeWithText("Вид текста").performClick()
            compose.onNodeWithText("A+").performClick()
            compose.onNodeWithText("Тёмная тема").performClick()
            compose.onNodeWithText("Готово").performClick()
            compose.onNodeWithText("Разделы").performClick()
            compose.onNodeWithText("2. Second chapter").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-page-number").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("This is the second chapter.").assertIsDisplayed()
            compose.onNodeWithText("Библиотека").performClick()
            compose.onNodeWithTag("main-navigation").assertIsDisplayed()
            compose.onNodeWithText("Продолжить чтение").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-page-number").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("main-navigation").assertDoesNotExist()
            compose.onNodeWithText("This is the second chapter.").assertIsDisplayed()
            assertEquals(1, store.position(row.id).chapter)
            compose.onNodeWithTag("reader-comments").performClick()
            compose.onNodeWithText("Изменённая заметка").assertIsDisplayed()
            compose.onNodeWithTag("comment-edit-$commentId").performClick()
            compose.onNodeWithTag("comment-delete").performScrollTo().performClick()
            compose.waitUntil(5_000) { store.comments(row.id).isEmpty() }
            compose.onNodeWithText("Закрыть").performClick()
            compose.onNodeWithText("Разделы").performClick()
            compose.onNodeWithText("1. First chapter").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-page-number").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("reader-page").performTouchInput { swipeUp() }
            compose.waitUntil(10_000) { store.position(row.id).paragraph > 2 }
            val saved = store.position(row.id)
            val pageNumber = compose.onNodeWithTag("reader-page-number").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
            compose.onNodeWithText("Библиотека").performClick()
            assertEquals(saved, store.position(row.id))
            compose.onNodeWithText("Продолжить чтение").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-page-number").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("reader-page-number").assertTextEquals(pageNumber)
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("main-navigation").assertIsDisplayed()
            compose.onNodeWithText("Мои книги").assertIsDisplayed()
        } finally {
            preferences.select(app.wordpocket.data.TranslationEngine.GOOGLE_ONLINE, consent = true)
            store.delete(row.id)
            store.saveSettings(app.wordpocket.reader.ReaderPreferences())
            database.words().filter { it.item.word == "reading" }.forEach { database.delete(it.id) }
            database.writableDatabase.delete("translations", "source = ? AND model = ?", arrayOf("reading", LOCAL_CACHE_KEY))
            database.writableDatabase.delete("translations", "source = ? AND model = ?", arrayOf("reading a book", LOCAL_CACHE_KEY))
            database.writableDatabase.delete("translations", "source = ? AND model = ?", arrayOf("I am reading a book.", LOCAL_CACHE_KEY))
            database.close()
            file.delete()
        }
    }
}
