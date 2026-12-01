package app.wordpocket.feature.favorites.model

data class SavedWord(val id: Long, val item: VocabularyItem, val context: String, val addedAt: Long)
