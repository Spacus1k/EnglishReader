package app.wordpocket.feature.reader.ui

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
import app.wordpocket.feature.translation.model.Translation
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.translation.model.TranslationResult
import app.wordpocket.feature.favorites.model.VocabularyItem
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.wordpocket.feature.translation.model.TranslateState
import app.wordpocket.core.ui.theme.readerSheetColor
import app.wordpocket.core.ui.theme.WordPocketTheme

@RunWith(AndroidJUnit4::class)
class ReaderWordSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun referenceStyleSheetSavesLocalWordOnceAndBackDismissesIt() {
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
        compose.onNodeWithTag("reader-sheet-pronunciation", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("reader-sheet-drag-handle").assertIsDisplayed()
        compose.onNodeWithText("Произнести").assertIsDisplayed()
        compose.onNodeWithText("Сохранить").assertIsDisplayed()
        compose.onNodeWithText("Перевод предложения").assertDoesNotExist()
        compose.onNodeWithText("Закрыть").assertDoesNotExist()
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

    @Test fun shortScreenAndLargeTextKeepActionsVisibleAndTextScrollable() {
        val state = mutableStateOf(TranslateState(source = "world", needsModel = true))
        compose.setContent {
            val density = LocalDensity.current
            val shortScreen = Configuration(LocalConfiguration.current).apply { screenHeightDp = 420 }
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f),
                LocalConfiguration provides shortScreen) {
                WordPocketTheme {
                    ReaderWordSheet(state.value, emptySet(), onSave = {}, onDismiss = {}, onDetails = {}, onRetry = {})
                }
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("IPA · US  /ˈwɝɫd/").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reader-sheet-save").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        compose.onNodeWithTag("reader-sheet-speak").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        assertTextFits("reader-sheet-word")
        assertTextFits("reader-sheet-translation")
        assertTextFits("reader-sheet-pronunciation")
        assertTextFits("reader-sheet-retry")
        val word = compose.onNodeWithTag("reader-sheet-word", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val pronunciation = compose.onNodeWithTag("reader-sheet-pronunciation", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val translation = compose.onNodeWithTag("reader-sheet-translation", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val retry = compose.onNodeWithTag("reader-sheet-retry").getUnclippedBoundsInRoot()
        assertTrue("Transcription must not overlap the selected text", word.bottom <= pronunciation.top)
        assertTrue("Translation must not overlap the transcription", pronunciation.bottom <= translation.top)
        assertTrue("Model hint must not overlap the translation", translation.bottom <= retry.top)
        compose.runOnIdle { state.value = TranslateState(source = "world", error = "Ошибка") }
        assertTextFits("reader-sheet-translation")
        assertTextFits("reader-sheet-retry")
    }

    private fun assertTextFits(tag: String) {
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true)
        node.performScrollTo()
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
        compose.onNodeWithTag("reader-sheet-pronunciation", useUnmergedTree = true).assertIsDisplayed()
    }

    private fun result() = TranslateState(source = "reading", result = TranslationResult(
        Translation("reading", "чтение", "", "", "", emptyList()), true, TranslationEngine.LOCAL))

    @Test fun onlineSheetShowsResultWithoutConfirmationAndCanSave() {
        val state = TranslateState(source = "reading", engine = TranslationEngine.GOOGLE_ONLINE,
            result = TranslationResult(Translation("reading", "чтение", "", "", "", emptyList()), false, TranslationEngine.GOOGLE_ONLINE))
        var saved: VocabularyItem? = null
        compose.setContent { WordPocketTheme {
            ReaderWordSheet(state, emptySet(), onSave = { saved = it }, onDismiss = {}, onDetails = {}, onRetry = {})
        } }
        compose.onNodeWithText("Разрешить онлайн-перевод?").assertDoesNotExist()
        compose.onNodeWithText("Неизвестный переводчик · онлайн").assertIsDisplayed()
        compose.onNodeWithTag("reader-sheet-translation", useUnmergedTree = true).assertTextEquals("чтение")
        compose.onNodeWithTag("reader-sheet-save").assertIsEnabled().performClick()
        assertEquals("google-online", saved!!.provider)
    }

    @Test fun longSelectionIsNotEllipsizedExamplesAreOmittedAndSpeechUsesEntireSource() {
        val source = "He carried his own low temperature always about with him; he iced his office in the dog-days, " +
            "and didn't thaw it one degree at Christmas."
        val translated = "Он всегда носил с собой свою собственную низкую температуру; в самые жаркие дни он охлаждал свой кабинет, " +
            "а на Рождество не повышал температуру ни на один градус."
        var spoken: String? = null
        compose.setContent { WordPocketTheme {
            ReaderWordSheet(TranslateState(source = source, result = TranslationResult(
                Translation(source, translated, "", "Do not show this example.", "Не показывать этот пример.", emptyList()),
                false, TranslationEngine.GOOGLE_ONLINE)), emptySet(), onSave = {}, onDismiss = {}, onDetails = {}, onRetry = {},
                onSpeak = { spoken = it })
        } }
        compose.onNodeWithText("Do not show this example.").assertDoesNotExist()
        compose.onNodeWithText("Не показывать этот пример.").assertDoesNotExist()
        compose.onNodeWithText("Перевод").assertDoesNotExist()
        compose.onNodeWithText("Перевести предложение").assertDoesNotExist()
        assertTextFits("reader-sheet-word")
        assertTextFits("reader-sheet-translation")
        compose.onNodeWithTag("reader-sheet-save").assertIsDisplayed()
        compose.onNodeWithTag("reader-sheet-speak").assertIsDisplayed().performClick()
        assertEquals(source, spoken)
        val speak = compose.onNodeWithTag("reader-sheet-speak").getUnclippedBoundsInRoot()
        val save = compose.onNodeWithTag("reader-sheet-save").getUnclippedBoundsInRoot()
        assertTrue("Save stays to the right of speech", speak.right <= save.left)
    }
}
