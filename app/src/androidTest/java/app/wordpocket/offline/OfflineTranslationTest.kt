package app.wordpocket.offline

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.data.TranslationEngine
import app.wordpocket.data.VocabularyDatabase
import app.wordpocket.data.CredentialStore
import app.wordpocket.data.WordRepository
import app.wordpocket.network.GeminiClient
import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import android.net.ConnectivityManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineTranslationTest {
    @Test fun realModelTranslatesWithoutGeminiKeyAndUsesSeparateCache() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val offline = OfflineTranslator()
        // Test on an isolated emulator; do not run a network-download test on a user's device.
        val offlineOnly = InstrumentationRegistry.getArguments().getString("offlineOnly") == "true"
        if (offlineOnly) {
            assertNull("Offline check requires all device networks to be disabled",
                context.getSystemService(ConnectivityManager::class.java).activeNetwork)
            assertTrue("Download the model before the offline-only run", offline.isReady())
        } else offline.download(allowCellular = false)
        assertTrue(offline.isReady())
        val database = VocabularyDatabase(context, "offline-test.db")
        val credentials = CredentialStore(context, "offline-test-credentials")
        credentials.clear()
        val repository = WordRepository(credentials, database, GeminiClient(), app.wordpocket.data.TranslationPreferences(context, "test-offline-preferences"), offline)
        try {
            // A Gemini cache entry must never masquerade as an offline translation.
            database.cache(app.wordpocket.data.Translation("hello", "WRONG_ENGINE", "", "", "", emptyList()), "gemini-2.5-flash-lite")
            val start = SystemClock.elapsedRealtime()
            val result = repository.translate("hello")
            println("ML Kit first translation (ms): ${SystemClock.elapsedRealtime() - start}")
            assertEquals(TranslationEngine.LOCAL, result.engine)
            assertFalse(result.fromCache)
            assertTrue(result.translation.translation.any { it in 'А'..'я' })
            assertNotEquals("WRONG_ENGINE", result.translation.translation)
            assertFalse(credentials.settings().hasKey)
            val cached = repository.translate("hello")
            assertTrue(cached.fromCache)
            assertEquals(result.translation, cached.translation)
            val item = result.translation.asVocabularyItem("mlkit")
            repository.save(item, "hello")
            assertEquals("mlkit", database.words().single().item.provider)
            val phrase = offline.translate("I am reading a book.")
            assertTrue(phrase.translation.any { it in 'А'..'я' })
        } finally {
            credentials.clear()
            database.close()
            context.deleteDatabase("offline-test.db")
        }
    }
}
