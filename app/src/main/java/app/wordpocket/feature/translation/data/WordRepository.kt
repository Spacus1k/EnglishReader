package app.wordpocket.feature.translation.data

import app.wordpocket.R
import app.wordpocket.core.text.UiText

import app.wordpocket.feature.translation.data.online.GoogleOnlineClient
import app.wordpocket.feature.translation.model.TranslationException
import app.wordpocket.feature.translation.data.offline.OfflineTranslator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import app.wordpocket.feature.favorites.model.VocabularyItem
import app.wordpocket.feature.favorites.model.SavedWord
import app.wordpocket.feature.translation.model.TranslationEngine
import app.wordpocket.feature.translation.model.TranslationResult
import app.wordpocket.feature.translation.model.prepareSource
import app.wordpocket.feature.favorites.data.VocabularyDatabase

class WordRepository(
    private val database: VocabularyDatabase,
    val translationPreferences: TranslationPreferences,
    private val offline: OfflineTranslator = OfflineTranslator(),
    private val googleOnline: GoogleOnlineClient = GoogleOnlineClient(),
) {
    private val _words = MutableStateFlow<List<SavedWord>>(emptyList())
    val words = _words.asStateFlow()

    suspend fun refreshWords() = withContext(Dispatchers.IO) { _words.value = database.words() }

    suspend fun translate(text: String, force: Boolean = false, engine: TranslationEngine = TranslationEngine.LOCAL): TranslationResult {
        val source = prepareSource(text)
        if (engine == TranslationEngine.LOCAL) {
            if (!force) withContext(Dispatchers.IO) { database.cached(source, LOCAL_CACHE_KEY) }?.let {
                return TranslationResult(it, true, TranslationEngine.LOCAL)
            }
            val translation = offline.translate(source)
            withContext(Dispatchers.IO) { database.cache(translation, LOCAL_CACHE_KEY) }
            return TranslationResult(translation, false, TranslationEngine.LOCAL)
        }
        val selected = withContext(Dispatchers.IO) { translationPreferences.engine() == TranslationEngine.GOOGLE_ONLINE }
        if (!selected) throw TranslationException(UiText(R.string.error_online_not_selected))
        if (!force) withContext(Dispatchers.IO) { database.cached(source, GOOGLE_ONLINE_CACHE_KEY) }?.let {
            return TranslationResult(it, true, TranslationEngine.GOOGLE_ONLINE)
        }
        val translation = googleOnline.translate(source)
        withContext(Dispatchers.IO) { database.cache(translation, GOOGLE_ONLINE_CACHE_KEY) }
        return TranslationResult(translation, false, TranslationEngine.GOOGLE_ONLINE)
    }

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

    suspend fun delete(ids: Set<Long>) = withContext(Dispatchers.IO) {
        database.delete(ids)
        _words.value = database.words()
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) { database.clearCache() }
}
