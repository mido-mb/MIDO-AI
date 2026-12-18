package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import com.example.data.local.MessageEntity
import com.example.data.model.AiEngine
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

class OpenAiCompatibleStreamingClient(
    private val context: Context
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun streamChat(
        engine: AiEngine,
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
                    message = "لم يتم إدخال مفتاح ${engine.displayName} بعد. يمكنك الحصول على مفتاح مجاني من الإعدادات."
                )
            )
            close()
            return@callbackFlow
        }

        if (!isNetworkAvailable()) {
            trySend(
                StreamEvent.Error(
                    type = ChatErrorType.NO_NETWORK,
                    message = "لا يوجد اتصال بالإنترنت حالياً. تحقق من شبكتك وأعد المحاولة."
                )
            )
            close()
            return@callbackFlow
        }

        val baseUrl = when (engine) {
            AiEngine.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
            AiEngine.OPENROUTER -> "https://openrouter.ai/api/v1/chat/completions"
            else -> ""
        }

        val payload = buildRequestJson(
            modelId = modelId,
            systemPrompt = systemPrompt,
            history = history
        )

        val reqBuilder = Request.Builder()
            .url(baseUrl)
            .addHeader("Authorization", "Bearer $cleanKey")
            .addHeader("Content-Type", "application/json")

        if (engine == AiEngine.OPENROUTER) {
            reqBuilder.addHeader("HTTP-Referer", "https://mido.ai")
            reqBuilder.addHeader("X-Title", "MIDO AI")
        }

        val request = reqBuilder
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val call: Call = httpClient.newCall(request)
        try {
            val response = call.execute()
            response.use { res ->
                if (!res.isSuccessful) {
                    val errorBody = res.body?.string().orEmpty()
                    val (errType, errMsg) = mapHttpError(engine, res.code, errorBody)
                    trySend(StreamEvent.Error(errType, errMsg))
                    close()
                    return@callbackFlow
                }

                val source = res.body?.source()
                if (source == null) {
                    trySend(
                        StreamEvent.Error(
                            ChatErrorType.API_ERROR,
                            "لم يتم استلام رد من خادم ${engine.displayName}."
                        )
                    )
                    close()
                    return@callbackFlow
                }

                var totalCharsStreamed = 0
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) {
                        val jsonStr = line.removePrefix("data:").trim()
                        if (jsonStr.isEmpty()) continue
                        if (jsonStr == "[DONE]") break

                        val parsed = runCatching { JSONObject(jsonStr) }.getOrNull() ?: continue
                        val choices = parsed.optJSONArray("choices") ?: continue
                        if (choices.length() > 0) {
                            val choice = choices.getJSONObject(0)
                            val delta = choice.optJSONObject("delta")
                            val content = delta?.optString("content", "").orEmpty()
                            if (content.isNotEmpty()) {
                                totalCharsStreamed += content.length
                                trySend(StreamEvent.Delta(content))
                            }
                        }
                    }
                }

                val estimatedTokens = ((totalCharsStreamed + 200) / 4).coerceAtLeast(1)
                trySend(StreamEvent.Completed(estimatedTokens))
                close()
            }
        } catch (e: IOException) {
            if (!call.isCanceled()) {
                val isNet = e is UnknownHostException || e is ConnectException || e is SocketTimeoutException
                val type = if (isNet) ChatErrorType.NO_NETWORK else ChatErrorType.API_ERROR
                val msg = if (isNet) {
                    "تعذّر الاتصال بخادم ${engine.displayName}. تحقق من الإنترنت."
                } else {
                    "انقطع الاتصال أثناء استقبال الرد: ${e.localizedMessage ?: "خطأ غير معروف"}"
                }
                trySend(StreamEvent.Error(type, msg))
            }
            close()
        } catch (e: Exception) {
            if (!call.isCanceled()) {
                trySend(
                    StreamEvent.Error(
                        ChatErrorType.API_ERROR,
                        "خطأ أثناء معالجة الطلب: ${e.localizedMessage ?: "يرجى إعادة المحاولة"}"
                    )
                )
            }
            close()
        }

        awaitClose {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun testConnection(
        engine: AiEngine,
        apiKey: String,
        modelId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) throw IllegalArgumentException("المفتاح فارغ")

            val baseUrl = when (engine) {
                AiEngine.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
                AiEngine.OPENROUTER -> "https://openrouter.ai/api/v1/chat/completions"
                else -> ""
            }

            val payload = JSONObject().apply {
                put("model", modelId)
                put("max_tokens", 5)
                val msgs = JSONArray().put(
                    JSONObject().put("role", "user").put("content", "ping")
                )
                put("messages", msgs)
            }

            val reqBuilder = Request.Builder()
                .url(baseUrl)
                .addHeader("Authorization", "Bearer $cleanKey")
                .addHeader("Content-Type", "application/json")

            if (engine == AiEngine.OPENROUTER) {
                reqBuilder.addHeader("HTTP-Referer", "https://mido.ai")
                reqBuilder.addHeader("X-Title", "MIDO AI")
            }

            val request = reqBuilder
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val res = httpClient.newCall(request).execute()
            res.use { r ->
                if (r.isSuccessful) {
                    "تم الاتصال بنجاح بمحرك ${engine.displayName}!"
                } else {
                    val body = r.body?.string().orEmpty()
                    val (errType, msg) = mapHttpError(engine, r.code, body)
                    throw IOException(msg)
                }
            }
        }
    }

    private fun buildRequestJson(
        modelId: String,
        systemPrompt: String,
        history: List<MessageEntity>
    ): JSONObject {
        val root = JSONObject()
        root.put("model", modelId)
        root.put("stream", true)

        val messages = JSONArray()
        messages.put(
            JSONObject().put("role", "system").put("content", systemPrompt)
        )

        for (msg in history) {
            if (msg.role != ChatRepository.ROLE_USER && msg.role != ChatRepository.ROLE_MODEL) continue
            if (msg.content.isBlank() && msg.imagePath.isNullOrBlank()) continue

            val role = if (msg.role == ChatRepository.ROLE_USER) "user" else "assistant"
            val imagePath = msg.imagePath

            if (!imagePath.isNullOrBlank()) {
                val file = File(imagePath)
                if (file.exists()) {
                    val bytes = runCatching { file.readBytes() }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) {
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        val contentParts = JSONArray()
                        if (msg.content.isNotBlank()) {
                            contentParts.put(
                                JSONObject().put("type", "text").put("text", msg.content)
                            )
                        }
                        contentParts.put(
                            JSONObject()
                                .put("type", "image_url")
                                .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                        )
                        messages.put(
                            JSONObject().put("role", role).put("content", contentParts)
                        )
                        continue
                    }
                }
            }

            messages.put(
                JSONObject().put("role", role).put("content", msg.content)
            )
        }

        root.put("messages", messages)
        return root
    }

    private fun mapHttpError(engine: AiEngine, code: Int, rawBody: String): Pair<ChatErrorType, String> {
        val message = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val lower = (rawBody + " " + message).lowercase()

        return when {
            code == 429 || lower.contains("rate_limit") || lower.contains("quota") -> {
                ChatErrorType.QUOTA_EXCEEDED to
                    "تم تجاوز حد الطلبات في ${engine.displayName}. انتظر لحظات ثم أعد المحاولة."
            }
            code == 401 || code == 403 || lower.contains("invalid_api_key") || lower.contains("unauthorized") -> {
                ChatErrorType.INVALID_KEY to
                    "مفتاح ${engine.displayName} غير صالح. تحقق منه في الإعدادات."
            }
            code == 404 || lower.contains("model_not_found") -> {
                ChatErrorType.API_ERROR to
                    "النموذج المحدد غير متوفر في ${engine.displayName}. تأكد من اسم النموذج في الإعدادات."
            }
            else -> {
                val detail = message.ifBlank { "رمز الخطأ $code" }
                ChatErrorType.API_ERROR to "تعذّر إتمام الطلب من ${engine.displayName} ($detail)."
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
