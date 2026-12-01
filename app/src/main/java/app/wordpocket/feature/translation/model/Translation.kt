package app.wordpocket.feature.translation.model

import app.wordpocket.feature.favorites.model.VocabularyItem

import org.json.JSONArray
import org.json.JSONObject

data class Translation(
    val source: String,
    val translation: String,
    val partOfSpeech: String,
    val example: String,
    val exampleTranslation: String,
    val vocabulary: List<VocabularyItem>,
) {
    fun asVocabularyItem(provider: String = "unknown") = VocabularyItem(source, translation, partOfSpeech, example, exampleTranslation, provider)

    fun toJson(): JSONObject = JSONObject()
        .put("source", source)
        .put("translation", translation)
        .put("partOfSpeech", partOfSpeech)
        .put("example", example)
        .put("exampleTranslation", exampleTranslation)
        .put("vocabulary", JSONArray().also { array -> vocabulary.forEach { array.put(it.toJson()) } })

    companion object {
        fun fromJson(source: String, json: JSONObject): Translation {
            val array = json.optJSONArray("vocabulary") ?: JSONArray()
            return Translation(
                source = source,
                translation = json.getString("translation").trim().also { require(it.isNotEmpty()) },
                partOfSpeech = json.optString("partOfSpeech"),
                example = json.optString("example"),
                exampleTranslation = json.optString("exampleTranslation"),
                vocabulary = (0 until minOf(array.length(), 8)).map {
                    VocabularyItem.fromJson(array.getJSONObject(it))
                },
            )
        }
    }
}
