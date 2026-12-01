package app.wordpocket.feature.translation.model

import app.wordpocket.R
import app.wordpocket.core.text.UiText
import app.wordpocket.core.text.TextValidationException

fun prepareSource(text: String): String = text.trim().also {
    if (it.isBlank()) throw TextValidationException(UiText(R.string.error_source_empty))
    if (it.length > 4_000) throw TextValidationException(UiText(R.string.error_source_size))
}
