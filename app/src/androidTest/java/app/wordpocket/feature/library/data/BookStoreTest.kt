package app.wordpocket.feature.library.data

import android.content.Context
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import app.wordpocket.feature.library.epub.createReaderTestBook
import app.wordpocket.feature.reader.selection.TextAnchor
import app.wordpocket.feature.reader.selection.textSelection
import app.wordpocket.feature.reader.model.ReadingPosition
import app.wordpocket.feature.reader.model.ReaderPreferences

@RunWith(AndroidJUnit4::class)
class BookStoreTest {
    @Test fun migrationKeepsBooksPositionsAndSettingsAndCommentsSurviveReopening() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "test-reader-comments-${java.util.UUID.randomUUID()}.db"
        val directory = "test-reader-comments-books"
        var store = BookStore(context, name, directory)
        val file = createReaderTestBook(context, "Migration test")
        var id: String? = null
        try {
            val row = store.import(Uri.fromFile(file)); id = row.id
            val position = ReadingPosition(0, 0, 0, 4)
            val settings = ReaderPreferences(fontSize = 24, theme = "dark")
            store.savePosition(row.id, position); store.saveSettings(settings); store.markOpened(row.id)
            store.close()
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("DROP TABLE comments")
                it.version = 1
            }
            store = BookStore(context, name, directory)
            assertEquals(listOf(row), store.library())
            assertEquals(position, store.position(row.id)); assertEquals(settings, store.settings())
            assertEquals(row.id, store.lastBook()); assertTrue(store.comments(row.id).isEmpty())
            val chapter = store.read(row.id).chapters[0]
            val paragraph = chapter.paragraphs.indexOfFirst { "reading" in it.text }
            val offset = chapter.paragraphs[paragraph].text.indexOf("reading")
            val picked = textSelection(chapter, TextAnchor(paragraph, offset), TextAnchor(paragraph, offset + 7))!!
            store.saveComment(row.id, 0, picked, "  Настоящий контекст  ")
            val commentId = store.comments(row.id).single().id
            store.saveComment(row.id, 0, picked, "Изменённая заметка")
            store.close(); store = BookStore(context, name, directory)
            val saved = store.comments(row.id).single()
            assertEquals(commentId, saved.id); assertEquals("Изменённая заметка", saved.note)
            assertEquals("reading", saved.excerpt); assertEquals(offset, saved.start)
            store.deleteComment("other-book", commentId)
            assertEquals(1, store.comments(row.id).size)
            store.deleteComment(row.id, commentId); assertTrue(store.comments(row.id).isEmpty())
            store.saveComment(row.id, 0, picked, "Удаляется вместе с книгой")
            store.delete(row.id); id = null
            assertTrue(store.comments(row.id).isEmpty())
        } finally {
            id?.let(store::delete); store.close(); file.delete(); context.deleteDatabase(name)
        }
    }
    @Test fun importSurvivesOriginalFileDeletionAndRetainsPositionWithoutDuplicates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BookStore(context, "test-reader.db", "test-reader-books")
        val file = createReaderTestBook(context, "Storage test")
        var id: String? = null
        try {
            val row = store.import(Uri.fromFile(file))
            id = row.id
            assertEquals(row, store.import(Uri.fromFile(file)))
            assertEquals(1, store.library().size)
            assertTrue(file.delete())
            assertEquals("Storage test", store.read(row.id).title)
            val position = ReadingPosition(1, 1, 35, 12)
            store.savePosition(row.id, position)
            store.markOpened(row.id)
            val settings = ReaderPreferences(24, 1.8f, "dark", "horizontal", true, "slide")
            store.saveSettings(settings)
            val reopened = BookStore(context, "test-reader.db", "test-reader-books")
            try {
                assertEquals(position, reopened.position(row.id))
                assertEquals(row.id, reopened.lastBook())
                assertEquals(settings, reopened.settings())
            } finally { reopened.close() }
            store.delete(row.id)
            id = null
            assertTrue(store.library().isEmpty())
            assertNull(store.lastBook())
        } finally {
            id?.let(store::delete)
            file.delete()
            store.close()
            context.deleteDatabase("test-reader.db")
        }
    }
}
