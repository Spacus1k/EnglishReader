package app.wordpocket

import android.app.Application
import app.wordpocket.data.CredentialStore
import app.wordpocket.data.VocabularyDatabase
import app.wordpocket.data.WordRepository
import app.wordpocket.data.TranslationPreferences
import app.wordpocket.network.GeminiClient
import app.wordpocket.reader.BookStore
import app.wordpocket.pronunciation.PronunciationStore

class WordPocketApp : Application() {
    val bookStore by lazy { BookStore(this) }
    val pronunciations by lazy { PronunciationStore(this) }
    val repository: WordRepository by lazy {
        WordRepository(CredentialStore(this), VocabularyDatabase(this), GeminiClient(), TranslationPreferences(this))
    }
}
