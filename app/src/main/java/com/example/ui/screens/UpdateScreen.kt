package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.update.UpdateManager
import com.example.data.update.UpdateUiState
import com.example.ui.ChatViewModel
import com.example.ui.theme.LocalMidoPalette

@Composable
fun UpdateScreen(
    viewModel: ChatViewModel,
    onDismiss: () -> Unit
) {
    val palette = LocalMidoPalette.current
    val context = LocalContext.current
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.updateManager.refreshInstallPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentVersionName = remember { viewModel.updateManager.getCurrentVersionName() }
    val currentVersionCode = remember { viewModel.updateManager.getCurrentVersionCode() }

    val isMandatory = (updateState as? UpdateUiState.UpdateAvailable)?.info?.mandatory == true ||
        (updateState as? UpdateUiState.Downloading)?.info?.mandatory == true ||
        (updateState as? UpdateUiState.DownloadReady)?.info?.mandatory == true

    BackHandler {
        if (!isMandatory) {
            viewModel.dismissUpdate()
            onDismiss()
        }
    }

    // Keep the clean welcome-screen character in the update screen header without overlapping the top badge.
    val characterRes = R.drawable.char_gemini_idle

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surface0)
    ) {
        // Stage header with bottom-anchored clean welcome character
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(Color(0xFF89D3F8))
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            Image(
                painter = painterResource(id = characterRes),
                contentDescription = stringResource(R.string.cd_character_stage),
                alignment = Alignment.BottomCenter,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 48.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isMandatory) {
                    IconButton(
                        onClick = {
                            viewModel.dismissUpdate()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("update_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.36f),
                    shape = RoundedCornerShape(50.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.40f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "تحديث MIDO AI",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.size(48.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .widthIn(max = 620.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = when (updateState) {
                    is UpdateUiState.UpdateAvailable -> "يتوفر إصدار جديد من MIDO AI!"
                    is UpdateUiState.Downloading -> "جارٍ تحميل التحديث..."
                    is UpdateUiState.DownloadReady -> "التحديث جاهز للتثبيت"
                    is UpdateUiState.UpToDate -> "التطبيق محدّث بالفعل"
                    is UpdateUiState.Checking -> "جاري البحث عن تحديثات..."
                    is UpdateUiState.Error -> "تعذّر إتمام التحديث"
                    UpdateUiState.Idle -> "تحديثات التطبيق"
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                ),
                modifier = Modifier.testTag("update_screen_title")
            )

            Text(
                text = "الإصدار الحالي على جهازك: \u2066v$currentVersionName ($currentVersionCode)\u2069",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )

            when (val state = updateState) {
                is UpdateUiState.Checking -> {
                    Surface(
                        color = palette.surface1,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.outlineSecondary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = palette.stageBlue,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = "جاري التحقق من أحدث نسخة متوفرة...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                        }
                    }
                }

                is UpdateUiState.UpdateAvailable -> {
                    val info = state.info
                    Surface(
                        color = palette.surface1,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.stageBlue.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "النسخة الجديدة: \u2066v${info.versionName} (${info.versionCode})\u2069",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = palette.stageBlue
                                    )
                                )
                                if (info.mandatory) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(50.dp)
                                    ) {
                                        Text(
                                            text = "إجباري",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = MaterialTheme.colorScheme.error,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "ما الجديد في هذا الإصدار:",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary
                            )
                            Text(
                                text = info.changelog,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                lineHeight = 22.sp
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.downloadUpdate(info) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.stageBlue,
                            contentColor = palette.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("download_update_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("تحميل وتثبيت التحديث", fontWeight = FontWeight.Bold)
                    }

                    if (!info.mandatory) {
                        OutlinedButton(
                            onClick = {
                                viewModel.dismissUpdate()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("dismiss_update_button")
                        ) {
                            Text("تأجيل التحديث لاحقاً")
                        }
                    }
                }

                is UpdateUiState.Downloading -> {
                    Surface(
                        color = palette.surface1,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.outlineSecondary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (state.progressPercent >= 0) {
                                    "نسبة التحميل: ${state.progressPercent}%"
                                } else {
                                    "جارٍ تحميل التحديث..."
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = palette.stageBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            if (state.progressPercent >= 0) {
                                LinearProgressIndicator(
                                    progress = { state.progressPercent / 100f },
                                    color = palette.stageBlue,
                                    trackColor = palette.surface2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50.dp))
                                        .testTag("update_download_progress")
                                )
                            } else {
                                LinearProgressIndicator(
                                    color = palette.stageBlue,
                                    trackColor = palette.surface2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50.dp))
                                        .testTag("update_download_progress")
                                )
                            }
                            val mbDone = state.bytesDownloaded / (1024f * 1024f)
                            val mbTotal = if (state.totalBytes > 0) state.totalBytes / (1024f * 1024f) else 0f
                            Text(
                                text = if (mbTotal > 0f) {
                                    String.format(java.util.Locale.US, "%.1f MB / %.1f MB", mbDone, mbTotal)
                                } else {
                                    String.format(java.util.Locale.US, "%.1f MB", mbDone)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }

                is UpdateUiState.DownloadReady -> {
                    Surface(
                        color = palette.surface1,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.stageBlue.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "تم تحميل النسخة \u2066v${state.info.versionName}\u2069 والتحقق من التوقيع.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                            if (state.needsInstallPermission) {
                                Text(
                                    text = "يرجى تفعيل إذن «تثبيت التطبيقات من مصادر غير معروفة» لتطبيق MIDO AI، ثم العودة والضغط على «تثبيت الآن».",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = { viewModel.updateManager.installApk(state.apkFile) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.stageBlue,
                                    contentColor = palette.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("install_update_button")
                            ) {
                                Icon(Icons.Outlined.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (state.needsInstallPermission) "منح الإذن والتثبيت" else "تثبيت الآن",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                is UpdateUiState.Error -> {
                    val manualDownloadUrl = state.retryInfo?.apkUrl
                        ?.takeIf { it.startsWith("https://") }
                        ?: UpdateManager.LATEST_APK_URL
                    val openManualDownload: () -> Unit = {
                        viewModel.prepareForManualUpdate()
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(manualDownloadUrl)).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                            )
                        }
                    }

                    Surface(
                        color = palette.errorSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.errorBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(16.dp)
                        )
                    }

                    if (!state.isSignatureMismatch) {
                        state.retryInfo?.let { retryInfo ->
                            Button(
                                onClick = { viewModel.downloadUpdate(retryInfo) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.stageBlue,
                                    contentColor = palette.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("retry_download_update_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("إعادة تحميل التحديث", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.checkForUpdates() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("recheck_update_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("إعادة الفحص")
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = openManualDownload,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isSignatureMismatch) palette.stageBlue else palette.surface2,
                                contentColor = if (state.isSignatureMismatch) palette.onPrimary else palette.textPrimary
                            ),
                            border = if (state.isSignatureMismatch) null else BorderStroke(1.dp, palette.outlinePrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("manual_update_button")
                        ) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("تحديث يدوي", fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "يجب إلغاء تثبيت النسخة القديمة وتحميل الجديدة — مفاتيحك محفوظة في حساب Google وستُسترجع تلقائياً بعد تسجيل الدخول",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textSecondary
                            ),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                is UpdateUiState.UpToDate, UpdateUiState.Idle -> {
                    Surface(
                        color = palette.surface1,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.outlineSecondary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "لديك أحدث نسخة من MIDO AI حالياً.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.checkForUpdates() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("التحقق مرة أخرى")
                    }
                }
            }
        }
    }
}
