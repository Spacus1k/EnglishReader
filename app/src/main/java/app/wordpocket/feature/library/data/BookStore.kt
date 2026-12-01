package app.wordpocket.feature.library.data

import app.wordpocket.R
import app.wordpocket.core.text.UiText

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import app.wordpocket.feature.library.epub.EpubException
import app.wordpocket.feature.library.epub.EpubParser
import app.wordpocket.feature.reader.selection.TextAnchor
import app.wordpocket.feature.reader.selection.textSelection
import app.wordpocket.feature.library.model.EpubBook
import app.wordpocket.feature.reader.selection.ReaderWordSelection
import app.wordpocket.feature.reader.comments.ReaderComment
import app.wordpocket.feature.library.model.LibraryNote
import app.wordpocket.feature.library.model.LibraryBook
import app.wordpocket.feature.library.model.LibraryBookDetails
import app.wordpocket.feature.reader.model.ReadingPosition
import app.wordpocket.feature.reader.model.ReaderPreferences

class BookStore(private val context: Context, databaseName: String = "reader.db", directoryName: String = "books") :
    SQLiteOpenHelper(context, databaseName, null, 2) {
    private val directory = File(context.filesDir, directoryName).apply { mkdirs() }
    private val statisticsDirectory = File(context.cacheDir, "$directoryName-statistics").apply { mkdirs() }
    private val covers = BookCoverStore(File(context.filesDir, "$directoryName-covers"))
    private val preferences = context.getSharedPreferences("$databaseName-preferences", Context.MODE_PRIVATE)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE books (id TEXT PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, imported_at INTEGER NOT NULL)")
        createComments(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createComments(db)
    }

    private fun createComments(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE comments (id INTEGER PRIMARY KEY AUTOINCREMENT, book_id TEXT NOT NULL,
            chapter INTEGER NOT NULL, paragraph INTEGER NOT NULL, start_offset INTEGER NOT NULL,
            end_paragraph INTEGER NOT NULL, end_offset INTEGER NOT NULL, excerpt TEXT NOT NULL,
            note TEXT NOT NULL, updated_at INTEGER NOT NULL,
            UNIQUE(book_id, chapter, paragraph, start_offset, end_paragraph, end_offset))""")
        db.execSQL("CREATE INDEX comments_book ON comments(book_id, chapter, paragraph, start_offset)")
    }

    @Synchronized fun comments(bookId: String): List<ReaderComment> = readableDatabase.query("comments", null,
        "book_id = ?", arrayOf(bookId), null, null, "chapter, paragraph, start_offset").use { cursor -> buildList {
        while (cursor.moveToNext()) {
            fun string(name: String) = cursor.getString(cursor.getColumnIndexOrThrow(name))
            fun int(name: String) = cursor.getInt(cursor.getColumnIndexOrThrow(name))
            add(ReaderComment(cursor.getLong(cursor.getColumnIndexOrThrow("id")), string("book_id"), int("chapter"),
                int("paragraph"), int("start_offset"), int("end_paragraph"), int("end_offset"), string("excerpt"),
                string("note"), cursor.getLong(cursor.getColumnIndexOrThrow("updated_at"))))
        }
    } }

    @Synchronized fun saveComment(bookId: String, chapter: Int, selection: ReaderWordSelection, note: String) {
        require(note.isNotBlank() && note.length <= 4000)
        val content = read(bookId).chapters.getOrNull(chapter) ?: throw EpubException(UiText(R.string.error_book_chapter_missing))
        val verified = textSelection(content, TextAnchor(selection.paragraph, selection.start),
            TextAnchor(selection.endParagraph, selection.end)) ?: throw EpubException(UiText(R.string.error_book_excerpt_missing))
        require(verified.translation.word == selection.translation.word)
        val where = "book_id = ? AND chapter = ? AND paragraph = ? AND start_offset = ? AND end_paragraph = ? AND end_offset = ?"
        val args = arrayOf(bookId, chapter.toString(), selection.paragraph.toString(), selection.start.toString(),
            selection.endParagraph.toString(), selection.end.toString())
        val values = ContentValues().apply {
            put("book_id", bookId); put("chapter", chapter); put("paragraph", selection.paragraph); put("start_offset", selection.start)
            put("end_paragraph", selection.endParagraph); put("end_offset", selection.end); put("excerpt", verified.translation.word)
            put("note", note.trim()); put("updated_at", System.currentTimeMillis())
        }
        if (writableDatabase.update("comments", values, where, args) == 0) writableDatabase.insertOrThrow("comments", null, values)
    }

    @Synchronized fun deleteComment(bookId: String, id: Long) {
        writableDatabase.delete("comments", "book_id = ? AND id = ?", arrayOf(bookId, id.toString()))
    }

    @Synchronized fun notes(): List<LibraryNote> = readableDatabase.rawQuery(
        """SELECT c.*, b.title AS book_title, b.author AS book_author FROM comments c
            INNER JOIN books b ON b.id = c.book_id ORDER BY c.updated_at DESC, c.id DESC""", null,
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) {
            fun string(name: String) = cursor.getString(cursor.getColumnIndexOrThrow(name))
            fun int(name: String) = cursor.getInt(cursor.getColumnIndexOrThrow(name))
            val comment = ReaderComment(cursor.getLong(cursor.getColumnIndexOrThrow("id")), string("book_id"),
                int("chapter"), int("paragraph"), int("start_offset"), int("end_paragraph"), int("end_offset"),
                string("excerpt"), string("note"), cursor.getLong(cursor.getColumnIndexOrThrow("updated_at")))
            add(LibraryNote(comment, LibraryBook(comment.bookId, string("book_title"), string("book_author"))))
        }
    } }

    @Synchronized fun updateNote(bookId: String, id: Long, note: String) {
        require(note.isNotBlank() && note.length <= 4000)
        val changed = writableDatabase.update("comments", ContentValues().apply {
            put("note", note.trim()); put("updated_at", System.currentTimeMillis())
        }, "book_id = ? AND id = ?", arrayOf(bookId, id.toString()))
        if (changed != 1) throw EpubException(UiText(R.string.error_note_missing))
    }

    @Synchronized fun library(): List<LibraryBook> = readableDatabase.query("books", arrayOf("id", "title", "author"),
        null, null, null, null, "imported_at DESC").use { cursor -> buildList {
        while (cursor.moveToNext()) add(LibraryBook(cursor.getString(0), cursor.getString(1), cursor.getString(2)))
    } }

    fun import(uri: Uri): LibraryBook {
        val temporary = File.createTempFile("epub-", ".zip", context.cacheDir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val input = context.contentResolver.openInputStream(uri) ?: throw EpubException(UiText(R.string.error_book_open_file))
            input.use { source -> temporary.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > EpubParser.MAX_ARCHIVE_BYTES) throw EpubException(UiText(R.string.error_book_size))
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                }
            } }
            val id = digest.digest().joinToString("") { "%02x".format(it) }
            val book = EpubParser { it.resolve(context) }.parse(temporary)
            val target = contentFile(id)
            if (!target.exists()) {
                val pending = File.createTempFile("book-", ".json", directory)
                try {
                    pending.writeText(book.toJson().toString())
                    if (!pending.renameTo(target)) throw EpubException(UiText(R.string.error_book_save))
                } finally { pending.delete() }
            }
            val row = LibraryBook(id, book.title, book.author)
            synchronized(this) {
                writableDatabase.insertWithOnConflict("books", null, ContentValues().apply {
                    put("id", id); put("title", row.title); put("author", row.author); put("imported_at", System.currentTimeMillis())
                }, SQLiteDatabase.CONFLICT_IGNORE)
                // Re-selecting the same EPUB adds its cover without replacing text, notes or position.
                // A missing/unsupported image must not block the text import.
                runCatching { covers.import(id, temporary) }
            }
            return row
        } finally { temporary.delete() }
    }

    fun read(id: String): EpubBook = EpubBook.fromJson(JSONObject(contentFile(id).readText()))

    fun libraryDetails(id: String): LibraryBookDetails {
        // Existing imports need no migration; summaries are derived once from their local text.
        val cache = File(statisticsDirectory, contentFile(id).name)
        val statistics = runCatching { BookStatistics.fromJson(JSONObject(cache.readText())) }.getOrNull()
            ?: BookStatistics.fromBook(read(id)).also { summary ->
                // A missing/evicted cache must never prevent opening a book.
                runCatching { cache.writeText(summary.toJson().toString()) }
            }
        return statistics.details(position(id)).copy(coverPath = covers.path(id))
    }

    @Synchronized fun delete(id: String) {
        val file = contentFile(id)
        if (file.exists() && !file.delete()) throw EpubException(UiText(R.string.error_book_delete))
        writableDatabase.delete("books", "id = ?", arrayOf(id))
        writableDatabase.delete("comments", "book_id = ?", arrayOf(id))
        File(statisticsDirectory, file.name).delete()
        covers.delete(id)
        preferences.edit().remove("position-$id").apply()
        if (lastBook() == id) preferences.edit().remove("last-book").apply()
    }

    fun lastBook(): String? = preferences.getString("last-book", null)
    fun markOpened(id: String) { preferences.edit().putString("last-book", id).apply() }
    fun position(id: String): ReadingPosition = runCatching {
        val json = JSONObject(preferences.getString("position-$id", "{}")!!)
        ReadingPosition(json.optInt("chapter").coerceAtLeast(0), json.optInt("paragraph").coerceAtLeast(0),
            json.optInt("offset").coerceAtLeast(0), json.optInt("textOffset").coerceAtLeast(0))
    }.getOrDefault(ReadingPosition())
    fun savePosition(id: String, position: ReadingPosition) {
        preferences.edit().putString("position-$id", JSONObject().put("chapter", position.chapter)
            .put("paragraph", position.paragraph).put("offset", position.offset).put("textOffset", position.textOffset).toString()).apply()
    }
    fun settings() = ReaderPreferences(preferences.getInt("font-size", 20).coerceIn(14, 32),
        preferences.getFloat("line-spacing", 1.5f).coerceIn(1.2f, 2f), preferences.getString("theme", "system")!!,
        preferences.getString("reading-mode", "vertical").let { if (it == "horizontal") it else "vertical" },
        preferences.getBoolean("volume-keys", false),
        preferences.getString("page-animation", "curl").let { if (it in listOf("none", "slide")) it!! else "curl" })
    fun saveSettings(settings: ReaderPreferences) {
        preferences.edit().putInt("font-size", settings.fontSize).putFloat("line-spacing", settings.lineSpacing)
            .putString("theme", settings.theme).putString("reading-mode", settings.readingMode)
            .putBoolean("volume-keys", settings.volumeKeys).putString("page-animation", settings.pageAnimation).apply()
    }
    private fun contentFile(id: String): File {
        require(id.matches(Regex("[a-f0-9]{64}")))
        return File(directory, "$id.json")
    }
}
