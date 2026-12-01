package app.wordpocket.feature.library.epub

import android.content.Context
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

fun createReaderTestBook(context: Context, title: String): File {
    val file = File.createTempFile("reader-test", ".epub", context.cacheDir)
    ZipOutputStream(file.outputStream()).use { zip ->
        mapOf(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to "<container><rootfiles><rootfile full-path='OPS/book.opf'/></rootfiles></container>",
            "OPS/book.opf" to """<package><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>$title</dc:title><dc:creator>Test author</dc:creator></metadata><manifest><item id="first" href="first.xhtml" media-type="application/xhtml+xml"/><item id="second" href="second.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="first"/><itemref idref="second"/></spine></package>""",
            "OPS/first.xhtml" to "<html><body><h1>First chapter</h1><p>Hello world. I am reading a book.</p>${(1..50).joinToString("") { "<p>Paragraph $it contains words for scrolling and reading.</p>" }}</body></html>",
            "OPS/second.xhtml" to "<html><body><h1>Second chapter</h1><p>This is the second chapter.</p></body></html>",
        ).forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
    }
    return file
}
