package app.wordpocket.network

import app.wordpocket.data.Translation
import app.wordpocket.data.prepareSource
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Experimental, undocumented endpoint. No keys, proxy, TLS overrides or automatic retries. */
class GoogleOnlineClient(
    private val client: OkHttpClient = defaultClient(),
    private val endpoint: HttpUrl = ENDPOINT.toHttpUrl(),
) {
    suspend fun translate(text: String): Translation {
        val source = prepareSource(text)
        val request = Request.Builder().url(endpoint).header("User-Agent", USER_AGENT)
            .post(FormBody.Builder().add("sl", "en").add("tl", "ru").add("q", source).build()).build()
        val (status, body) = execute(request)
        return parseResponse(source, status, body)
    }

    private suspend fun execute(request: Request): Pair<Int, String> = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(
                    TranslationException("Не удалось связаться с Google онлайн. Проверьте интернет или выберите офлайн-перевод."),
                )
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        // Do not read/retain error pages, and bound both declared and streaming responses.
                        if (!it.isSuccessful) return@use it.code to ""
                        val body = it.body ?: throw TranslationException("Google онлайн не вернул ответ.")
                        if (body.contentLength() > MAX_RESPONSE_BYTES) throw TranslationException("Ответ Google онлайн слишком большой.")
                        val bytes = body.source()
                        bytes.request(MAX_RESPONSE_BYTES + 1)
                        if (bytes.buffer.size > MAX_RESPONSE_BYTES) throw TranslationException("Ответ Google онлайн слишком большой.")
                        it.code to bytes.readUtf8()
                    }
                }
                if (continuation.isActive) result.fold(
                    onSuccess = { continuation.resume(it) },
                    onFailure = { continuation.resumeWithException(
                        if (it is TranslationException) it else TranslationException("Не удалось прочитать ответ Google онлайн. Повторите запрос или выберите офлайн-перевод."),
                    ) },
                )
            }
        })
    }

    companion object {
        const val ENDPOINT = "https://translate.google.com/translate_a/single?client=at&dt=t&dt=ld&dt=qca&dt=rm&dt=bd&dj=1&hl=uk-RU&ie=UTF-8&oe=UTF-8&inputm=2&otf=2&iid=1dd3b944-fa62-4b55-b330-74909a99969e"
        const val USER_AGENT = "AndroidTranslate/5.3.0.RC02.130475354-53000263 5.1 phone TRANSLATE_OPM5_TEST_1"
        private const val MAX_RESPONSE_BYTES = 256L * 1024

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()

        fun parseResponse(source: String, status: Int, body: String): Translation {
            if (status !in 200..299) throw TranslationException(when (status) {
                403, 429 -> "Google онлайн ограничил доступ (HTTP $status). Попробуйте позже или выберите офлайн-перевод."
                in 300..399 -> "Google онлайн перенаправил запрос (HTTP $status). Неофициальный сервис недоступен; выберите офлайн-перевод."
                else -> "Google онлайн не выполнил перевод (HTTP $status). Повторите позже или выберите офлайн-перевод."
            })
            try {
                val sentences = JSONObject(body).getJSONArray("sentences")
                val translated = buildString {
                    for (index in 0 until sentences.length()) {
                        val sentence = sentences.getJSONObject(index)
                        if (sentence.has("trans")) append(sentence.get("trans") as String)
                    }
                }.trim()
                require(translated.isNotBlank())
                return Translation(source, translated, "", "", "", emptyList())
            } catch (_: Exception) {
                // Never display raw bodies: they can contain the selected text or an HTML blocking page.
                throw TranslationException("Google онлайн вернул неожиданный или пустой ответ. Попробуйте позже или выберите офлайн-перевод.")
            }
        }
    }
}
