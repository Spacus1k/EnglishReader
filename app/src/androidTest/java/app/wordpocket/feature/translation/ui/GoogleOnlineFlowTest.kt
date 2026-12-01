package app.wordpocket.feature.translation.ui

import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.wordpocket.MainActivity
import app.wordpocket.TranslateActivity
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.translation.model.Translation
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.translation.data.TranslationPreferences
import app.wordpocket.feature.translation.data.WordRepository
import app.wordpocket.feature.translation.data.LOCAL_CACHE_KEY
import app.wordpocket.feature.translation.data.GOOGLE_ONLINE_CACHE_KEY
import app.wordpocket.feature.favorites.data.VocabularyDatabase
import app.wordpocket.feature.translation.data.online.GoogleOnlineClient
import app.wordpocket.feature.translation.model.TranslationException
import app.wordpocket.feature.library.epub.createReaderTestBook
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GoogleOnlineFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun onlineChoiceAppliesImmediatelyPersistsAndCanBeChanged() {
        val repository = (compose.activity.application as WordPocketApp).repository
        try {
            repository.translationPreferences.select(TranslationEngine.LOCAL)
            compose.onNodeWithTag("navigation-settings").performClick()
            compose.onNodeWithTag("settings-category-translation").performClick()
            compose.onNodeWithTag("translation-engine-local").assertTextEquals("✓ Офлайн · ML Kit")
            compose.onNodeWithTag("translation-engine-online").performScrollTo().performClick()
            compose.onNodeWithText("Включить Google онлайн?").assertDoesNotExist()
            compose.onNodeWithTag("translation-online-consent").assertDoesNotExist()
            compose.waitUntil(10_000) { repository.translationPreferences.engine() == TranslationEngine.GOOGLE_ONLINE }
            compose.activityRule.scenario.recreate()
            compose.onNodeWithTag("translation-engine-online").performScrollTo().assertTextEquals("✓ Google онлайн · эксперимент")
            compose.onNodeWithTag("translation-engine-local").performScrollTo().performClick()
            compose.waitUntil(10_000) { repository.translationPreferences.engine() == TranslationEngine.LOCAL }
        } finally { repository.translationPreferences.select(TranslationEngine.LOCAL) }
    }

    @Test fun onlineCacheIsDistinctSaveableAndExternalTranslationUsesSelectedEngine() {
        val repository = (compose.activity.application as WordPocketApp).repository
        val database = VocabularyDatabase(compose.activity)
        val source = "online test ${java.util.UUID.randomUUID()}"
        val online = Translation(source, "онлайн-перевод для проверки", "", "", "", emptyList())
        try {
            repository.translationPreferences.select(TranslationEngine.GOOGLE_ONLINE)
            database.cache(online, GOOGLE_ONLINE_CACHE_KEY)
            database.cache(online.copy(translation = "другой офлайн-перевод"), LOCAL_CACHE_KEY)
            compose.onNodeWithTag("navigation-translate").performClick()
            compose.onNodeWithText("Текст на английском").performTextInput(source)
            compose.onNodeWithText("Перевести с Google").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(online.translation).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Неизвестный переводчик · из локального кеша").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Сохранить слово / выражение").performScrollTo().performClick()
            compose.waitUntil(10_000) { database.words().any { it.item.word == source } }
            assertEquals("google-online", database.words().single { it.item.word == source }.item.provider)
            // Explicit per-result offline action leaves the global online choice unchanged.
            compose.onNodeWithText("Перевести офлайн").performScrollTo().performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("другой офлайн-перевод").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(TranslationEngine.GOOGLE_ONLINE, repository.translationPreferences.engine())
            val intent = Intent(compose.activity, TranslateActivity::class.java).setAction(Intent.ACTION_PROCESS_TEXT)
                .setType("text/plain").putExtra(Intent.EXTRA_PROCESS_TEXT, source)
            ActivityScenario.launch<TranslateActivity>(intent).use {
                compose.waitUntil(10_000) { compose.onAllNodesWithText(online.translation).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("Неизвестный переводчик · из локального кеша").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("Разрешить онлайн-перевод?").assertDoesNotExist()
            }
        } finally {
            repository.translationPreferences.select(TranslationEngine.LOCAL)
            database.words().filter { it.item.word == source }.forEach { database.delete(it.id) }
            database.writableDatabase.delete("translations", "source = ?", arrayOf(source))
            database.close()
        }
    }

    @Test fun onlineSelectionNeedsNoConsentOrKeyAndPersistsChoice() = runBlocking {
        val context = compose.activity
        val prefs = TranslationPreferences(context, "test-online-preferences")
        val database = VocabularyDatabase(context, "test-online-vocabulary.db")
        val repository = WordRepository(database, prefs)
        try {
            prefs.select(TranslationEngine.LOCAL)
            database.cache(Translation("hello", "привет", "", "", "", emptyList()), GOOGLE_ONLINE_CACHE_KEY)
            assertThrows(TranslationException::class.java) { runBlocking { repository.translate("hello", engine = TranslationEngine.GOOGLE_ONLINE) } }
            prefs.select(TranslationEngine.GOOGLE_ONLINE)
            assertEquals(TranslationEngine.GOOGLE_ONLINE, TranslationPreferences(context, "test-online-preferences").engine())
            val result = repository.translate("hello", engine = TranslationEngine.GOOGLE_ONLINE)
            assertTrue(result.fromCache)
            assertEquals(TranslationEngine.GOOGLE_ONLINE, result.engine)
        } finally {
            prefs.select(TranslationEngine.LOCAL)
            database.close()
            context.deleteDatabase("test-online-vocabulary.db")
        }
    }

    @Test fun optionalLiveAndroidRequest() = runBlocking {
        // Not part of ordinary regressions: only explicitly authorized runs contact Google.
        if (InstrumentationRegistry.getArguments().getString("onlineLive") != "true") return@runBlocking
        val translation = GoogleOnlineClient().translate("She finally made up her mind.")
        assertTrue(translation.translation.any { it in 'А'..'я' })
        println("Google online live Android EN→RU: ${translation.translation}")
    }

    @Test fun readerUsesOnlineCacheOnlyAfterActionAndPreservesSelectionAndSourceContext() {
        val app = compose.activity.application as WordPocketApp
        val file = createReaderTestBook(compose.activity, "Online reader ${java.util.UUID.randomUUID()}")
        val book = app.bookStore.import(Uri.fromFile(file))
        val database = VocabularyDatabase(compose.activity)
        try {
            // An old false consent flag must not block the reader after upgrading.
            compose.activity.getSharedPreferences("translation-preferences", android.content.Context.MODE_PRIVATE).edit()
                .putString("quickEngine", "online").putBoolean("googleOnlineConsent", false).commit()
            database.cache(Translation("reading", "онлайн-чтение", "", "", "", emptyList()), GOOGLE_ONLINE_CACHE_KEY)
            compose.onNodeWithTag("navigation-vocabulary").performClick()
            compose.onNodeWithTag("navigation-read").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(book.title).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Читать книгу").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-progress").fetchSemanticsNodes().isNotEmpty() }
            val paragraph = compose.onNodeWithText("Hello world. I am reading a book.")
            val layouts = mutableListOf<TextLayoutResult>()
            paragraph.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            paragraph.performTouchInput { longClick(layouts.single().getBoundingBox("Hello world. I am ".length + 2).center) }
            compose.onNodeWithTag("reader-word-sheet").assertDoesNotExist()
            compose.onNodeWithTag("selection-translate").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("онлайн-чтение").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Неизвестный переводчик · из кеша").assertIsDisplayed()
            compose.onNodeWithText("Разрешить онлайн-перевод?").assertDoesNotExist()
            compose.onNodeWithTag("reader-sheet-save").performClick()
            compose.waitUntil(10_000) { database.words().any { it.item.word == "reading" } }
            val saved = database.words().first { it.item.word == "reading" }
            assertEquals("google-online", saved.item.provider)
            assertEquals("I am reading a book.", saved.context)
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            compose.waitUntil(10_000) { compose.onAllNodesWithTag("reader-word-sheet").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("reader-selection-actions").assertIsDisplayed()
        } finally {
            app.repository.translationPreferences.select(TranslationEngine.LOCAL)
            app.bookStore.delete(book.id)
            file.delete()
            database.words().filter { it.item.word == "reading" }.forEach { database.delete(it.id) }
            database.writableDatabase.delete("translations", "source = ? AND model = ?", arrayOf("reading", GOOGLE_ONLINE_CACHE_KEY))
            database.close()
        }
    }

    @Test fun onlineFailureNeverReturnsOfflineCacheSilently() = runBlocking {
        val context = compose.activity
        val prefs = TranslationPreferences(context, "test-failed-online-preferences")
        val database = VocabularyDatabase(context, "test-failed-online.db")
        val repository = WordRepository(database, prefs,
            googleOnline = GoogleOnlineClient(endpoint = "https://127.0.0.1:1/".toHttpUrl()))
        try {
            prefs.select(TranslationEngine.GOOGLE_ONLINE)
            database.cache(Translation("hello", "локальный перевод", "", "", "", emptyList()), LOCAL_CACHE_KEY)
            assertThrows(TranslationException::class.java) { runBlocking { repository.translate("hello", engine = TranslationEngine.GOOGLE_ONLINE) } }
            assertNull(database.cached("hello", GOOGLE_ONLINE_CACHE_KEY))
            val explicitOffline = repository.translate("hello", engine = TranslationEngine.LOCAL)
            assertEquals("локальный перевод", explicitOffline.translation.translation)
            assertEquals(TranslationEngine.LOCAL, explicitOffline.engine)
        } finally {
            prefs.select(TranslationEngine.LOCAL)
            database.close()
            context.deleteDatabase("test-failed-online.db")
        }
    }

    @Test fun onlineIsDefaultAndFirstTranslationAndExternalActionNeedNoConfirmation() {
        val context = compose.activity
        val preferences = (context.application as WordPocketApp).repository.translationPreferences
        // Isolated emulator only: remove the test app's preference file to exercise a fresh install.
        context.getSharedPreferences("translation-preferences", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        assertEquals(TranslationEngine.GOOGLE_ONLINE, preferences.engine())
        val database = VocabularyDatabase(context)
        val source = "default online ${java.util.UUID.randomUUID()}"
        try {
            database.cache(Translation(source, "перевод без подтверждения", "", "", "", emptyList()), GOOGLE_ONLINE_CACHE_KEY)
            compose.onNodeWithTag("navigation-translate").performClick()
            compose.onNodeWithText("Текст на английском").performTextInput(source)
            compose.onNodeWithText("Перевести с Google").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("перевод без подтверждения").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Разрешить онлайн-перевод?").assertDoesNotExist()
            compose.onNodeWithText("Разрешить и перевести").assertDoesNotExist()
            val intent = Intent(context, TranslateActivity::class.java).setAction(Intent.ACTION_PROCESS_TEXT)
                .setType("text/plain").putExtra(Intent.EXTRA_PROCESS_TEXT, source)
            ActivityScenario.launch<TranslateActivity>(intent).use {
                compose.waitUntil(10_000) { compose.onAllNodesWithText("перевод без подтверждения").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("Разрешить онлайн-перевод?").assertDoesNotExist()
            }
        } finally {
            preferences.select(TranslationEngine.LOCAL)
            database.writableDatabase.delete("translations", "source = ?", arrayOf(source))
            database.close()
        }
    }

    @Test fun oldConsentFlagsAreIgnoredAndSavedOfflineChoiceSurvivesUpgrade() {
        val context = compose.activity
        val name = "test-legacy-translation-preferences"
        val storage = context.getSharedPreferences(name, android.content.Context.MODE_PRIVATE)
        val preferences = TranslationPreferences(context, name)
        try {
            storage.edit().clear().putString("quickEngine", "local").putBoolean("googleOnlineConsent", true).commit()
            assertEquals(TranslationEngine.LOCAL, preferences.engine())
            preferences.select(TranslationEngine.GOOGLE_ONLINE)
            assertEquals(TranslationEngine.GOOGLE_ONLINE, preferences.engine())
            assertFalse(storage.contains("googleOnlineConsent"))
            storage.edit().putBoolean("googleOnlineConsent", false).commit()
            assertEquals(TranslationEngine.GOOGLE_ONLINE, TranslationPreferences(context, name).engine())
            preferences.select(TranslationEngine.LOCAL)
            assertEquals(TranslationEngine.LOCAL, TranslationPreferences(context, name).engine())
        } finally { storage.edit().clear().commit() }
    }
}
