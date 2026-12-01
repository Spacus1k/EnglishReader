package app.wordpocket.core.speech

import app.wordpocket.R
import app.wordpocket.core.text.UiText

/** Local voices only. This controller never downloads data or falls back to a network voice. */
internal data class SpeechVoice(val name: String, val language: String, val country: String, val network: Boolean, val installed: Boolean = true)

internal interface SpeechEngine {
    val maxInputLength: Int
    fun initialize(onReady: (Boolean) -> Unit)
    fun voices(): List<SpeechVoice>
    fun select(voice: SpeechVoice): Boolean
    fun speak(text: String, flush: Boolean, id: String): Boolean
    fun stop()
    fun shutdown()
}

internal fun offlineEnglishVoice(voices: List<SpeechVoice>): SpeechVoice? = voices
    .filter { it.language == "en" && !it.network && it.installed }
    .sortedWith(compareBy<SpeechVoice> { it.country != "US" }.thenBy { it.name }).firstOrNull()

/** Preserve every character and avoid splitting UTF-16 surrogate pairs. */
internal fun speechChunks(text: String, limit: Int): List<String> {
    require(limit >= 2)
    val chunks = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
        var end = minOf(start + limit, text.length)
        if (end < text.length) {
            val wordBreak = text.lastIndexOf(' ', end - 1)
            if (wordBreak >= start + limit / 2) end = wordBreak + 1
            if (text[end - 1].isHighSurrogate() && text[end].isLowSurrogate()) end--
        }
        chunks += text.substring(start, end)
        start = end
    }
    return chunks
}

internal class EnglishSpeech(private val createEngine: () -> SpeechEngine, private val onMessage: (UiText?) -> Unit) {
    private var engine: SpeechEngine? = null
    private var ready = false
    private var closed = false
    private var pending: String? = null
    private var request = 0

    fun speak(text: String) {
        if (closed || text.isBlank()) return
        pending = text
        if (ready) { play(); return }
        if (engine != null) return
        onMessage(UiText(R.string.speech_preparing))
        try {
            val created = createEngine()
            engine = created
            created.initialize { success ->
                if (closed || engine !== created) return@initialize
                try {
                    val voice = if (success) offlineEnglishVoice(created.voices()) else null
                    if (voice == null || !created.select(voice)) {
                        unavailable()
                    } else {
                        ready = true
                        if (pending != null) play() else onMessage(null)
                    }
                } catch (_: Exception) { unavailable() }
            }
        } catch (_: Exception) { unavailable() }
    }

    private fun play() {
        val text = pending ?: return
        pending = null
        val current = engine ?: return
        try {
            request++
            val chunks = speechChunks(text, current.maxInputLength)
            for ((index, chunk) in chunks.withIndex()) {
                if (!current.speak(chunk, flush = index == 0, id = "wordpocket-$request-$index")) {
                    current.stop()
                    onMessage(UiText(R.string.error_speech))
                    return
                }
            }
            onMessage(null)
        } catch (_: Exception) {
            runCatching { current.stop() }
            onMessage(UiText(R.string.error_speech))
        }
    }

    private fun unavailable() {
        pending = null
        ready = false
        val current = engine
        engine = null
        runCatching { current?.shutdown() }
        onMessage(UiText(R.string.error_speech_voice_missing))
    }

    fun stop() {
        pending = null
        runCatching { engine?.stop() }
    }

    fun close() {
        if (closed) return
        closed = true
        stop()
        runCatching { engine?.shutdown() }
        engine = null
    }
}
