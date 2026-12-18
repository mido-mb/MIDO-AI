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
    val apkSha256: String,
    val changelog: String,
    val mandatory: Boolean = false
)

internal object UpdateIntegrity {
    private val sha256Pattern = Regex("^[0-9a-fA-F]{64}$")

    fun isValidSha256(value: String): Boolean = sha256Pattern.matches(value)

    fun matchesSha256(file: File, expectedHex: String): Boolean {
        if (!isValidSha256(expectedHex) || !file.isFile) return false
        val expected = ByteArray(32) { index ->
            expectedHex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return MessageDigest.isEqual(expected, digest.digest())
    }
}

sealed class UpdateUiState {
    object Idle : UpdateUiState()
    object Checking : UpdateUiState()
    data class UpdateAvailable(val info: UpdateInfo) : UpdateUiState()
    object UpToDate : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
    data class Downloading(val progressPercent: Int, val bytesDownloaded: Long, val totalBytes: Long) : UpdateUiState()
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
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, 0)
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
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
            packageInfo.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    suspend fun checkForUpdates() = withContext(Dispatchers.IO) {
        if (_uiState.value is UpdateUiState.Downloading) return@withContext
        _uiState.value = UpdateUiState.Checking

        try {
            val request = Request.Builder()
                .url(UPDATE_JSON_URL)
                .header("Cache-Control", "no-cache")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    _uiState.value = UpdateUiState.Error(
                        "تعذر التحقق من التحديثات (${response.code}). يرجى المحاولة لاحقاً."
                    )
                    return@withContext
                }

                val bodyString = response.body?.string()
                if (bodyString.isNullOrBlank()) {
                    _uiState.value = UpdateUiState.Error("استجابة خادم التحديثات فارغة.")
                    return@withContext
                }

                val json = JSONObject(bodyString)
                val serverCode = json.getInt("versionCode")
                val serverName = json.optString("versionName", "")
                val apkUrl = json.getString("apkUrl")
                val apkSha256 = json.optString("apkSha256", "")
                val changelog = json.optString("changelog", "تحسينات عامة وإصلاحات في الأداء.")
                val mandatory = json.optBoolean("mandatory", false)

                val currentCode = getCurrentVersionCode()
                if (serverCode > currentCode) {
                    if (!UpdateIntegrity.isValidSha256(apkSha256)) {
                        _uiState.value = UpdateUiState.Error(
                            "تعذر التحقق من سلامة بيانات التحديث. لن يتم عرض التحديث."
                        )
                        return@withContext
                    }
                    val info = UpdateInfo(
                        versionCode = serverCode,
                        versionName = serverName,
                        apkUrl = apkUrl,
                        apkSha256 = apkSha256,
                        changelog = changelog,
                        mandatory = mandatory
                    )
                    _uiState.value = UpdateUiState.UpdateAvailable(info)
                } else {
                    _uiState.value = UpdateUiState.UpToDate
                }
            }
        } catch (e: Exception) {
            _uiState.value = UpdateUiState.Error(
                "تعذر الاتصال بخادم التحديثات. تحقق من اتصال الإنترنت."
            )
        }
    }

    suspend fun downloadAndInstallApk(info: UpdateInfo) = withContext(Dispatchers.IO) {
        _uiState.value = UpdateUiState.Downloading(progressPercent = 0, bytesDownloaded = 0, totalBytes = 0)
        try {
            val request = Request.Builder().url(info.apkUrl).build()
            httpClient.newCall(request).execute().use { response ->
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

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        var bytesRead: Int
                        var totalDownloaded = 0L

                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            totalDownloaded += bytesRead

                            val progress = if (totalBytes > 0) {
                                ((totalDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                50
                            }

                            _uiState.value = UpdateUiState.Downloading(
                                progressPercent = progress,
                                bytesDownloaded = totalDownloaded,
                                totalBytes = totalBytes
                            )
                        }
                        output.flush()
                    }
                }

                if (!apkFile.exists() || apkFile.length() <= 0) {
                    _uiState.value = UpdateUiState.Error("الملف المحمل غير صالح.")
                    return@withContext
                }

                if (!UpdateIntegrity.matchesSha256(apkFile, info.apkSha256)) {
                    apkFile.delete()
                    _uiState.value = UpdateUiState.Error(
                        "فشل التحقق من سلامة ملف التحديث (SHA-256). تم إيقاف التثبيت."
                    )
                    return@withContext
                }
                if (!hasMatchingSigningCertificate(apkFile)) {
                    apkFile.delete()
                    _uiState.value = UpdateUiState.Error(
                        "شهادة توقيع التحديث لا تطابق التطبيق المثبّت. تم إيقاف التثبيت."
                    )
                    return@withContext
                }

                _uiState.value = UpdateUiState.DownloadReady(apkFile, info)
                installApk(apkFile)
            }
        } catch (e: Exception) {
            _uiState.value = UpdateUiState.Error("حدث خطأ أثناء تحميل التحديث: ${e.localizedMessage ?: "خطأ غير متوقع"}")
        }
    }

    private fun hasMatchingSigningCertificate(apkFile: File): Boolean {
        val packageManager = context.packageManager
        val flags = packageInfoSigningFlags()
        val downloadedPackage = packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return false
        if (downloadedPackage.packageName != context.packageName) return false

        val installedPackage = packageManager.getPackageInfo(context.packageName, flags)
        val downloadedSigners = signingCertificates(downloadedPackage) ?: return false
        val installedSigners = signingCertificates(installedPackage) ?: return false
        return downloadedSigners == installedSigners
    }

    @Suppress("DEPRECATION")
    private fun packageInfoSigningFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }

    @Suppress("DEPRECATION")
    private fun signingCertificates(packageInfo: PackageInfo): Set<String>? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            packageInfo.signatures
        } ?: return null
        return signatures.takeIf { it.isNotEmpty() }?.map { it.toCharsString() }?.toSet()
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
