package app.wordpocket.feature.translation.data.offline

import app.wordpocket.feature.translation.model.Translation
import app.wordpocket.R
import app.wordpocket.core.text.UiText
import app.wordpocket.core.text.HasUserText
import app.wordpocket.feature.translation.model.prepareSource
import app.wordpocket.feature.translation.model.TranslationException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class ModelDownloadRequired : Exception("Offline model required"), HasUserText {
    override val userText = UiText(R.string.error_local_model_required)
}

/** No text ever leaves the device. Downloads happen only after an explicit user action. */
class OfflineTranslator {
    private val options = TranslatorOptions.Builder()
        .setSourceLanguage(TranslateLanguage.ENGLISH)
        .setTargetLanguage(TranslateLanguage.RUSSIAN)
        .build()
    private val russianModel = TranslateRemoteModel.Builder(TranslateLanguage.RUSSIAN).build()

    suspend fun isReady(): Boolean = RemoteModelManager.getInstance().isModelDownloaded(russianModel).await()

    suspend fun download(allowCellular: Boolean) {
        if (isReady()) return
        val translator = com.google.mlkit.nl.translate.Translation.getClient(options)
        val conditions = DownloadConditions.Builder().apply { if (!allowCellular) requireWifi() }.build()
        // The SDK owns the download. Cancelling the UI wait cannot stop an already scheduled download.
        val task = translator.downloadModelIfNeeded(conditions)
        task.addOnCompleteListener { translator.close() }
        try {
            val finished = withTimeoutOrNull(180_000) { task.await(); true } ?: false
            if (!finished) throw TranslationException(UiText(R.string.error_local_download_pending))
        } catch (error: CancellationException) { throw error }
        catch (error: TranslationException) { throw error }
        catch (_: Exception) {
            throw TranslationException(UiText(R.string.error_local_download))
        }
    }

    suspend fun translate(text: String): Translation {
        val source = prepareSource(text)
        if (!isReady()) throw ModelDownloadRequired()
        val translator = com.google.mlkit.nl.translate.Translation.getClient(options)
        val task = translator.translate(source)
        task.addOnCompleteListener { translator.close() }
        try {
            val translated = task.await().trim()
            if (translated.isBlank()) throw TranslationException(UiText(R.string.error_local_empty_translation))
            return Translation(source, translated, "", "", "", emptyList())
        } catch (error: CancellationException) { throw error }
        catch (error: TranslationException) { throw error }
        catch (_: Exception) {
            throw TranslationException(UiText(R.string.error_local_translation))
        }
    }
}
