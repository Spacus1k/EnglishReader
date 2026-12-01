package app.wordpocket.feature.translation.data

import android.content.Context
import app.wordpocket.R
import app.wordpocket.core.text.UiText
import app.wordpocket.core.text.TextValidationException
import app.wordpocket.feature.translation.model.TranslationEngine

/** Persist the selected quick translator independently of reader settings. */
class TranslationPreferences(context: Context, name: String = "translation-preferences") {
    private val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun engine(): TranslationEngine = if (preferences.getString("quickEngine", "online") == "local")
        TranslationEngine.LOCAL else TranslationEngine.GOOGLE_ONLINE

    fun select(engine: TranslationEngine) {
        if (!preferences.edit().putString("quickEngine", if (engine == TranslationEngine.LOCAL) "local" else "online")
            .remove("googleOnlineConsent").commit())
            throw TextValidationException(UiText(R.string.error_translation_method_save))
    }
}
