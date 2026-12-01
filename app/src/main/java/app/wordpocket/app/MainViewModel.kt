package app.wordpocket.app

import android.app.Application
import app.wordpocket.R
import app.wordpocket.core.text.userMessage
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wordpocket.WordPocketApp
import app.wordpocket.feature.settings.model.SettingsState
import app.wordpocket.feature.settings.model.refreshLocalModelState
import app.wordpocket.feature.translation.model.TranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private fun text(resource: Int, vararg arguments: Any) = getApplication<Application>().getString(resource, *arguments)
    private fun userMessage(error: Exception) = getApplication<Application>().userMessage(error)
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
                _state.update { it.copy(localModelReady = true, message = text(R.string.local_model_ready_message)) }
            }
            _state.update { it.copy(downloading = false) }
        }
    }

    fun refresh() = viewModelScope.launch {
        safeAction {
            val quickEngine = withContext(Dispatchers.IO) { repository.translationPreferences.engine() }
            _state.update { it.copy(quickEngine = quickEngine, loading = false) }
        }
    }

    fun selectQuickEngine(engine: TranslationEngine) = action {
        withContext(Dispatchers.IO) { repository.translationPreferences.select(engine) }
        _state.update { it.copy(quickEngine = engine, message = if (engine == TranslationEngine.LOCAL)
            text(R.string.quick_translation_local_enabled)
            else text(R.string.quick_translation_online_enabled)) }
    }

    fun clearCache() = action {
        repository.clearCache()
        _state.update { it.copy(message = text(R.string.translation_cache_cleared)) }
    }

    fun deleteWord(id: Long) = action { repository.delete(id) }

    fun deleteWords(ids: Set<Long>, onDeleted: () -> Unit) {
        if (_state.value.busy || ids.isEmpty()) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                repository.delete(ids)
                onDeleted()
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.update { it.copy(message = text(R.string.error_words_delete)) } }
            finally { _state.update { it.copy(busy = false) } }
        }
    }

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
