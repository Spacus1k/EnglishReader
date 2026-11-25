package app.wordpocket.reader

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class LibraryBook(val id: String, val title: String, val author: String)
data class ReadingPosition(val chapter: Int = 0, val paragraph: Int = 0, val offset: Int = 0, val textOffset: Int = 0)
data class ReaderPreferences(
    val fontSize: Int = 20, val lineSpacing: Float = 1.5f, val theme: String = "system",
    val readingMode: String = "vertical", val volumeKeys: Boolean = false, val pageAnimation: String = "curl",
)

class BookStore(private val context: Context, databaseName: String = "reader.db", directoryName: String = "books") :
    SQLiteOpenHelper(context, databaseName, null, 2) {
    private val directory = File(context.filesDir, directoryName).apply { mkdirs() }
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
        val content = read(bookId).chapters.getOrNull(chapter) ?: throw EpubException("Раздел книги не найден.")
        val verified = textSelection(content, TextAnchor(selection.paragraph, selection.start),
            TextAnchor(selection.endParagraph, selection.end)) ?: throw EpubException("Фрагмент книги не найден.")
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

    @Synchronized fun library(): List<LibraryBook> = readableDatabase.query("books", arrayOf("id", "title", "author"),
        null, null, null, null, "imported_at DESC").use { cursor -> buildList {
        while (cursor.moveToNext()) add(LibraryBook(cursor.getString(0), cursor.getString(1), cursor.getString(2)))
    } }

    fun import(uri: Uri): LibraryBook {
        val temporary = File.createTempFile("epub-", ".zip", context.cacheDir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val input = context.contentResolver.openInputStream(uri) ?: throw EpubException("Не удалось открыть выбранный файл.")
            input.use { source -> temporary.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > EpubParser.MAX_ARCHIVE_BYTES) throw EpubException("Книга больше 50 МБ.")
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                }
            } }
            val id = digest.digest().joinToString("") { "%02x".format(it) }
            val book = EpubParser().parse(temporary)
            val target = contentFile(id)
            if (!target.exists()) {
                val pending = File.createTempFile("book-", ".json", directory)
                try {
                    pending.writeText(book.toJson().toString())
                    if (!pending.renameTo(target)) throw EpubException("Не удалось сохранить книгу. Проверьте свободное место.")
                } finally { pending.delete() }
            }
            val row = LibraryBook(id, book.title, book.author)
            synchronized(this) {
                writableDatabase.insertWithOnConflict("books", null, ContentValues().apply {
                    put("id", id); put("title", row.title); put("author", row.author); put("imported_at", System.currentTimeMillis())
                }, SQLiteDatabase.CONFLICT_IGNORE)
            }
            return row
        } finally { temporary.delete() }
    }

    fun read(id: String): EpubBook = EpubBook.fromJson(JSONObject(contentFile(id).readText()))

    @Synchronized fun delete(id: String) {
        val file = contentFile(id)
        if (file.exists() && !file.delete()) throw EpubException("Не удалось удалить локальную копию книги.")
        writableDatabase.delete("books", "id = ?", arrayOf(id))
        writableDatabase.delete("comments", "book_id = ?", arrayOf(id))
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
