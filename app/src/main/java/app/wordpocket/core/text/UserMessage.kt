package app.wordpocket.core.text

import android.content.Context
import app.wordpocket.R

internal fun Context.userMessage(error: Exception): String = when (error) {
    is HasUserText -> error.userText.resolve(this)
    else -> getString(R.string.error_action_retry)
}
