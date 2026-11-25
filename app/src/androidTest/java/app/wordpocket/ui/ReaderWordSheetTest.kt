package app.wordpocket.ui

import android.view.KeyEvent
import android.content.res.Configuration
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toPixelMap
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.data.Translation
import app.wordpocket.data.TranslationEngine
import app.wordpocket.data.TranslationResult
import app.wordpocket.data.VocabularyItem
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderWordSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun compactSheetSavesLocalWordOnceAndBackDismissesIt() {
        val visible = mutableStateOf(true)
        val savedWords = mutableStateOf(emptySet<String>())
        var saved: VocabularyItem? = null
        var expectedHeight = 120.dp
        compose.setContent { WordPocketTheme {
            expectedHeight = (LocalConfiguration.current.screenHeightDp.dp * .15f).coerceAtLeast(120.dp) +
                with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
            if (visible.value) ReaderWordSheet(result(), savedWords.value, onSave = {
                saved = it
                savedWords.value = setOf("reading")
            }, onDismiss = { visible.value = false }, onDetails = {}, onRetry = {})
        } }
        compose.onNodeWithTag("reader-word-sheet").assertIsDisplayed().assertHeightIsAtLeast(expectedHeight)
        compose.onNodeWithTag("reader-sheet-word", useUnmergedTree = true).assertTextEquals("reading")
        compose.onNodeWithTag("reader-sheet-translation", useUnmergedTree = true).assertTextEquals("чтение")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("IPA · US  /ˈɹɛdɪŋ/, /ˈɹidɪŋ/").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reader-sheet-pronunciation").assertIsDisplayed()
        val lightPixels = compose.onNodeWithTag("reader-word-sheet").captureToImage().toPixelMap()
        assertEquals(readerSheetColor(androidx.compose.ui.graphics.Color(0xFFF7F8F2)), lightPixels[lightPixels.width / 2, 2])
        compose.onNodeWithContentDescription("powered by Google Translate").assertDoesNotExist()
        compose.onNodeWithContentDescription("Добавить слово в словарь").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Уже в словаре").assertIsNotEnabled()
        assertEquals("reading", saved!!.word)
        assertEquals("чтение", saved!!.translation)
        assertEquals("mlkit", saved!!.provider)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("reader-word-sheet").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun shortScreenAndLargeTextDoNotCompressTranslationRow() {
        val state = mutableStateOf(TranslateState(source = "world", needsModel = true))
        compose.setContent {
            val density = LocalDensity.current
            val shortScreen = Configuration(LocalConfiguration.current).apply { screenHeightDp = 240 }
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f),
                LocalConfiguration provides shortScreen) {
                WordPocketTheme {
                    ReaderWordSheet(state.value, emptySet(), onSave = {}, onDismiss = {}, onDetails = {}, onRetry = {})
                }
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("IPA · US  /ˈwɝɫd/").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reader-sheet-translation-row").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("reader-sheet-save").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        assertTextFits("reader-sheet-word")
        assertTextFits("reader-sheet-translation")
        assertTextFits("reader-sheet-pronunciation")
        assertTextFits("reader-sheet-retry")
        val row = compose.onNodeWithTag("reader-sheet-translation-row").getUnclippedBoundsInRoot()
        val pronunciation = compose.onNodeWithTag("reader-sheet-pronunciation").getUnclippedBoundsInRoot()
        val retry = compose.onNodeWithTag("reader-sheet-retry").getUnclippedBoundsInRoot()
        assertTrue("Transcription must not overlap the translation", row.bottom <= pronunciation.top)
        assertTrue("Model hint must not overlap the transcription", pronunciation.bottom <= retry.top)
        compose.runOnIdle { state.value = TranslateState(source = "world", error = "Ошибка") }
        assertTextFits("reader-sheet-translation")
        assertTextFits("reader-sheet-retry")
    }

    private fun assertTextFits(tag: String) {
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true)
        node.assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertFalse("$tag is vertically clipped", layout.didOverflowHeight)
        assertTrue("$tag loses text", (0 until layout.lineCount).none(layout::isLineEllipsized))
        assertTrue("$tag has insufficient height", with(compose.density) {
            val bounds = node.getUnclippedBoundsInRoot()
            (bounds.bottom - bounds.top).toPx() + 1f >= layout.size.height
        })
    }

    @Test fun loadingAndMissingModelCannotSaveAndDetailsRemainAccessible() {
        val state = mutableStateOf(TranslateState(source = "reading", loading = true))
        var details = 0
        var retries = 0
        compose.setContent { WordPocketTheme(darkTheme = true) {
            ReaderWordSheet(state.value, emptySet(), onSave = { fail("Cannot save without translation") },
                onDismiss = {}, onDetails = { details++ }, onRetry = { retries++ })
        } }
        compose.onNodeWithTag("reader-sheet-translation", useUnmergedTree = true).assertTextEquals("Переводим…")
        compose.onNodeWithTag("reader-sheet-save").assertIsNotEnabled()
        compose.runOnIdle { state.value = TranslateState(source = "reading", needsModel = true) }
        compose.onNodeWithTag("reader-sheet-translation", useUnmergedTree = true).assertTextEquals("Скачать модель")
        compose.onNodeWithTag("reader-sheet-save").assertIsNotEnabled()
        compose.onNodeWithText("Нажмите, чтобы настроить офлайн-перевод").performClick()
        assertEquals(1, details)
        compose.runOnIdle { state.value = TranslateState(source = "reading", error = "Ошибка") }
        compose.onNodeWithText("Повторить перевод").performClick()
        assertEquals(1, retries)
        compose.onNodeWithTag("reader-sheet-details").performClick()
        assertEquals(2, details)
        val darkPixels = compose.onNodeWithTag("reader-word-sheet").captureToImage().toPixelMap()
        assertEquals(readerSheetColor(androidx.compose.ui.graphics.Color(0xFF111813)), darkPixels[darkPixels.width / 2, 2])
        compose.runOnIdle { state.value = TranslateState(source = "zzzxxyyunknown") }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Транскрипция не найдена").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reader-sheet-pronunciation").assertIsDisplayed()
    }

    private fun result() = TranslateState(source = "reading", result = TranslationResult(
        Translation("reading", "чтение", "", "", "", emptyList()), true, TranslationEngine.LOCAL))

    @Test fun firstOnlineConsentIsAboveSheetAndDoesNotTranslateUntilAllowed() {
        val state = mutableStateOf(TranslateState(source = "reading", engine = TranslationEngine.GOOGLE_ONLINE, needsOnlineConsent = true))
        var allowed = false
        compose.setContent { WordPocketTheme {
            ReaderWordSheet(state.value, emptySet(), onSave = {}, onDismiss = {}, onDetails = {}, onRetry = {},
                onAllowOnline = { allowed = true; state.value = state.value.copy(needsOnlineConsent = false) },
                onCancelOnline = { state.value = state.value.copy(needsOnlineConsent = false) })
        } }
        compose.onNodeWithText("Разрешить онлайн-перевод?").assertIsDisplayed()
        assertFalse(allowed)
        compose.onNodeWithText("Разрешить и перевести").assertIsDisplayed().performClick()
        assertTrue(allowed)
        compose.onNodeWithText("Разрешить онлайн-перевод?").assertDoesNotExist()
        compose.onNodeWithText("Неизвестный переводчик · онлайн").assertIsDisplayed()
    }
}
