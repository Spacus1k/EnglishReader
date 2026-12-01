package app.wordpocket.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

internal fun readerSheetColor(surface: Color): Color =
    if (surface.luminance() < .5f) Color(0xFF202B35) else Color.White

internal fun readerSheetContentColor(surface: Color): Color =
    if (surface.luminance() < .5f) Color(0xFFECF2F6) else Color(0xFF182D3A)

private val LightColors = lightColorScheme(
    primary = Color(0xFF27664C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EEDD),
    onPrimaryContainer = Color(0xFF123827),
    secondary = Color(0xFF795B32),
    background = Color(0xFFF7F8F2),
    surface = Color(0xFFF7F8F2),
    surfaceContainer = Color(0xFFEDF0E8),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFA0D6B7),
    onPrimary = Color(0xFF003822),
    primaryContainer = Color(0xFF165036),
    background = Color(0xFF111813),
    surface = Color(0xFF111813),
    surfaceContainer = Color(0xFF1D2820),
)

@Composable
fun WordPocketTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
