package app.wordpocket.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AppSettings(
    val hasKey: Boolean = false,
    val model: String = DEFAULT_MODEL,
    val consent: Boolean = false,
) {
    companion object { const val DEFAULT_MODEL = "gemini-2.5-flash-lite" }
}

/** Only ciphertext is stored on disk, in Android's non-backup directory. */
class CredentialStore(context: Context, fileName: String = "gemini-credentials") {
    private val file = AtomicFile(File(context.noBackupFilesDir, fileName))
    private val alias = "wordpocket.credentials.aes.v1"

    @Synchronized
    fun settings(): AppSettings = readJson()?.let {
        AppSettings(it.optString("apiKey").isNotBlank(), it.getString("model"), it.optBoolean("consent"))
    } ?: AppSettings()

    @Synchronized
    fun apiKey(): String = readJson()?.optString("apiKey").orEmpty()

    @Synchronized
    fun save(apiKey: String, model: String, consent: Boolean) {
        val cleanKey = validateApiKey(apiKey)
        val cleanModel = validateModel(model)
        require(consent) { "Подтвердите отправку выделенного текста в Google Gemini." }
        val data = JSONObject().put("apiKey", cleanKey).put("model", cleanModel)
            .put("consent", true).toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val encrypted = cipher.doFinal(data)
        val output = file.startWrite()
        try {
            output.write(cipher.iv.size)
            output.write(cipher.iv)
            output.write(encrypted)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    @Synchronized
    fun clear() { file.delete() }

    private fun readJson(): JSONObject? {
        if (!file.baseFile.exists()) return null
        val bytes = file.readFully()
        require(bytes.isNotEmpty())
        val ivLength = bytes[0].toInt()
        require(ivLength == 12 && bytes.size > 1 + ivLength + 16)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, bytes.copyOfRange(1, 1 + ivLength)))
        return JSONObject(String(cipher.doFinal(bytes.copyOfRange(1 + ivLength, bytes.size)), Charsets.UTF_8))
    }

    private fun encryptionKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256).build())
        }.generateKey()
    }

    companion object {
        fun validateApiKey(apiKey: String): String = apiKey.trim().also {
            require(it.length in 20..256 && it.all { char -> char in '!'..'~' }) {
                "Проверьте формат API-ключа."
            }
        }

        fun validateModel(model: String): String = model.trim().removePrefix("models/").also {
            require(it.matches(Regex("gemini-[a-zA-Z0-9._-]{1,80}"))) {
                "Укажите идентификатор модели Gemini, например ${AppSettings.DEFAULT_MODEL}."
            }
        }
    }
}
