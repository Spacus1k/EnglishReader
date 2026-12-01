package app.wordpocket.feature.favorites.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.wordpocket.feature.favorites.model.VocabularyItem
import app.wordpocket.feature.translation.model.Translation
import app.wordpocket.feature.favorites.model.SavedWord
import app.wordpocket.feature.favorites.model.normalizedWord

class VocabularyDatabase(context: Context, name: String = "vocabulary.db") : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE words (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                normalized TEXT NOT NULL UNIQUE,
                payload TEXT NOT NULL,
                context TEXT NOT NULL,
                added_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE translations (
                source TEXT NOT NULL,
                model TEXT NOT NULL,
                payload TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (source, model)
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No database migration registered for $oldVersion → $newVersion")
    }

    @Synchronized
    fun words(): List<SavedWord> {
        pruneCache()
        return readableDatabase.query(
            "words", arrayOf("id", "payload", "context", "added_at"), null, null, null, null, "added_at DESC, id DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(SavedWord(
                    cursor.getLong(0), VocabularyItem.fromJson(org.json.JSONObject(cursor.getString(1))),
                    cursor.getString(2), cursor.getLong(3),
                ))
            }
        }
    }

    /** Repeated saves update the entry instead of adding duplicates. */
    @Synchronized
    fun save(item: VocabularyItem, context: String) {
        val normalized = normalizedWord(item.word)
        require(normalized.isNotBlank())
        val values = ContentValues().apply {
            put("payload", item.toJson().toString())
            put("context", context)
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (db.update("words", values, "normalized = ?", arrayOf(normalized)) == 0) {
                values.put("normalized", normalized)
                values.put("added_at", System.currentTimeMillis())
                db.insertOrThrow("words", null, values)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    @Synchronized
    fun delete(id: Long) { writableDatabase.delete("words", "id = ?", arrayOf(id.toString())) }

    /** Delete the confirmed selection atomically, without touching translations or reader notes. */
    @Synchronized
    fun delete(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Stay below SQLite's bind-argument limit, including on older Android versions.
            ids.distinct().chunked(900).forEach { batch ->
                val placeholders = batch.joinToString(",") { "?" }
                db.delete("words", "id IN ($placeholders)", batch.map { it.toString() }.toTypedArray())
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    @Synchronized
    fun cached(source: String, model: String): Translation? {
        pruneCache()
        return readableDatabase.query(
            "translations", arrayOf("payload", "updated_at"), "source = ? AND model = ?",
            arrayOf(source, model), null, null, null,
        ).use {
            if (!it.moveToFirst() || System.currentTimeMillis() - it.getLong(1) > CACHE_TTL_MS) null
            else runCatching { Translation.fromJson(source, org.json.JSONObject(it.getString(0))) }.getOrNull()
        }
    }

    @Synchronized
    fun cache(result: Translation, model: String) {
        pruneCache()
        val db = writableDatabase
        db.insertWithOnConflict("translations", null, ContentValues().apply {
            put("source", result.source)
            put("model", model)
            put("payload", result.toJson().toString())
            put("updated_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
        db.execSQL("DELETE FROM translations WHERE rowid NOT IN (SELECT rowid FROM translations ORDER BY updated_at DESC LIMIT 150)")
    }

    @Synchronized
    fun clearCache() { writableDatabase.delete("translations", null, null) }

    private fun pruneCache() {
        writableDatabase.delete("translations", "updated_at < ?", arrayOf((System.currentTimeMillis() - CACHE_TTL_MS).toString()))
    }

    private companion object { const val CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1000 }
}
