package app.wordpocket.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
fun OnlineTranslationConsent(state: TranslateState, onAllow: (() -> Unit)?, onCancel: (() -> Unit)?) {
    if (state.needsOnlineConsent && onAllow != null && onCancel != null) {
        AlertDialog(onDismissRequest = onCancel, title = { Text("Разрешить онлайн-перевод?") },
            text = { Text("«Неизвестный переводчик» — название экспериментального режима. Фактический получатель текста — Google: выбранный фрагмент отправляется напрямую на translate.google.com через неофициальный сервис, без API-ключа. Контекст книги не отправляется. Сервис может перестать работать или ограничить доступ. Согласие сохраняется для следующих переводов; его можно отозвать, выбрав офлайн в настройках.") },
            confirmButton = { TextButton(onClick = onAllow) { Text("Разрешить и перевести") } },
            dismissButton = { TextButton(onClick = onCancel) { Text("Отмена") } })
    }
}
