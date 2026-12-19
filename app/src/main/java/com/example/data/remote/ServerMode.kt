package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Server mode: a person types a code, and the app talks to Mido's Worker
 * instead of the providers. The provider keys live in the Worker's secrets
 * and never reach this phone, so there is nothing here to extract from the
 * APK. What the phone holds is one signed token tied to the signed-in
 * account, and the server re-checks the code on every call, so revoking a
 * code stops it immediately.
 */
object ServerConfig {
    /**
     * Filled in once the Worker is deployed, e.g.
     * "https://mido-ai-proxy.<subdomain>.workers.dev". While it's blank the
     * settings card says server mode isn't ready yet instead of failing with
     * a network error nobody can act on.
     */
    const val WORKER_BASE_URL: String = "https://k.mido11mb.workers.dev"

    val isConfigured: Boolean get() = WORKER_BASE_URL.startsWith("https://")
}

data class ServerSession(
    val token: String,
    val uid: String,
    val expiresAtMillis: Long,
    val engines: List<String>
) {
    fun isUsableFor(uid: String?, now: Long = System.currentTimeMillis()): Boolean =
        token.isNotBlank() && uid != null && uid == this.uid && expiresAtMillis > now

    fun allows(engineId: String): Boolean = engines.isEmpty() || engineId in engines

    fun toJson(): String = JSONObject()
        .put("token", token)
        .put("uid", uid)
        .put("expiresAt", expiresAtMillis)
        .put("engines", JSONArray(engines))
        .toString()

    companion object {
        fun fromJson(raw: String?): ServerSession? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(raw)
                val enginesJson = o.optJSONArray("engines") ?: JSONArray()
                ServerSession(
                    token = o.optString("token"),
                    uid = o.optString("uid"),
                    expiresAtMillis = o.optLong("expiresAt"),
                    engines = (0 until enginesJson.length()).map { enginesJson.optString(it) }
                        .filter { it.isNotBlank() }
                )
            }.getOrNull()?.takeIf { it.token.isNotBlank() && it.uid.isNotBlank() }
        }
    }
}

class ServerModeClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * Redeems a code against the Worker. The Firebase ID token goes with it
     * because the server verifies who is asking rather than trusting a uid
     * the app claims.
     */
    suspend fun redeem(code: String, firebaseIdToken: String): Result<ServerSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(ServerConfig.isConfigured) { "وضع السيرفر مازال ما تجهّزش." }
                val body = JSONObject().put("code", code.trim()).toString()
                val request = Request.Builder()
                    .url(ServerConfig.WORKER_BASE_URL.trimEnd('/') + "/redeem")
                    .addHeader("Authorization", "Bearer $firebaseIdToken")
                    .addHeader("Content-Type", "application/json")
                    .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                httpClient.newCall(request).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    val json = runCatching { JSONObject(text) }.getOrNull()
                    if (!res.isSuccessful) {
                        // One plain message for a code that doesn't work. The
                        // server doesn't say whether it exists, is full, or
                        // was revoked, and neither do we.
                        throw IOException(
                            json?.optString("error")?.takeIf { it.isNotBlank() }
                                ?: "الكود هذا ما خدمش. تأكد منو وعاود جرّب."
                        )
                    }
                    ServerSession.fromJson(text)
                        ?: throw IOException("السيرفر جاوب بصح الرد ما تقراش. عاود جرّب.")
                }
            }
        }

    /**
     * Removes this account's activation on the server: the code is unlinked
     * from the signed-in Firebase account and the seat is freed, so the same
     * code can be redeemed again. The Firebase ID token proves who is
     * asking; the server token proves which code the activation came from.
     */
    suspend fun deactivate(serverToken: String, firebaseIdToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(ServerConfig.isConfigured) { "وضع السيرفر مازال ما تجهّزش." }
                val request = Request.Builder()
                    .url(ServerConfig.WORKER_BASE_URL.trimEnd('/') + "/deactivate")
                    .addHeader("Authorization", "Bearer $firebaseIdToken")
                    .addHeader("X-Mido-Token", serverToken)
                    .addHeader("Content-Type", "application/json")
                    .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                httpClient.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) {
                        val text = res.body?.string().orEmpty()
                        val json = runCatching { JSONObject(text) }.getOrNull()
                        throw IOException(
                            json?.optString("error")?.takeIf { it.isNotBlank() }
                                ?: "ما قدرناش نلغيو التفعيل ذرك. تأكد من الإنترنت وعاود جرّب."
                        )
                    }
                }
            }
        }
}
