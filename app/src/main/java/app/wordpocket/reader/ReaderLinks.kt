package app.wordpocket.reader

import java.net.URLEncoder

enum class ReaderWebsite { CAMBRIDGE, COLLOCATIONS }

/** Only fixed HTTPS hosts; selected book text is data, never a URL or a path. */
fun readerWebsiteUrl(website: ReaderWebsite, selectedText: String): String {
    val query = URLEncoder.encode(selectedText.trim().take(4000), "UTF-8")
    return when (website) {
        ReaderWebsite.CAMBRIDGE -> "https://dictionary.cambridge.org/search/english/direct/?q=$query"
        ReaderWebsite.COLLOCATIONS -> "https://skell.sketchengine.eu/#result?lang=en&query=$query&f=wordsketch"
    }
}
