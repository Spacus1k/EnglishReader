package app.wordpocket.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class VocabularyProviderTest {
    @Test fun oldSavedWordsRemainCompatible() {
        val old = JSONObject().put("word", "hello").put("translation", "привет")
        assertEquals("gemini", VocabularyItem.fromJson(old).provider)
    }

    @Test fun localProviderSurvivesSavingAndReading() {
        val item = VocabularyItem("hello", "привет", "", "", "", "mlkit")
        assertEquals(item, VocabularyItem.fromJson(item.toJson()))
    }

    @Test fun localWordDoesNotInventExamplesOrPartOfSpeech() {
        val translation = Translation("hello", "привет", "", "", "", emptyList())
        val item = translation.asVocabularyItem("mlkit")
        assertEquals("mlkit", item.provider)
        assertTrue(item.example.isEmpty())
        assertTrue(item.partOfSpeech.isEmpty())
    }
}
