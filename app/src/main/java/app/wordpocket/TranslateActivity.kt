package app.wordpocket

import android.content.Intent
import androidx.compose.ui.res.stringResource
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wordpocket.feature.favorites.model.normalizedWord
import app.wordpocket.feature.translation.ui.TranslateViewModel
import app.wordpocket.feature.translation.ui.TranslationContent
import app.wordpocket.core.ui.theme.WordPocketTheme

class TranslateActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Never replace selected text in the calling app, even if it is editable.
        setResult(RESULT_CANCELED)
        val source = if (intent.action == Intent.ACTION_PROCESS_TEXT && intent.type == "text/plain") {
            runCatching { intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty() }.getOrDefault("")
        } else ""
        setContent {
            WordPocketTheme {
                val model: TranslateViewModel = viewModel()
                val state by model.state.collectAsStateWithLifecycle()
                val words by model.words.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { model.initialize(source) }
                Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 3.dp,
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                    Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.8f).dp)
                        .verticalScroll(rememberScrollState()).padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.external_translation_title), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                        TranslationContent(state, words.map { normalizedWord(it.item.word) }.toSet(), model::save,
                            onRetry = model::retry,
                            onSettings = { startActivity(Intent(this@TranslateActivity, MainActivity::class.java).putExtra("open_settings", true)) },
                            onDownload = model::downloadModel, onOffline = model::translateOffline)
                        TextButton(onClick = { finish() }) { Text(stringResource(R.string.action_close)) }
                    }
                }
            }
        }
        window.setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
    }
}
