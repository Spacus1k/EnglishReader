package app.wordpocket.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.MainActivity
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.translation.data.LOCAL_CACHE_KEY
import app.wordpocket.feature.translation.model.Translation
import app.wordpocket.feature.favorites.data.VocabularyDatabase
import app.wordpocket.feature.favorites.model.normalizedWord
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TranslationFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun readingIsTheFirstAndDefaultTab() {
        compose.onNodeWithText("Мои книги").assertIsDisplayed()
        compose.onNodeWithTag("main-screen-title").assertDoesNotExist()
        compose.onNodeWithTag("navigation-read").assertIsSelected()
        compose.onNodeWithTag("settings-loading").assertDoesNotExist()
        val tabs = listOf("read", "vocabulary", "translate", "settings").map {
            compose.onNodeWithTag("navigation-$it").fetchSemanticsNode().positionInRoot.x
        }
        assertTrue(tabs.zipWithNext().all { (left, right) -> left < right })
    }

    @Test fun headerFollowsSelectedTabAndSurvivesActivityRecreation() {
        listOf("vocabulary" to "Мой словарь", "translate" to "Перевести", "settings" to "Настройки").forEach { (tab, title) ->
            compose.onNodeWithTag("navigation-$tab").performClick()
            compose.onNodeWithTag("main-screen-title").assertTextEquals(title).assertIsDisplayed()
            compose.onNodeWithText("WordPocket").assertDoesNotExist()
            compose.onNodeWithText("Английские слова — в твоём кармане").assertDoesNotExist()
        }
        compose.onNodeWithTag("settings-category-reading").performClick()
        compose.onNodeWithTag("main-screen-title").assertTextEquals("Настройки")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("navigation-settings").assertIsSelected()
        compose.onNodeWithTag("main-screen-title").assertTextEquals("Настройки").assertIsDisplayed()
        compose.onNodeWithTag("navigation-read").performClick()
        compose.onNodeWithTag("main-screen-title").assertDoesNotExist()
        compose.onNodeWithText("Мои книги").assertIsDisplayed()
    }

    @Test fun cachedTranslationCanBeSavedAndFoundWithoutNetwork() {
        val preferences = (compose.activity.application as WordPocketApp).repository.translationPreferences
        preferences.select(TranslationEngine.LOCAL)
        val source = "integration word ${java.util.UUID.randomUUID()}"
        val database = VocabularyDatabase(compose.activity)
        val result = Translation(source, "слово для проверки", "существительное", "", "", emptyList())
        database.cache(result, LOCAL_CACHE_KEY)
        try {
            compose.onNodeWithText("Перевести").performClick()
            compose.onNodeWithText("Текст на английском").performTextInput(source)
            compose.onNodeWithText("Перевести с Google").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("слово для проверки").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Сохранить слово / выражение").performScrollTo().performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                database.words().any { normalizedWord(it.item.word) == normalizedWord(source) }
            }
            compose.onNodeWithText("Словарь").performClick()
            compose.onNodeWithText("Найти слово или перевод").performTextInput(source)
            compose.onAllNodesWithText(source).onLast().assertIsDisplayed()
            compose.onNodeWithText("слово для проверки").assertIsDisplayed()
        } finally {
            preferences.select(TranslationEngine.GOOGLE_ONLINE)
            database.words().filter { it.item.word == source }.forEach { database.delete(it.id) }
            database.writableDatabase.delete("translations", "source = ?", arrayOf(source))
            database.close()
        }
    }

    @Test fun settingsKeepBothTranslatorsAndPrivacyWithoutGeminiControls() {
        compose.onNodeWithText("Настройки").performClick()
        compose.onNodeWithTag("settings-category-translation").assertIsDisplayed().performClick()
        compose.onNodeWithText("Быстрый офлайн-перевод").assertIsDisplayed()
        compose.onNodeWithTag("translation-engine-local").assertIsDisplayed()
        compose.onNodeWithTag("translation-engine-online").assertIsDisplayed()
        compose.onNodeWithContentDescription("powered by Google Translate").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Очистить кеш переводов").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Gemini", substring = true).assertCountEquals(0)
        compose.onNodeWithText("Gemini API-ключ").assertDoesNotExist()
        compose.onNodeWithText("Новый API-ключ (необязательно)").assertDoesNotExist()
        compose.onNodeWithText("Открыть Google AI Studio").assertDoesNotExist()
        compose.onNodeWithText("Загрузить доступные модели").assertDoesNotExist()
    }
}
