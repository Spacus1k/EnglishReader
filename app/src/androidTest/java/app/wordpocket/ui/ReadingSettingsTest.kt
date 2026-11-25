package app.wordpocket.ui

import android.net.Uri
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.MainActivity
import app.wordpocket.WordPocketApp
import app.wordpocket.reader.ReaderPreferences
import app.wordpocket.reader.createReaderTestBook
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadingSettingsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun settingsCategoriesPersistAndPagerSupportsBothAxesVolumeAndFold() {
        val store = (compose.activity.application as WordPocketApp).bookStore
        val file = createReaderTestBook(compose.activity, "Reading settings ${java.util.UUID.randomUUID()}")
        val row = store.import(Uri.fromFile(file))
        try {
            compose.onNodeWithText("Настройки").performClick()
            compose.onNodeWithTag("settings-category-translation").assertIsDisplayed()
            compose.onNodeWithTag("settings-category-interface").assertIsDisplayed().performClick()
            compose.onNodeWithText("A+").performClick()
            assertEquals(22, store.settings().fontSize)
            compose.onNodeWithText("← Настройки").performClick()
            compose.onNodeWithTag("settings-category-reading").assertIsDisplayed().performClick()
            compose.onNodeWithText("Горизонтальный").performClick()
            compose.onNodeWithTag("reading-volume-keys").performClick()
            compose.onNodeWithText("Без анимации").performScrollTo().performClick()
            assertEquals("horizontal", store.settings().readingMode)
            assertTrue(store.settings().volumeKeys)
            assertEquals("none", store.settings().pageAnimation)
            compose.runOnUiThread { assertNull(compose.activity.readerVolumeHandler) }
            compose.onNodeWithText("Читать").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(row.title).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Читать книгу").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-page-number").fetchSemanticsNodes().isNotEmpty() }
            val first = number()
            compose.onNodeWithText("← Назад").assertDoesNotExist()
            compose.onNodeWithText("Далее →").assertDoesNotExist()
            compose.onNodeWithTag("reader-page").performTouchInput { swipeUp() }
            compose.onNodeWithTag("reader-page-number").assertTextEquals(first)
            compose.onNodeWithTag("reader-page").performTouchInput { swipeLeft() }
            assertNotEquals(first, number())
            compose.onNodeWithTag("reader-page").performTouchInput { swipeRight() }
            compose.onNodeWithTag("reader-page-number").assertTextEquals(first)
            sendVolume(KeyEvent.KEYCODE_VOLUME_DOWN)
            assertNotEquals(first, number())
            sendVolume(KeyEvent.KEYCODE_VOLUME_UP)
            compose.onNodeWithTag("reader-page-number").assertTextEquals(first)
            compose.onNodeWithText("Вид текста").performClick()
            compose.waitForIdle()
            compose.runOnUiThread { assertNull(compose.activity.readerVolumeHandler) }
            compose.onNodeWithText("Готово").performClick()
            compose.onNodeWithText("Библиотека").performClick()
            compose.waitForIdle()
            compose.runOnUiThread { assertNull(compose.activity.readerVolumeHandler) }
            compose.onNodeWithText("Настройки").performClick()
            compose.onNodeWithTag("settings-category-reading").performClick()
            compose.onNodeWithText("Вертикальный").performClick()
            compose.onNodeWithText("Переворот страницы").performScrollTo().performClick()
            compose.onNodeWithText("Читать").performClick()
            compose.onNodeWithText("Продолжить чтение").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-page-number").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("reader-page").performTouchInput {
                down(Offset(width * .9f, height * .9f))
                moveTo(Offset(width * .7f, height * .7f))
            }
            compose.onNodeWithTag("reader-fold").assertIsDisplayed()
            compose.onNodeWithTag("reader-page").performTouchInput { up() }
            compose.waitUntil(10_000) { number() != first }
            val second = number()
            // A short drag returns the sheet instead of accidentally changing the page.
            compose.onNodeWithTag("reader-page").performTouchInput {
                down(Offset(width * .9f, height * .9f))
                moveTo(Offset(width * .88f, height * .85f))
                up()
            }
            compose.onNodeWithTag("reader-page-number").assertTextEquals(second)
            sendVolume(KeyEvent.KEYCODE_VOLUME_UP)
            compose.waitUntil(10_000) { number() == first }
        } finally {
            store.delete(row.id)
            store.saveSettings(ReaderPreferences())
            file.delete()
        }
    }

    private fun number() = compose.onNodeWithTag("reader-page-number").fetchSemanticsNode()
        .config[SemanticsProperties.Text].single().text

    private fun sendVolume(key: Int) {
        compose.runOnUiThread {
            assertNotNull(compose.activity.readerVolumeHandler)
            assertTrue(compose.activity.onKeyDown(key, KeyEvent(KeyEvent.ACTION_DOWN, key)))
            assertTrue(compose.activity.onKeyUp(key, KeyEvent(KeyEvent.ACTION_UP, key)))
        }
        compose.waitForIdle()
    }
}
