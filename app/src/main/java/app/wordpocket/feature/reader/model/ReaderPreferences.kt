package app.wordpocket.feature.reader.model

data class ReaderPreferences(
    val fontSize: Int = 20, val lineSpacing: Float = 1.5f, val theme: String = "system",
    val readingMode: String = "vertical", val volumeKeys: Boolean = false, val pageAnimation: String = "curl",
)
