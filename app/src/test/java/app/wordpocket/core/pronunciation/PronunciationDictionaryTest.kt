package app.wordpocket.core.pronunciation

import org.junit.Assert.*
import org.junit.Test

class PronunciationDictionaryTest {
    private val dictionary = PronunciationDictionary.read("""
        reading	/ˈɹɛdɪŋ/, /ˈɹidɪŋ/
        don't	/ˈdoʊnt/
        well-known	/ˌwɛɫˈnoʊn/
        malformed
        invalid	invalid
    """.trimIndent().reader())

    @Test fun preservesIpaStressAndAllVariants() {
        assertEquals("/ˈɹɛdɪŋ/, /ˈɹidɪŋ/", dictionary.lookup("reading"))
    }

    @Test fun ignoresCaseAndSupportsCurlyApostropheAndHyphen() {
        assertEquals("/ˈɹɛdɪŋ/, /ˈɹidɪŋ/", dictionary.lookup("  READING  "))
        assertEquals("/ˈdoʊnt/", dictionary.lookup("Don’t"))
        assertEquals("/ˌwɛɫˈnoʊn/", dictionary.lookup("well-known"))
    }

    @Test fun unknownWordsAndPhrasesAreNotGuessed() {
        listOf("unknown", "readings", "reading a book", "reading!", "слово", "", "123", "invalid")
            .forEach { assertNull(dictionary.lookup(it)) }
    }
}
