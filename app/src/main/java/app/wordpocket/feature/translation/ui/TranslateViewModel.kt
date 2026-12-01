package app.wordpocket.feature.translation.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wordpocket.R
import app.wordpocket.WordPocketApp
import app.wordpocket.core.text.userMessage
import app.wordpocket.feature.favorites.model.VocabularyItem
import app.wordpocket.feature.translation.data.offline.ModelDownloadRequired
import app.wordpocket.feature.translation.model.TranslateState
import app.wordpocket.feature.translation.model.TranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TranslateViewModel(application: Application) : AndroidViewModel(application) {
    private fun text(resource: Int, vararg arguments: Any) = getApplication<Application>().getString(resource, *arguments)
    private fun userMessage(error: Exception) = getApplication<Application>().userMessage(error)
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
                val result = repository.translate(source, force, selectedEngine)
                _state.value = _state.value.copy(loading = false, result = result)
            } catch (error: CancellationException) { throw error }
            catch (error: ModelDownloadRequired) {
                _state.value = _state.value.copy(loading = false, needsModel = true, error = userMessage(error))
            }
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
        translate(_state.value.source, force = true, engine = _state.value.engine, context = _state.value.context)
    }

    fun translateOffline() = translate(_state.value.source, engine = TranslationEngine.LOCAL, context = _state.value.context)

    fun dismiss() { job?.cancel(); _state.value = TranslateState() }

    fun save(item: VocabularyItem) {
        if (_state.value.saving) return
        val context = _state.value.context.ifBlank { _state.value.source }
        viewModelScope.launch {
            _state.value = _state.value.copy(saving = true, message = null)
            try {
                repository.save(item, context)
                _state.value = _state.value.copy(message = text(R.string.word_saved_message, item.word))
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { _state.value = _state.value.copy(message = userMessage(error)) }
            finally { _state.value = _state.value.copy(saving = false) }
        }
    }
}
