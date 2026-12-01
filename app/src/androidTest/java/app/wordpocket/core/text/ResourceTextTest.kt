package app.wordpocket.core.text

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.wordpocket.R
import app.wordpocket.feature.translation.model.prepareSource
import app.wordpocket.feature.translation.data.online.GoogleOnlineClient
import app.wordpocket.feature.translation.model.TranslationException
import app.wordpocket.feature.library.epub.EpubParser
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ResourceTextTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun everyStringResolvesAndEveryFormatAcceptsItsArguments() {
        val placeholder = Regex("%(\\d+)\\$(?:\\.\\d+)?([dsf])")
        R.string::class.java.fields.filter { it.type == Int::class.javaPrimitiveType }.forEach { field ->
            val id = field.getInt(null)
            val template = context.getString(id)
            val matches = placeholder.findAll(template).toList()
            val arguments = matches.sortedBy { it.groupValues[1].toInt() }.map {
                when (it.groupValues[2]) { "d" -> 12; "f" -> 42.5; else -> "Sample" }
            }
            val resolved = UiText(id, arguments).resolve(context)
            assertTrue("${field.name} is empty", resolved.isNotBlank())
            assertFalse("${field.name} has unresolved placeholders", placeholder.containsMatchIn(resolved))
        }
        assertEquals("IPA · US  /həˈləʊ/", UiText(R.string.pronunciation_us, "/həˈləʊ/").resolve(context))
        assertEquals("2/10 · Chapter", UiText(R.string.reader_chapter_header, 2, 10, "Chapter").resolve(context))
        assertEquals("Комментарии (3)", UiText(R.string.reader_comments_count, 3).resolve(context))
        assertEquals("«100% & <word>» будет удалено из локального словаря.",
            UiText(R.string.delete_word_message, "100% & <word>").resolve(context))
    }

    @Test fun validationAndProviderFailuresResolveSafeResourceMessages() {
        val source = assertThrows(TextValidationException::class.java) { prepareSource(" ") }
        assertEquals(context.getString(R.string.error_source_empty), source.userText.resolve(context))
        val online = assertThrows(TranslationException::class.java) { GoogleOnlineClient.parseResponse("private", 403, "private-body") }
        assertEquals(context.getString(R.string.error_online_access, 403), online.userText.resolve(context))
        assertFalse(online.userText.resolve(context).contains("private"))
    }

    @Test fun epubMissingTitlesUseResourcesWhileBookTextRemainsUntouched() {
        val file = File.createTempFile("resource-fallback-", ".epub", context.cacheDir)
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                mapOf(
                    "META-INF/container.xml" to "<container><rootfiles><rootfile full-path='book.opf'/></rootfiles></container>",
                    "book.opf" to "<package><metadata/><manifest><item id='a' href='chapter.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='a'/></spine></package>",
                    "chapter.xhtml" to "<html><body><p>Original text &amp; 100%.</p></body></html>",
                ).forEach { (path, text) ->
                    zip.putNextEntry(ZipEntry(path)); zip.write(text.toByteArray()); zip.closeEntry()
                }
            }
            val book = EpubParser { it.resolve(context) }.parse(file)
            assertEquals(context.getString(R.string.epub_title_fallback), book.title)
            assertEquals(context.getString(R.string.epub_chapter_fallback, 1), book.chapters.single().title)
            assertEquals("Original text & 100%.", book.chapters.single().paragraphs.single().text)
        } finally { file.delete() }
    }
}
