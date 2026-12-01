package app.wordpocket.feature.favorites.model

fun normalizedWord(word: String): String = word.trim()
    .replace(Regex("\\s+"), " ").lowercase(java.util.Locale.ROOT)
