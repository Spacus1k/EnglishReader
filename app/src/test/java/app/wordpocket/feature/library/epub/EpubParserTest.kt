package app.wordpocket.feature.library.epub

import app.wordpocket.R

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import app.wordpocket.feature.library.model.EpubBook
import app.wordpocket.feature.reader.selection.ENGLISH_WORD

class EpubParserTest {
    private fun parse(overrides: Map<String, String> = emptyMap(), opf: String = DEFAULT_OPF): EpubBook {
        val file = File.createTempFile("epub-test", ".epub")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                (mapOf(
                    "mimetype" to "application/epub+zip",
                    "META-INF/container.xml" to """<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/book.opf"/></rootfiles></container>""",
                    "OPS/book.opf" to opf,
                    "OPS/first.xhtml" to "<html><body><h1>First</h1><p>Hello <em>world</em> &amp; friends.</p></body></html>",
                    "OPS/second.xhtml" to "<html><body><h2>Second</h2><p>A second chapter.</p></body></html>",
                ) + overrides).forEach { (name, text) ->
                    zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
                }
            }
            return EpubParser { "resource-${it.resource}" }.parse(file)
        } finally { file.delete() }
    }

    @Test fun metadataSpineAndInlineTextArePreserved() {
        val book = parse()
        assertEquals("A test book", book.title)
        assertEquals("An author", book.author)
        assertEquals(listOf("Second", "First"), book.chapters.map { it.title })
        assertEquals("Hello world & friends.", book.chapters[1].paragraphs.last().text)
        assertTrue(book.chapters[1].paragraphs.first().heading)
    }
    @Test fun activeMarkupIsNotIncluded() {
        val book = parse(mapOf("OPS/first.xhtml" to "<body><p>Visible text.</p><script>steal()</script><style>hidden</style><div hidden>SECRET</div><iframe src='https://example.com'>REMOTE</iframe></body>"))
        assertEquals(listOf("Visible text."), book.chapters[1].paragraphs.map { it.text })
    }
    @Test fun bodyTextWithoutParagraphsAndNestedBlocksWorks() {
        val book = parse(mapOf("OPS/first.xhtml" to "<body>Start <em>here</em><div><p>One.</p><p>Two<br/>lines.</p></div>End.</body>"))
        assertEquals(listOf("Start here", "One.", "Two lines.", "End."), book.chapters[1].paragraphs.map { it.text })
    }
    @Test fun encryptedSpineIsRejected() {
        expectFailure(R.string.error_epub_drm) { parse(mapOf("META-INF/encryption.xml" to "<encryption><EncryptedData><CipherData><CipherReference URI='OPS/first.xhtml'/></CipherData></EncryptedData></encryption>")) }
    }
    @Test fun encryptedFontsDoNotRejectReadableText() {
        assertEquals(2, parse(mapOf("META-INF/encryption.xml" to "<encryption><CipherReference URI='OPS/font.otf'/></encryption>")).chapters.size)
    }
    @Test fun fixedLayoutIsRejected() {
        expectFailure(R.string.error_epub_fixed_layout) { parse(opf = DEFAULT_OPF.replace("</metadata>", "<meta property='rendition:layout'>pre-paginated</meta></metadata>")) }
    }
    @Test fun missingSpineFileIsRejected() {
        expectFailure(R.string.error_epub_missing_entry) { parse(opf = DEFAULT_OPF.replace("first.xhtml", "missing.xhtml")) }
    }
    @Test fun externalChapterIsRejected() {
        expectFailure(R.string.error_epub_external_link) { parse(opf = DEFAULT_OPF.replace("first.xhtml", "https://example.com/book")) }
    }
    @Test fun missingSpineIsRejected() {
        expectFailure(R.string.error_epub_spine) { parse(opf = DEFAULT_OPF.replace(Regex("<spine>.*?</spine>"), "<spine/>")) }
    }
    @Test fun hugeParagraphsAreChunkedForLayout() {
        val book = parse(mapOf("OPS/first.xhtml" to "<body><p>${"word ".repeat(2000)}</p></body>"))
        assertTrue(book.chapters[1].paragraphs.all { it.text.length <= 3000 })
        assertEquals(2000, book.chapters[1].paragraphs.sumOf { ENGLISH_WORD.findAll(it.text).count() })
    }
    @Test fun archiveTraversalIsRejected() {
        expectFailure(R.string.error_epub_unsafe_path) { EpubParser.resolvePath("OPS", "../../outside.xhtml") }
        expectFailure(R.string.error_epub_unsafe_path) { EpubParser.resolvePath("OPS", "%2e%2e/%2e%2e/outside.xhtml") }
        expectFailure(R.string.error_epub_unsafe_path) { EpubParser.resolvePath("", "/etc/passwd") }
    }
    @Test fun relativePathsAndEncodedSpacesResolve() {
        assertEquals("Text/chapter one.xhtml", EpubParser.resolvePath("OPS", "../Text/chapter%20one.xhtml#top"))
    }
    @Test fun decompressedEntrySizeIsBounded() {
        expectFailure(R.string.error_epub_file_size) { EpubParser.readLimited("123456".byteInputStream(), 5) }
    }
    @Test fun normalizedBookRoundTripsThroughJson() {
        val book = parse()
        assertEquals(book, EpubBook.fromJson(book.toJson()))
    }
    private fun expectFailure(resource: Int, block: () -> Unit) {
        try { block(); fail("Expected an EPUB error") }
        catch (error: EpubException) { assertEquals(resource, error.userText.resource) }
    }
    companion object {
        private const val DEFAULT_OPF = """<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>A test book</dc:title><dc:creator>An author</dc:creator></metadata><manifest><item id="a" href="first.xhtml" media-type="application/xhtml+xml"/><item id="b" href="second.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="b"/><itemref idref="a"/></spine></package>"""
    }
}
