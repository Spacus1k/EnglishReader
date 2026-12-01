package app.wordpocket.feature.favorites.model

import org.json.JSONObject

data class VocabularyItem(
    val word: String,
    val translation: String,
    val partOfSpeech: String,
    val example: String,
    val exampleTranslation: String,
    val provider: String = "unknown",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("word", word)
        .put("translation", translation)
        .put("partOfSpeech", partOfSpeech)
        .put("example", example)
        .put("exampleTranslation", exampleTranslation)
        .put("provider", provider)

    companion object {
        fun fromJson(json: JSONObject): VocabularyItem = VocabularyItem(
            word = json.getString("word").trim().also { require(it.isNotEmpty()) },
            translation = json.getString("translation").trim().also { require(it.isNotEmpty()) },
            partOfSpeech = json.optString("partOfSpeech"),
            example = json.optString("example"),
            exampleTranslation = json.optString("exampleTranslation"),
            // Legacy entries predate the provider field; retain their original provenance, not an active engine.
            provider = json.optString("provider", "gemini"),
        )
    }
}
