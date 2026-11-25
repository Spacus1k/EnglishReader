package app.wordpocket.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wordpocket.WordPocketApp
import app.wordpocket.data.AppSettings
import app.wordpocket.data.TranslationResult
import app.wordpocket.data.TranslationEngine
import app.wordpocket.offline.ModelDownloadRequired
import app.wordpocket.data.VocabularyItem
import app.wordpocket.network.TranslationException
import app.wordpocket.network.GeminiModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun userMessage(error: Exception): String = when (error) {
    is TranslationException, is IllegalArgumentException -> error.message ?: "Не удалось выполнить действие."
    else -> "Не удалось выполнить действие. Проверьте настройки и попробуйте снова."
}

data class SettingsState(
    val settings: AppSettings = AppSettings(),
    val loading: Boolean = true,
    val busy: Boolean = false,
    val message: String? = null,
    val models: List<GeminiModel> = emptyList(),
    val localModelReady: Boolean? = null,
    val downloading: Boolean = false,
    val quickEngine: TranslationEngine = TranslationEngine.GOOGLE_ONLINE,
)

internal suspend fun refreshLocalModelState(state: MutableStateFlow<SettingsState>, check: suspend () -> Boolean) {
    try {
        // Finish the suspending check before reading state: other startup tasks may update it meanwhile.
        val ready = check()
        state.update { it.copy(localModelReady = ready) }
    } catch (error: CancellationException) { throw error }
    catch (_: Exception) { state.update { it.copy(localModelReady = false) } }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as WordPocketApp).repository
    val words = repository.words
    private val _state = MutableStateFlow(SettingsState())
    val state = _state.asStateFlow()

    init {
        refresh()
        refreshLocalModel()
        viewModelScope.launch { safeAction { repository.refreshWords() } }
    }

    fun refreshLocalModel() = viewModelScope.launch {
        refreshLocalModelState(_state, repository::localModelReady)
    }

    fun downloadLocalModel(allowCellular: Boolean) {
        if (_state.value.downloading) return
        viewModelScope.launch {
            _state.update { it.copy(downloading = true, message = null) }
            safeAction {
                repository.downloadLocalModel(allowCellular)
                _state.update { it.copy(localModelReady = true, message = "Языковая модель готова. Можно переводить без интернета.") }
            }
            _state.update { it.copy(downloading = false) }
        }
    }

    fun refresh() = viewModelScope.launch {
        safeAction {
            val settings = withContext(Dispatchers.IO) { repository.credentials.settings() }
            val quickEngine = withContext(Dispatchers.IO) { repository.translationPreferences.engine() }
            _state.update { it.copy(settings = settings, quickEngine = quickEngine, loading = false) }
        }
    }

    fun saveSettings(key: String, model: String, consent: Boolean) = action {
        val effectiveKey = withContext(Dispatchers.IO) {
            key.ifBlank { repository.credentials.apiKey() }
        }
        withContext(Dispatchers.IO) { repository.credentials.save(effectiveKey, model, consent) }
        val settings = withContext(Dispatchers.IO) { repository.credentials.settings() }
        _state.update { it.copy(settings = settings, message = "Настройки сохранены.") }
    }

    fun checkKey(key: String, model: String, consent: Boolean) = action {
        require(consent) { "Подтвердите отправку текста в Gemini перед проверкой." }
        val effectiveKey = withContext(Dispatchers.IO) { key.ifBlank { repository.credentials.apiKey() } }
        repository.checkKey(effectiveKey, model)
        _state.update { it.copy(message = "Подключение работает. Не забудьте сохранить изменённые настройки.") }
    }

    fun loadModels(key: String, consent: Boolean) = action {
        require(consent) { "Подтвердите обращение к Google Gemini в настройках." }
        _state.update { it.copy(models = emptyList()) }
        val effectiveKey = withContext(Dispatchers.IO) { key.ifBlank { repository.credentials.apiKey() } }
        val models = repository.listModels(effectiveKey)
        _state.update { it.copy(models = models,
            message = "Получено моделей: ${models.size}. Выберите модель, проверьте подключение и сохраните настройки.") }
    }

    fun dismissModels() { _state.update { it.copy(models = emptyList()) } }

    fun clearKey() = action {
        withContext(Dispatchers.IO) { repository.credentials.clear() }
        _state.update { it.copy(settings = AppSettings(), models = emptyList(), message = "Ключ удалён с устройства.") }
    }

    fun selectQuickEngine(engine: TranslationEngine, consent: Boolean = false) = action {
        withContext(Dispatchers.IO) { repository.translationPreferences.select(engine, consent) }
        _state.update { it.copy(quickEngine = engine, message = if (engine == TranslationEngine.LOCAL)
            "Выбран офлайн-перевод. Текст не отправляется в онлайн-сервис."
            else "Включён экспериментальный Google онлайн. Выбранный текст отправляется в Google по действию перевода.") }
    }

    fun clearCache() = action {
        repository.clearCache()
        _state.update { it.copy(message = "Кеш переводов очищен. Сохранённые слова остались в словаре.") }
    }

    fun deleteWord(id: Long) = action { repository.delete(id) }

    private fun action(block: suspend () -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            safeAction(block)
            _state.update { it.copy(busy = false, loading = false) }
        }
    }

    private suspend fun safeAction(block: suspend () -> Unit) {
        try { block() }
        catch (error: CancellationException) { throw error }
        catch (error: Exception) { _state.update { it.copy(message = userMessage(error), loading = false) } }
    }
}

data class TranslateState(
    val source: String = "",
    val loading: Boolean = false,
    val result: TranslationResult? = null,
    val error: String? = null,
    val message: String? = null,
    val saving: Boolean = false,
    val engine: TranslationEngine = TranslationEngine.LOCAL,
    val needsModel: Boolean = false,
    val downloading: Boolean = false,
    val context: String = "",
    val needsOnlineConsent: Boolean = false,
)

class TranslateViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as WordPocketApp).repository
    val words = repository.words
    private val _state = MutableStateFlow(TranslateState())
    val state = _state.asStateFlow()
    private var job: Job? = null
    private var initialized = false

    init {
        viewModelScope.launch {
            try { repository.refreshWords() }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(message = userMessage(error)) }
        }
    }

    fun initialize(source: String) {
        if (initialized) return
        initialized = true
        translate(source)
    }

    fun translate(source: String, force: Boolean = false, engine: TranslationEngine? = null, context: String = "") {
        job?.cancel()
        _state.value = TranslateState(source = source, loading = true, engine = engine ?: TranslationEngine.LOCAL, context = context.take(1500))
        job = viewModelScope.launch {
            try {
                val selectedEngine = engine ?: withContext(Dispatchers.IO) { repository.translationPreferences.engine() }
                _state.value = _state.value.copy(engine = selectedEngine)
                if (selectedEngine == TranslationEngine.GOOGLE_ONLINE &&
                    !withContext(Dispatchers.IO) { repository.translationPreferences.onlineAllowed() }) {
                    _state.value = _state.value.copy(loading = false, needsOnlineConsent = true)
                    return@launch
                }
                val result = repository.translate(source, force, selectedEngine, context)
                _state.value = _state.value.copy(loading = false, result = result)
            } catch (error: CancellationException) { throw error }
            catch (error: ModelDownloadRequired) {
                _state.value = _state.value.copy(loading = false, needsModel = true, error = error.message)
            }
            catch (error: Exception) { _state.value = _state.value.copy(loading = false, error = userMessage(error)) }
        }
    }

    fun explain(force: Boolean = false) {
        if (_state.value.loading || _state.value.downloading) return
        job?.cancel()
        val source = _state.value.source
        val context = _state.value.context
        _state.value = _state.value.copy(loading = true, engine = TranslationEngine.GEMINI, error = null, needsModel = false, message = null)
        job = viewModelScope.launch {
            try {
                val result = repository.translate(source, force = force, engine = TranslationEngine.GEMINI, context = context)
                _state.value = _state.value.copy(loading = false, result = result)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(loading = false, error = userMessage(error)) }
        }
    }

    fun downloadModel(allowCellular: Boolean) {
        if (_state.value.downloading) return
        val source = _state.value.source
        val context = _state.value.context
        job?.cancel()
        _state.value = _state.value.copy(downloading = true, error = null)
        job = viewModelScope.launch {
            try {
                repository.downloadLocalModel(allowCellular)
                translate(source, engine = TranslationEngine.LOCAL, context = context)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(downloading = false, error = userMessage(error)) }
        }
    }

    fun retry() {
        if (_state.value.engine == TranslationEngine.GEMINI) explain(force = true)
        else translate(_state.value.source, force = true, engine = _state.value.engine, context = _state.value.context)
    }

    fun translateOffline() = translate(_state.value.source, engine = TranslationEngine.LOCAL, context = _state.value.context)

    fun allowOnline() {
        val pending = _state.value
        job?.cancel()
        _state.value = pending.copy(needsOnlineConsent = false, loading = true)
        job = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.translationPreferences.select(TranslationEngine.GOOGLE_ONLINE, consent = true) }
                translate(pending.source, engine = TranslationEngine.GOOGLE_ONLINE, context = pending.context)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(loading = false, error = userMessage(error)) }
        }
    }

    fun cancelOnlineConsent() {
        _state.value = _state.value.copy(needsOnlineConsent = false, error = "Онлайн-перевод не разрешён. Выберите офлайн-перевод или подтвердите отправку в настройках.")
    }

    fun dismiss() { job?.cancel(); _state.value = TranslateState() }

    fun save(item: VocabularyItem) {
        if (_state.value.saving) return
        val context = _state.value.context.ifBlank { _state.value.source }
        viewModelScope.launch {
            _state.value = _state.value.copy(saving = true, message = null)
            try {
                repository.save(item, context)
                _state.value = _state.value.copy(message = "«${item.word}» сохранено в словарь.")
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(message = userMessage(error)) }
            finally { _state.value = _state.value.copy(saving = false) }
        }
    }
}
