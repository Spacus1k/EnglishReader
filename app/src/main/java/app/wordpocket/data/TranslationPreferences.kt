package app.wordpocket.data

import android.content.Context

/** Independent of Gemini credentials: removing a key must not reset the quick translator. */
class TranslationPreferences(context: Context, name: String = "translation-preferences") {
    private val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun engine(): TranslationEngine = if (preferences.getString("quickEngine", "online") == "local")
        TranslationEngine.LOCAL else TranslationEngine.GOOGLE_ONLINE

    fun onlineAllowed(): Boolean = engine() == TranslationEngine.GOOGLE_ONLINE && preferences.getBoolean("googleOnlineConsent", false)

    fun select(engine: TranslationEngine, consent: Boolean = false) {
        require(engine != TranslationEngine.GEMINI) { "Gemini доступен по отдельной кнопке." }
        require(engine != TranslationEngine.GOOGLE_ONLINE || consent) {
            "Подтвердите отправку выбранного текста в неофициальный онлайн-сервис Google."
        }
        check(preferences.edit().putString("quickEngine", if (engine == TranslationEngine.LOCAL) "local" else "online")
            .putBoolean("googleOnlineConsent", engine == TranslationEngine.GOOGLE_ONLINE && consent).commit()) {
            "Не удалось сохранить способ перевода."
        }
    }
}
