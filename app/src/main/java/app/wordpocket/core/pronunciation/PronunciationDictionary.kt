package app.wordpocket.core.pronunciation

import java.io.Reader
import java.util.Locale

/** Exact dictionary lookup only: do not guess pronunciation from spelling or strip word endings. */
class PronunciationDictionary private constructor(private val entries: Map<String, String>) {
    fun lookup(word: String): String? = key(word)?.let(entries::get)

    companion object {
        private val englishWord = Regex("[a-z]+(?:['-][a-z]+)*")

        private fun key(word: String): String? = word.trim().lowercase(Locale.ROOT).replace('’', '\'')
            .takeIf { englishWord.matches(it) }

        fun read(reader: Reader): PronunciationDictionary {
            val entries = HashMap<String, String>()
            reader.buffered().useLines { lines -> lines.forEach { line ->
                val separator = line.indexOf('\t')
                if (separator > 0) {
                    val word = key(line.substring(0, separator))
                    val ipa = line.substring(separator + 1).trim()
                    if (word != null && ipa.startsWith('/') && ipa.endsWith('/')) entries[word] = ipa
                }
            } }
            return PronunciationDictionary(entries)
        }
    }
}
