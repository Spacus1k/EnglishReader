package app.wordpocket.feature.library.model

import org.json.JSONArray
import org.json.JSONObject

data class BookParagraph(val text: String, val heading: Boolean = false)
data class BookChapter(val title: String, val paragraphs: List<BookParagraph>)
data class EpubBook(val title: String, val author: String, val chapters: List<BookChapter>) {
    fun toJson(): JSONObject = JSONObject().put("title", title).put("author", author)
        .put("chapters", JSONArray().also { chaptersJson -> chapters.forEach { chapter ->
            chaptersJson.put(JSONObject().put("title", chapter.title).put("paragraphs", JSONArray().also { paragraphs ->
                chapter.paragraphs.forEach { paragraphs.put(JSONObject().put("text", it.text).put("heading", it.heading)) }
            }))
        } })

    companion object {
        fun fromJson(json: JSONObject) = EpubBook(json.getString("title"), json.optString("author"),
            json.getJSONArray("chapters").let { chapters -> (0 until chapters.length()).map { index ->
                val chapter = chapters.getJSONObject(index)
                BookChapter(chapter.getString("title"), chapter.getJSONArray("paragraphs").let { paragraphs ->
                    (0 until paragraphs.length()).map { i -> paragraphs.getJSONObject(i).let {
                        BookParagraph(it.getString("text"), it.optBoolean("heading"))
                    } }
                })
            } })
    }
}
