package app.wordpocket.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.wordpocket.data.SavedWord
import app.wordpocket.data.TranslationEngine
import app.wordpocket.data.normalizedWord
import app.wordpocket.reader.ReaderViewModel
import app.wordpocket.reader.ReaderPreferences

private enum class MainTab(val title: String, val icon: String, val screenTitle: String = title) {
    READ("Читать", "▤"), VOCABULARY("Словарь", "Aa", "Мой словарь"), TRANSLATE("Перевести", "EN/RU"), SETTINGS("Настройки", "⚙"),
}

@Composable
fun MainScreen(openSettings: Boolean, model: MainViewModel = viewModel(), readerModel: ReaderViewModel = viewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val words by model.words.collectAsStateWithLifecycle()
    val readerState by readerModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(if (openSettings) MainTab.SETTINGS else MainTab.READ) }
    val readingBook = tab == MainTab.READ && readerState.book != null
    LaunchedEffect(tab) { if (tab == MainTab.SETTINGS) model.refresh() }
    Scaffold(bottomBar = {
        if (!readingBook) NavigationBar(Modifier.testTag("main-navigation")) {
            MainTab.entries.forEach { destination ->
                NavigationBarItem(selected = tab == destination, onClick = { tab = destination },
                    modifier = Modifier.testTag("navigation-${destination.name.lowercase()}"),
                    icon = { Text(destination.icon, style = MaterialTheme.typography.labelLarge) },
                    label = { Text(destination.title) })
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (tab != MainTab.READ) Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
                Text(tab.screenTitle, style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.testTag("main-screen-title"))
            }
            if (tab == MainTab.SETTINGS && state.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("settings-loading"))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when (tab) {
                    MainTab.READ -> ReaderScreen(onSettings = { tab = MainTab.SETTINGS }, model = readerModel)
                    MainTab.VOCABULARY -> VocabularyScreen(words, model::deleteWord, onTranslate = { tab = MainTab.TRANSLATE }, message = state.message)
                    MainTab.TRANSLATE -> ManualTranslationScreen(onSettings = { tab = MainTab.SETTINGS })
                    MainTab.SETTINGS -> SettingsScreen(state, model, readerState.preferences, readerModel::settings)
                }
            }
        }
    }
}

@Composable
private fun VocabularyScreen(words: List<SavedWord>, onDelete: (Long) -> Unit, onTranslate: () -> Unit, message: String?) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<SavedWord?>(null) }
    var pendingDelete by remember { mutableStateOf<SavedWord?>(null) }
    val filtered = remember(words, query) {
        words.filter { it.item.word.contains(query.trim(), ignoreCase = true) || it.item.translation.contains(query.trim(), ignoreCase = true) }
    }
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 720.dp), contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Сохранено: ${words.size} · доступно без интернета", style = MaterialTheme.typography.bodySmall)
        }
        item { OutlinedTextField(query, onValueChange = { query = it }, label = { Text("Найти слово или перевод") },
            singleLine = true, modifier = Modifier.fillMaxWidth()) }
        message?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }
        if (words.isEmpty()) item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Первое слово — начало коллекции", style = MaterialTheme.typography.titleLarge)
                    Text("Выдели английское слово в другом приложении и выбери «Перевести с Google · WordPocket». В окне перевода нажми «Сохранить».")
                    Text("Пункт может находиться в меню ⋮. Он доступен только в приложениях, поддерживающих обработку выделенного текста.",
                        style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onTranslate) { Text("Попробовать перевод") }
                }
            }
        }
        else if (filtered.isEmpty()) item { Text("Ничего не найдено. Попробуй другой запрос.") }
        items(filtered, key = { it.id }) { word ->
            Card(Modifier.fillMaxWidth().clickable { selected = word }) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(word.item.word, style = MaterialTheme.typography.titleLarge)
                    Text(word.item.translation, color = MaterialTheme.colorScheme.primary)
                    if (word.item.provider == "mlkit") GoogleTranslationAttribution()
                    if (word.item.provider == "google-online") Text("Неизвестный переводчик", style = MaterialTheme.typography.bodySmall)
                    if (word.item.partOfSpeech.isNotBlank()) Text(word.item.partOfSpeech, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { pendingDelete = word }) { Text("Удалить") }
                }
            }
        }
    }
    selected?.let { word ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(word.item.word) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectionContainer { Text(word.item.translation, style = MaterialTheme.typography.titleMedium) }
                if (word.item.provider == "mlkit") GoogleTranslationAttribution()
                if (word.item.provider == "google-online") Text("Неизвестный переводчик", style = MaterialTheme.typography.bodySmall)
                if (word.item.partOfSpeech.isNotBlank()) Text(word.item.partOfSpeech)
                ExampleContent(word.item.example, word.item.exampleTranslation)
                if (word.context.isNotBlank() && word.context != word.item.word) {
                    HorizontalDivider()
                    Text("Исходный фрагмент", style = MaterialTheme.typography.labelMedium)
                    SelectionContainer { Text(word.context) }
                }
            }
        }, confirmButton = { TextButton(onClick = { selected = null }) { Text("Закрыть") } })
    }
    pendingDelete?.let { word ->
        AlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text("Удалить слово?") },
            text = { Text("«${word.item.word}» будет удалено из локального словаря.") },
            confirmButton = { TextButton(onClick = { onDelete(word.id); pendingDelete = null }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Отмена") } })
    }
}

@Composable
private fun ManualTranslationScreen(onSettings: () -> Unit, model: TranslateViewModel = viewModel()) {
    var text by rememberSaveable { mutableStateOf("") }
    val state by model.state.collectAsStateWithLifecycle()
    val words by model.words.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("EN → RU", style = MaterialTheme.typography.headlineSmall)
        Text("Способ быстрого перевода выбирается в настройках: офлайн или экспериментальный Google онлайн. Объяснения Gemini — по отдельной кнопке.")
        OutlinedTextField(text, onValueChange = { if (it.length <= 4000) text = it },
            label = { Text("Текст на английском") }, minLines = 3, maxLines = 6,
            supportingText = { Text("${text.length} / 4000") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { model.translate(text) }, enabled = text.isNotBlank() && !state.loading && !state.downloading) { Text("Перевести с Google") }
        if (state.source.isNotBlank()) TranslationContent(state, words.map { normalizedWord(it.item.word) }.toSet(), model::save,
            onRetry = model::retry, onSettings = onSettings, onExplain = { model.explain() }, onDownload = model::downloadModel,
            onOffline = model::translateOffline, onAllowOnline = model::allowOnline, onCancelOnline = model::cancelOnlineConsent)
    }
}

@Composable
private fun SettingsScreen(state: SettingsState, model: MainViewModel, preferences: ReaderPreferences,
    onPreferences: (ReaderPreferences) -> Unit) {
    var category by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    BackHandler(enabled = category != null) { category = null }
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        val current = category
        if (current == null) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SettingsCategory.entries.forEach { destination ->
                    Card(onClick = { category = destination },
                        modifier = Modifier.fillMaxWidth().testTag("settings-category-${destination.name.lowercase()}")) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(destination.title, style = MaterialTheme.typography.titleLarge)
                            Text(destination.description, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { category = null }) { Text("← Настройки") }
                Text(current.title, style = MaterialTheme.typography.titleLarge)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (current) {
                    SettingsCategory.TRANSLATION -> TranslationSettingsContent(state, model)
                    SettingsCategory.INTERFACE -> InterfaceSettingsContent(preferences, onPreferences)
                    SettingsCategory.READING -> ReadingSettingsContent(preferences, onPreferences)
                }
            }
        }
    }
}

private enum class SettingsCategory(val title: String, val description: String) {
    TRANSLATION("Перевод", "Офлайн EN → RU, Google онлайн, Gemini API, кеш и приватность"),
    INTERFACE("Интерфейс", "Тема читалки, размер текста и межстрочный интервал"),
    READING("Чтение", "Направление свайпа, кнопки громкости и анимация страниц"),
}

@Composable
private fun ReadingSettingsContent(preferences: ReaderPreferences, onPreferences: (ReaderPreferences) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Режим чтения", style = MaterialTheme.typography.headlineSmall)
        Text("Один свайп переключает одну страницу, а не прокручивает текст.")
        listOf("vertical" to "Вертикальный", "horizontal" to "Горизонтальный").forEach { (mode, name) ->
            OutlinedButton(onClick = { onPreferences(preferences.copy(readingMode = mode)) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (preferences.readingMode == mode) "✓ $name" else name)
            }
        }
        Text(if (preferences.readingMode == "vertical") "Вверх — следующая страница, вниз — предыдущая."
            else "Влево — следующая страница, вправо — предыдущая.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Переключение кнопками громкости", modifier = Modifier.weight(1f))
            Switch(checked = preferences.volumeKeys, onCheckedChange = { onPreferences(preferences.copy(volumeKeys = it)) },
                modifier = Modifier.testTag("reading-volume-keys"))
        }
        Text("Работает независимо от направления свайпа: громкость − — вперёд, + — назад. Только при открытой книге; в меню и окне перевода кнопки регулируют звук.",
            style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("Анимация перелистывания", style = MaterialTheme.typography.titleLarge)
        listOf("none" to "Без анимации", "slide" to "Сдвиг", "curl" to "Переворот страницы").forEach { (animation, name) ->
            OutlinedButton(onClick = { onPreferences(preferences.copy(pageAnimation = animation)) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (preferences.pageAnimation == animation) "✓ $name" else name)
            }
        }
        Text("При перевороте загиб и угол страницы следуют за пальцем. После отпускания лист переворачивается или возвращается назад.",
            style = MaterialTheme.typography.bodySmall)
        Text("Изменения сохраняются автоматически.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun InterfaceSettingsContent(preferences: ReaderPreferences, onPreferences: (ReaderPreferences) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Внешний вид читалки", style = MaterialTheme.typography.headlineSmall)
        Text("Настройки применяются к книгам и сохраняются автоматически. Те же параметры доступны через «Вид текста» во время чтения.")
        ReaderAppearanceControls(preferences, onPreferences)
    }
}

@Composable
private fun TranslationSettingsContent(state: SettingsState, model: MainViewModel) {
    // Deliberately not rememberSaveable: never persist a plaintext key in saved UI state.
    var key by remember { mutableStateOf("") }
    var modelId by remember(state.settings.model) { mutableStateOf(state.settings.model) }
    var consent by remember(state.settings.consent) { mutableStateOf(state.settings.consent) }
    var visible by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmOnline by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(Unit) { model.refreshLocalModel() }
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(state.message) { if (state.message == "Настройки сохранены." || state.message == "Ключ удалён с устройства.") key = "" }
    Column(Modifier.fillMaxSize().widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Быстрый офлайн-перевод", style = MaterialTheme.typography.headlineSmall)
        Text("По умолчанию выбран онлайн-перевод; перед первой отправкой нужно согласие. ML Kit доступен без интернета независимо от онлайн-сервиса. Gemini — по отдельной кнопке.")
        Text("Способ быстрого перевода", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { model.selectQuickEngine(TranslationEngine.LOCAL) }, enabled = !state.busy && !state.loading,
            modifier = Modifier.fillMaxWidth().testTag("translation-engine-local")) {
            Text(if (state.quickEngine == TranslationEngine.LOCAL) "✓ Офлайн · ML Kit" else "Офлайн · ML Kit")
        }
        OutlinedButton(onClick = { confirmOnline = true }, enabled = !state.busy && !state.loading,
            modifier = Modifier.fillMaxWidth().testTag("translation-engine-online")) {
            Text(if (state.quickEngine == TranslationEngine.GOOGLE_ONLINE) "✓ Google онлайн · эксперимент" else "Google онлайн · эксперимент")
        }
        Text("Онлайн: без API-ключа, но через неофициальный адрес Google Translate. Выбранный фрагмент отправляется напрямую в Google только по действию перевода, в том числе через меню выделения другого приложения. Контекст книги не отправляется. Сервис может перестать работать или ограничить доступ; автоматического переключения нет.",
            style = MaterialTheme.typography.bodySmall)
        Text("Подпись источника в результатах: «Неизвестный переводчик». Это название режима, не неизвестный получатель: запрос получает Google.",
            style = MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(when (state.localModelReady) {
                    true -> "Модель EN → RU готова"
                    false -> "Модель EN → RU ещё не скачана"
                    null -> "Проверяем языковую модель…"
                }, style = MaterialTheme.typography.titleMedium)
                if (state.localModelReady == true) Text("Можно переводить без интернета и API-ключа.")
                else ModelDownloadContent(state.downloading, model::downloadLocalModel)
                state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        GoogleTranslationAttribution()
        TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://cloud.google.com/translate"))) } }) {
            Text("О технологии Google Translate")
        }
        HorizontalDivider()
        Text("Твой Gemini API", style = MaterialTheme.typography.headlineSmall)
        Text("Необязательно: объяснения и примеры. Текст отправляется напрямую в Google только по нажатию кнопки Gemini или проверки подключения.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (state.settings.hasKey) "Ключ сохранён на устройстве" else "Ключ пока не добавлен", style = MaterialTheme.typography.titleMedium)
                Text("Нужен ключ Gemini API из Google AI Studio. Подписка на приложение Gemini не заменяет API-ключ.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }
                }) { Text("Открыть Google AI Studio") }
            }
        }
        OutlinedTextField(key, onValueChange = { if (it.length <= 256) { key = it; model.dismissModels() } }, singleLine = true,
            label = { Text(if (state.settings.hasKey) "Новый API-ключ (необязательно)" else "Gemini API-ключ") },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailingIcon = { TextButton(onClick = { visible = !visible }) { Text(if (visible) "Скрыть" else "Показать") } },
            enabled = !state.busy, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(modelId, onValueChange = { if (it.length <= 90) modelId = it }, singleLine = true,
            label = { Text("Идентификатор модели") }, supportingText = { Text("Если модель не найдена, загрузите список через свой ключ и выберите другую.") },
            enabled = !state.busy, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Checkbox(consent, onCheckedChange = { consent = it }, enabled = !state.busy)
            Text("Разрешаю отправлять выделенный текст в Google Gemini. Запросы используют квоту моего проекта и могут тарифицироваться. Проверка подключения отправит слово hello.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp).weight(1f))
        }
        OutlinedButton(onClick = { model.loadModels(key, consent) },
            enabled = !state.busy && !state.loading && consent && (key.isNotBlank() || state.settings.hasKey),
            modifier = Modifier.fillMaxWidth()) { Text("Загрузить доступные модели") }
        Text("Список загружается из Gemini API без отправки текста для перевода. Поддержка формата перевода и квота проверяются кнопкой «Проверить подключение».",
            style = MaterialTheme.typography.bodySmall)
        if (state.busy) CircularProgressIndicator()
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Button(onClick = { model.saveSettings(key, modelId, consent) },
            enabled = !state.busy && !state.loading && consent && (key.isNotBlank() || state.settings.hasKey),
            modifier = Modifier.fillMaxWidth()) { Text("Сохранить настройки") }
        OutlinedButton(onClick = { model.checkKey(key, modelId, consent) },
            enabled = !state.busy && consent && (key.isNotBlank() || state.settings.hasKey), modifier = Modifier.fillMaxWidth()) {
            Text("Проверить подключение")
        }
        TextButton(onClick = { confirmDelete = true }, enabled = !state.busy) { Text("Удалить API-ключ") }
        HorizontalDivider()
        Text("Хранение и приватность", style = MaterialTheme.typography.titleMedium)
        Text("Ключ зашифрован с помощью Android Keystore, исключён из резервных копий и не записывается в логи. На этом экране отключены скриншоты.", style = MaterialTheme.typography.bodySmall)
        Text("Словарь и кеш хранятся локально и могут попасть в системную резервную копию Android. Кеш содержит до 150 переводов; записи старше 30 дней очищаются при использовании приложения.", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = model::clearCache, enabled = !state.busy) { Text("Очистить кеш переводов") }
        Text("Чтобы перестать отправлять текст в Gemini, удали API-ключ. Сохранённые слова останутся доступны.", style = MaterialTheme.typography.bodySmall)
        Text("Офлайн-перевод Google Translate может содержать ошибки и не заменяет профессиональный перевод.", style = MaterialTheme.typography.bodySmall)
        Text("THIS SERVICE MAY CONTAIN TRANSLATIONS POWERED BY GOOGLE. GOOGLE DISCLAIMS ALL WARRANTIES RELATED TO THE TRANSLATIONS, EXPRESS OR IMPLIED, INCLUDING ANY WARRANTIES OF ACCURACY, RELIABILITY, AND ANY IMPLIED WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.",
            style = MaterialTheme.typography.bodySmall)
    }
    if (confirmOnline) AlertDialog(onDismissRequest = { confirmOnline = false }, title = { Text("Включить Google онлайн?") },
        text = { Text("Это экспериментальный неофициальный сервис, а не Google Cloud API. Выбранный текст будет отправляться в Google при нажатии перевода в книге, на вкладке «Перевести» или через меню другого приложения. Работа и отсутствие блокировок не гарантируются. Можно в любой момент вернуться к офлайн-переводу; ключ Gemini не требуется.") },
        confirmButton = { TextButton(onClick = { model.selectQuickEngine(TranslationEngine.GOOGLE_ONLINE, consent = true); confirmOnline = false },
            modifier = Modifier.testTag("translation-online-consent")) { Text("Разрешить и включить") } },
        dismissButton = { TextButton(onClick = { confirmOnline = false }) { Text("Отмена") } })
    if (state.models.isNotEmpty()) AlertDialog(
        onDismissRequest = model::dismissModels,
        title = { Text("Выбрать модель Gemini") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Модели из API с вашим ключом. Стоимость и лимиты зависят от выбранной модели.",
                    style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.models, key = { it.id }) { available ->
                        Card(Modifier.fillMaxWidth().clickable {
                            modelId = available.id
                            model.dismissModels()
                        }) {
                            Column(Modifier.padding(12.dp)) {
                                Text(available.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(available.id, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = model::dismissModels) { Text("Отмена") } },
    )
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Удалить ключ?") },
        text = { Text("Новые переводы через Gemini будут недоступны до добавления ключа. Словарь и кеш останутся на устройстве.") },
        confirmButton = { TextButton(onClick = { model.clearKey(); confirmDelete = false }) { Text("Удалить") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } })
}
