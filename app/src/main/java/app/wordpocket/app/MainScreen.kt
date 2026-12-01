package app.wordpocket.app

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wordpocket.R
import app.wordpocket.feature.favorites.ui.VocabularyScreen
import app.wordpocket.feature.reader.ui.ReaderScreen
import app.wordpocket.feature.reader.ui.ReaderStatusBarEffect
import app.wordpocket.feature.reader.ui.ReaderViewModel
import app.wordpocket.feature.settings.ui.SettingsScreen
import app.wordpocket.feature.translation.ui.ManualTranslationScreen

private enum class MainTab(@StringRes val title: Int, @StringRes val icon: Int, @StringRes val screenTitle: Int = title) {
    READ(R.string.action_read, R.string.navigation_read_icon),
    VOCABULARY(R.string.tab_favorites, R.string.navigation_vocabulary_icon),
    TRANSLATE(R.string.action_translate, R.string.navigation_translation_icon),
    SETTINGS(R.string.title_settings, R.string.navigation_settings_icon),
}

@Composable
fun MainScreen(openSettings: Boolean, model: MainViewModel = viewModel(), readerModel: ReaderViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val words by model.words.collectAsStateWithLifecycle()
    val readerState by readerModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(if (openSettings) MainTab.SETTINGS else MainTab.READ) }
    var favoriteDetailVisible by remember { mutableStateOf(false) }
    val readingBook = tab == MainTab.READ && readerState.book != null
    var readerFullscreen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(readingBook) { if (!readingBook) readerFullscreen = false }
    ReaderStatusBarEffect(readingBook && readerFullscreen)
    LaunchedEffect(tab) { if (tab == MainTab.SETTINGS) model.refresh() }
    val contentInsets = when {
        readingBook && readerFullscreen -> WindowInsets.navigationBars.union(WindowInsets.captionBar)
            .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        readingBook -> WindowInsets.systemBars.union(WindowInsets.displayCutout)
        else -> ScaffoldDefaults.contentWindowInsets
    }
    Scaffold(contentWindowInsets = contentInsets, bottomBar = {
        if (!readingBook && !favoriteDetailVisible) NavigationBar(Modifier.testTag("main-navigation")) {
            MainTab.entries.forEach { destination ->
                NavigationBarItem(selected = tab == destination, onClick = { tab = destination },
                    modifier = Modifier.testTag("navigation-${destination.name.lowercase()}"),
                    icon = {
                        if (destination == MainTab.VOCABULARY) {
                            Icon(painterResource(if (tab == destination) R.drawable.ic_favorites_filled else R.drawable.ic_favorites),
                                contentDescription = null)
                        } else Text(stringResource(destination.icon), style = MaterialTheme.typography.labelLarge)
                    },
                    label = { Text(stringResource(destination.title)) })
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (tab != MainTab.READ && tab != MainTab.VOCABULARY) Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
                Text(stringResource(tab.screenTitle), style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.testTag("main-screen-title"))
            }
            if (tab == MainTab.SETTINGS && state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("settings-loading"))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when (tab) {
                    MainTab.READ -> ReaderScreen(onSettings = { tab = MainTab.SETTINGS }, model = readerModel,
                        fullscreen = readerFullscreen, onFullscreen = { readerFullscreen = it })
                    MainTab.VOCABULARY -> VocabularyScreen(words, model::deleteWords,
                        onTranslate = { tab = MainTab.TRANSLATE }, message = state.message,
                        busy = state.busy, openingBook = readerState.busy,
                        navigationError = readerState.error, onClearNavigationError = readerModel::clearError,
                        onDetailVisible = { favoriteDetailVisible = it },
                        onOpenNote = { comment, onOpened -> readerModel.openComment(comment) { onOpened(); tab = MainTab.READ } })
                    MainTab.TRANSLATE -> ManualTranslationScreen(onSettings = { tab = MainTab.SETTINGS })
                    MainTab.SETTINGS -> SettingsScreen(state, model, readerState.preferences, readerModel::settings)
                }
            }
        }
    }
}
