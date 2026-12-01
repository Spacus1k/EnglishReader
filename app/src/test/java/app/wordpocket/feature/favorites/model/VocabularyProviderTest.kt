package app.wordpocket.feature.favorites.model

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import app.wordpocket.feature.translation.model.Translation

class VocabularyProviderTest {
    @Test fun oldSavedWordsRemainCompatible() {
        val old = JSONObject().put("word", "hello").put("translation", "привет")
        assertEquals("gemini", VocabularyItem.fromJson(old).provider)
    }

    @Test fun localProviderSurvivesSavingAndReading() {
        val item = VocabularyItem("hello", "привет", "", "", "", "mlkit")
        assertEquals(item, VocabularyItem.fromJson(item.toJson()))
    }

    @Test fun legacyExplanationsRemainReadableWithoutAnActiveProvider() {
        val item = VocabularyItem("bank", "берег", "noun", "A river bank.", "Берег реки.", "gemini")
        assertEquals(item, VocabularyItem.fromJson(item.toJson()))
    }

    @Test fun unspecifiedNewProviderIsNotGemini() {
        assertEquals("unknown", VocabularyItem("hello", "привет", "", "", "").provider)
        assertEquals("unknown", Translation("hello", "привет", "", "", "", emptyList()).asVocabularyItem().provider)
    }

    @Test fun localWordDoesNotInventExamplesOrPartOfSpeech() {
        val translation = Translation("hello", "привет", "", "", "", emptyList())
        val item = translation.asVocabularyItem("mlkit")
        assertEquals("mlkit", item.provider)
        assertTrue(item.example.isEmpty())
        assertTrue(item.partOfSpeech.isEmpty())
    }
}
