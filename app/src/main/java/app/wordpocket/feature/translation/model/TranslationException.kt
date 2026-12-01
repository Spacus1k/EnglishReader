package app.wordpocket.feature.translation.model

import app.wordpocket.core.text.HasUserText
import app.wordpocket.core.text.UiText

class TranslationException(override val userText: UiText) :
    Exception("Translation failed: ${userText.resource}"), HasUserText
