package app.wordpocket.feature.translation.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.feature.translation.model.Translation
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.translation.model.TranslationResult
import app.wordpocket.feature.favorites.model.VocabularyItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.wordpocket.feature.translation.model.TranslateState

@RunWith(AndroidJUnit4::class)
class LocalTranslationUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun localResultIsSaveableAndHasNoExplanationAction() {
        var saved: VocabularyItem? = null
        val translation = Translation("hello", "привет", "", "", "", emptyList())
        compose.setContent {
            MaterialTheme {
                TranslationContent(
                    TranslateState(source = "hello", result = TranslationResult(translation, false, TranslationEngine.LOCAL),
                         engine = TranslationEngine.LOCAL),
                     emptySet(), onSave = { saved = it }, onRetry = {}, onSettings = {}, onDownload = {},
                )
            }
        }
        compose.onNodeWithText("привет").assertIsDisplayed()
        compose.onAllNodesWithText("Gemini", substring = true).assertCountEquals(0)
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

    @Test fun onlineResultIsSaveableAndUsesRequestedSourceLabelWithoutExplanationAction() {
        var saved: VocabularyItem? = null
        val translation = Translation("hello", "привет", "", "", "", emptyList())
        compose.setContent { MaterialTheme {
            TranslationContent(TranslateState(source = "hello", result = TranslationResult(translation, false, TranslationEngine.GOOGLE_ONLINE),
                 engine = TranslationEngine.GOOGLE_ONLINE), emptySet(),
                 onSave = { saved = it }, onRetry = {}, onSettings = {}, onDownload = {})
        } }
        compose.onNodeWithText("Неизвестный переводчик · онлайн · эксперимент").assertIsDisplayed()
        compose.onAllNodesWithText("Gemini", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Сохранить слово / выражение").performClick()
        assertEquals("google-online", saved!!.provider)
    }

    @Test fun failedTranslationOffersRetryAndSettingsWithoutGemini() {
        compose.setContent { MaterialTheme {
            TranslationContent(TranslateState(source = "hello", engine = TranslationEngine.GOOGLE_ONLINE,
                error = "Ошибка перевода"), emptySet(), onSave = {}, onRetry = {}, onSettings = {}, onDownload = {})
        } }
        compose.onNodeWithText("Ошибка перевода").assertIsDisplayed()
        compose.onNodeWithText("Повторить").assertIsDisplayed()
        compose.onNodeWithText("Настройки перевода").assertIsDisplayed()
        compose.onAllNodesWithText("Gemini", substring = true).assertCountEquals(0)
    }
}
