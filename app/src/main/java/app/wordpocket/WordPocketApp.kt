package app.wordpocket

import android.app.Application
import app.wordpocket.feature.favorites.data.VocabularyDatabase
import app.wordpocket.feature.translation.data.WordRepository
import app.wordpocket.feature.translation.data.TranslationPreferences
import app.wordpocket.feature.library.data.BookStore
import app.wordpocket.core.pronunciation.PronunciationStore

class WordPocketApp : Application() {
    val bookStore by lazy { BookStore(this) }
    val pronunciations by lazy { PronunciationStore(this) }
    val repository: WordRepository by lazy {
        WordRepository(VocabularyDatabase(this), TranslationPreferences(this))
    }
}
