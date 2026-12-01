package app.wordpocket.core.speech

import app.wordpocket.R
import app.wordpocket.core.text.UiText

import org.junit.Assert.*
import org.junit.Test

class EnglishSpeechTest {
    private val us = SpeechVoice("us-local", "en", "US", false)
    private class FakeEngine : SpeechEngine {
        override val maxInputLength = 20
        var callback: ((Boolean) -> Unit)? = null
        var available = listOf(SpeechVoice("us-local", "en", "US", false))
        var selected: SpeechVoice? = null
        val spoken = mutableListOf<Pair<String, Boolean>>()
        var stopped = 0
        var closed = 0
        var accept = true
        override fun initialize(onReady: (Boolean) -> Unit) { callback = onReady }
        override fun voices() = available
        override fun select(voice: SpeechVoice): Boolean { selected = voice; return true }
        override fun speak(text: String, flush: Boolean, id: String): Boolean { spoken += text to flush; return accept }
        override fun stop() { stopped++ }
        override fun shutdown() { closed++ }
    }

    @Test fun onlyOfflineEnglishVoicesAreEligibleAndUsIsPreferred() {
        val network = us.copy(name = "network", network = true)
        val british = us.copy(name = "british", country = "GB")
        val russian = us.copy(name = "ru", language = "ru")
        val missing = us.copy(name = "not-downloaded", installed = false)
        assertEquals(us, offlineEnglishVoice(listOf(british, russian, network, missing, us)))
        assertEquals(british, offlineEnglishVoice(listOf(network, british)))
        assertNull(offlineEnglishVoice(listOf(network, russian, missing)))
    }

    @Test fun chunksKeepFullTextAndSurrogatePairs() {
        val text = "She made a decision.\n\n" + "🙂hello ".repeat(30)
        val chunks = speechChunks(text, 20)
        assertEquals(text, chunks.joinToString(""))
        assertTrue(chunks.all { it.length <= 20 })
        assertTrue(chunks.none { it.last().isHighSurrogate() || it.first().isLowSurrogate() })
        assertEquals(emptyList<String>(), speechChunks("", 20))
    }

    @Test fun initializationIsLazyAndOnlyLatestRequestedSelectionIsSpoken() {
        val fake = FakeEngine()
        var creates = 0
        val speaker = EnglishSpeech({ creates++; fake }) {}
        assertEquals(0, creates)
        speaker.speak("first")
        speaker.speak("second")
        assertTrue(fake.spoken.isEmpty())
        fake.callback!!(true)
        assertEquals(listOf("second" to true), fake.spoken)
        assertEquals(us, fake.selected)
        assertEquals(1, creates)
        speaker.close()
    }

    @Test fun longSelectionQueuesAllChunksAndNextClickFlushesOldSpeech() {
        val fake = FakeEngine()
        val speaker = EnglishSpeech({ fake }) {}
        val text = "all selected words ".repeat(8)
        speaker.speak(text)
        fake.callback!!(true)
        assertEquals(text, fake.spoken.joinToString("") { it.first })
        assertTrue(fake.spoken.first().second)
        assertTrue(fake.spoken.drop(1).none { it.second })
        speaker.speak("again")
        assertEquals("again" to true, fake.spoken.last())
        speaker.close()
    }

    @Test fun missingLocalVoiceShowsHintAndNeverSelectsNetworkVoice() {
        val fake = FakeEngine().apply { available = listOf(us.copy(network = true)) }
        var message: UiText? = null
        val speaker = EnglishSpeech({ fake }) { message = it }
        speaker.speak("private selection")
        fake.callback!!(true)
        assertNull(fake.selected)
        assertTrue(fake.spoken.isEmpty())
        assertEquals(R.string.error_speech_voice_missing, message!!.resource)
        assertEquals(1, fake.closed)
    }

    @Test fun stopWhileInitializingCancelsPendingTextAndCloseIgnoresLateCallback() {
        val fake = FakeEngine()
        val speaker = EnglishSpeech({ fake }) {}
        speaker.speak("pending")
        speaker.stop()
        fake.callback!!(true)
        assertTrue(fake.spoken.isEmpty())
        speaker.speak("now")
        assertEquals("now" to true, fake.spoken.single())
        speaker.close()
        speaker.close()
        fake.callback!!(true)
        speaker.speak("closed")
        assertEquals(1, fake.closed)
        assertEquals(1, fake.spoken.size)
    }

    @Test fun failedInitializationOrSpeakReportsAnErrorWithoutAffectingTranslation() {
        val fake = FakeEngine()
        var message: UiText? = null
        val speaker = EnglishSpeech({ fake }) { message = it }
        speaker.speak("hello")
        fake.callback!!(false)
        assertEquals(R.string.error_speech_voice_missing, message!!.resource)
        val failing = FakeEngine().apply { accept = false }
        val second = EnglishSpeech({ failing }) { message = it }
        second.speak("hello")
        failing.callback!!(true)
        assertEquals(R.string.error_speech, message!!.resource)
        assertEquals(1, failing.stopped)
        second.close()
    }
}
