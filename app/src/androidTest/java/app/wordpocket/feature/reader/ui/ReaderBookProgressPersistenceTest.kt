package app.wordpocket.feature.reader.ui

import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.MainActivity
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.library.epub.createReaderTestBook
import app.wordpocket.feature.reader.model.ReaderPreferences
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReaderBookProgressPersistenceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun chapterNavigationPersistsAndOldChapterCannotOverwriteIt() {
        val store = (compose.activity.application as WordPocketApp).bookStore
        val settings = store.settings()
        val file = createReaderTestBook(compose.activity, "Book progress ${UUID.randomUUID()}")
        val row = store.import(Uri.fromFile(file))
        fun model() = ViewModelProvider(compose.activity)[ReaderViewModel::class.java]
        try {
            compose.runOnUiThread {
                model().settings(ReaderPreferences(pageAnimation = "none"))
                model().open(row)
            }
            waitForPages()
            assertEquals(0.0, percent(), .1)
            val firstPosition = store.position(row.id)
            compose.runOnUiThread { model().chapter(1) }
            waitForPages()
            val lastChapterPercent = percent()
            assertTrue(lastChapterPercent > 0.0)
            compose.onNodeWithTag("reader-chapter-title").assertTextEquals("2/2 · Second chapter")
            compose.onNodeWithText("This is the second chapter.").assertIsDisplayed()
            val lastPosition = store.position(row.id)
            assertEquals(1, lastPosition.chapter)
            // A late passive update from the disposed chapter must not undo explicit navigation.
            compose.runOnUiThread { model().savePosition(firstPosition) }
            assertEquals(lastPosition, store.position(row.id))
            compose.activityRule.scenario.recreate()
            waitForPages()
            assertEquals(lastChapterPercent, percent(), .0)
            assertEquals(lastPosition, store.position(row.id))
            compose.runOnUiThread { model().chapter(0) }
            waitForPages()
            assertEquals(0.0, percent(), .1)
            assertEquals(firstPosition, store.position(row.id))
            compose.onNodeWithTag("reader-page").performTouchInput { swipeUp() }
            val readingPercent = percent()
            assertTrue(readingPercent > 0.0)
            val exactPosition = store.position(row.id)
            compose.runOnUiThread { model().settings(ReaderPreferences(fontSize = 32, pageAnimation = "none")) }
            waitForPages()
            assertEquals(readingPercent, percent(), .0)
            assertEquals(exactPosition, store.position(row.id))
            compose.onNodeWithTag("reader-progress").assertHasNoClickAction().performTouchInput { click() }
            assertEquals(exactPosition, store.position(row.id))
        } finally {
            compose.runOnUiThread { model().closeBook(); model().settings(settings) }
            store.delete(row.id)
            file.delete()
        }
    }

    private fun waitForPages() = compose.waitUntil(10_000) {
        compose.onAllNodesWithTag("reader-progress").fetchSemanticsNodes().isNotEmpty()
    }

    private fun percent() = compose.onNodeWithTag("reader-progress").fetchSemanticsNode()
        .config[SemanticsProperties.Text].single().text.removeSuffix("%").replace(',', '.').toDouble()
}
