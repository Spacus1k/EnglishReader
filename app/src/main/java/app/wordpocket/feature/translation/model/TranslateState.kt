package app.wordpocket.feature.translation.model

data class TranslateState(
    val source: String = "",
    val loading: Boolean = false,
    val result: TranslationResult? = null,
    val error: String? = null,
    val message: String? = null,
    val saving: Boolean = false,
    val engine: TranslationEngine = TranslationEngine.LOCAL,
    val needsModel: Boolean = false,
    val downloading: Boolean = false,
    val context: String = "",
)
