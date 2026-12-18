package com.example.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
    data class Error(
        val message: String,
        val retryInfo: UpdateInfo? = null
    ) : UpdateUiState()
    data class Downloading(
        val progressPercent: Int,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val info: UpdateInfo? = null
    ) : UpdateUiState()
    data class DownloadReady(
        val apkFile: File,
        val info: UpdateInfo,
        val needsInstallPermission: Boolean = false
    ) : UpdateUiState()
}

class UpdateManager(private val context: Context) {

    companion object {
        const val UPDATE_JSON_URL = "https://raw.githubusercontent.com/mido-mb/MIDO-AI/main/version.json"
    }

    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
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

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    suspend fun checkForUpdates(isManualCheck: Boolean = false) = withContext(Dispatchers.IO) {
        val currentState = _uiState.value
        if (currentState is UpdateUiState.Downloading) return@withContext
        if (isManualCheck && currentState is UpdateUiState.Checking) return@withContext

        if (isManualCheck) {
            _uiState.value = UpdateUiState.Checking
        }

        try {
            // Bust GitHub Raw CDN cache so newly pushed version.json appears immediately.
            val freshUrl = "$UPDATE_JSON_URL?t=${System.currentTimeMillis()}"
            val request = Request.Builder()
                .url(freshUrl)
                .header("Cache-Control", "no-cache, no-store, must-revalidate")
                .header("Pragma", "no-cache")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (isManualCheck) {
                        _uiState.value = UpdateUiState.Error(
                            "تعذر التحقق من التحديثات (${response.code}). يرجى المحاولة لاحقاً."
                        )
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
                val serverCode = json.optInt("versionCode", -1)
                val serverName = json.optString("versionName", "").trim()
                val apkUrl = json.optString("apkUrl", "").trim()
                val changelog = json.optString("changelog", "تحسينات عامة وإصلاحات في الأداء.").trim()
                val mandatory = json.optBoolean("mandatory", false)
                val apkSha256 = json.optString("apkSha256", "").trim().lowercase()

                if (serverCode <= 0 || apkUrl.isBlank()) {
                    if (isManualCheck) {
                        _uiState.value = UpdateUiState.Error("بيانات ملف التحديث غير مكتملة.")
                    }
                    return@withContext
                }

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
                        changelog = changelog.ifBlank { "تحسينات عامة وإصلاحات في الأداء." },
                        mandatory = mandatory,
                        apkSha256 = apkSha256
                    )
                    _uiState.value = UpdateUiState.UpdateAvailable(info)
                } else if (isManualCheck) {
                    _uiState.value = UpdateUiState.UpToDate
                }
            }
        } catch (_: Exception) {
            if (isManualCheck) {
                _uiState.value = UpdateUiState.Error("تعذر الاتصال بخادم التحديثات. تحقق من اتصال الإنترنت.")
            }
        }
    }

    suspend fun downloadAndInstallApk(info: UpdateInfo) = withContext(Dispatchers.IO) {
        if (_uiState.value is UpdateUiState.Downloading) return@withContext

        if (!info.apkUrl.startsWith("https://")) {
            _uiState.value = UpdateUiState.Error("رابط ملف التحديث غير صالح.", retryInfo = info)
            return@withContext
        }

        _uiState.value = UpdateUiState.Downloading(
            progressPercent = 0,
            bytesDownloaded = 0,
            totalBytes = 0,
            info = info
        )

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean up stale APK/part files before downloading a fresh copy.
        updatesDir.listFiles()?.forEach { oldFile ->
            if (oldFile.isFile) runCatching { oldFile.delete() }
        }
        val partFile = File(updatesDir, "mido_ai_v${info.versionCode}.apk.part")
        val finalApkFile = File(updatesDir, "mido_ai_v${info.versionCode}.apk")

        try {
            val request = Request.Builder()
                .url(info.apkUrl)
                .header("Cache-Control", "no-cache")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    _uiState.value = UpdateUiState.Error(
                        "فشل تحميل ملف التحديث (رمز الخطأ: ${response.code})",
                        retryInfo = info
                    )
                    return@withContext
                }

                val body = response.body ?: run {
                    _uiState.value = UpdateUiState.Error(
                        "ملف التحديث غير متوفر للتحميل.",
                        retryInfo = info
                    )
                    return@withContext
                }

                val totalBytes = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var bytesRead: Int
                        var totalDownloaded = 0L
                        var lastReportedPercent = -2

                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            digest.update(buffer, 0, bytesRead)
                            totalDownloaded += bytesRead

                            val progress = if (totalBytes > 0) {
                                ((totalDownloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }

                            if (progress != lastReportedPercent || totalBytes <= 0) {
                                lastReportedPercent = progress
                                _uiState.value = UpdateUiState.Downloading(
                                    progressPercent = progress,
                                    bytesDownloaded = totalDownloaded,
                                    totalBytes = totalBytes,
                                    info = info
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (!partFile.exists() || partFile.length() <= 0L) {
                    runCatching { partFile.delete() }
                    _uiState.value = UpdateUiState.Error(
                        "الملف المحمل غير صالح.",
                        retryInfo = info
                    )
                    return@withContext
                }

                if (info.apkSha256.isNotBlank()) {
                    val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHash.equals(info.apkSha256, ignoreCase = true)) {
                        runCatching { partFile.delete() }
                        _uiState.value = UpdateUiState.Error(
                            "فشل التحقق من بصمة ملف التحديث (SHA-256).",
                            retryInfo = info
                        )
                        return@withContext
                    }
                }

                if (!hasMatchingSigningCertificate(partFile)) {
                    runCatching { partFile.delete() }
                    _uiState.value = UpdateUiState.Error(
                        "توقيع ملف التحديث لا يطابق التطبيق المثبت. تأكد من استخدام نفس مفتاح التوقيع أو احذف النسخة القديمة وثبّت الجديدة يدوياً.",
                        retryInfo = info
                    )
                    return@withContext
                }

                if (finalApkFile.exists()) runCatching { finalApkFile.delete() }
                val readyFile = if (partFile.renameTo(finalApkFile)) finalApkFile else partFile
                val needsPermission = !canRequestPackageInstalls()

                _uiState.value = UpdateUiState.DownloadReady(
                    apkFile = readyFile,
                    info = info,
                    needsInstallPermission = needsPermission
                )

                withContext(Dispatchers.Main) {
                    installApk(readyFile)
                }
            }
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            _uiState.value = UpdateUiState.Error(
                "حدث خطأ أثناء تحميل التحديث: ${e.localizedMessage ?: "خطأ غير متوقع"}",
                retryInfo = info
            )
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
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            _uiState.value = UpdateUiState.Error("ملف التحديث غير موجود. يرجى إعادة التحميل.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !canRequestPackageInstalls()) {
            val current = _uiState.value
            if (current is UpdateUiState.DownloadReady) {
                _uiState.value = current.copy(needsInstallPermission = true)
            }
            runCatching {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(permIntent)
            }.onFailure {
                _uiState.value = UpdateUiState.Error("يرجى السماح للتطبيق بتثبيت التطبيقات من مصادر غير معروفة من الإعدادات.")
            }
            return
        }

        val current = _uiState.value
        if (current is UpdateUiState.DownloadReady && current.needsInstallPermission) {
            _uiState.value = current.copy(needsInstallPermission = false)
        }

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
            _uiState.value = UpdateUiState.Error("تعذر فتح مثبت الحزم: ${it.localizedMessage ?: "خطأ غير متوقع"}")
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
