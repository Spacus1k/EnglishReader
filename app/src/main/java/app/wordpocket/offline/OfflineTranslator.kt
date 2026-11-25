package app.wordpocket.offline

import app.wordpocket.data.Translation
import app.wordpocket.data.prepareSource
import app.wordpocket.network.TranslationException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class ModelDownloadRequired : Exception("Для офлайн-перевода сначала скачайте языковую модель EN → RU.")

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
            if (!finished) throw TranslationException("Загрузка ещё не завершена. Проверьте Wi-Fi и повторите: ML Kit может продолжить скачивание в фоне.")
        } catch (error: CancellationException) { throw error }
        catch (error: TranslationException) { throw error }
        catch (_: Exception) {
            throw TranslationException("Не удалось скачать языковую модель. Проверьте соединение, свободное место и попробуйте снова.")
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
            if (translated.isBlank()) throw TranslationException("Локальная модель не вернула перевод. Попробуйте другой фрагмент.")
            return Translation(source, translated, "", "", "", emptyList())
        } catch (error: CancellationException) { throw error }
        catch (error: TranslationException) { throw error }
        catch (_: Exception) {
            throw TranslationException("Не удалось перевести на устройстве. Проверьте языковую модель в настройках или используйте Gemini.")
        }
    }
}
