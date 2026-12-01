package app.wordpocket.feature.translation.data.offline

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.favorites.data.VocabularyDatabase
import app.wordpocket.feature.translation.data.WordRepository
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
    @Test fun realModelTranslatesWithoutApiKeyAndUsesSeparateCache() = runBlocking {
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
        val repository = WordRepository(database, app.wordpocket.feature.translation.data.TranslationPreferences(context, "test-offline-preferences"), offline)
        try {
            // Another engine's cache entry must never masquerade as an offline translation.
            database.cache(app.wordpocket.feature.translation.model.Translation("hello", "WRONG_ENGINE", "", "", "", emptyList()), app.wordpocket.feature.translation.data.GOOGLE_ONLINE_CACHE_KEY)
            val start = SystemClock.elapsedRealtime()
            val result = repository.translate("hello")
            println("ML Kit first translation (ms): ${SystemClock.elapsedRealtime() - start}")
            assertEquals(TranslationEngine.LOCAL, result.engine)
            assertFalse(result.fromCache)
            assertTrue(result.translation.translation.any { it in 'А'..'я' })
            assertNotEquals("WRONG_ENGINE", result.translation.translation)
            val cached = repository.translate("hello")
            assertTrue(cached.fromCache)
            assertEquals(result.translation, cached.translation)
            val item = result.translation.asVocabularyItem("mlkit")
            repository.save(item, "hello")
            assertEquals("mlkit", database.words().single().item.provider)
            val phrase = offline.translate("I am reading a book.")
            assertTrue(phrase.translation.any { it in 'А'..'я' })
        } finally {
            database.close()
            context.deleteDatabase("offline-test.db")
        }
    }
}
