package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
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
import androidx.compose.material.icons.outlined.SystemUpdate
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
import com.example.data.model.AiEngine
import com.example.data.model.LanguageDialect
import com.example.data.update.UpdateManager
import com.example.data.update.UpdateUiState
import com.example.ui.ChatViewModel
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMidoPalette
import com.example.ui.theme.NavyText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The big settings list, grouped the way Mido asked for it: engines, character and
 * stage, group chat, chat and memory, data, then the app itself.
 *
 * His standing rule governs every control here: it does something real or it isn't on
 * the screen. That's why there's no dark/light toggle (one navy palette, no light
 * scheme), no computer token or computer switches (no runner exists yet, and collecting
 * a GitHub token for a feature that doesn't run is worse than not showing it), no
 * auto-shrink for the stage (he overruled that), no colour pickers (the engine colours
 * are the character's hoodies and the clips are already coloured) and no silent-update
 * toggle (Android doesn't allow one). Where the app simply can't offer a choice — the
 * dark theme, the voice-input language — the screen says so in a line instead of
 * pretending with a switch.
 */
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
    val reduceMotionSetting by viewModel.reduceMotionSetting.collectAsStateWithLifecycle()
    val discussionRounds by viewModel.securePreferences.discussionRounds.collectAsStateWithLifecycle()
    val temperature by viewModel.temperature.collectAsStateWithLifecycle()
    val languageDialect by viewModel.languageDialect.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()

    var showClearConversationsDialog by remember { mutableStateOf(false) }
    var showClearKeysDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var dataStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // A counter left over from yesterday has to read as zero, not as today's use.
        viewModel.securePreferences.refreshDailyTokens()
    }

    val formattedTokens = remember(dailyTokens) {
        NumberFormat.getIntegerInstance(Locale.US).format(dailyTokens)
    }

    // Save the export wherever Mido picks, through the system file picker. The text is
    // built after he picks, so cancelling the picker costs nothing.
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

    Scaffold(
        containerColor = palette.surface0,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "الإعدادات",
                        style = MaterialTheme.typography.titleLarge.copy(color = palette.textPrimary)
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // ---------------------------------------------------------- المحركات
                SettingsGroupHeader("المحركات والمفاتيح")

                Text(
                    text = "المفاتيح تُحفظ مشفّرة حصرياً داخل Android Keystore على هاتفك، وما تدخل في الكود ولا في التصدير ولا في أي سجلّ. مفتاح واحد يكفي باش تبدأ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                // Four cards, Nemotron included and last. It has no key field because it
                // has no key of its own; hiding it inside OpenRouter's card is what made
                // its roughly 50 requests a day invisible.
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
                    title = "طلبات اليوم، محرك بمحرك",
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
                                // OpenRouter's colour is nearly black, so the outline is
                                // what keeps its dot visible on the navy surface.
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
                                text = if (engine == AiEngine.NVIDIA_NEMOTRON) {
                                    "\u2066$count / ~50\u2069"
                                } else {
                                    "\u2066$count\u2069"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (engine == AiEngine.NVIDIA_NEMOTRON && count >= 40) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    BrandBlue
                                },
                                modifier = Modifier.testTag("daily_requests_${engine.id}")
                            )
                        }
                    }

                    Text(
                        text = "العدّادات تحسب كل طلب أرسله التطبيق فعلاً اليوم، بما فيه اختبار الاتصال والطلبات التي رجعت بخطأ حصة، وترجع للصفر مع بداية اليوم. OpenRouter وNemotron يتقاسمان مفتاحاً واحداً، فحدود OpenRouter المجانية تخصّهما معاً، وحصة Nemotron وحدها حوالي 50 طلباً في اليوم.",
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

                // ------------------------------------------------- الشخصية والمنصة
                SettingsGroupHeader("الشخصية والمنصة")

                SettingsSectionCard(
                    title = "حجم منصة الشخصية",
                    icon = Icons.Outlined.AspectRatio
                ) {
                    Text(
                        text = "حدد ارتفاع منصة الشخصية في الشاشة. تظل بالحجم المحدد أثناء المحادثة ولا تختفي، والكيبورد ما يصغّرهاش.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )

                    val sizes = listOf(
                        0.30f to "30%",
                        0.40f to "40%",
                        0.50f to "50% (الافتراضي)",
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
                                color = if (isSelected) BrandBlue else palette.surface2,
                                contentColor = if (isSelected) NavyText else palette.textPrimary,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) BrandBlue else palette.outlineSecondary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewModel.setStageSizeRatio(ratio) }
                                    .testTag("stage_size_btn_${(ratio * 100).toInt()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label.split(" ")[0],
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "النصف (50%) هو الافتراضي. ما كاش تصغير تلقائي، لأنك طلبت المنصة تبقى بحجمها.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

                SettingsSectionCard(
                    title = "حركة الشخصية",
                    icon = Icons.Outlined.Movie
                ) {
                    SettingsSwitchRow(
                        title = "مقاطع الشخصية",
                        description = "الشخصية تبدّل مقاطعها حسب ما يحدث فعلاً: تسمع وأنت تكتب، تفكّر حتى يوصل أول الرد، تشرح وهي تردّ، وتضحك مرة واحدة وترجع عادية. إذا أطفأتها تبقى في صورتها العادية الثابتة وما يتشغّل حتى مقطع.",
                        checked = characterAnimationEnabled,
                        onCheckedChange = { viewModel.securePreferences.setCharacterAnimationEnabled(it) },
                        testTag = "character_clips_switch"
                    )

                    SettingsSwitchRow(
                        title = "تقليل الحركة",
                        description = "تقف مقاطع الفيديو والانتقالات المتحركة وتبقى صورة الشخصية الثابتة لكل حالة. هذا يزيد على ضبط تقليل الحركة تاع الهاتف نفسه وما ينقصش منو: إذا كان الهاتف مضبوطاً عليه، يبقى مفعّلاً ولو أطفأته هنا.",
                        checked = reduceMotionSetting,
                        onCheckedChange = { viewModel.securePreferences.setReduceMotionSetting(it) },
                        testTag = "reduce_motion_switch"
                    )
                }

                // ------------------------------------------------ المحادثة الجماعية
                SettingsGroupHeader("المحادثة الجماعية")

                SettingsSectionCard(
                    title = "جولات النقاش",
                    icon = Icons.Outlined.Groups
                ) {
                    Text(
                        text = "في الجولة الأولى يجاوب كل محرك وحده من نفس الرسالة، باش تكون الأجوبة مستقلة فعلاً. جولات النقاش بعدها هي التي يردّ فيها كل واحد على زملائه بالاسم. النقاش يحبس وحده بعد الجولات هذي وما يكملش وحده أبداً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )

                    val roundOptions = listOf(
                        0 to ("الأجوبة فقط" to "كل محرك يجاوب مرة واحدة، بلا نقاش بيناتهم. الأرخص في الحصة."),
                        1 to ("أجوبة + جولة نقاش (الافتراضي)" to "أجوبة مستقلة، ومن بعد كل واحد يردّ على زملائه."),
                        2 to ("أجوبة + جولتين نقاش" to "نقاش أطول، ويصرف من الحصة المجانية أكثر بملحوظ.")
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

                    // The quota cost of the choice he just made, in requests rather than
                    // in the abstract: this is the setting that can eat Nemotron's day.
                    val callsPerMessage = AiEngine.individualEngines.size * (discussionRounds + 1)
                    Text(
                        text = "بهذا الضبط، كل رسالة جماعية تكلّف \u2066$callsPerMessage\u2069 طلبات إذا شارك الأربعة كلهم، منها \u2066${discussionRounds + 1}\u2069 من حصة Nemotron التي هي حوالي 50 في اليوم. المحرك المشغول بمهمته أو الذي بلا مفتاح يجلس برّا الجولة، فالعدد الحقيقي يقدر يكون أقل.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandBlue,
                        modifier = Modifier.testTag("discussion_rounds_cost_text")
                    )
                }

                // ------------------------------------------------- المحادثة والذاكرة
                SettingsGroupHeader("المحادثة والذاكرة")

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
                                        "ما كاش ملاحظة محفوظة بعد. قل في أي محادثة «افتكر إن…» وتتحفظ هنا."
                                    } else {
                                        "\u2066${memories.size}\u2069 ملاحظة محفوظة، وتتبعث مع كل طلب باش تراعيها المحركات في أجوبتها."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.OpenInNew,
                                contentDescription = null,
                                tint = BrandBlue,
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
                            color = BrandBlue,
                            modifier = Modifier.testTag("temperature_value_text")
                        )
                    }

                    Text(
                        text = "القيم الصغيرة تعطي أجوبة أدقّ وأكثر مباشرة، والكبيرة تعطي تنوّعاً وإبداعاً أكثر ومخاطرة أكبر في الغلط. الافتراضي 0.7، والقيمة تتبعث مع كل طلب للمحركات الأربعة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )

                    // 0..1 rather than the 0..2 the clients clamp to: past 1 the free
                    // models mostly get incoherent, so the extra travel would be a trap.
                    Slider(
                        value = temperature.coerceIn(0f, 1f),
                        onValueChange = { viewModel.securePreferences.setTemperature(it) },
                        valueRange = 0f..1f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = BrandBlue,
                            activeTrackColor = BrandBlue,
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

                    Text(
                        text = "اللهجة المختارة تدخل في تعليمات كل محرك، فتتبدّل الردود نفسها ماشي الواجهة. واجهة التطبيق عربية، والإدخال الصوتي مضبوط على العربية ويسمع اللهجات القريبة منها؛ ما كاش اختيار لغة صوتية في هذي النسخة، لذا ما حطيناش قائمة ما تدير والو.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

                // ----------------------------------------------------------- البيانات
                SettingsGroupHeader("البيانات")

                SettingsSectionCard(
                    title = "تصدير المحادثات",
                    icon = Icons.Outlined.Download
                ) {
                    Text(
                        text = "ملف نصي واحد فيه كل محادثة برسائلها بالترتيب، ومن بعدها الذاكرة المحفوظة. الصور والملفات المرفقة ما تدخلش في ملف نصي، والرسالة التي كان معها مرفق مكتوب عليها ذلك. مفاتيح API ما تدخلش في التصدير أبداً.",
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
                                containerColor = BrandBlue,
                                contentColor = NavyText
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("export_share_button")
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = NavyText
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
                                .heightIn(min = 46.dp)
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
                    title = "المسح",
                    icon = Icons.Outlined.DeleteForever
                ) {
                    Text(
                        text = "المحادثات والمفاتيح يتمسحوا كل واحد وحده، باش بدء المحادثات من جديد ما يكلّفكش مفاتيحك. ملاحظات الذاكرة تتمسح من شاشة الذاكرة نفسها.",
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
                            .heightIn(min = 46.dp)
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
                            .heightIn(min = 46.dp)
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
                            color = BrandBlue,
                            modifier = Modifier.testTag("settings_data_status_text")
                        )
                    }
                }

                // ------------------------------------------------------------ التطبيق
                SettingsGroupHeader("التطبيق")

                SettingsSectionCard(
                    title = "المظهر",
                    icon = Icons.Outlined.DarkMode
                ) {
                    Text(
                        text = "التطبيق داكن بالتصميم: لوحة كحلية واحدة، وما كاش وضع فاتح مبني، لذا ما كاش زر تبديل هنا لأنو ما كانش يدير والو. ألوان المحركات هي ألوان تريكوات الشخصية في مقاطعها، ماشي تفضيلاً يتبدّل من الإعدادات.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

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

                    // Filled in and read-only, the way Mido asked for it in Mido Share: he
                    // can see exactly where updates come from without being able to break
                    // them with a stray tap.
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

                    Text(
                        text = "الرابط مدموج في التطبيق وما يحتاجش تكتبو ولا يتبدّل من هنا. التطبيق يتحقق ويحمّل التحديث ويتأكد من بصمته، بصح Android ديما يطلب منك أنت تضغط «تثبيت» في الأخير؛ ما كاش تثبيت صامت لتطبيق مثبّت بهذي الطريقة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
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
                            color = if (updateState is UpdateUiState.UpdateAvailable || updateState is UpdateUiState.DownloadReady) {
                                BrandBlue
                            } else if (updateState is UpdateUiState.Error) {
                                MaterialTheme.colorScheme.error
                            } else {
                                palette.textSecondary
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
                                containerColor = BrandBlue,
                                contentColor = NavyText
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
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
                                    .heightIn(min = 44.dp)
                                    .testTag("settings_open_update_screen_button")
                            ) {
                                Text("عرض التحديث")
                            }
                        }
                    }
                }

                // Credit line. Unchanged, and last.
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
                            color = BrandBlue,
                            fontSize = 12.sp
                        ),
                        modifier = Modifier.testTag("author_credit_text")
                    )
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
                    text = "تتمسح كل محادثة مع الصور والملفات التي كانت معها، وما كاش تراجع. مفاتيحك وذاكرتك وإعداداتك يبقاو كما هم. إذا حبيت نسخة، صدّر المحادثات قبل المسح.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConversationsDialog = false
                        // startNewChat first: it stops any streaming turn and drops the
                        // current conversation id, so the next send can't insert into a
                        // conversation this delete just removed.
                        viewModel.startNewChat()
                        scope.launch {
                            viewModel.repository.clearConversationsOnly()
                            dataStatus = "تمسحات كل المحادثات ومرفقاتها. المفاتيح والذاكرة والإعدادات ما تمسّوش."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("clear_conversations_confirm_button")
                ) {
                    Text("مسح المحادثات")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConversationsDialog = false },
                    modifier = Modifier.heightIn(min = 44.dp)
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
                    text = "يتمسحوا مفاتيح Gemini وGroq وOpenRouter من التخزين المشفّر، وNemotron يحبس معهم لأنو يعمل بمفتاح OpenRouter. محادثاتك وذاكرتك وإعداداتك يبقاو، بصح لازم تعاود تدخّل المفاتيح باش تجاوب المحركات من جديد.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearKeysDialog = false
                        viewModel.stopStreaming()
                        viewModel.securePreferences.clearApiKeysOnly()
                        dataStatus = "تمسحات المفاتيح من التخزين المشفّر. المحادثات والذاكرة ما تمسّوش."
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("clear_keys_confirm_button")
                ) {
                    Text("مسح المفاتيح")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearKeysDialog = false },
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("إلغاء")
                }
            }
        )
    }
}

/**
 * One engine's card. Gemini, Groq and OpenRouter own a key; Nemotron doesn't, so its
 * card says where its key comes from and what its free quota really is instead of
 * showing an empty key box that would only confuse him.
 */
@Composable
private fun EngineConfigCard(
    engine: AiEngine,
    viewModel: ChatViewModel,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalMidoPalette.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isNemotron = engine == AiEngine.NVIDIA_NEMOTRON

    val hasGeminiKey by viewModel.securePreferences.hasGeminiKey.collectAsStateWithLifecycle()
    val hasGroqKey by viewModel.securePreferences.hasGroqKey.collectAsStateWithLifecycle()
    val hasOpenRouterKey by viewModel.securePreferences.hasOpenRouterKey.collectAsStateWithLifecycle()
    val hasKey = when (engine) {
        AiEngine.GEMINI -> hasGeminiKey
        AiEngine.GROQ -> hasGroqKey
        AiEngine.OPENROUTER, AiEngine.NVIDIA_NEMOTRON -> hasOpenRouterKey
        AiEngine.GROUP -> false
    }

    val geminiModel by viewModel.securePreferences.geminiModel.collectAsStateWithLifecycle()
    val groqModel by viewModel.securePreferences.groqModel.collectAsStateWithLifecycle()
    val openRouterModel by viewModel.securePreferences.openRouterModel.collectAsStateWithLifecycle()
    val nemotronModel by viewModel.securePreferences.nemotronModel.collectAsStateWithLifecycle()
    val currentModel = when (engine) {
        AiEngine.GEMINI -> geminiModel
        AiEngine.GROQ -> groqModel
        AiEngine.OPENROUTER -> openRouterModel
        AiEngine.NVIDIA_NEMOTRON -> nemotronModel
        AiEngine.GROUP -> AiEngine.GEMINI.defaultModel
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
            // A test is a real request against the free limit, so the counter says so.
            viewModel.securePreferences.recordEngineRequest(engine)
            val result = viewModel.testConnection(engine, inputKey)
            isTesting = false
            testStatus = result.getOrElse { "فشل الاتصال: ${it.localizedMessage}" }
        }
    }

    SettingsSectionCard(
        title = "محرك ${engine.displayName}",
        icon = Icons.Outlined.Key
    ) {
        if (engine == AiEngine.OPENROUTER) {
            Text(
                text = "مفتاحه يشغّل أيضاً محرك Nemotron (الرابع) في البطاقة التي تحت، بلا مفتاح منفصل.",
                style = MaterialTheme.typography.bodySmall,
                color = AiEngine.NVIDIA_NEMOTRON.stageColor
            )
        }

        if (isNemotron) {
            Text(
                text = "المحرك الرابع، ويعمل بنفس مفتاح OpenRouter، لذا ما كاش خانة مفتاح هنا لأنو ما عندوش مفتاح وحده.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Text(
                text = "حصته المجانية حوالي 50 طلباً في اليوم فقط، وهي محسوبة من حدود OpenRouter المجانية نفسها. رسالة جماعية واحدة بجولة نقاش تستهلك طلبين منها، واختبار الاتصال وحده يستهلك طلباً.",
                style = MaterialTheme.typography.bodySmall,
                color = engine.stageColor,
                modifier = Modifier.testTag("nemotron_quota_note")
            )
        } else {
            // Link to the free key console
            Surface(
                color = palette.surface2,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenUrl(engine.keyConsoleUrl) }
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
                                color = engine.stageColor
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
                        contentDescription = null,
                        tint = engine.stageColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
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
                tint = if (hasKey) BrandBlue else palette.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = when {
                    isNemotron && hasKey -> "مفتاح OpenRouter محفوظ، وNemotron جاهز للعمل به"
                    isNemotron -> "احفظ مفتاح OpenRouter في البطاقة التي فوق أولاً، ومن بعد يجهز Nemotron وحده"
                    hasKey -> "المفتاح محفوظ ومشفّر ($maskedKey)"
                    else -> "لم يتم حفظ مفتاح بعد"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasKey) BrandBlue else palette.textSecondary
            )
        }

        if (!isNemotron) {
            // Key input with paste and show/hide. Onboarding writes to this same
            // encrypted store, so a key entered there shows up here already masked.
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
                    focusedBorderColor = engine.stageColor,
                    unfocusedBorderColor = palette.outlineSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("key_input_${engine.id}")
            )
        }

        // Model id, free text as before, but a blank field no longer saves: it used to
        // write every keystroke, so clearing the box left the engine with an empty
        // model and an error that didn't explain itself.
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
                focusedBorderColor = engine.stageColor,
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
                    // The flow may not change if the stored id was already the default
                    // and only the box held something unsaved, so set the box too.
                    inputModel = engine.defaultModel
                    testStatus = "رجع معرّف النموذج للافتراضي الذي جاء مع التطبيق."
                },
                enabled = inputModel.trim() != engine.defaultModel,
                modifier = Modifier
                    .heightIn(min = 40.dp)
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
                        BrandBlue
                    }
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isNemotron) {
                Button(
                    onClick = {
                        val trimmed = inputKey.trim()
                        if (trimmed.isNotEmpty()) {
                            viewModel.securePreferences.saveApiKey(engine, trimmed)
                            inputKey = ""
                            testStatus = "تم تشفير المفتاح وحفظه بنجاح."
                        }
                    },
                    enabled = inputKey.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = engine.stageColor,
                        contentColor = if (engine == AiEngine.GEMINI) NavyText else Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("save_key_${engine.id}")
                ) {
                    Text("حفظ المفتاح")
                }
            }

            OutlinedButton(
                onClick = { runConnectionTest() },
                // Nemotron tests through the saved OpenRouter key and its own model id,
                // which is what makes the button worth a request: it proves the model
                // id in the box above actually answers.
                enabled = (hasKey || inputKey.isNotBlank()) && !isTesting,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = engine.stageColor),
                border = BorderStroke(1.dp, engine.stageColor),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("test_conn_${engine.id}")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = engine.stageColor
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.NetworkCheck,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isNemotron) "اختبار بمفتاح OpenRouter" else "اختبار الاتصال")
                }
            }

            if (hasKey && !isNemotron) {
                OutlinedButton(
                    onClick = {
                        viewModel.securePreferences.clearApiKey(engine)
                        inputKey = ""
                        testStatus = "تمت إزالة المفتاح."
                    },
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("إزالة")
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.Bold,
            color = BrandBlue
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
                checkedTrackColor = BrandBlue,
                checkedThumbColor = Color.White,
                uncheckedTrackColor = palette.surface3,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedBorderColor = palette.outlinePrimary
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

/** A full-width choice, because the Arabic labels here don't fit in a third of a row. */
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
        border = BorderStroke(1.dp, if (isSelected) BrandBlue else palette.outlineSecondary),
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
                    tint = BrandBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    val palette = LocalMidoPalette.current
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
                    tint = BrandBlue,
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
