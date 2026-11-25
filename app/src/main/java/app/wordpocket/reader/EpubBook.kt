package app.wordpocket.reader

import org.json.JSONArray
import org.json.JSONObject
import java.text.BreakIterator
import java.util.Locale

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

data class ReaderSelection(val word: String, val sentence: String)

/** Exact range in original paragraphs, with an exclusive end offset. */
data class ReaderWordSelection(val translation: ReaderSelection, val paragraph: Int, val start: Int, val end: Int,
    val endParagraph: Int = paragraph)

/** Keep apostrophes and hyphens inside English words, but never translate punctuation taps. */
val ENGLISH_WORD = Regex("[A-Za-z]+(?:['’\\-][A-Za-z]+)*")

fun selectionAt(text: String, offset: Int): ReaderSelection? {
    if (offset !in text.indices) return null
    val word = ENGLISH_WORD.findAll(text).firstOrNull { offset in it.range } ?: return null
    val sentences = BreakIterator.getSentenceInstance(Locale.ENGLISH).apply { setText(text) }
    val start = sentences.preceding(word.range.first + 1).let { if (it == BreakIterator.DONE) 0 else it }
    val end = sentences.following(word.range.last).let { if (it == BreakIterator.DONE) text.length else it }
    // A damaged book may contain a single enormous "sentence". Bound the context around the tapped word.
    val boundedStart = maxOf(start, word.range.first - 700)
    val boundedEnd = minOf(end, word.range.last + 701)
    return ReaderSelection(word.value, text.substring(boundedStart, boundedEnd).trim())
}
