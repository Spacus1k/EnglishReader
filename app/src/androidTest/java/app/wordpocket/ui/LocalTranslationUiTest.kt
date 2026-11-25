package app.wordpocket.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.data.Translation
import app.wordpocket.data.TranslationEngine
import app.wordpocket.data.TranslationResult
import app.wordpocket.data.VocabularyItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalTranslationUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun localResultIsSaveableWhileGeminiHasFailed() {
        var saved: VocabularyItem? = null
        val translation = Translation("hello", "привет", "", "", "", emptyList())
        compose.setContent {
            MaterialTheme {
                TranslationContent(
                    TranslateState(source = "hello", result = TranslationResult(translation, false, TranslationEngine.LOCAL),
                        engine = TranslationEngine.GEMINI, error = "Gemini недоступен"),
                    emptySet(), onSave = { saved = it }, onRetry = {}, onSettings = {}, onExplain = {}, onDownload = {},
                )
            }
        }
        compose.onNodeWithText("привет").assertIsDisplayed()
        compose.onNodeWithText("Gemini недоступен").assertIsDisplayed()
        compose.onNodeWithText("Сохранить слово / выражение").performClick()
        assertNotNull(saved)
        assertEquals("mlkit", saved!!.provider)
        assertEquals("привет", saved!!.translation)
    }

    @Test fun downloadIsExplicitAndWifiOnlyByDefault() {
        var cellularAllowed: Boolean? = null
        compose.setContent { MaterialTheme { ModelDownloadContent(false) { cellularAllowed = it } } }
        assertNull(cellularAllowed)
        compose.onNodeWithText("Скачать модель EN → RU").performClick()
        assertEquals(false, cellularAllowed)
    }

    @Test fun downloadingDisablesDuplicateRequests() {
        compose.setContent { MaterialTheme { ModelDownloadContent(true) {} } }
        compose.onNodeWithText("Скачиваем модель…").assertIsNotEnabled()
    }

    @Test fun onlineResultRemainsSaveableAfterGeminiFailureAndUsesRequestedSourceLabel() {
        var saved: VocabularyItem? = null
        val translation = Translation("hello", "привет", "", "", "", emptyList())
        compose.setContent { MaterialTheme {
            TranslationContent(TranslateState(source = "hello", result = TranslationResult(translation, false, TranslationEngine.GOOGLE_ONLINE),
                engine = TranslationEngine.GEMINI, error = "Gemini недоступен"), emptySet(),
                onSave = { saved = it }, onRetry = {}, onSettings = {}, onExplain = {}, onDownload = {})
        } }
        compose.onNodeWithText("Неизвестный переводчик · онлайн · эксперимент").assertIsDisplayed()
        compose.onNodeWithText("Сохранить слово / выражение").performClick()
        assertEquals("google-online", saved!!.provider)
    }
}
