package com.itskxi.money.data.ai

import android.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The AI service answered with an error. [code] is the HTTP status, [badKey] that the key is the reason. */
class AiHttpException(val code: Int, val badKey: Boolean = false) : IOException("The AI service answered $code")

/** Something that reads a photo or recording. */
interface AiModel {
    /**
     * @return the model's answer as text; empty when it gave none.
     * @throws AiHttpException or IOException when there is no answer.
     */
    suspend fun ask(key: String, prompt: String, mimeType: String, bytes: ByteArray): String

    /** @throws AiHttpException when the key is not accepted. */
    suspend fun check(key: String)
}

/** [AiModel] over the Gemini REST API. The key goes in a header, so it never shows up in an address. */
class GeminiClient(private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : AiModel {

    override suspend fun ask(key: String, prompt: String, mimeType: String, bytes: ByteArray): String = withContext(ioDispatcher) {
        val media = JSONObject().put("mimeType", mimeType).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
        val parts = JSONArray().put(JSONObject().put("inlineData", media)).put(JSONObject().put("text", prompt))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseFormat", JSONObject().put("text", ANSWER_FORMAT)))
        answerText(request(key, "$MODEL_URL:generateContent", body.toString().toByteArray()))
    }

    override suspend fun check(key: String) {
        withContext(ioDispatcher) { request(key, MODEL_URL, null) }
    }

    private fun request(key: String, url: String, body: ByteArray?): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("x-goog-api-key", key)
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val error = connection.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
                throw AiHttpException(code, badKey = code == 401 || code == 403 || "API_KEY_INVALID" in error)
            }
            return connection.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Reads pictures and sound, and has a free tier. */
        private const val MODEL = "gemini-3.5-flash-lite"
        private const val MODEL_URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL"

        private val ANSWER_FORMAT = JSONObject(
            """{"mimeType":"APPLICATION_JSON","schema":{"type":"object","required":["entries"],"properties":{"entries":{
            "type":"array","items":{"type":"object","required":["type","amount"],"properties":{
            "type":{"type":"string","enum":["expense","income"]},"amount":{"type":"string"},"currency":{"type":"string"},
            "category":{"type":["string","null"]},"account":{"type":["string","null"]},"date":{"type":["string","null"]},
            "time":{"type":["string","null"]},"note":{"type":["string","null"]}}}}}}}""",
        )

        /** The words of the first answer, without the model's thoughts. */
        internal fun answerText(response: String): String {
            val parts = JSONObject(response).optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
            return (0 until parts.length()).map { parts.getJSONObject(it) }
                .filterNot { it.optBoolean("thought") }
                .joinToString("") { it.optString("text") }
        }
    }
}
