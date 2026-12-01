package app.wordpocket.feature.reader.ui

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.wordpocket.core.ui.theme.WordPocketTheme

@RunWith(AndroidJUnit4::class)
class ReaderHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun actionsOnlyAppearInRightMenuAndEachChoiceClosesIt() {
        val expanded = mutableStateOf(false)
        val count = mutableStateOf(2)
        val actions = mutableListOf<String>()
        compose.setContent { WordPocketTheme {
            ReaderHeader("Test book", "1/2 · First chapter", count.value, expanded.value, { expanded.value = it },
                { actions += "library" }, { actions += "chapters" }, { actions += "appearance" }, { actions += "comments" })
        } }
        compose.onNodeWithTag("reader-book-title").assertTextEquals("Test book")
        compose.onNodeWithTag("reader-chapter-title").assertTextEquals("1/2 · First chapter")
        assertChapterPrimary()
        compose.onNodeWithText("Библиотека").assertDoesNotExist()
        compose.onNodeWithText("Разделы").assertDoesNotExist()
        compose.onNodeWithText("Вид текста").assertDoesNotExist()
        compose.onNodeWithTag("reader-comments").assertDoesNotExist()
        compose.onNodeWithTag("reader-menu-fullscreen").assertDoesNotExist()
        val menu = compose.onNodeWithTag("reader-menu-button").assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val title = compose.onNodeWithTag("reader-book-title").getUnclippedBoundsInRoot()
        assertTrue("Menu must stay to the right", title.right <= menu.getUnclippedBoundsInRoot().left)
        val items = listOf("reader-menu-library" to "Библиотека", "reader-menu-chapters" to "Разделы",
            "reader-menu-appearance" to "Вид текста", "reader-comments" to "Комментарии (2)",
            "reader-menu-fullscreen" to "Развернуть")
        listOf("reader-menu-library", "reader-menu-chapters", "reader-menu-appearance", "reader-comments").forEach { tag ->
            menu.performClick()
            compose.onNodeWithText("Комментарии (2)").assertIsDisplayed()
            items.forEach { (itemTag, text) ->
                val icon = compose.onNodeWithTag("$itemTag-icon", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
                val label = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertTrue("Icon must precede $text", icon.right <= label.left)
            }
            compose.onNodeWithTag(tag).assertIsDisplayed().performClick()
            compose.onNodeWithTag("reader-menu").assertDoesNotExist()
        }
        assertEquals(listOf("library", "chapters", "appearance", "comments"), actions)
        compose.runOnIdle { count.value = 3 }
        menu.performClick()
        compose.onNodeWithText("Комментарии (3)").assertIsDisplayed()
    }

    @Test fun fullscreenChoiceChangesLabelAndClosesMenuInBothDirections() {
        val expanded = mutableStateOf(false)
        val fullscreen = mutableStateOf(false)
        compose.setContent { WordPocketTheme {
            ReaderHeader("Test", "1/1 · Chapter", 0, expanded.value, { expanded.value = it }, {}, {}, {}, {},
                fullscreen.value, { fullscreen.value = it })
        } }
        compose.onNodeWithTag("reader-menu-button").performClick()
        compose.onNodeWithText("Развернуть").assertIsDisplayed().performClick()
        compose.onNodeWithTag("reader-menu").assertDoesNotExist()
        compose.runOnIdle { assertTrue(fullscreen.value) }
        compose.onNodeWithTag("reader-menu-button").performClick()
        compose.onNodeWithText("Развернуть").assertDoesNotExist()
        compose.onNodeWithText("Свернуть").assertIsDisplayed().performClick()
        compose.onNodeWithTag("reader-menu").assertDoesNotExist()
        compose.runOnIdle { assertFalse(fullscreen.value) }
    }

    @Test fun backDismissesMenuWithoutInvokingAnyAction() {
        val expanded = mutableStateOf(false)
        compose.setContent { WordPocketTheme {
            ReaderHeader("Test", "1/1 · Chapter", 0, expanded.value, { expanded.value = it },
                { fail("Back must not leave the book") }, {}, {}, {})
        } }
        compose.onNodeWithContentDescription("Меню книги").performClick()
        compose.onNodeWithTag("reader-menu").assertIsDisplayed()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithTag("reader-menu").assertDoesNotExist()
        compose.onNodeWithTag("reader-book-title").assertIsDisplayed()
    }

    @Test fun longTitlesAndLargeFontNeverOverlapBurgerOrPage() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                WordPocketTheme { Box(Modifier.width(280.dp)) {
                    ReaderHeader("A very long book title which cannot fit on a narrow screen",
                        "4/8 · A very long chapter title which wraps onto another line", 0, false, {}, {}, {}, {}, {})
                } }
            }
        }
        val header = compose.onNodeWithTag("reader-header").getUnclippedBoundsInRoot()
        val title = compose.onNodeWithTag("reader-book-title").assertIsDisplayed().getUnclippedBoundsInRoot()
        val chapter = compose.onNodeWithTag("reader-chapter-title").assertIsDisplayed().getUnclippedBoundsInRoot()
        val menu = compose.onNodeWithTag("reader-menu-button").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(chapter.bottom <= title.top)
        assertTrue(title.right <= menu.left && chapter.right <= menu.left)
        assertTrue(title.bottom <= header.bottom && menu.bottom <= header.bottom)
        assertChapterPrimary()
    }

    private fun assertChapterPrimary() {
        val chapter = compose.onNodeWithTag("reader-chapter-title")
        val book = compose.onNodeWithTag("reader-book-title")
        assertTrue("Chapter must precede book title", chapter.getUnclippedBoundsInRoot().bottom <= book.getUnclippedBoundsInRoot().top)
        val chapterLayout = mutableListOf<TextLayoutResult>()
        val bookLayout = mutableListOf<TextLayoutResult>()
        chapter.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(chapterLayout) }
        book.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(bookLayout) }
        assertTrue("Chapter must use a larger text style", chapterLayout.single().layoutInput.style.fontSize.value >
            bookLayout.single().layoutInput.style.fontSize.value)
    }
}
