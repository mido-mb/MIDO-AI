package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.update.UpdateUiState
import com.example.ui.ChatViewModel
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.LocalMidoPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit
) {
    val palette = LocalMidoPalette.current
    val context = LocalContext.current
    val state by viewModel.updateState.collectAsStateWithLifecycle()
    var openError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = palette.surface0,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "تحديث التطبيق",
                        style = MaterialTheme.typography.titleLarge.copy(color = palette.textPrimary)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "رجوع",
                            tint = palette.textPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surface0,
                    titleContentColor = palette.textPrimary
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                color = palette.surface1,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "الإصدار الحالي: ${viewModel.updateManager.getCurrentVersionName()}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary
                    )
                    when (val current = state) {
                        UpdateUiState.Idle -> UpdateMessage(
                            title = "تحقق من وجود إصدار أحدث",
                            detail = "سيتم جلب معلومات الإصدار من version.json.",
                            icon = Icons.Outlined.SystemUpdate
                        )
                        UpdateUiState.Checking -> {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(32.dp)
                                    .align(Alignment.CenterHorizontally),
                                color = BrandBlue
                            )
                            UpdateMessage(
                                title = "جارٍ التحقق من التحديثات…",
                                detail = "يتم الاتصال بخادم التحديثات.",
                                icon = Icons.Outlined.SystemUpdate
                            )
                        }
                        UpdateUiState.UpToDate -> UpdateMessage(
                            title = "التطبيق محدّث",
                            detail = "أنت تستخدم أحدث إصدار متاح.",
                            icon = Icons.Outlined.CheckCircle
                        )
                        is UpdateUiState.UpdateAvailable -> {
                            UpdateMessage(
                                title = "يتوفر تحديث ${current.info.versionName}",
                                detail = current.info.changelog,
                                icon = Icons.Outlined.SystemUpdate
                            )
                            if (current.info.mandatory) {
                                Text(
                                    text = "هذا التحديث مطلوب.",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = { viewModel.downloadUpdate(current.info) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("download_update_button")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null)
                                Text("تحميل وتثبيت")
                            }
                            OutlinedButton(
                                onClick = {
                                    openError = null
                                    try {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(current.info.apkUrl))
                                        )
                                    } catch (_: ActivityNotFoundException) {
                                        openError = "لا يوجد تطبيق متاح لفتح رابط التنزيل."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                                Text("فتح رابط التنزيل")
                            }
                        }
                        is UpdateUiState.Error -> UpdateMessage(
                            title = "تعذّر التحقق أو الاتصال",
                            detail = current.message,
                            icon = Icons.Outlined.SystemUpdate
                        )
                        is UpdateUiState.Downloading -> {
                            CircularProgressIndicator(
                                progress = { current.progressPercent / 100f },
                                modifier = Modifier
                                    .size(32.dp)
                                    .align(Alignment.CenterHorizontally),
                                color = BrandBlue
                            )
                            UpdateMessage(
                                title = "جارٍ تحميل التحديث (${current.progressPercent}%)",
                                detail = "يتم تنزيل ملف التثبيت.",
                                icon = Icons.Outlined.Download
                            )
                        }
                        is UpdateUiState.DownloadReady -> {
                            UpdateMessage(
                                title = "اكتمل تنزيل التحديث",
                                detail = "إذا لم يفتح المثبّت تلقائياً، يمكنك فتحه مجدداً.",
                                icon = Icons.Outlined.CheckCircle
                            )
                            OutlinedButton(
                                onClick = {
                                    viewModel.updateManager.installApk(current.apkFile)
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("فتح مثبّت التحديث")
                            }
                        }
                    }
                    openError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            openError = null
                            viewModel.checkForUpdates()
                        },
                        enabled = state !is UpdateUiState.Checking && state !is UpdateUiState.Downloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("check_updates_button")
                    ) {
                        Text("التحقق من وجود تحديثات")
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateMessage(
    title: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val palette = LocalMidoPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.foundation.layout.Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = BrandBlue)
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary
            )
        }
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )
    }
}
