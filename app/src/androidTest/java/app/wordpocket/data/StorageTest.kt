package app.wordpocket.data

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.wordpocket.MainActivity
import app.wordpocket.TranslateActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StorageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun keyIsEncryptedAndCanBeDeleted() {
        val store = CredentialStore(context, "test-credentials")
        val key = "test-only-key-not-a-real-secret-12345"
        try {
            store.save(key, "gemini-2.5-flash-lite", true)
            assertEquals(key, store.apiKey())
            assertTrue(store.settings().hasKey)
            val file = java.io.File(context.noBackupFilesDir, "test-credentials")
            assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains(key))
            store.clear()
            assertFalse(store.settings().hasKey)
        } finally { store.clear() }
    }

    @Test fun duplicateWordsUpdateInsteadOfAddingRows() {
        val database = VocabularyDatabase(context, "test-vocabulary.db")
        val item = VocabularyItem("TEST_unique_storage_word", "тест", "существительное", "", "")
        try {
            database.save(item, "first context")
            database.save(item.copy(word = "test_unique_storage_word", translation = "новый перевод"), "updated context")
            val results = database.words().filter { normalizedWord(it.item.word) == normalizedWord(item.word) }
            assertEquals(1, results.size)
            assertEquals("новый перевод", results.single().item.translation)
            assertEquals("updated context", results.single().context)
            database.delete(results.single().id)
        } finally {
            database.close()
            context.deleteDatabase("test-vocabulary.db")
        }
    }

    @Test fun contextMenuIntentResolvesToTranslateActivity() {
        val intent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").setPackage(context.packageName)
        val resolved = context.packageManager.resolveActivity(intent, 0)
        assertEquals(TranslateActivity::class.java.name, resolved?.activityInfo?.name)
        assertTrue(resolved!!.activityInfo.exported)
    }

    @Test fun launcherAndTranslationWindowOpen() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val main = instrumentation.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        instrumentation.waitForIdleSync()
        val translate = instrumentation.startActivitySync(Intent(context, TranslateActivity::class.java)
            .setAction(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT, "").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        instrumentation.waitForIdleSync()
        assertNotNull(translate)
        instrumentation.runOnMainSync { translate.finish(); main.finish() }
    }
}
