package app.wordpocket.core.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech

internal class AndroidSpeechEngine(context: Context) : SpeechEngine {
    private val context = context.applicationContext
    private var tts: TextToSpeech? = null
    private var closed = false
    override val maxInputLength: Int get() = TextToSpeech.getMaxSpeechInputLength()

    override fun initialize(onReady: (Boolean) -> Unit) {
        // onInit can run before the constructor returns; dispatch after tts has been assigned.
        val handler = Handler(Looper.getMainLooper())
        tts = TextToSpeech(context) { status ->
            handler.post { if (!closed) onReady(status == TextToSpeech.SUCCESS) }
        }
    }

    override fun voices(): List<SpeechVoice> = tts?.voices.orEmpty().map {
        SpeechVoice(it.name, it.locale.language, it.locale.country, it.isNetworkConnectionRequired,
            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty())
    }

    override fun select(voice: SpeechVoice): Boolean {
        val local = tts?.voices?.firstOrNull { it.name == voice.name && !it.isNetworkConnectionRequired &&
            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() } ?: return false
        return tts?.setVoice(local) == TextToSpeech.SUCCESS
    }

    override fun speak(text: String, flush: Boolean, id: String): Boolean =
        tts?.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, id) == TextToSpeech.SUCCESS

    override fun stop() { tts?.stop() }
    override fun shutdown() { closed = true; tts?.shutdown(); tts = null }
}
