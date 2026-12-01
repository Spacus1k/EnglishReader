package app.wordpocket.feature.reader.ui

import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.MainActivity
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.reader.model.ReadingPosition
import app.wordpocket.feature.reader.selection.TextAnchor
import app.wordpocket.feature.library.epub.createReaderTestBook
import app.wordpocket.feature.reader.selection.textSelection
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReaderCommentDetailTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun commentCardOpensSharedDetailsAndBackReturnsToPopupWithoutMovingReadingPosition() {
        val store = (compose.activity.application as WordPocketApp).bookStore
        val file = createReaderTestBook(compose.activity, "Reader note details ${UUID.randomUUID()}")
        val book = store.import(Uri.fromFile(file))
        val chapter = store.read(book.id).chapters[0]
        val paragraph = chapter.paragraphs.indexOfFirst { "reading" in it.text }
        val start = chapter.paragraphs[paragraph].text.indexOf("reading")
        store.saveComment(book.id, 0,
            textSelection(chapter, TextAnchor(paragraph, start), TextAnchor(paragraph, start + 7))!!, "Комментарий в попапе")
        val comment = store.comments(book.id).single()
        store.savePosition(book.id, ReadingPosition(chapter = 1))
        try {
            compose.runOnUiThread { ViewModelProvider(compose.activity)[ReaderViewModel::class.java].open(book) }
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-progress").fetchSemanticsNodes().isNotEmpty() }
            val previousPosition = store.position(book.id)
            compose.onNodeWithTag("reader-menu-button").performClick()
            compose.onNodeWithTag("reader-comments").performClick()
            compose.onNodeWithText("Открыть / изменить").assertDoesNotExist()
            compose.onNodeWithTag("reader-comment-${comment.id}").performClick()
            compose.onNodeWithTag("note-detail-screen").assertIsDisplayed()
            compose.onNodeWithTag("reader-header").assertDoesNotExist()
            compose.onNodeWithTag("main-navigation").assertDoesNotExist()
            compose.onNodeWithTag("note-detail-comment").assertTextEquals(comment.note)
            compose.onNodeWithTag("note-excerpt", useUnmergedTree = true).assertTextEquals(comment.excerpt)
            compose.onNodeWithTag("note-detail-copy").performScrollTo().assertIsEnabled()
            compose.onNodeWithTag("note-detail-share").performScrollTo().assertIsEnabled()
            assertEquals(previousPosition, store.position(book.id))
            compose.activityRule.scenario.recreate()
            compose.onNodeWithTag("note-detail-screen").assertIsDisplayed()
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("reader-comment-${comment.id}").assertIsDisplayed()
            assertEquals(previousPosition, store.position(book.id))
            compose.onNodeWithTag("reader-comment-${comment.id}").performClick()
            compose.onNodeWithTag("note-detail-edit").performScrollTo().performClick()
            compose.onNodeWithTag("note-draft").performTextReplacement("Отредактировано в деталях")
            compose.onNodeWithTag("note-save").performScrollTo().performClick()
            compose.waitUntil(10_000) { store.comments(book.id).single().note == "Отредактировано в деталях" }
            compose.onNodeWithTag("note-detail-comment").performScrollTo().assertTextEquals("Отредактировано в деталях")
            compose.onNodeWithTag("note-open-book").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-progress").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("note-detail-screen").assertDoesNotExist()
            assertEquals(0, store.position(book.id).chapter)
            compose.onNodeWithTag("reader-note-marker-${comment.id}", useUnmergedTree = true).performClick()
            compose.onNodeWithTag("note-detail-screen").assertIsDisplayed()
            compose.onNodeWithTag("favorite-detail-back").assertContentDescriptionEquals("Вернуться к книге")
            compose.onNodeWithTag("favorite-detail-back").performClick()
            compose.onNodeWithTag("reader-header").assertIsDisplayed()
        } finally { store.delete(book.id); file.delete() }
    }
}
