package app.wordpocket.feature.translation.model

data class TranslationResult(val translation: Translation, val fromCache: Boolean, val engine: TranslationEngine = TranslationEngine.LOCAL)
