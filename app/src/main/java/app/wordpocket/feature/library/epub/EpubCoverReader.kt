package app.wordpocket.feature.library.epub

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.File
import java.util.zip.ZipFile

/** Read only a declared local cover; never fetch URLs, execute markup or unpack archive paths. */
internal object EpubCoverReader {
    private const val MAX_MARKUP_BYTES = 1024L * 1024
    private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
    private val IMAGE_TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/gif")

    fun read(file: File): ByteArray? {
        if (file.length() > EpubParser.MAX_ARCHIVE_BYTES) return null
        return runCatching {
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().take(5001).toList()
                if (entries.size > 5000 || entries.map { it.name }.distinct().size != entries.size) return null
                fun bytes(path: String, limit: Long): ByteArray? {
                    val entry = zip.getEntry(path) ?: return null
                    if (entry.isDirectory || entry.size > limit) return null
                    return runCatching { zip.getInputStream(entry).use { EpubParser.readLimited(it, limit) } }.getOrNull()
                }
                fun xml(path: String): Element? = bytes(path, MAX_MARKUP_BYTES)?.let {
                    Jsoup.parse(it.toString(Charsets.UTF_8).removePrefix("\uFEFF"), "", Parser.xmlParser())
                }
                fun path(base: String, href: String): String? = href.takeIf { it.isNotBlank() }?.let {
                    runCatching { EpubParser.resolvePath(base, it) }.getOrNull()
                }
                val container = xml("META-INF/container.xml") ?: return null
                val rootfile = container.getAllElements().firstOrNull { it.localName() == "rootfile" } ?: return null
                val opfPath = path("", rootfile.attr("full-path")) ?: return null
                val opf = xml(opfPath) ?: return null
                val base = opfPath.substringBeforeLast('/', "")
                val encrypted = xml("META-INF/encryption.xml")?.getAllElements()
                    ?.filter { it.localName() == "CipherReference" }?.mapNotNull { path("", it.attr("URI")) }?.toSet().orEmpty()
                val items = opf.getAllElements().filter { it.localName() == "item" }
                val byId = items.associateBy { it.attr("id") }
                val candidates = linkedSetOf<String>()
                // EPUB 3: a manifest image with properties="cover-image".
                items.filter { "cover-image" in it.attr("properties").split(Regex("\\s+")) }
                    .forEach { path(base, it.attr("href"))?.let(candidates::add) }
                // EPUB 2: metadata points to the cover's manifest ID.
                opf.getAllElements().filter { it.localName() == "meta" && it.attr("name").equals("cover", true) }
                    .forEach { meta -> byId[meta.attr("content")]?.let { item ->
                        path(base, item.attr("href"))?.let(candidates::add)
                    } }
                // Some EPUBs declare a cover page instead of the image itself.
                opf.getAllElements().filter { it.localName() == "reference" && it.attr("type") == "cover" }
                    .forEach { path(base, it.attr("href"))?.let(candidates::add) }
                items.filter { it.attr("id").equals("cover", true) ||
                    it.attr("href").substringAfterLast('/').substringBeforeLast('.').equals("cover", true) }
                    .forEach { path(base, it.attr("href"))?.let(candidates::add) }

                val manifest = items.mapNotNull { item -> path(base, item.attr("href"))?.let { it to item } }.toMap()
                for (candidate in candidates.take(8)) {
                    if (candidate in encrypted) continue
                    val type = manifest[candidate]?.attr("media-type")
                    if (type in IMAGE_TYPES) bytes(candidate, MAX_IMAGE_BYTES)?.let { return it }
                    if (type !in setOf("application/xhtml+xml", "text/html", "image/svg+xml")) continue
                    val markup = bytes(candidate, MAX_MARKUP_BYTES) ?: continue
                    val page = Jsoup.parse(markup.toString(Charsets.UTF_8).removePrefix("\uFEFF"), "", Parser.xmlParser())
                    val pageBase = candidate.substringBeforeLast('/', "")
                    for (image in page.getAllElements().filter { it.localName() in setOf("img", "image") }.take(8)) {
                        val href = if (image.localName() == "img") image.attr("src")
                            else image.attr("href").ifBlank { image.attr("xlink:href") }
                        val imagePath = path(pageBase, href) ?: continue
                        if (imagePath in encrypted || manifest[imagePath]?.attr("media-type") !in IMAGE_TYPES) continue
                        bytes(imagePath, MAX_IMAGE_BYTES)?.let { return it }
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun Element.localName() = tagName().substringAfter(':')
}
