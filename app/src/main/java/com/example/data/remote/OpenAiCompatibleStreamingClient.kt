package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.MessageEntity
import com.example.data.model.AiEngine
import com.example.data.model.ChatErrorType
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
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
        history: List<MessageEntity>,
        temperature: Float = 0.7f,
        serverBaseUrl: String? = null
    ): Flow<StreamEvent> = callbackFlow {
        val cleanKey = apiKey?.trim().orEmpty()
        if (cleanKey.isEmpty()) {
            send(
                StreamEvent.Error(
                    type = ChatErrorType.NO_KEY,
                    message = "لم يتم إدخال مفتاح ${engine.displayName} بعد. يمكنك الحصول على مفتاح مجاني من الإعدادات."
                )
            )
            close()
            return@callbackFlow
        }

        if (!isNetworkAvailable()) {
            send(
                StreamEvent.Error(
                    type = ChatErrorType.NO_NETWORK,
                    message = "لا يوجد اتصال بالإنترنت حالياً. تحقق من شبكتك وأعد المحاولة."
                )
            )
            close()
            return@callbackFlow
        }

        // In server mode the bearer below is a signed token, not a provider
        // key, and the Worker swaps it for the real one.
        val baseUrl = if (serverBaseUrl != null) {
            serverBaseUrl.trimEnd('/') + "/ai/${engine.id}/chat/completions"
        } else when (engine) {
            AiEngine.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
            AiEngine.OPENROUTER -> "https://openrouter.ai/api/v1/chat/completions"
            AiEngine.COHERE -> "https://api.cohere.ai/compatibility/v1/chat/completions"
            else -> ""
        }

        val payload = buildRequestJson(
            modelId = modelId,
            systemPrompt = systemPrompt,
            history = history,
            temperature = temperature,
            engine = engine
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
        val worker = launch(Dispatchers.IO) {
            try {
                val response = call.execute()
                response.use { res ->
                if (!res.isSuccessful) {
                    val errorBody = res.body?.string().orEmpty()
                    val (errType, errMsg) = mapHttpError(engine, res.code, errorBody)
                    send(StreamEvent.Error(errType, errMsg))
                    close()
                    return@launch
                }

                val source = res.body?.source()
                if (source == null) {
                    send(
                        StreamEvent.Error(
                            ChatErrorType.API_ERROR,
                            "لم يتم استلام رد من خادم ${engine.displayName}."
                        )
                    )
                    close()
                    return@launch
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
                            val content = delta?.stringValue("content").orEmpty()
                            if (content.isNotEmpty() && !content.isNullReply()) {
                                totalCharsStreamed += content.length
                                send(StreamEvent.Delta(content))
                            }
                        }
                    }
                }

                val estimatedTokens = ((totalCharsStreamed + 200) / 4).coerceAtLeast(1)
                send(StreamEvent.Completed(estimatedTokens))
                close()
            }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                if (!call.isCanceled()) {
                    val isNet = e is UnknownHostException || e is ConnectException || e is SocketTimeoutException
                    val type = if (isNet) ChatErrorType.NO_NETWORK else ChatErrorType.API_ERROR
                    val msg = if (isNet) {
                        "تعذّر الاتصال بخادم ${engine.displayName}. تحقق من الإنترنت."
                    } else {
                        "انقطع الاتصال أثناء استقبال الرد: ${e.localizedMessage ?: "خطأ غير معروف"}"
                    }
                    send(StreamEvent.Error(type, msg))
                }
            } catch (e: Exception) {
                if (!call.isCanceled()) {
                    send(
                        StreamEvent.Error(
                            ChatErrorType.API_ERROR,
                            "خطأ أثناء معالجة الطلب: ${e.localizedMessage ?: "يرجى إعادة المحاولة"}"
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
                AiEngine.COHERE -> "https://api.cohere.ai/compatibility/v1/chat/completions"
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

    internal fun buildRequestJson(
        modelId: String,
        systemPrompt: String,
        history: List<MessageEntity>,
        temperature: Float = 0.7f,
        engine: AiEngine
    ): JSONObject {
        val root = JSONObject()
        root.put("model", modelId)
        root.put("stream", true)
        root.put("temperature", temperature.coerceIn(0f, 2f).toDouble())

        val messages = JSONArray()
        messages.put(
            JSONObject().put("role", "system").put("content", systemPrompt)
        )

        for (msg in history) {
            if (msg.role != ChatRepository.ROLE_USER && msg.role != ChatRepository.ROLE_MODEL) continue
            if ((msg.content.isBlank() || msg.content.isNullReply()) && msg.imagePath.isNullOrBlank()) continue

            val role = if (
                msg.role == ChatRepository.ROLE_USER ||
                msg.engine != engine.id
            ) "user" else "assistant"
            // Group transcripts name everybody. Without [ميدو] the engine
            // can't tell the user apart from a colleague, since colleagues
            // also arrive in the user role. Its own replies stay unlabelled
            // because they already carry the assistant role.
            val baseText = when {
                msg.role == ChatRepository.ROLE_USER && msg.engine == AiEngine.GROUP.id ->
                    "[ميدو]: ${msg.content.ifBlank { "[مرفق]" }}"
                msg.role == ChatRepository.ROLE_MODEL && msg.engine != engine.id ->
                    "[${AiEngine.fromId(msg.engine).displayName}]: ${msg.content}"
                else -> msg.content
            }
            val imagePath = msg.imagePath
            val text = if (!imagePath.isNullOrBlank() && File(imagePath).exists()) {
                listOf(baseText, "[المرفق لم يُرسل لأن هذا المحرك لا يدعم تحليل الصور أو PDF.]")
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
            } else {
                baseText
            }
            appendMessage(messages, role, if (text.isNullReply()) "" else text)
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

    private fun appendMessage(messages: JSONArray, role: String, content: Any) {
        val previous = messages.optJSONObject(messages.length() - 1)
        if (previous?.optString("role") != role) {
            messages.put(JSONObject().put("role", role).put("content", content))
            return
        }

        val previousContent = previous.opt("content")
        if (previousContent is String && content is String) {
            previous.put("content", listOf(previousContent, content).filter { it.isNotBlank() }.joinToString("\n"))
            return
        }

        val parts = when (previousContent) {
            is JSONArray -> previousContent
            is String -> JSONArray().put(JSONObject().put("type", "text").put("text", previousContent))
            else -> JSONArray()
        }
        when (content) {
            is JSONArray -> for (i in 0 until content.length()) parts.put(content.get(i))
            is String -> if (content.isNotBlank()) {
                parts.put(JSONObject().put("type", "text").put("text", content))
            }
        }
        previous.put("content", parts)
    }

    private fun JSONObject.stringValue(key: String): String? =
        if (isNull(key)) null else opt(key) as? String

    private fun String.isNullReply(): Boolean = trim().equals("null", ignoreCase = true)

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
