package app.wordpocket.core.text

import android.content.Context
import androidx.annotation.StringRes

/** A resource and its arguments, without retaining an Activity or resolving a locale in domain code. */
data class UiText(@StringRes val resource: Int, val arguments: List<Any> = emptyList()) {
    constructor(@StringRes resource: Int, vararg arguments: Any) : this(resource, arguments.toList())

    fun resolve(context: Context): String = context.getString(resource, *arguments.toTypedArray())
}

interface HasUserText {
    val userText: UiText
}

class TextValidationException(override val userText: UiText) :
    IllegalArgumentException("Invalid input: ${userText.resource}"), HasUserText
