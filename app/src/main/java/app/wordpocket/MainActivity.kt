package app.wordpocket

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.wordpocket.app.MainScreen
import app.wordpocket.core.ui.theme.WordPocketTheme

class MainActivity : ComponentActivity() {
    var readerVolumeHandler: ((KeyEvent) -> Boolean)? = null

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (readerVolumeHandler?.invoke(event) == true) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (readerVolumeHandler?.invoke(event) == true) return true
        return super.onKeyUp(keyCode, event)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openSettings = intent.getBooleanExtra("open_settings", false)
        setContent { WordPocketTheme { MainScreen(openSettings = openSettings) } }
    }
}
