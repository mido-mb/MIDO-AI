package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import com.example.data.local.MessageEntity
import com.example.data.model.AiEngine
import com.example.data.model.ChatErrorType
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed class StreamEvent {
    data class Delta(val text: String) : StreamEvent()
    data class Completed(val totalTokens: Int) : StreamEvent()
    data class Error(val type: ChatErrorType, val message: String) : StreamEvent()
}

class GeminiStreamingClient(
    private val context: Context
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun streamChat(
        apiKey: String?,
        modelId: String,
        systemPrompt: String,
        history: List<MessageEntity>,
        temperature: Float = 0.7f,
        serverBaseUrl: String? = null
    ): Flow<StreamEvent> = callbackFlow {
        val cleanKey = apiKey?.trim().orEmpty()
        if (cleanKey.isEmpty()) {
            send(
                StreamEvent.Error(
                    type = ChatErrorType.NO_KEY,
                    message = "لم يتم حفظ مفتاح Gemini API بعد. احصل على مفتاحك المجاني من Google AI Studio."
                )
            )
            close()
            return@callbackFlow
        }

        if (!isNetworkAvailable()) {
            send(
                StreamEvent.Error(
                    type = ChatErrorType.NO_NETWORK,
                    message = "لا يوجد اتصال بالإنترنت حالياً. تحقق من الشبكة ثم أعد المحاولة."
                )
            )
            close()
            return@callbackFlow
        }

        val payload = buildRequestJson(
            systemPrompt = systemPrompt,
            history = history,
            temperature = temperature
        )
        // Server mode sends the same body to Mido's Worker with a signed
        // token; the Worker adds the real key, which this phone never sees.
        val url = if (serverBaseUrl != null) {
            serverBaseUrl.trimEnd('/') + "/ai/gemini/models/$modelId:streamGenerateContent?alt=sse"
        } else {
            "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse"
        }
        val request = Request.Builder()
            .url(url)
            .apply {
                if (serverBaseUrl != null) addHeader("Authorization", "Bearer $cleanKey")
                else addHeader("x-goog-api-key", cleanKey)
            }
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val call: Call = httpClient.newCall(request)
        val worker = launch(Dispatchers.IO) {
            try {
                val response = call.execute()
                response.use { res ->
                if (!res.isSuccessful) {
                    val errorBody = res.body?.string().orEmpty()
                    val (errType, errMsg) = mapHttpError(res.code, errorBody)
                    send(StreamEvent.Error(errType, errMsg))
                    close()
                    return@launch
                }

                val source = res.body?.source()
                if (source == null) {
                    send(
                        StreamEvent.Error(
                            ChatErrorType.API_ERROR,
                            "لم يصل رد من خادم Gemini. أعد المحاولة."
                        )
                    )
                    close()
                    return@launch
                }

                var lastReportedTokens = 0
                var totalCharsStreamed = 0
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) {
                        val jsonStr = line.removePrefix("data:").trim()
                        if (jsonStr.isEmpty() || jsonStr == "[DONE]") continue
                        val parsed = runCatching { JSONObject(jsonStr) }.getOrNull() ?: continue

                        val usage = parsed.optJSONObject("usageMetadata")
                        if (usage != null) {
                            val total = usage.optInt("totalTokenCount", 0)
                            if (total > 0) lastReportedTokens = total
                        }

                        val candidates = parsed.optJSONArray("candidates") ?: continue
                        if (candidates.length() > 0) {
                            val candidate = candidates.getJSONObject(0)
                            val content = candidate.optJSONObject("content")
                            val parts = content?.optJSONArray("parts")
                            if (parts != null) {
                                for (i in 0 until parts.length()) {
                                    val text = parts.optJSONObject(i)?.stringValue("text").orEmpty()
                                    if (text.isNotEmpty() && !text.isNullReply()) {
                                        totalCharsStreamed += text.length
                                        send(StreamEvent.Delta(text))
                                    }
                                }
                            }
                        }
                    }
                }

                val fallbackEstimate = estimateTokens(history, totalCharsStreamed)
                val finalTokens = if (lastReportedTokens > 0) lastReportedTokens else fallbackEstimate
                send(StreamEvent.Completed(finalTokens))
                close()
            }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (!call.isCanceled()) {
                    val isNet = e is UnknownHostException || e is ConnectException || e is SocketTimeoutException
                    val type = if (isNet) ChatErrorType.NO_NETWORK else ChatErrorType.API_ERROR
                    val msg = if (isNet) {
                        "تعذّر الوصول إلى خادم Gemini. تحقق من اتصالك بالإنترنت."
                    } else {
                        "انقطع الاتصال أثناء استقبال الرد: ${e.localizedMessage ?: "خطأ شبكة"}"
                    }
                    send(StreamEvent.Error(type, msg))
                }
            } catch (e: Exception) {
                if (!call.isCanceled()) {
                    send(
                        StreamEvent.Error(
                            ChatErrorType.API_ERROR,
                            "حدث خطأ غير متوقع: ${e.localizedMessage ?: "يرجى المحاولة مجدداً"}"
                        )
                    )
                }
            } finally {
                close()
            }
        }

        awaitClose {
            call.cancel()
            worker.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun testConnection(apiKey: String, modelId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) throw IllegalArgumentException("المفتاح فارغ")

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
            val payload = JSONObject().apply {
                val contents = JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "ping")))
                )
                put("contents", contents)
            }
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", cleanKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val res = httpClient.newCall(request).execute()
            res.use { r ->
                if (r.isSuccessful) {
                    "تم الاتصال بنجاح بمحرك Gemini!"
                } else {
                    val body = r.body?.string().orEmpty()
                    val (_, msg) = mapHttpError(r.code, body)
                    throw IOException(msg)
                }
            }
        }
    }

    internal fun buildRequestJson(
        systemPrompt: String,
        history: List<MessageEntity>,
        temperature: Float = 0.7f
    ): JSONObject {
        val root = JSONObject()

        val systemParts = JSONArray().put(JSONObject().put("text", systemPrompt))
        root.put("system_instruction", JSONObject().put("parts", systemParts))
        root.put(
            "generationConfig",
            JSONObject().put("temperature", temperature.coerceIn(0f, 2f).toDouble())
        )

        val contents = JSONArray()
        for (msg in history) {
            if (msg.role != ChatRepository.ROLE_USER && msg.role != ChatRepository.ROLE_MODEL) continue
            if ((msg.content.isBlank() || msg.content.isNullReply()) && msg.imagePath.isNullOrBlank()) continue

            val role = when {
                msg.role == ChatRepository.ROLE_USER -> "user"
                msg.engine != AiEngine.GEMINI.id -> "user"
                else -> "model"
            }
            val parts = JSONArray()
            val imagePath = msg.imagePath
            if (!imagePath.isNullOrBlank()) {
                val file = File(imagePath)
                if (file.exists()) {
                    val bytes = runCatching { file.readBytes() }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        parts.put(
                            JSONObject().put(
                                "inline_data",
                                JSONObject()
                                    .put("mime_type", file.mimeTypeForAttachment())
                                    .put("data", b64)
                            )
                        )
                    }
                }
            }
            // Group transcripts name everybody. Without [ميدو] the engine
            // can't tell the user apart from a colleague, since colleagues
            // also arrive in the user role. Gemini's own replies stay
            // unlabelled because they already carry the model role.
            val text = when {
                msg.role == ChatRepository.ROLE_USER && msg.engine == AiEngine.GROUP.id ->
                    "[ميدو]: ${msg.content.ifBlank { "[مرفق]" }}"
                msg.role == ChatRepository.ROLE_MODEL && msg.engine != AiEngine.GEMINI.id ->
                    "[${AiEngine.fromId(msg.engine).displayName}]: ${msg.content}"
                else -> msg.content
            }
            if (text.isNotBlank() && !msg.content.isNullReply()) {
                parts.put(JSONObject().put("text", text))
            }
            if (parts.length() > 0) {
                val previous = contents.optJSONObject(contents.length() - 1)
                if (previous?.optString("role") == role) {
                    val previousParts = previous.optJSONArray("parts") ?: JSONArray()
                    for (i in 0 until parts.length()) previousParts.put(parts.get(i))
                    previous.put("parts", previousParts)
                } else {
                    contents.put(JSONObject().put("role", role).put("parts", parts))
                }
            }
        }
        root.put("contents", contents)
        return root
    }

    private fun mapHttpError(code: Int, rawBody: String): Pair<ChatErrorType, String> {
        val apiMessage = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val lower = (rawBody + " " + apiMessage).lowercase()

        return when {
            code == 429 || lower.contains("resource_exhausted") || lower.contains("quota") -> {
                ChatErrorType.QUOTA_EXCEEDED to
                    "تم تجاوز حد الاستخدام لـ Gemini. انتظر قليلاً ثم أعد المحاولة."
            }
            code == 401 || code == 403 ||
                lower.contains("api_key_invalid") ||
                lower.contains("api key not valid") ||
                lower.contains("permission_denied") -> {
                ChatErrorType.INVALID_KEY to
                    "مفتاح Gemini API غير صالح. تأكد منه في الإعدادات."
            }
            else -> {
                val detail = apiMessage.ifBlank { "رمز الحالة $code" }
                ChatErrorType.API_ERROR to "تعذّر إكمال الطلب ($detail)."
            }
        }
    }

    private fun estimateTokens(history: List<MessageEntity>, outputChars: Int): Int {
        val inputChars = history
            .filter { it.role == ChatRepository.ROLE_USER || it.role == ChatRepository.ROLE_MODEL }
            .sumOf { it.content.length + if (it.imagePath != null) 1024 else 0 }
        return ((inputChars + outputChars) / 4).coerceAtLeast(1)
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun JSONObject.stringValue(key: String): String? =
        if (isNull(key)) null else opt(key) as? String

    private fun String.isNullReply(): Boolean = trim().equals("null", ignoreCase = true)

    private fun File.mimeTypeForAttachment(): String = when (extension.lowercase()) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }
}
