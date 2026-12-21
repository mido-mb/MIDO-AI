package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Token
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.auth.signOutWithCleanup
import com.example.data.model.AiEngine
import com.example.data.model.AppAccentColor
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeMode
import com.example.data.model.LanguageDialect
import com.example.data.update.UpdateManager
import com.example.data.update.UpdateUiState
import com.example.ui.AccountSyncState
import com.example.ui.ChatViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMidoPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsCategory(val labelAr: String, val tag: String) {
    ALL("الكل", "all"),
    APPEARANCE("المظهر", "appearance"),
    KEYS("المفاتيح", "keys"),
    BEHAVIOR("السلوك", "behavior"),
    DATA("البيانات", "data"),
    SYSTEM("النظام", "system")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onOpenUpdates: () -> Unit = {},
    onOpenMemory: () -> Unit = {}
) {
    val palette = LocalMidoPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val stageSizeRatio by viewModel.stageSizeRatio.collectAsStateWithLifecycle()
    val dailyTokens by viewModel.dailyTokens.collectAsStateWithLifecycle()
    val dailyRequests by viewModel.securePreferences.dailyRequests.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val characterAnimationEnabled by viewModel.characterAnimationEnabled.collectAsStateWithLifecycle()
    val useNewCharacterVideos by viewModel.useNewCharacterVideos.collectAsStateWithLifecycle()
    val reduceMotionSetting by viewModel.reduceMotionSetting.collectAsStateWithLifecycle()
    val discussionRounds by viewModel.securePreferences.discussionRounds.collectAsStateWithLifecycle()
    val temperature by viewModel.temperature.collectAsStateWithLifecycle()
    val languageDialect by viewModel.languageDialect.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()

    val themeMode by viewModel.securePreferences.themeMode.collectAsStateWithLifecycle()
    val accentColor by viewModel.securePreferences.accentColor.collectAsStateWithLifecycle()
    val fontScale by viewModel.securePreferences.fontScale.collectAsStateWithLifecycle()
    val accountSyncState by viewModel.accountSyncState.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf(SettingsCategory.ALL) }
    var showClearConversationsDialog by remember { mutableStateOf(false) }
    var showClearKeysDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var dataStatus by remember { mutableStateOf<String?>(null) }
    var keyFileExportCode by remember { mutableStateOf("") }
    var keyFileImportCode by remember { mutableStateOf("") }
    var keyFileStatus by remember { mutableStateOf<String?>(null) }
    var pendingKeyFileText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.securePreferences.refreshDailyTokens()
    }

    val formattedTokens = remember(dailyTokens) {
        NumberFormat.getIntegerInstance(Locale.US).format(dailyTokens)
    }

    val saveExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isExporting = true
        dataStatus = null
        scope.launch {
            val written = runCatching {
                val text = viewModel.repository.exportConversationsAsText()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("تعذّر فتح الملف للكتابة")
                }
            }.isSuccess
            isExporting = false
            dataStatus = if (written) {
                "حُفظ ملف المحادثات والذاكرة في المكان الذي اخترته."
            } else {
                "ما قدرناش نحفظ الملف. جرّب مكاناً آخر أو استعمل المشاركة."
            }
        }
    }

    // The key file stays on the phone: export writes ciphertext where the
    // owner chooses, import only reads a file the person picks.
    val exportKeyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = viewModel.buildEncryptedKeyFile(keyFileExportCode)
            val written = text != null && runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("no stream")
                }
            }.isSuccess
            keyFileStatus = if (written) {
                "تحفّظ الملف المشفر. ابعثو في الخاص لشخص واحد برك، والكود ابعثو وحدو."
            } else {
                "ما قدرناش نصنعو الملف. تأكد بلي عندك مفاتيح مدخلة والكود فيه 6 خانات على الأقل."
            }
        }
    }

    val importKeyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            pendingKeyFileText = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().take(64_000).toByteArray().toString(Charsets.UTF_8)
                    }
                }
            }.getOrNull()
            keyFileStatus = if (pendingKeyFileText != null) {
                "الملف واجد. اكتب الكود تاعو واضغط استيراد."
            } else {
                "ما قدرناش نقراو الملف هذا."
            }
        }
    }

    fun shareChats() {
        isExporting = true
        dataStatus = null
        scope.launch {
            val file = runCatching {
                val text = viewModel.repository.exportConversationsAsText()
                withContext(Dispatchers.IO) {
                    val directory = File(context.cacheDir, "exports").apply { mkdirs() }
                    File(directory, exportFileName()).apply {
                        writeText(text, Charsets.UTF_8)
                    }
                }
            }.getOrNull()
            isExporting = false
            if (file == null) {
                dataStatus = "ما قدرناش نجهّز ملف التصدير."
                return@launch
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "محادثات MIDO AI")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(intent, "مشاركة محادثات MIDO AI"))
            }.onFailure {
                dataStatus = "ما كاش تطبيق يقبل المشاركة على هاتفك. استعمل «حفظ في ملف»."
            }
        }
    }

    val showAppearance = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.APPEARANCE
    val showKeys = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.KEYS
    var showAiFeatures by remember { mutableStateOf(false) }
    val showBehavior = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.BEHAVIOR
    val showData = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.DATA
    val showSystem = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.SYSTEM

    Scaffold(
        containerColor = palette.surface0,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "الإعدادات",
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = palette.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.textPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surface0,
                    titleContentColor = palette.textPrimary,
                    navigationIconContentColor = palette.textPrimary
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Category filter tabs — keeps every section cleanly organized on its own
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsCategory.entries.forEach { category ->
                    val isSelected = selectedCategory == category
                    Surface(
                        color = if (isSelected) palette.stageBlue else palette.surface1,
                        contentColor = if (isSelected) palette.onPrimary else palette.textSecondary,
                        shape = RoundedCornerShape(50.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) palette.stageBlue else palette.outlineSecondary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50.dp))
                            .clickable { selectedCategory = category }
                            .testTag("settings_category_${category.tag}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = category.labelAr,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ================================================= حساب Google ومزامنة المفاتيح
                if (viewModel.currentUserId != null && (selectedCategory == SettingsCategory.ALL || showKeys || showSystem)) {
                    SettingsGroupHeader("حساب Google ومزامنة المفاتيح")

                    SettingsSectionCard(
                        title = viewModel.userDisplayName?.takeIf { it.isNotBlank() } ?: "حساب Google مرتبط",
                        icon = Icons.Outlined.AccountCircle
                    ) {
                        if (!viewModel.userEmail.isNullOrBlank()) {
                            Text(
                                text = viewModel.userEmail,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Medium,
                                    textDirection = TextDirection.Ltr
                                )
                            )
                        }

                        val syncText = when (val s = accountSyncState) {
                            AccountSyncState.Idle -> "مفاتيحك محفوظة بأمان في حسابك وتُسترجع تلقائياً بعد أي تحديث."
                            AccountSyncState.Syncing -> "جارٍ مزامنة المفاتيح مع حسابك..."
                            AccountSyncState.Saved -> "تم حفظ مفاتيحك ومزامنتها مع حسابك ✅"
                            is AccountSyncState.Restored -> if (s.afterUpdate) {
                                "تم تحديث التطبيق واسترجاع ${s.count} من مفاتيحك تلقائياً ✅"
                            } else {
                                "تم استرجاع ${s.count} من مفاتيحك المحفوظة ✅"
                            }
                            is AccountSyncState.Error -> s.message
                        }

                        Text(
                            text = syncText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (accountSyncState is AccountSyncState.Error) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    palette.textSecondary
                                }
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.manualRestoreKeysFromCloud() },
                                enabled = accountSyncState !is AccountSyncState.Syncing,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sync_restore_keys_button")
                            ) {
                                Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("مزامنة الآن")
                            }

                            OutlinedButton(
                                onClick = {
                                    signOutWithCleanup(
                                        context = context,
                                        scope = scope,
                                        beforeSignOut = { viewModel.clearLocalSessionOnSignOut() }
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تسجيل الخروج")
                            }
                        }
                    }
                }

                // ================================================= المظهر والتخصيص
                if (showAppearance) {
                    SettingsGroupHeader("المظهر والتخصيص")

                    SettingsSectionCard(
                        title = "سمة التطبيق",
                        icon = Icons.Outlined.DarkMode
                    ) {
                        Text(
                            text = "اختر المظهر المناسب لك. يتم تطبيقه فوراً في كل شاشات التطبيق وحفظه تلقائياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        AppThemeMode.entries.forEach { mode ->
                            SettingsSelectableRow(
                                title = mode.labelAr,
                                description = mode.subtitleAr,
                                isSelected = themeMode == mode,
                                onClick = { viewModel.securePreferences.setThemeMode(mode) },
                                testTag = "theme_mode_${mode.name.lowercase()}"
                            )
                        }
                    }

                    SettingsSectionCard(
                        title = "لون التمييز الأساسي",
                        icon = Icons.Outlined.ColorLens
                    ) {
                        Text(
                            text = "يغيّر لون الأزرار، شريط الاختيار، رسائلك، والعناصر النشطة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AppAccentColor.entries.forEach { option ->
                                val isSelected = accentColor == option
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { viewModel.securePreferences.setAccentColor(option) }
                                        .padding(vertical = 6.dp)
                                        .testTag("accent_color_${option.name.lowercase()}"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(option.color)
                                            .border(
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) palette.textPrimary else palette.outlineSecondary,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = option.labelAr,
                                                tint = option.onAccentColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = option.labelAr,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) palette.textPrimary else palette.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    SettingsSectionCard(
                        title = "حجم الخط",
                        icon = Icons.Outlined.TextFields
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppFontScale.entries.forEach { scale ->
                                val isSelected = fontScale == scale
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) palette.stageBlue else palette.surface2,
                                    contentColor = if (isSelected) palette.onPrimary else palette.textPrimary,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) palette.stageBlue else palette.outlineSecondary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.securePreferences.setFontScale(scale) }
                                        .testTag("font_scale_${scale.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = scale.labelAr,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsSectionCard(
                        title = "حجم منصة الشخصية",
                        icon = Icons.Outlined.AspectRatio
                    ) {
                        Text(
                            text = "حدد ارتفاع منصة الشخصية في الشاشة. تظل بالحجم المحدد أثناء المحادثة ولا تختفي.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        val sizes = listOf(
                            0.30f to "30%",
                            0.40f to "40%",
                            0.50f to "50%",
                            0.60f to "60%"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sizes.forEach { (ratio, label) ->
                                val isSelected = kotlin.math.abs(stageSizeRatio - ratio) < 0.04f
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) palette.stageBlue else palette.surface2,
                                    contentColor = if (isSelected) palette.onPrimary else palette.textPrimary,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) palette.stageBlue else palette.outlineSecondary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.setStageSizeRatio(ratio) }
                                        .testTag("stage_size_btn_${(ratio * 100).toInt()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsSectionCard(
                        title = "حركة الشخصية",
                        icon = Icons.Outlined.Movie
                    ) {
                        SettingsSwitchRow(
                            title = "مقاطع الشخصية",
                            description = "تبدّل الشخصية مقاطعها حسب الحالة (استماع، تفكير، شرح، ضحك). إذا أطفأتها تبقى الصورة الثابتة.",
                            checked = characterAnimationEnabled,
                            onCheckedChange = { viewModel.securePreferences.setCharacterAnimationEnabled(it) },
                            testTag = "character_clips_switch"
                        )
                        SettingsSwitchRow(
                            title = "الفيديوهات الجديدة (تحت التعديل)",
                            description = "تحت التعديل — تشغيلها يعرض فيديوهات الشخصية الجديدة، وإطفاؤها يرجّع الفيديوهات الأصلية كما كانت.",
                            checked = useNewCharacterVideos,
                            onCheckedChange = { viewModel.securePreferences.setUseNewCharacterVideos(it) },
                            testTag = "new_character_videos_switch"
                        )

                        SettingsSwitchRow(
                            title = "تقليل الحركة",
                            description = "إيقاف مقاطع الفيديو والانتقالات المتحركة لإبقاء صورة ثابتة خفيفة.",
                            checked = reduceMotionSetting,
                            onCheckedChange = { viewModel.securePreferences.setReduceMotionSetting(it) },
                            testTag = "reduce_motion_switch"
                        )
                    }
                }

                // ================================================= الميزات
        if (showAiFeatures) {
            AiFeaturesDialog(onDismiss = { showAiFeatures = false })
        }
        SettingsGroupHeader("الميزات")
        SettingsSectionCard(
            title = "الميزات",
            icon = Icons.Outlined.Star
        ) {
            Text(
                text = "100 ميزة ذكاء اصطناعي جديدة، لكل ميزة مفتاح تشغيل خاص بها. فعّل ما تريد وسيُطبَّق في المحادثة.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.stageBlue,
                contentColor = palette.onPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showAiFeatures = true }
                    .testTag("ai_features_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "✨ الميزات",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        // ================================================= المحركات والمفاتيح
                if (showKeys) {
                    SettingsGroupHeader("المحركات والمفاتيح")

                    Text(
                        text = "كل محرك من الأربعة يملك مفتاحه المجاني المستقل ورابط الحصول عليه مباشرة. تُحفظ المفاتيح مشفّرة داخل Android Keystore على هاتفك فقط.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    AiEngine.individualEngines.forEach { engine ->
                        EngineConfigCard(
                            engine = engine,
                            viewModel = viewModel,
                            onOpenUrl = { url ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            }
                        )
                    }

                    SettingsSectionCard(
                        title = "طلبات اليوم حسب المحرك",
                        icon = Icons.Outlined.Token
                    ) {
                        AiEngine.individualEngines.forEach { engine ->
                            val count = dailyRequests[engine] ?: 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surface2)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = engine.stageColor,
                                        border = BorderStroke(1.dp, palette.outlinePrimary),
                                        modifier = Modifier.size(12.dp)
                                    ) {}
                                    Text(
                                        text = engine.displayName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = palette.textPrimary
                                    )
                                }
                                Text(
                                    text = "\u2066$count\u2069",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.stageBlue,
                                    modifier = Modifier.testTag("daily_requests_${engine.id}")
                                )
                            }
                        }

                        Text(
                            text = "تحسب العدّادات كل طلب فعلي أرسله التطبيق اليوم (بما فيه اختبار الاتصال) وتُصفّر تلقائياً في اليوم التالي.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        Text(
                            text = "إجمالي التوكنز اليوم (تقديري): \u2066$formattedTokens\u2069",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            modifier = Modifier.testTag("daily_token_counter_text")
                        )
                    }
                }

                // ================================================= السلوك والمحادثة
                if (showBehavior) {
                    SettingsGroupHeader("السلوك والمحادثة")

                    SettingsSectionCard(
                        title = "جولات النقاش الجماعي",
                        icon = Icons.Outlined.Groups
                    ) {
                        Text(
                            text = "في الجولة الأولى يجاوب كل محرك باستقلالية، ثم في جولات النقاش يردّ كل محرك على زملائه بالاسم.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        val roundOptions = listOf(
                            0 to ("الأجوبة فقط" to "كل محرك يجاوب مرة واحدة بلا نقاش بيناتهم. الأوفر في الحصة."),
                            1 to ("أجوبة + جولة نقاش (الافتراضي)" to "أجوبة مستقلة ثم جولة تعقيب واحدة بين المحركات."),
                            2 to ("أجوبة + جولتين نقاش" to "نقاش أعمق ويستهلك طلبات أكثر من الحصة المجانية.")
                        )
                        roundOptions.forEach { (rounds, labels) ->
                            SettingsSelectableRow(
                                title = labels.first,
                                description = labels.second,
                                isSelected = discussionRounds == rounds,
                                onClick = { viewModel.securePreferences.setDiscussionRounds(rounds) },
                                testTag = "discussion_rounds_$rounds"
                            )
                        }

                        val callsPerMessage = AiEngine.individualEngines.size * (discussionRounds + 1)
                        Text(
                            text = "كل رسالة جماعية تكلّف حتى \u2066$callsPerMessage\u2069 طلبات إذا شاركت المحركات الأربعة كلها.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.stageBlue,
                            modifier = Modifier.testTag("discussion_rounds_cost_text")
                        )
                    }

                    SettingsSectionCard(
                        title = "الذاكرة",
                        icon = Icons.Outlined.QuestionAnswer
                    ) {
                        Surface(
                            color = palette.surface2,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, palette.outlineSecondary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenMemory() }
                                .testTag("settings_open_memory_row")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "ما يتذكّره التطبيق عنك",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = if (memories.isEmpty()) {
                                            "لا توجد ملاحظات محفوظة بعد. اكتب «افتكر إن…» داخل أي محادثة لحفظها."
                                        } else {
                                            "\u2066${memories.size}\u2069 ملاحظة محفوظة وتُرسل مع كل طلب."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = palette.stageBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    SettingsSectionCard(
                        title = "أسلوب الردود",
                        icon = Icons.Outlined.Language
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "حرارة الردود",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary
                            )
                            Text(
                                text = "\u2066${String.format(Locale.US, "%.1f", temperature)}\u2069",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.stageBlue,
                                modifier = Modifier.testTag("temperature_value_text")
                            )
                        }

                        Text(
                            text = "القيم الصغيرة تعطي إجابات أدقّ، والكبيرة تعطي تنوّعاً وإبداعاً أكبر. الافتراضي 0.7.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        Slider(
                            value = temperature.coerceIn(0f, 1f),
                            onValueChange = { viewModel.securePreferences.setTemperature(it) },
                            valueRange = 0f..1f,
                            steps = 9,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.stageBlue,
                                activeTrackColor = palette.stageBlue,
                                inactiveTrackColor = palette.surface3
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("temperature_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "دقيق",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                            Text(
                                text = "مبدع",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }

                        Text(
                            text = "لهجة الردود",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )

                        LanguageDialect.entries.forEach { dialect ->
                            SettingsSelectableRow(
                                title = dialect.labelAr,
                                description = dialect.promptInstruction,
                                isSelected = languageDialect == dialect,
                                onClick = { viewModel.securePreferences.setLanguageDialect(dialect) },
                                testTag = "dialect_${dialect.name.lowercase()}"
                            )
                        }
                    }
                }

                // ================================================= البيانات والخصوصية
                if (showData) {
                    SettingsGroupHeader("البيانات والخصوصية")

                    SettingsSectionCard(
                        title = "تصدير المحادثات",
                        icon = Icons.Outlined.Download
                    ) {
                        Text(
                            text = "ملف نصي واحد يشمل جميع محادثاتك والذاكرة المحفوظة دون أي مفاتيح API.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { shareChats() },
                                enabled = !isExporting,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.stageBlue,
                                    contentColor = palette.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("export_share_button")
                            ) {
                                if (isExporting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = palette.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("مشاركة")
                                }
                            }

                            OutlinedButton(
                                onClick = { saveExportLauncher.launch(exportFileName()) },
                                enabled = !isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("export_save_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("حفظ في ملف")
                            }
                        }
                    }

                    SettingsSectionCard(
                        title = "مسح البيانات",
                        icon = Icons.Outlined.DeleteForever
                    ) {
                        Text(
                            text = "يمكنك مسح المحادثات وحدها أو مفاتيح API وحدها دون التأثير على القسم الآخر.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )

                        OutlinedButton(
                            onClick = { showClearConversationsDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("clear_conversations_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مسح كل المحادثات")
                        }

                        OutlinedButton(
                            onClick = { showClearKeysDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("clear_keys_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مسح مفاتيح API")
                        }

                        if (dataStatus != null) {
                            Text(
                                text = dataStatus.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.stageBlue,
                                modifier = Modifier.testTag("settings_data_status_text")
                            )
                        }
                    }
                }

                // ================================================= النظام والتحديثات
                if (showSystem) {
                    SettingsGroupHeader("النظام والتحديثات")

                    SettingsSectionCard(
                        title = "تحديثات التطبيق",
                        icon = Icons.Outlined.SystemUpdate
                    ) {
                        val currentVersionName = remember { viewModel.updateManager.getCurrentVersionName() }
                        val currentVersionCode = remember { viewModel.updateManager.getCurrentVersionCode() }

                        Text(
                            text = "الإصدار الحالي: \u2066v$currentVersionName ($currentVersionCode)\u2069",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            modifier = Modifier.testTag("settings_current_version_text")
                        )

                        OutlinedTextField(
                            value = UpdateManager.UPDATE_JSON_URL,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("رابط التحديثات المدموج في التطبيق") },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                textDirection = TextDirection.Ltr
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.outlineSecondary,
                                unfocusedBorderColor = palette.outlineSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_url_field")
                        )

                        val statusMessage = when (val state = updateState) {
                            is UpdateUiState.Checking -> "جاري التحقق من توفر تحديث جديد..."
                            is UpdateUiState.UpToDate -> "أنت تستخدم أحدث إصدار حالياً."
                            is UpdateUiState.UpdateAvailable -> "يتوفر تحديث جديد: \u2066v${state.info.versionName} (${state.info.versionCode})\u2069"
                            is UpdateUiState.Downloading -> if (state.progressPercent >= 0) {
                                "جاري تحميل التحديث (${state.progressPercent}%)..."
                            } else {
                                "جاري تحميل التحديث..."
                            }
                            is UpdateUiState.DownloadReady -> "التحديث جاهز للتثبيت."
                            is UpdateUiState.Error -> state.message
                            UpdateUiState.Idle -> null
                        }

                        if (!statusMessage.isNullOrBlank()) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = when (updateState) {
                                    is UpdateUiState.UpdateAvailable, is UpdateUiState.DownloadReady -> palette.stageBlue
                                    is UpdateUiState.Error -> MaterialTheme.colorScheme.error
                                    else -> palette.textSecondary
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.checkForUpdates() },
                                enabled = updateState !is UpdateUiState.Checking && updateState !is UpdateUiState.Downloading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.stageBlue,
                                    contentColor = palette.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_check_updates_button")
                            ) {
                                Text("التحقق من التحديثات")
                            }

                            if (updateState is UpdateUiState.UpdateAvailable ||
                                updateState is UpdateUiState.Downloading ||
                                updateState is UpdateUiState.DownloadReady ||
                                (updateState as? UpdateUiState.Error)?.retryInfo != null
                            ) {
                                OutlinedButton(
                                    onClick = onOpenUpdates,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_open_update_screen_button")
                                ) {
                                    Text("عرض التحديث")
                                }
                            }
                        }
                    }

                    // Server mode. A code is checked by Mido's server, which
                    // calls the providers with keys that never reach a phone.
                    // Own keys still win per engine, so this only fills the
                    // engines a person hasn't set up themselves.
                    val serverSession by viewModel.serverSession.collectAsStateWithLifecycle()
                    var serverCode by remember { mutableStateOf("") }
                    var serverMessage by remember { mutableStateOf<String?>(null) }
                    var serverBusy by remember { mutableStateOf(false) }
                    SettingsSectionCard(
                        title = "كود التفعيل",
                        icon = Icons.Outlined.CloudSync
                    ) {
                        val active = viewModel.activeServerSession()
                        if (active != null) {
                            Text(
                                text = "وضع السيرفر خدام في حسابك 🌹 التطبيق يكلم سيرفر ميدو، وما تحتاج حتى مفتاح. الحدود هي حدود المحركات المجانية والسيرفر المجاني برك، وإذا دخلت مفاتيحك أنت في محرك، مفاتيحك هي اللي تخدم في هذاك المحرك.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("server_mode_active")
                            )
                            var showDeactivateDialog by remember { mutableStateOf(false) }
                            OutlinedButton(
                                enabled = !serverBusy,
                                onClick = { showDeactivateDialog = true },
                                modifier = Modifier.testTag("server_mode_deactivate")
                            ) { Text(if (serverBusy) "راني نلغي التفعيل…" else "إلغاء التفعيل") }
                            if (showDeactivateDialog) {
                                AlertDialog(
                                    onDismissRequest = { showDeactivateDialog = false },
                                    title = { Text("إلغاء التفعيل؟") },
                                    text = {
                                        Text("راح ينحى ربط الكود بحسابك من السيرفر، ويتمسح التفعيل من تلفونك، ويرجع التطبيق يطلب كود ولا مفاتيحك أنت. الكود ما يتحرقش ويقدر يتعاود استعمالو من جديد.")
                                    },
                                    confirmButton = {
                                        Button(
                                            onClick = {
                                                showDeactivateDialog = false
                                                serverBusy = true
                                                serverMessage = null
                                                scope.launch {
                                                    val result = viewModel.deactivateServerCode()
                                                    serverBusy = false
                                                    serverMessage = result.fold(
                                                        onSuccess = { "تلغى التفعيل 🌹 الكود تحرر ويقدر يتعاود استعمالو." },
                                                        onFailure = { it.message ?: "ما قدرناش نلغيو التفعيل ذرك." }
                                                    )
                                                }
                                            },
                                            modifier = Modifier.testTag("server_mode_deactivate_confirm")
                                        ) { Text("إلغاء التفعيل") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showDeactivateDialog = false }) {
                                            Text("رجوع")
                                        }
                                    }
                                )
                            }
                        } else {
                            Text(
                                text = "إذا عطاك ميدو كود، اكتبو هنا والتطبيق يولي يخدم وحدو بلا ما تدخل حتى مفتاح وبلا ملف. المفاتيح تبقى في السيرفر وما توصلش لتلفونك، والكود مربوط بحسابك وعندو حدّ يومي، ويقدر يتحبس في أي وقت. إذا عندك مفاتيحك، خليهم كيما هوما، ما تحتاجش هذا.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                            OutlinedTextField(
                                value = serverCode,
                                onValueChange = { serverCode = it.take(64) },
                                label = { Text("كود التفعيل") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("server_code_field")
                            )
                            Button(
                                enabled = !serverBusy && serverCode.isNotBlank(),
                                onClick = {
                                    serverBusy = true
                                    serverMessage = null
                                    scope.launch {
                                        val result = viewModel.redeemServerCode(serverCode)
                                        serverBusy = false
                                        serverMessage = result.fold(
                                            onSuccess = { "تم التفعيل 🌹 التطبيق خدام ذرك بلا مفاتيح." },
                                            onFailure = { it.message ?: "الكود هذا ما خدمش." }
                                        )
                                        if (result.isSuccess) serverCode = ""
                                    }
                                },
                                modifier = Modifier.testTag("server_code_button")
                            ) { Text(if (serverBusy) "راني نتحقق…" else "تفعيل الكود") }
                        }
                        serverMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = palette.stageBlue
                                ),
                                modifier = Modifier.testTag("server_code_message")
                            )
                        }
                        if (serverSession == null) {
                            Text(
                                text = "الوضع الحالي: مفاتيحك أنت، مشفرة في حسابك.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    // Personal greeting codes. These show a message and nothing
                    // else: no keys, no quota, no other account, no fake tier.
                    var greetingCode by remember { mutableStateOf("") }
                    var greetingMessage by remember { mutableStateOf<String?>(null) }
                    SettingsSectionCard(
                        title = "كود خاص",
                        icon = Icons.Outlined.Key
                    ) {
                        OutlinedTextField(
                            value = greetingCode,
                            onValueChange = { greetingCode = it.filter { c -> c.isDigit() }.take(16) },
                            label = { Text("اكتب الكود هنا") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("greeting_code_field")
                        )
                        Button(
                            onClick = {
                                greetingMessage = when (greetingCode.trim()) {
                                    "0561666045" -> "أهلا بيك يا هبة 🌹 لقد فعّلتي خيار العمل الفائق."
                                    "05616660450" -> "تم التفعيل 🌹"
                                    else -> "الكود هذا ما عرفتوش."
                                }
                            },
                            modifier = Modifier.testTag("greeting_code_button")
                        ) { Text("تفعيل") }
                        greetingMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = palette.stageBlue
                                ),
                                modifier = Modifier.testTag("greeting_code_message")
                            )
                        }
                        Text(
                            text = "الكود رسالة شخصية برك، ما يفتح حتى مفتاح ولا رصيد. مفاتيحك تبقى تاعك ومشفرة في حسابك، وإعداداتك تتحفظ مع الحساب وترجع بعد أي إعادة تثبيت.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }

                    SettingsSectionCard(
                        title = "ملف المفاتيح المشفر",
                        icon = Icons.Outlined.Key
                    ) {
                        Text(
                            text = "التطبيق ما فيه حتى مفتاح. تقدر تصدّر مفاتيحك أنت في ملف واحد مشفر بكود تختارو ذرك، واللي يستورد الملف يكتب الكود فالمفاتيح يدخلو لحسابو هو ويتعاودو يتشفرو بكلمة السر تاعو. الملف ما يطلع لحتى بلاصة من التطبيق.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        OutlinedTextField(
                            value = keyFileExportCode,
                            onValueChange = { keyFileExportCode = it.take(64) },
                            label = { Text("كود التصدير (تختارو أنت)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("key_file_export_code")
                        )
                        Text(
                            text = "كود أرقام قصير ضعيف إذا تسرّب الملف، خاطر يتجرّب بسرعة. اختار كود أطول وما يكونش رقم تلفون معروف.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Button(
                            onClick = { exportKeyFileLauncher.launch("mido-ai-keys.json") },
                            enabled = keyFileExportCode.length >= 6,
                            modifier = Modifier.testTag("key_file_export_button")
                        ) { Text("تصدير الملف المشفر") }
                        OutlinedButton(
                            onClick = { importKeyFileLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("key_file_pick_button")
                        ) { Text("اختيار ملف مفاتيح") }
                        if (pendingKeyFileText != null) {
                            OutlinedTextField(
                                value = keyFileImportCode,
                                onValueChange = { keyFileImportCode = it.take(64) },
                                label = { Text("كود الملف") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("key_file_import_code")
                            )
                            Button(
                                onClick = {
                                    val count = pendingKeyFileText?.let {
                                        viewModel.importEncryptedKeyFile(it, keyFileImportCode)
                                    }
                                    keyFileStatus = if (count != null) {
                                        pendingKeyFileText = null
                                        keyFileImportCode = ""
                                        "دخلو $count مفاتيح لحسابك 🌹"
                                    } else {
                                        "الكود غالط ولا الملف مخسّر. ما تبدّل حتى مفتاح."
                                    }
                                },
                                enabled = keyFileImportCode.isNotEmpty(),
                                modifier = Modifier.testTag("key_file_import_button")
                            ) { Text("استيراد") }
                        }
                        keyFileStatus?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.stageBlue,
                                modifier = Modifier.testTag("key_file_status")
                            )
                        }
                        Text(
                            text = "كون صريح مع روحك: اللي عندو الملف والكود مع بعض عندو المفاتيح. ابعث الملف في الخاص لشخص واحد برك، وما تحطّوش في المستودع ولا في منشور عام.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "تمت صناعة هذا التطبيق من طرف محمد مباركي (ميدو)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium,
                                color = palette.stageBlue,
                                fontSize = 12.sp
                            ),
                            modifier = Modifier.testTag("author_credit_text")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showClearConversationsDialog) {
        AlertDialog(
            onDismissRequest = { showClearConversationsDialog = false },
            title = {
                Text(
                    text = "مسح كل المحادثات؟",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "تتمسح كل محادثة مع مرفقاتها بلا تراجع. مفاتيحك وذاكرتك وإعداداتك تبقى كما هي.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConversationsDialog = false
                        viewModel.startNewChat()
                        scope.launch {
                            viewModel.repository.clearConversationsOnly()
                            dataStatus = "تمسحات كل المحادثات ومرفقاتها."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_conversations_confirm_button")
                ) {
                    Text("مسح المحادثات")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConversationsDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showClearKeysDialog) {
        AlertDialog(
            onDismissRequest = { showClearKeysDialog = false },
            title = {
                Text(
                    text = "مسح مفاتيح API؟",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "يتمسحوا مفاتيح Gemini وGroq وOpenRouter وCohere من التخزين المشفّر. محادثاتك وذاكرتك وإعداداتك تبقى كما هي.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearKeysDialog = false
                        viewModel.clearAllApiKeysAndSync()
                        dataStatus = "تمسحات المفاتيح من الجهاز ومن حسابك السحابي."
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_keys_confirm_button")
                ) {
                    Text("مسح المفاتيح")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearKeysDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun EngineConfigCard(
    engine: AiEngine,
    viewModel: ChatViewModel,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalMidoPalette.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val hasGeminiKey by viewModel.securePreferences.hasGeminiKey.collectAsStateWithLifecycle()
    val hasGroqKey by viewModel.securePreferences.hasGroqKey.collectAsStateWithLifecycle()
    val hasOpenRouterKey by viewModel.securePreferences.hasOpenRouterKey.collectAsStateWithLifecycle()
    val hasCohereKey by viewModel.securePreferences.hasCohereKey.collectAsStateWithLifecycle()
    val hasKey = when (engine) {
        AiEngine.GEMINI -> hasGeminiKey
        AiEngine.GROQ -> hasGroqKey
        AiEngine.OPENROUTER -> hasOpenRouterKey
        AiEngine.COHERE -> hasCohereKey
        AiEngine.GROUP -> false
    }

    val geminiModel by viewModel.securePreferences.geminiModel.collectAsStateWithLifecycle()
    val groqModel by viewModel.securePreferences.groqModel.collectAsStateWithLifecycle()
    val openRouterModel by viewModel.securePreferences.openRouterModel.collectAsStateWithLifecycle()
    val cohereModel by viewModel.securePreferences.cohereModel.collectAsStateWithLifecycle()
    val currentModel = when (engine) {
        AiEngine.GEMINI -> geminiModel
        AiEngine.GROQ -> groqModel
        AiEngine.OPENROUTER -> openRouterModel
        AiEngine.COHERE -> cohereModel
        AiEngine.GROUP -> AiEngine.GEMINI.defaultModel
    }

    val engineAccent = when (engine) {
        AiEngine.OPENROUTER -> if (palette.isLight) Color(0xFF4F46E5) else Color(0xFF818CF8)
        else -> engine.stageColor
    }

    val maskedKey = remember(hasKey, engine) { viewModel.securePreferences.getMaskedKey(engine) }

    var inputKey by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var inputModel by remember(currentModel) { mutableStateOf(currentModel) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    fun runConnectionTest() {
        isTesting = true
        testStatus = "جاري اختبار الاتصال..."
        scope.launch {
            viewModel.securePreferences.recordEngineRequest(engine)
            val result = viewModel.testConnection(engine, inputKey)
            isTesting = false
            testStatus = result.getOrElse { "فشل الاتصال: ${it.localizedMessage}" }
        }
    }

    SettingsSectionCard(
        title = "محرك ${engine.displayName}",
        icon = Icons.Outlined.Key,
        accentTint = engineAccent
    ) {
        // Direct link to get a free API key — identical for all 4 engines
        Surface(
            color = palette.surface2,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, engineAccent.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onOpenUrl(engine.keyConsoleUrl) }
                .testTag("key_link_${engine.id}")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "احصل على مفتاح مجاني من ${engine.keyConsoleName}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = engineAccent
                        )
                    )
                    Text(
                        text = engine.keyConsoleUrl,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = palette.textSecondary
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.OpenInNew,
                    contentDescription = "فتح رابط المفتاح",
                    tint = engineAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Status indicator
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (hasKey) Icons.Outlined.CheckCircle else Icons.Outlined.Key,
                contentDescription = null,
                tint = if (hasKey) palette.stageBlue else palette.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (hasKey) "المفتاح محفوظ ومشفّر ($maskedKey)" else "لم يتم حفظ مفتاح بعد",
                style = MaterialTheme.typography.bodySmall,
                color = if (hasKey) palette.stageBlue else palette.textSecondary
            )
        }

        OutlinedTextField(
            value = inputKey,
            onValueChange = {
                inputKey = it
                testStatus = null
            },
            label = { Text("مفتاح ${engine.displayName}") },
            placeholder = { Text(if (hasKey && maskedKey != null) maskedKey else "الصق المفتاح هنا...") },
            singleLine = true,
            visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                textDirection = TextDirection.Ltr
            ),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        clipboard.getText()?.text?.let { pasted ->
                            inputKey = pasted.trim()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = "لصق",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { keyVisible = !keyVisible }) {
                        Icon(
                            imageVector = if (keyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "إظهار المفتاح",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = engineAccent,
                unfocusedBorderColor = palette.outlineSecondary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("key_input_${engine.id}")
        )

        OutlinedTextField(
            value = inputModel,
            onValueChange = {
                inputModel = it
                testStatus = null
                if (it.isNotBlank()) {
                    viewModel.securePreferences.setModelForEngine(engine, it.trim())
                }
            },
            label = { Text("معرّف النموذج (${engine.displayName})") },
            singleLine = true,
            isError = inputModel.isBlank(),
            supportingText = if (inputModel.isBlank()) {
                { Text("الخانة فارغة، فما تحفظ والو والمحرك ما زال على آخر معرّف محفوظ.") }
            } else {
                null
            },
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                textDirection = TextDirection.Ltr
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = engineAccent,
                unfocusedBorderColor = palette.outlineSecondary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("model_input_${engine.id}")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "\u2066${engine.defaultModel}\u2069",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp
                ),
                color = palette.textTertiary,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {
                    viewModel.securePreferences.resetModelForEngine(engine)
                    inputModel = engine.defaultModel
                    testStatus = "رجع معرّف النموذج للافتراضي."
                },
                enabled = inputModel.trim() != engine.defaultModel,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reset_model_${engine.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("إرجاع للافتراضي")
            }
        }

        if (testStatus != null) {
            Text(
                text = testStatus.orEmpty(),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = if (testStatus?.startsWith("فشل") == true) {
                        MaterialTheme.colorScheme.error
                    } else {
                        palette.stageBlue
                    }
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val trimmed = inputKey.trim()
                    if (trimmed.isNotEmpty()) {
                        viewModel.saveAndSyncApiKey(engine, trimmed)
                        inputKey = ""
                        testStatus = "تم تشفير المفتاح وحفظه في حسابك بنجاح."
                    }
                },
                enabled = inputKey.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = engineAccent,
                    contentColor = if (engine == AiEngine.GEMINI || engine == AiEngine.COHERE) Color(0xFF071A2E) else Color.White
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("save_key_${engine.id}")
            ) {
                Text("حفظ المفتاح")
            }

            OutlinedButton(
                onClick = { runConnectionTest() },
                enabled = (hasKey || inputKey.isNotBlank()) && !isTesting,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = engineAccent),
                border = BorderStroke(1.dp, engineAccent),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("test_conn_${engine.id}")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = engineAccent
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.NetworkCheck,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("اختبار الاتصال")
                }
            }

            if (hasKey) {
                OutlinedButton(
                    onClick = {
                        viewModel.clearAndSyncApiKey(engine)
                        inputKey = ""
                        testStatus = "تمت إزالة المفتاح من الجهاز وحسابك."
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("إزالة")
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupHeader(title: String) {
    val palette = LocalMidoPalette.current
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.Bold,
            color = palette.stageBlue
        ),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val palette = LocalMidoPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = palette.stageBlue,
                checkedThumbColor = palette.onPrimary,
                uncheckedTrackColor = palette.surface3,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedBorderColor = palette.outlinePrimary
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsSelectableRow(
    title: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalMidoPalette.current
    Surface(
        color = if (isSelected) palette.surface3 else palette.surface2,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isSelected) palette.stageBlue else palette.outlineSecondary),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = palette.textPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = palette.stageBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    accentTint: Color? = null,
    content: @Composable () -> Unit
) {
    val palette = LocalMidoPalette.current
    val resolvedTint = accentTint ?: palette.stageBlue
    Surface(
        color = palette.surface1,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, palette.outlineSecondary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = resolvedTint,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                )
            }
            content()
        }
    }
}

private fun exportFileName(): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    return "mido-ai-chats-$stamp.txt"
}
