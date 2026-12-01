package app.wordpocket.core.pronunciation

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import java.io.IOException

/** One shared, lazy dictionary per Application; never read the asset on the UI thread. */
class PronunciationStore(context: Context) {
    private val assets = context.applicationContext.assets
    private val dictionary = CoroutineScope(SupervisorJob() + Dispatchers.IO).async(start = CoroutineStart.LAZY) {
        try {
            assets.open("pronunciation/en_US.tsv").reader(Charsets.UTF_8).use(PronunciationDictionary::read)
        } catch (_: IOException) { null }
    }

    suspend fun lookup(word: String): String? = dictionary.await()?.lookup(word)
}
