package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import com.example.data.local.MessageEntity
import com.example.data.model.ChatErrorType
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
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
        history: List<MessageEntity>
    ): Flow<StreamEvent> = callbackFlow {
        val cleanKey = apiKey?.trim().orEmpty()
        if (cleanKey.isEmpty()) {
            trySend(
                StreamEvent.Error(
                    type = ChatErrorType.NO_KEY,
                    message = "لم يتم حفظ مفتاح Gemini API بعد. احصل على مفتاحك المجاني من Google AI Studio."
                )
            )
            close()
            return@callbackFlow
        }

        if (!isNetworkAvailable()) {
            trySend(
                StreamEvent.Error(
                    type = ChatErrorType.NO_NETWORK,
                    message = "لا يوجد اتصال بالإنترنت حالياً. تحقق من الشبكة ثم أعد المحاولة."
                )
            )
            close()
            return@callbackFlow
        }

        val payload = buildRequestJson(systemPrompt = systemPrompt, history = history)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", cleanKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val call: Call = httpClient.newCall(request)
        try {
            val response = call.execute()
            response.use { res ->
                if (!res.isSuccessful) {
                    val errorBody = res.body?.string().orEmpty()
                    val (errType, errMsg) = mapHttpError(res.code, errorBody)
                    trySend(StreamEvent.Error(errType, errMsg))
                    close()
                    return@callbackFlow
                }

                val source = res.body?.source()
                if (source == null) {
                    trySend(
                        StreamEvent.Error(
                            ChatErrorType.API_ERROR,
                            "لم يصل رد من خادم Gemini. أعد المحاولة."
                        )
                    )
                    close()
                    return@callbackFlow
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
                                    val text = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                                    if (text.isNotEmpty()) {
                                        totalCharsStreamed += text.length
                                        trySend(StreamEvent.Delta(text))
                                    }
                                }
                            }
                        }
                    }
                }

                val fallbackEstimate = estimateTokens(history, totalCharsStreamed)
                val finalTokens = if (lastReportedTokens > 0) lastReportedTokens else fallbackEstimate
                trySend(StreamEvent.Completed(finalTokens))
                close()
            }
        } catch (e: IOException) {
            if (!call.isCanceled()) {
                val isNet = e is UnknownHostException || e is ConnectException || e is SocketTimeoutException
                val type = if (isNet) ChatErrorType.NO_NETWORK else ChatErrorType.API_ERROR
                val msg = if (isNet) {
                    "تعذّر الوصول إلى خادم Gemini. تحقق من اتصالك بالإنترنت."
                } else {
                    "انقطع الاتصال أثناء استقبال الرد: ${e.localizedMessage ?: "خطأ شبكة"}"
                }
                trySend(StreamEvent.Error(type, msg))
            }
            close()
        } catch (e: Exception) {
            if (!call.isCanceled()) {
                trySend(
                    StreamEvent.Error(
                        ChatErrorType.API_ERROR,
                        "حدث خطأ غير متوقع: ${e.localizedMessage ?: "يرجى المحاولة مجدداً"}"
                    )
                )
            }
            close()
        }

        awaitClose {
            call.cancel()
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

    private fun buildRequestJson(
        systemPrompt: String,
        history: List<MessageEntity>
    ): JSONObject {
        val root = JSONObject()

        val systemParts = JSONArray().put(JSONObject().put("text", systemPrompt))
        root.put("system_instruction", JSONObject().put("parts", systemParts))

        val contents = JSONArray()
        for (msg in history) {
            if (msg.role != ChatRepository.ROLE_USER && msg.role != ChatRepository.ROLE_MODEL) continue
            if (msg.content.isBlank() && msg.imagePath.isNullOrBlank()) continue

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
                                    .put("mime_type", "image/jpeg")
                                    .put("data", b64)
                            )
                        )
                    }
                }
            }
            if (msg.content.isNotBlank()) {
                parts.put(JSONObject().put("text", msg.content))
            }
            if (parts.length() > 0) {
                contents.put(
                    JSONObject()
                        .put("role", msg.role)
                        .put("parts", parts)
                )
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
}
