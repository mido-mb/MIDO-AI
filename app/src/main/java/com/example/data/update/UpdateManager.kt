package com.example.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String,
    val mandatory: Boolean = false,
    val apkSha256: String = ""
)

sealed class UpdateUiState {
    object Idle : UpdateUiState()
    object Checking : UpdateUiState()
    data class UpdateAvailable(val info: UpdateInfo) : UpdateUiState()
    object UpToDate : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
    data class Downloading(
        val progressPercent: Int,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val info: UpdateInfo? = null
    ) : UpdateUiState()
    data class DownloadReady(val apkFile: File, val info: UpdateInfo) : UpdateUiState()
}

class UpdateManager(private val context: Context) {

    companion object {
        const val UPDATE_JSON_URL = "https://raw.githubusercontent.com/mido-mb/MIDO-AI/main/version.json"
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    fun getCurrentVersionCode(): Int {
        return runCatching {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode
            }
        }.getOrDefault(1)
    }

    fun getCurrentVersionName(): String {
        return runCatching {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            packageInfo.versionName ?: "1.0"
        }.getOrDefault("1.0")
    }

    suspend fun checkForUpdates(isManualCheck: Boolean = false) = withContext(Dispatchers.IO) {
        if (_uiState.value is UpdateUiState.Downloading) return@withContext

        if (isManualCheck) {
            _uiState.value = UpdateUiState.Checking
        }

        try {
            val request = Request.Builder()
                .url(UPDATE_JSON_URL)
                .header("Cache-Control", "no-cache")
                .build()

            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                if (isManualCheck) {
                    _uiState.value = UpdateUiState.Error("تعذر التحقق من التحديثات (${response.code}). يرجى المحاولة لاحقاً.")
                }
                return@withContext
            }

            val bodyString = response.body?.string()
            if (bodyString.isNullOrBlank()) {
                if (isManualCheck) {
                    _uiState.value = UpdateUiState.Error("استجابة خادم التحديثات فارغة.")
                }
                return@withContext
            }

            val json = JSONObject(bodyString)
            val serverCode = json.getInt("versionCode")
            val serverName = json.optString("versionName", "")
            val apkUrl = json.getString("apkUrl").trim()
            val changelog = json.optString("changelog", "تحسينات عامة وإصلاحات في الأداء.")
            val mandatory = json.optBoolean("mandatory", false)
            val apkSha256 = json.optString("apkSha256", "").trim().lowercase()

            if (!apkUrl.startsWith("https://")) {
                if (isManualCheck) {
                    _uiState.value = UpdateUiState.Error("رابط التحديث غير آمن.")
                }
                return@withContext
            }

            val currentCode = getCurrentVersionCode()
            if (serverCode > currentCode) {
                val info = UpdateInfo(
                    versionCode = serverCode,
                    versionName = serverName.ifBlank { serverCode.toString() },
                    apkUrl = apkUrl,
                    changelog = changelog,
                    mandatory = mandatory,
                    apkSha256 = apkSha256
                )
                _uiState.value = UpdateUiState.UpdateAvailable(info)
            } else if (isManualCheck) {
                _uiState.value = UpdateUiState.UpToDate
            }
        } catch (_: Exception) {
            if (isManualCheck) {
                _uiState.value = UpdateUiState.Error("تعذر الاتصال بخادم التحديثات. تحقق من اتصال الإنترنت.")
            }
        }
    }

    suspend fun downloadAndInstallApk(info: UpdateInfo) = withContext(Dispatchers.IO) {
        if (!info.apkUrl.startsWith("https://")) {
            _uiState.value = UpdateUiState.Error("رابط ملف التحديث غير صالح.")
            return@withContext
        }
        _uiState.value = UpdateUiState.Downloading(
            progressPercent = 0,
            bytesDownloaded = 0,
            totalBytes = 0,
            info = info
        )
        try {
            val request = Request.Builder().url(info.apkUrl).build()
            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                _uiState.value = UpdateUiState.Error("فشل تحميل ملف التحديث (رمز الخطأ: ${response.code})")
                return@withContext
            }

            val body = response.body ?: run {
                _uiState.value = UpdateUiState.Error("ملف التحديث غير متوفر للتحميل.")
                return@withContext
            }

            val totalBytes = body.contentLength()
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "mido_ai_v${info.versionCode}.apk")
            val digest = MessageDigest.getInstance("SHA-256")

            body.byteStream().use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead: Int
                    var totalDownloaded = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        digest.update(buffer, 0, bytesRead)
                        totalDownloaded += bytesRead

                        val progress = if (totalBytes > 0) {
                            ((totalDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            50
                        }

                        _uiState.value = UpdateUiState.Downloading(
                            progressPercent = progress,
                            bytesDownloaded = totalDownloaded,
                            totalBytes = totalBytes,
                            info = info
                        )
                    }
                    output.flush()
                }
            }

            if (!apkFile.exists() || apkFile.length() <= 0) {
                apkFile.delete()
                _uiState.value = UpdateUiState.Error("الملف المحمل غير صالح.")
                return@withContext
            }

            if (info.apkSha256.isNotBlank()) {
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualHash.equals(info.apkSha256, ignoreCase = true)) {
                    apkFile.delete()
                    _uiState.value = UpdateUiState.Error("فشل التحقق من بصمة ملف التحديث (SHA-256).")
                    return@withContext
                }
            }

            if (!hasMatchingSigningCertificate(apkFile)) {
                apkFile.delete()
                _uiState.value = UpdateUiState.Error("توقيع ملف التحديث لا يطابق التطبيق المثبت.")
                return@withContext
            }

            _uiState.value = UpdateUiState.DownloadReady(apkFile, info)
            installApk(apkFile)
        } catch (e: Exception) {
            _uiState.value = UpdateUiState.Error("حدث خطأ أثناء تحميل التحديث: ${e.localizedMessage ?: "خطأ غير متوقع"}")
        }
    }

    private fun hasMatchingSigningCertificate(apkFile: File): Boolean {
        return runCatching {
            val installedHashes = installedSignatureHashes()
            if (installedHashes.isEmpty()) return false
            val archiveHashes = archiveSignatureHashes(apkFile)
            archiveHashes.isNotEmpty() && archiveHashes == installedHashes
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun installedSignatureHashes(): Set<String> {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, flags)
        return extractSignatureHashes(pkgInfo)
    }

    @Suppress("DEPRECATION")
    private fun archiveSignatureHashes(apkFile: File): Set<String> {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pkgInfo = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return emptySet()
        return extractSignatureHashes(pkgInfo)
    }

    @Suppress("DEPRECATION")
    private fun extractSignatureHashes(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return emptySet()
        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            digest.reset()
            digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun installApk(apkFile: File) {
        runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(intent)
        }.onFailure {
            _uiState.value = UpdateUiState.Error("تعذر فتح مثبت الحزم: ${it.localizedMessage}")
        }
    }

    fun dismissUpdate() {
        val current = _uiState.value
        if (current is UpdateUiState.UpdateAvailable && current.info.mandatory) {
            return
        }
        _uiState.value = UpdateUiState.Idle
    }
}
