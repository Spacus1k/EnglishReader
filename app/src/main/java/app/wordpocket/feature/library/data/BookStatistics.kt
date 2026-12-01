package app.wordpocket.feature.library.data

import org.json.JSONArray
import org.json.JSONObject
import app.wordpocket.feature.library.model.EpubBook
import app.wordpocket.feature.library.model.LibraryBookDetails
import app.wordpocket.feature.reader.model.ReadingPosition

/** Progress is based on the saved text position, not page count or font size. */
internal data class BookStatistics(val wordCount: Int, val paragraphLengths: List<List<Int>>) {
    fun details(position: ReadingPosition): LibraryBookDetails {
        val total = paragraphLengths.sumOf { chapter -> chapter.sumOf { it.toLong() } }
        val chapterIndex = position.chapter.coerceIn(paragraphLengths.indices)
        val chapter = paragraphLengths[chapterIndex]
        val paragraphIndex = position.paragraph.coerceIn(chapter.indices)
        val before = paragraphLengths.take(chapterIndex).sumOf { it.sumOf { length -> length.toLong() } } +
            chapter.take(paragraphIndex).sumOf { it.toLong() } +
            position.textOffset.coerceIn(0, chapter[paragraphIndex])
        return LibraryBookDetails(wordCount, if (total > 0) (before.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f)
    }

    fun toJson() = JSONObject().put("version", 1).put("wordCount", wordCount)
        .put("paragraphLengths", JSONArray().also { chapters ->
            paragraphLengths.forEach { chapters.put(JSONArray(it)) }
        })

    companion object {
        private val WORD = Regex("[\\p{L}\\p{N}]+(?:['’\\-][\\p{L}\\p{N}]+)*")

        fun fromBook(book: EpubBook) = BookStatistics(
            book.chapters.sumOf { chapter -> chapter.paragraphs.sumOf { WORD.findAll(it.text).count() } },
            book.chapters.map { chapter -> chapter.paragraphs.map { it.text.length } },
        )

        fun fromJson(json: JSONObject): BookStatistics {
            require(json.getInt("version") == 1)
            val wordCount = json.getInt("wordCount").also { require(it >= 0) }
            val chapters = json.getJSONArray("paragraphLengths")
            val lengths = (0 until chapters.length()).map { index ->
                val paragraphs = chapters.getJSONArray(index)
                (0 until paragraphs.length()).map { paragraphs.getInt(it).also { length -> require(length >= 0) } }
                    .also { require(it.isNotEmpty()) }
            }.also { require(it.isNotEmpty()) }
            return BookStatistics(wordCount, lengths)
        }
    }
}
