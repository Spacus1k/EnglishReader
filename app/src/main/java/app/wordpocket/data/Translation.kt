package app.wordpocket.data

import org.json.JSONArray
import org.json.JSONObject

data class VocabularyItem(
    val word: String,
    val translation: String,
    val partOfSpeech: String,
    val example: String,
    val exampleTranslation: String,
    val provider: String = "gemini",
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
            provider = json.optString("provider", "gemini"),
        )
    }
}

data class Translation(
    val source: String,
    val translation: String,
    val partOfSpeech: String,
    val example: String,
    val exampleTranslation: String,
    val vocabulary: List<VocabularyItem>,
) {
    fun asVocabularyItem(provider: String = "gemini") = VocabularyItem(source, translation, partOfSpeech, example, exampleTranslation, provider)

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

data class SavedWord(val id: Long, val item: VocabularyItem, val context: String, val addedAt: Long)

fun normalizedWord(word: String): String = word.trim()
    .replace(Regex("\\s+"), " ").lowercase(java.util.Locale.ROOT)

fun prepareSource(text: String): String = text.trim().also {
    require(it.isNotBlank()) { "Сначала выделите слово или предложение." }
    require(it.length <= 4_000) { "Выделите не больше 4000 символов за один раз." }
}
