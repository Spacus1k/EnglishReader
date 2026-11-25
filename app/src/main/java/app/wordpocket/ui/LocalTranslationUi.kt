package app.wordpocket.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.wordpocket.R

@Composable
fun ModelDownloadContent(downloading: Boolean, onDownload: (Boolean) -> Unit) {
    var allowCellular by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Один раз скачайте модель EN → RU — примерно 30 МБ. Затем текст переводится на телефоне без API-ключа и интернета.",
            style = MaterialTheme.typography.bodyMedium)
        Row {
            Checkbox(allowCellular, onCheckedChange = { allowCellular = it }, enabled = !downloading)
            Text("Разрешить мобильный интернет для скачивания", modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodySmall)
        }
        Button(onClick = { onDownload(allowCellular) }, enabled = !downloading) {
            Text(if (downloading) "Скачиваем модель…" else "Скачать модель EN → RU")
        }
        if (downloading) {
            LinearProgressIndicator()
            Text("Без разрешения мобильного интернета загрузка ждёт Wi-Fi. ML Kit может продолжить скачивание после закрытия окна.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun GoogleTranslationAttribution() {
    val context = LocalContext.current
    Image(painterResource(R.drawable.google_translate_attribution), contentDescription = "powered by Google Translate",
        modifier = Modifier.background(Color.White).padding(4.dp).height(24.dp).clickable {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://translate.google.com"))) }
        })
}
