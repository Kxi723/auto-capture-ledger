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

/** A model the owner can choose. */
data class AiModelInfo(
    /** As used in requests, e.g. "gemini-3.5-flash-lite". */
    val id: String,
    /** Google's name for it. */
    val name: String,
)

/** Something that reads a photo or recording. */
interface AiModel {
    /**
     * @return the model's answer as text; empty when it gave none.
     * @throws AiHttpException or IOException when there is no answer.
     */
    suspend fun ask(key: String, model: String, prompt: String, mimeType: String, bytes: ByteArray): String

    /**
     * The models this key can use now that suit the app.
     *
     * @throws AiHttpException when the key is not accepted, or IOException without a network.
     */
    suspend fun models(key: String): List<AiModelInfo>
}

/** [AiModel] over the Gemini REST API. The key goes in a header, so it never shows up in an address. */
class GeminiClient(private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : AiModel {

    override suspend fun ask(key: String, model: String, prompt: String, mimeType: String, bytes: ByteArray): String = withContext(ioDispatcher) {
        val media = JSONObject().put("mimeType", mimeType).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
        val parts = JSONArray().put(JSONObject().put("inlineData", media)).put(JSONObject().put("text", prompt))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseFormat", JSONObject().put("text", ANSWER_FORMAT)))
        answerText(request(key, "$MODELS_URL/$model:generateContent", body.toString().toByteArray()))
    }

    override suspend fun models(key: String): List<AiModelInfo> = withContext(ioDispatcher) {
        suitableModels(request(key, "$MODELS_URL?pageSize=1000", null))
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
        private const val MODELS_URL = "https://generativelanguage.googleapis.com/v1beta/models"

        /** Models made for something else, trial versions, and numbered copies of the same model. */
        private val UNSUITABLE = Regex("image|tts|live|audio|embed|robot|computer|transcribe|translate|omni|preview|-exp|-\\d{3}$")

        /** The general Gemini models in Google's list, newest first; the default one leads. */
        internal fun suitableModels(response: String): List<AiModelInfo> {
            val rows = JSONObject(response).optJSONArray("models") ?: return emptyList()
            return (0 until rows.length()).map { rows.getJSONObject(it) }.mapNotNull { row ->
                val id = row.optString("name").removePrefix("models/")
                val methods = row.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                if (!id.startsWith("gemini-") || "\"generateContent\"" !in methods || UNSUITABLE.containsMatchIn(id)) return@mapNotNull null
                AiModelInfo(id, row.optString("displayName").ifEmpty { id })
            }.sortedWith(compareByDescending<AiModelInfo> { it.id == AiKey.DEFAULT_MODEL }.thenByDescending { it.id })
        }

        private val ANSWER_FORMAT = JSONObject(
            """{"mimeType":"APPLICATION_JSON","schema":{"type":"object","required":["heard","entries"],"propertyOrdering":["heard","entries"],"properties":{
            "heard":{"type":["string","null"]},"entries":{
            "type":"array","items":{"type":"object","required":["type","amount","note","why","category"],
            "propertyOrdering":["type","amount","currency","note","why","category","account","date","time"],"properties":{
            "type":{"type":"string","enum":["expense","income"]},"amount":{"type":"string"},"currency":{"type":"string"},
            "category":{"type":["string","null"]},"account":{"type":["string","null"]},"date":{"type":["string","null"]},
            "time":{"type":["string","null"]},"note":{"type":["string","null"]},"why":{"type":["string","null"]}}}}}}}""",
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
