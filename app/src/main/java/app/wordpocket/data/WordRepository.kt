package app.wordpocket.data

import app.wordpocket.network.GeminiClient
import app.wordpocket.network.GoogleOnlineClient
import app.wordpocket.network.TranslationException
import app.wordpocket.offline.OfflineTranslator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

enum class TranslationEngine(val provider: String) { LOCAL("mlkit"), GOOGLE_ONLINE("google-online"), GEMINI("gemini") }
data class TranslationResult(val translation: Translation, val fromCache: Boolean, val engine: TranslationEngine = TranslationEngine.GEMINI)
const val LOCAL_CACHE_KEY = "mlkit-en-ru-v1"
const val GOOGLE_ONLINE_CACHE_KEY = "google-unofficial-en-ru-v1"

class WordRepository(
    val credentials: CredentialStore,
    private val database: VocabularyDatabase,
    private val gemini: GeminiClient,
    val translationPreferences: TranslationPreferences,
    private val offline: OfflineTranslator = OfflineTranslator(),
    private val googleOnline: GoogleOnlineClient = GoogleOnlineClient(),
) {
    private val _words = MutableStateFlow<List<SavedWord>>(emptyList())
    val words = _words.asStateFlow()

    suspend fun refreshWords() = withContext(Dispatchers.IO) { _words.value = database.words() }

    suspend fun translate(text: String, force: Boolean = false, engine: TranslationEngine = TranslationEngine.LOCAL, context: String = ""): TranslationResult {
        val source = prepareSource(text)
        if (engine == TranslationEngine.LOCAL) {
            if (!force) withContext(Dispatchers.IO) { database.cached(source, LOCAL_CACHE_KEY) }?.let {
                return TranslationResult(it, true, TranslationEngine.LOCAL)
            }
            val translation = offline.translate(source)
            withContext(Dispatchers.IO) { database.cache(translation, LOCAL_CACHE_KEY) }
            return TranslationResult(translation, false, TranslationEngine.LOCAL)
        }
        if (engine == TranslationEngine.GOOGLE_ONLINE) {
            val allowed = withContext(Dispatchers.IO) { translationPreferences.onlineAllowed() }
            if (!allowed) throw TranslationException("Включите экспериментальный Google онлайн и подтвердите отправку текста в настройках перевода.")
            if (!force) withContext(Dispatchers.IO) { database.cached(source, GOOGLE_ONLINE_CACHE_KEY) }?.let {
                return TranslationResult(it, true, TranslationEngine.GOOGLE_ONLINE)
            }
            val translation = googleOnline.translate(source)
            withContext(Dispatchers.IO) { database.cache(translation, GOOGLE_ONLINE_CACHE_KEY) }
            return TranslationResult(translation, false, TranslationEngine.GOOGLE_ONLINE)
        }
        val settings = withContext(Dispatchers.IO) { credentials.settings() }
        val cacheModel = if (context.isBlank()) settings.model else settings.model + "-context-" +
            java.security.MessageDigest.getInstance("SHA-256").digest(context.take(1500).toByteArray()).joinToString("") { "%02x".format(it) }
        if (!force) withContext(Dispatchers.IO) { database.cached(source, cacheModel) }?.let {
            return TranslationResult(it, true)
        }
        if (!settings.hasKey || !settings.consent) throw TranslationException("Добавьте свой ключ Gemini API и подтвердите отправку текста в настройках.")
        val key = withContext(Dispatchers.IO) { credentials.apiKey() }
        val translation = gemini.translate(source, key, settings.model, context)
        withContext(Dispatchers.IO) { database.cache(translation, cacheModel) }
        return TranslationResult(translation, false)
    }

    suspend fun checkKey(key: String, model: String) { gemini.translate("hello", key, model) }

    suspend fun listModels(key: String) = gemini.listModels(key)

    suspend fun localModelReady() = offline.isReady()

    suspend fun downloadLocalModel(allowCellular: Boolean) = offline.download(allowCellular)

    suspend fun save(item: VocabularyItem, context: String) = withContext(Dispatchers.IO) {
        database.save(item, context)
        _words.value = database.words()
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        database.delete(id)
        _words.value = database.words()
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) { database.clearCache() }
}
