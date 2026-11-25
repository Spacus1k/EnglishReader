package app.wordpocket.reader

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.File
import java.io.InputStream
import java.net.URI
import java.util.zip.ZipFile

class EpubException(message: String) : Exception(message)

/** Text-first EPUB 2/3. Never executes scripts, fetches URLs, or extracts archive paths to disk. */
class EpubParser {
    fun parse(file: File): EpubBook {
        try {
            if (file.length() > MAX_ARCHIVE_BYTES) fail("Книга больше 50 МБ. Для первой версии выберите EPUB меньшего размера.")
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().take(5001).toList()
                if (entries.size > 5000) fail("В EPUB слишком много файлов.")
                if (entries.map { it.name }.distinct().size != entries.size) fail("EPUB содержит повторяющиеся имена файлов.")
                var totalRead = 0L
                fun read(path: String): String {
                    val entry = zip.getEntry(path) ?: fail("В EPUB отсутствует один из необходимых файлов.")
                    if (entry.isDirectory || entry.size > MAX_ENTRY_BYTES) fail("Один из разделов EPUB слишком большой.")
                    val bytes = entry.let { zip.getInputStream(it).use { input -> readLimited(input, MAX_ENTRY_BYTES) } }
                    totalRead += bytes.size
                    if (totalRead > 24L * 1024 * 1024) fail("Текст EPUB слишком большой для первой версии.")
                    return bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                }
                val container = xml(read("META-INF/container.xml"))
                val rootfile = container.getAllElements().firstOrNull { it.localName() == "rootfile" }
                    ?: fail("Не найдено описание книги EPUB.")
                val opfPath = resolvePath("", rootfile.attr("full-path"))
                val opf = xml(read(opfPath))
                if (opf.getAllElements().none { it.localName() == "package" }) fail("Некорректное описание EPUB.")
                if (opf.getAllElements().any { it.localName() == "meta" && it.attr("property") == "rendition:layout" && it.text() == "pre-paginated" }) {
                    fail("EPUB с фиксированной вёрсткой пока не поддерживается. Нужна обычная текстовая книга.")
                }
                val items = opf.getAllElements().filter { it.localName() == "item" }.associateBy { it.attr("id") }
                val spine = opf.getAllElements().filter { it.localName() == "itemref" && it.attr("linear") != "no" }
                if (spine.isEmpty() || spine.size > 1000) fail("Не найден порядок чтения или в книге слишком много разделов.")
                val encrypted = zip.getEntry("META-INF/encryption.xml")?.let {
                    xml(read(it.name)).getAllElements().filter { node -> node.localName() == "CipherReference" }
                        .map { node -> resolvePath("", node.attr("URI")) }.toSet()
                }.orEmpty()
                val chapters = spine.mapNotNull { ref ->
                    val item = items[ref.attr("idref")] ?: fail("Повреждён порядок разделов EPUB.")
                    val path = resolvePath(opfPath.substringBeforeLast('/', ""), item.attr("href"))
                    if (path in encrypted) fail("Эта книга зашифрована или защищена DRM. Поддерживаются EPUB без DRM.")
                    if (item.attr("properties").split(' ').contains("nav")) return@mapNotNull null
                    if (item.attr("media-type") !in listOf("application/xhtml+xml", "text/html")) {
                        fail("В книге есть нетекстовый раздел. Такой EPUB пока не поддерживается.")
                    }
                    val html = Jsoup.parse(read(path))
                    html.select("script, style, noscript, iframe, object, svg, math, nav, [hidden], [aria-hidden=true]").remove()
                    val paragraphs = paragraphs(html.body())
                    if (paragraphs.isEmpty()) null else BookChapter(
                        paragraphs.firstOrNull { it.heading }?.text?.take(160)
                            ?: html.title().takeIf { it.isNotBlank() }?.take(160) ?: "Раздел ${spine.indexOf(ref) + 1}", paragraphs)
                }
                if (chapters.isEmpty()) fail("В EPUB не найден текст. Книги только с изображениями пока не поддерживаются.")
                val metadata = opf.getAllElements().firstOrNull { it.localName() == "metadata" }
                return EpubBook(
                    metadata?.getAllElements()?.firstOrNull { it.localName() == "title" }?.text()?.take(300)?.ifBlank { null } ?: "Без названия",
                    metadata?.getAllElements()?.filter { it.localName() == "creator" }?.joinToString(", ") { it.text() }?.take(300).orEmpty(), chapters,
                )
            }
        } catch (error: EpubException) { throw error }
        catch (_: Exception) { fail("Не удалось прочитать EPUB. Проверьте, что файл не повреждён и не защищён DRM.") }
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
                if (result.size > 100_000) fail("В книге слишком много абзацев.")
            }
        }
        fun visit(node: Node, depth: Int) {
            if (depth > 150) fail("Слишком сложная разметка EPUB.")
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
    private fun fail(message: String): Nothing = throw EpubException(message)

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
                if (total > maxBytes) throw EpubException("Файл или раздел EPUB слишком большой.")
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        }

        fun resolvePath(baseDirectory: String, href: String): String {
            val uri = runCatching { URI(href.replace(" ", "%20")) }.getOrNull()
                ?: throw EpubException("Некорректная ссылка внутри EPUB.")
            if (uri.isAbsolute || uri.rawAuthority != null) throw EpubException("Внешние ссылки вместо текста EPUB не поддерживаются.")
            val path = uri.path.orEmpty()
            if (path.startsWith('/') || path.contains('\\') || path.contains('\u0000')) throw EpubException("Небезопасный путь в EPUB.")
            val parts = mutableListOf<String>()
            (listOf(baseDirectory, path).joinToString("/")).split('/').forEach {
                when (it) {
                    "", "." -> Unit
                    ".." -> if (parts.isEmpty()) throw EpubException("Небезопасный путь в EPUB.") else parts.removeAt(parts.lastIndex)
                    else -> parts.add(it)
                }
            }
            return parts.joinToString("/").ifBlank { throw EpubException("Пустой путь в EPUB.") }
        }
    }
}
