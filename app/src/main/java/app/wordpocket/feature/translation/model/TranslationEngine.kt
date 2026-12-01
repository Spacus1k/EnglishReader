package app.wordpocket.feature.translation.model

enum class TranslationEngine(val provider: String) { LOCAL("mlkit"), GOOGLE_ONLINE("google-online") }
