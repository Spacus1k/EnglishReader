package app.wordpocket.feature.reader.ui

import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import app.wordpocket.feature.reader.model.ReaderPreferences

/** Exactly the same metrics for measuring a paragraph and rendering its page fragments. */
internal fun readerTextStyle(preferences: ReaderPreferences, heading: Boolean) = TextStyle(
    fontFamily = FontFamily.Serif,
    fontWeight = if (heading) FontWeight.Bold else FontWeight.Normal,
    fontSize = (preferences.fontSize + if (heading) 3 else 0).sp,
    lineHeight = (preferences.fontSize * preferences.lineSpacing).sp,
    // Do not inherit Material's letter spacing only during rendering: that changes line wrapping.
    letterSpacing = 0.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    // A fragment has new first/last lines. Keep their heights identical to the original paragraph.
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)
