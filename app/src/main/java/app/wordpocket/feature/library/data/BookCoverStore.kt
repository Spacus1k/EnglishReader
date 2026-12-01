package app.wordpocket.feature.library.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import java.io.File
import app.wordpocket.feature.library.epub.EpubCoverReader

/** Save a bounded thumbnail, not an untrusted full-size image or the whole EPUB. */
internal class BookCoverStore(private val directory: File) {
    fun path(id: String): String? = file(id).takeIf { it.isFile }?.absolutePath

    fun import(id: String, epub: File) {
        val bytes = EpubCoverReader.read(epub) ?: return
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..20000 || bounds.outHeight !in 1..20000) return
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        try {
            if (!directory.isDirectory && !directory.mkdirs()) return
            val target = AtomicFile(file(id))
            val output = target.startWrite()
            try {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                target.finishWrite(output)
            } catch (error: Exception) {
                target.failWrite(output)
                throw error
            }
        } finally { bitmap.recycle() }
    }

    fun delete(id: String) { AtomicFile(file(id)).delete() }

    private fun file(id: String): File {
        require(id.matches(Regex("[a-f0-9]{64}")))
        return File(directory, "$id.png")
    }
}
