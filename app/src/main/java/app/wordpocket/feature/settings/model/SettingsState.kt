package app.wordpocket.feature.settings.model

import app.wordpocket.feature.translation.model.TranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

data class SettingsState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val message: String? = null,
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
