package app.wordpocket.feature.settings.model

import app.wordpocket.feature.translation.model.TranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStateTest {
    @Test fun delayedModelCheckDoesNotRestoreOldLoadingOrSettings() = runTest {
        val state = MutableStateFlow(SettingsState())
        val ready = CompletableDeferred<Boolean>()
        val job = launch { refreshLocalModelState(state) { ready.await() } }
        runCurrent()
        val loaded = state.value.copy(quickEngine = TranslationEngine.LOCAL, loading = false,
            busy = true, downloading = true, message = "Current message")
        state.update { loaded }
        ready.complete(true)
        job.join()
        assertEquals(loaded.copy(localModelReady = true), state.value)
    }

    @Test fun failedModelCheckPreservesCompletedLoadingAndCurrentMessage() = runTest {
        val state = MutableStateFlow(SettingsState())
        val ready = CompletableDeferred<Boolean>()
        val job = launch { refreshLocalModelState(state) { ready.await() } }
        runCurrent()
        val loaded = state.value.copy(loading = false, message = "Settings ready")
        state.update { loaded }
        ready.completeExceptionally(IllegalStateException("Model check failed"))
        job.join()
        assertEquals(loaded.copy(localModelReady = false), state.value)
    }

    @Test fun cancelledModelCheckDoesNotReportMissingModel() = runTest {
        val loaded = SettingsState(loading = false, localModelReady = true)
        val state = MutableStateFlow(loaded)
        val job = launch { refreshLocalModelState(state) { throw CancellationException() } }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(loaded, state.value)
    }
}
