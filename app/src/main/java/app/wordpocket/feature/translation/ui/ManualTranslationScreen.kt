package app.wordpocket.feature.translation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wordpocket.R
import app.wordpocket.feature.favorites.model.normalizedWord

@Composable
internal fun ManualTranslationScreen(onSettings: () -> Unit, model: TranslateViewModel = viewModel()) {
    var text by rememberSaveable { mutableStateOf("") }
    val state by model.state.collectAsStateWithLifecycle()
    val words by model.words.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.translation_direction), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.translation_method_help))
        OutlinedTextField(text, onValueChange = { if (it.length <= 4000) text = it },
            label = { Text(stringResource(R.string.label_english_text)) }, minLines = 3, maxLines = 6,
            supportingText = { Text(stringResource(R.string.translation_character_count, text.length)) }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { model.translate(text) }, enabled = text.isNotBlank() && !state.loading && !state.downloading) { Text(stringResource(R.string.action_translate_google)) }
        if (state.source.isNotBlank()) TranslationContent(state, words.map { normalizedWord(it.item.word) }.toSet(), model::save,
            onRetry = model::retry, onSettings = onSettings, onDownload = model::downloadModel,
            onOffline = model::translateOffline)
    }
}
