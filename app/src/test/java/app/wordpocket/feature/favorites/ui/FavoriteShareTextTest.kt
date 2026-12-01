package app.wordpocket.feature.favorites.ui

import app.wordpocket.feature.favorites.model.SavedWord
import app.wordpocket.feature.favorites.model.VocabularyItem
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteShareTextTest {
    private val word = SavedWord(1, VocabularyItem("reading", "чтение\nчитающий", "", "", ""), "Private book context", 0)

    @Test fun sharesWordAllPronunciationVariantsAndFullTranslationButNotBookContext() {
        assertEquals("reading\n/ˈɹɛdɪŋ/, /ˈɹidɪŋ/\nчтение\nчитающий", wordShareText(word, "/ˈɹɛdɪŋ/, /ˈɹidɪŋ/"))
    }

    @Test fun missingPronunciationIsNotGuessedOrIncludedAsEmptyLine() {
        assertEquals("reading\nчтение\nчитающий", wordShareText(word, null))
        assertEquals("reading\nчтение\nчитающий", wordShareText(word, " "))
    }
}
