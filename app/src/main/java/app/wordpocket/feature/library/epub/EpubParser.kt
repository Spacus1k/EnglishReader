package app.wordpocket.feature.library.epub

import app.wordpocket.R
import app.wordpocket.core.text.UiText

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.File
import java.io.InputStream
import java.net.URI
import java.util.zip.ZipFile
import app.wordpocket.feature.library.model.BookParagraph
import app.wordpocket.feature.library.model.BookChapter
import app.wordpocket.feature.library.model.EpubBook

class EpubException(override val userText: app.wordpocket.core.text.UiText) :
    Exception("EPUB failed: ${userText.resource}"), app.wordpocket.core.text.HasUserText

/** Text-first EPUB 2/3. Never executes scripts, fetches URLs, or extracts archive paths to disk. */
class EpubParser(private val text: (app.wordpocket.core.text.UiText) -> String) {
    fun parse(file: File): EpubBook {
        try {
            if (file.length() > MAX_ARCHIVE_BYTES) fail(UiText(R.string.error_epub_archive_size))
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().take(5001).toList()
                if (entries.size > 5000) fail(UiText(R.string.error_epub_entry_count))
                if (entries.map { it.name }.distinct().size != entries.size) fail(UiText(R.string.error_epub_duplicate_entries))
                var totalRead = 0L
                fun read(path: String): String {
                    val entry = zip.getEntry(path) ?: fail(UiText(R.string.error_epub_missing_entry))
                    if (entry.isDirectory || entry.size > MAX_ENTRY_BYTES) fail(UiText(R.string.error_epub_entry_size))
                    val bytes = entry.let { zip.getInputStream(it).use { input -> readLimited(input, MAX_ENTRY_BYTES) } }
                    totalRead += bytes.size
                    if (totalRead > 24L * 1024 * 1024) fail(UiText(R.string.error_epub_text_size))
                    return bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                }
                val container = xml(read("META-INF/container.xml"))
                val rootfile = container.getAllElements().firstOrNull { it.localName() == "rootfile" }
                    ?: fail(UiText(R.string.error_epub_missing_metadata))
                val opfPath = resolvePath("", rootfile.attr("full-path"))
                val opf = xml(read(opfPath))
                if (opf.getAllElements().none { it.localName() == "package" }) fail(UiText(R.string.error_epub_metadata))
                if (opf.getAllElements().any { it.localName() == "meta" && it.attr("property") == "rendition:layout" && it.text() == "pre-paginated" }) {
                    fail(UiText(R.string.error_epub_fixed_layout))
                }
                val items = opf.getAllElements().filter { it.localName() == "item" }.associateBy { it.attr("id") }
                val spine = opf.getAllElements().filter { it.localName() == "itemref" && it.attr("linear") != "no" }
                if (spine.isEmpty() || spine.size > 1000) fail(UiText(R.string.error_epub_spine))
                val encrypted = zip.getEntry("META-INF/encryption.xml")?.let {
                    xml(read(it.name)).getAllElements().filter { node -> node.localName() == "CipherReference" }
                        .map { node -> resolvePath("", node.attr("URI")) }.toSet()
                }.orEmpty()
                val chapters = spine.mapNotNull { ref ->
                    val item = items[ref.attr("idref")] ?: fail(UiText(R.string.error_epub_spine_corrupt))
                    val path = resolvePath(opfPath.substringBeforeLast('/', ""), item.attr("href"))
                    if (path in encrypted) fail(UiText(R.string.error_epub_drm))
                    if (item.attr("properties").split(' ').contains("nav")) return@mapNotNull null
                    if (item.attr("media-type") !in listOf("application/xhtml+xml", "text/html")) {
                        fail(UiText(R.string.error_epub_nontext_section))
                    }
                    val html = Jsoup.parse(read(path))
                    html.select("script, style, noscript, iframe, object, svg, math, nav, [hidden], [aria-hidden=true]").remove()
                    val paragraphs = paragraphs(html.body())
                    if (paragraphs.isEmpty()) null else BookChapter(
                        paragraphs.firstOrNull { it.heading }?.text?.take(160)
                            ?: html.title().takeIf { it.isNotBlank() }?.take(160) ?: text(UiText(R.string.epub_chapter_fallback, spine.indexOf(ref) + 1)), paragraphs)
                }
                if (chapters.isEmpty()) fail(UiText(R.string.error_epub_no_text))
                val metadata = opf.getAllElements().firstOrNull { it.localName() == "metadata" }
                return EpubBook(
                    metadata?.getAllElements()?.firstOrNull { it.localName() == "title" }?.text()?.take(300)?.ifBlank { null } ?: text(UiText(R.string.epub_title_fallback)),
                    metadata?.getAllElements()?.filter { it.localName() == "creator" }?.joinToString(", ") { it.text() }?.take(300).orEmpty(), chapters,
                )
            }
        } catch (error: EpubException) { throw error }
        catch (_: Exception) { fail(UiText(R.string.error_epub_read)) }
    }

    private fun paragraphs(root: Element): List<BookParagraph> {
        val result = mutableListOf<BookParagraph>()
        val buffer = StringBuilder()
        var heading = false
        fun flush() {
            val text = buffer.toString().replace(Regex("[\\s\u00a0]+"), " ").trim()
            buffer.setLength(0)
            if (text.isNotBlank()) {
                // Limit layout work for EPUBs containing very long paragraphs.
                var start = 0
                while (start < text.length) {
                    var end = minOf(start + 3000, text.length)
                    if (end < text.length) text.lastIndexOf(' ', end).takeIf { it > start + 1500 }?.let { end = it }
                    result.add(BookParagraph(text.substring(start, end).trim(), heading))
                    start = end
                }
                if (result.size > 100_000) fail(UiText(R.string.error_epub_paragraph_count))
            }
        }
        fun visit(node: Node, depth: Int) {
            if (depth > 150) fail(UiText(R.string.error_epub_markup_complexity))
            if (node is TextNode) { buffer.append(node.wholeText); return }
            if (node !is Element) return
            val tag = node.normalName()
            val block = tag in setOf("p", "div", "section", "article", "li", "blockquote", "pre", "h1", "h2", "h3", "h4", "h5", "h6", "tr")
            if (tag == "br") { buffer.append(' '); return }
            if (tag in setOf("td", "th")) buffer.append(' ')
            if (block) flush()
            val oldHeading = heading
            if (tag.matches(Regex("h[1-6]"))) heading = true
            node.childNodes().forEach { visit(it, depth + 1) }
            if (block) flush()
            heading = oldHeading
        }
        visit(root, 0)
        flush()
        return result
    }

    private fun xml(text: String) = Jsoup.parse(text, "", Parser.xmlParser())
    private fun Element.localName() = tagName().substringAfter(':')
    private fun fail(message: UiText): Nothing = throw EpubException(message)

    companion object {
        const val MAX_ARCHIVE_BYTES = 50L * 1024 * 1024
        private const val MAX_ENTRY_BYTES = 5L * 1024 * 1024

        fun readLimited(input: InputStream, maxBytes: Long): ByteArray {
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) throw EpubException(UiText(R.string.error_epub_file_size))
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        }

        fun resolvePath(baseDirectory: String, href: String): String {
            val uri = runCatching { URI(href.replace(" ", "%20")) }.getOrNull()
                ?: throw EpubException(UiText(R.string.error_epub_link))
            if (uri.isAbsolute || uri.rawAuthority != null) throw EpubException(UiText(R.string.error_epub_external_link))
            val path = uri.path.orEmpty()
            if (path.startsWith('/') || path.contains('\\') || path.contains('\u0000')) throw EpubException(UiText(R.string.error_epub_unsafe_path))
            val parts = mutableListOf<String>()
            (listOf(baseDirectory, path).joinToString("/")).split('/').forEach {
                when (it) {
                    "", "." -> Unit
                    ".." -> if (parts.isEmpty()) throw EpubException(UiText(R.string.error_epub_unsafe_path)) else parts.removeAt(parts.lastIndex)
                    else -> parts.add(it)
                }
            }
            return parts.joinToString("/").ifBlank { throw EpubException(UiText(R.string.error_epub_empty_path)) }
        }
    }
}
