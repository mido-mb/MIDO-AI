package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.OpenInNew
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AiEngine
import com.example.data.model.LanguageDialect
import com.example.ui.ChatViewModel
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMidoPalette
import com.example.ui.theme.NavyText
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onNavigateToUpdates: () -> Unit
) {
    val palette = LocalMidoPalette.current
    val context = LocalContext.current

    val stageSizeRatio by viewModel.stageSizeRatio.collectAsStateWithLifecycle()
    val dailyTokens by viewModel.dailyTokens.collectAsStateWithLifecycle()
    val selectedEngine by viewModel.selectedEngine.collectAsStateWithLifecycle()
    val temperature by viewModel.temperature.collectAsStateWithLifecycle()
    val languageDialect by viewModel.languageDialect.collectAsStateWithLifecycle()
    val characterAnimationEnabled by viewModel.characterAnimationEnabled.collectAsStateWithLifecycle()
    val reduceMotionSetting by viewModel.reduceMotionSetting.collectAsStateWithLifecycle()

    var showClearDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.securePreferences.refreshDailyTokens()
    }

    val formattedTokens = remember(dailyTokens) {
        NumberFormat.getIntegerInstance(Locale.US).format(dailyTokens)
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
                // 1. Stage Size Control (STAGE SIZE RULE: 30%, 40%, 50%, 60%)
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
                }

                SettingsSectionCard(
                    title = "المحرك ودرجة الإبداع",
                    icon = Icons.Outlined.NetworkCheck
                ) {
                    Text(
                        text = "اختر المحرك المستخدم افتراضياً. تؤثر درجة الإبداع في طلبات Gemini وGroq وOpenRouter وNemotron.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    AiEngine.selectableEngines.chunked(2).forEach { engineRow ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            engineRow.forEach { engine ->
                                SettingsChoice(
                                    label = engine.arabicBadge,
                                    selected = selectedEngine == engine,
                                    onClick = { viewModel.onEngineSelected(engine) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "settings_engine_${engine.id}"
                                )
                            }
                            if (engineRow.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Text(
                        text = "درجة الإبداع: ${"%.1f".format(Locale.US, temperature)}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary
                    )
                    Slider(
                        value = temperature.coerceIn(0f, 2f),
                        onValueChange = viewModel.securePreferences::setTemperature,
                        valueRange = 0f..2f,
                        steps = 19,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("temperature_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("أكثر دقة", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        Text("أكثر تنوعاً", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }

                SettingsSectionCard(
                    title = "اللغة والحركة",
                    icon = Icons.Outlined.AspectRatio
                ) {
                    Text(
                        text = "أسلوب الرد",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LanguageDialect.entries.forEach { dialect ->
                            SettingsChoice(
                                label = dialect.labelAr,
                                selected = languageDialect == dialect,
                                onClick = { viewModel.securePreferences.setLanguageDialect(dialect) },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "settings_dialect_${dialect.name.lowercase()}"
                            )
                        }
                    }
                    SettingsSwitchRow(
                        title = "تحريك الشخصية",
                        description = "السماح بحركة اليد أثناء التحية.",
                        checked = characterAnimationEnabled,
                        onCheckedChange = viewModel.securePreferences::setCharacterAnimationEnabled,
                        testTag = "character_animation_switch"
                    )
                    SettingsSwitchRow(
                        title = "تقليل الحركة",
                        description = "إيقاف حركة اليد أثناء التحية.",
                        checked = reduceMotionSetting,
                        onCheckedChange = viewModel.securePreferences::setReduceMotionSetting,
                        testTag = "reduce_motion_switch"
                    )
                }

                // API keys and model IDs for each supported provider.
                AiEngine.individualEngines.forEach { engine ->
                    EngineKeyConfigCard(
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
                    title = "تحديث التطبيق",
                    icon = Icons.Outlined.NetworkCheck
                ) {
                    Text(
                        text = "تحقق يدوياً من version.json لمعرفة ما إذا كان إصدار أحدث متاحاً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Button(
                        onClick = {
                            viewModel.checkForUpdates()
                            onNavigateToUpdates()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .testTag("settings_check_updates")
                    ) {
                        Text("التحقق من وجود تحديثات")
                    }
                }

                // Estimated Daily Tokens
                SettingsSectionCard(
                    title = "الاستهلاك التقديري اليومي",
                    icon = Icons.Outlined.Token
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surface2)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "إجمالي التوكنز اليوم",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary
                            )
                            Text(
                                text = "عداد تقديري يتجدد يومياً",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        Text(
                            text = "\u2066$formattedTokens\u2069",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = BrandBlue,
                            modifier = Modifier.testTag("daily_token_counter_text")
                        )
                    }
                }

                // 4. Data and Privacy
                SettingsSectionCard(
                    title = "البيانات والخصوصية",
                    icon = Icons.Outlined.DeleteForever
                ) {
                    Text(
                        text = "المفاتيح تُحفظ مشفّرة حصرياً داخل Android Keystore على هاتفك. لا يتم مشاركة أي مفتاح مع أي طرف ثالث.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )

                    Button(
                        onClick = { showClearDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .testTag("clear_all_data_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("مسح جميع المحادثات والمفاتيح")
                    }
                }

                // Credit Line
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

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = {
                Text(
                    text = "تأكيد مسح جميع البيانات",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "سيتم حذف سجل المحادثات بالكامل ومفاتيح API المحفوظة ولا يمكن التراجع عن ذلك.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllData()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("مسح الكل")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearDialog = false },
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun SettingsChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    val palette = LocalMidoPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandBlue else palette.surface2,
        contentColor = if (selected) NavyText else palette.textPrimary,
        border = BorderStroke(1.dp, if (selected) BrandBlue else palette.outlineSecondary),
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            )
        }
    }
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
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
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun EngineKeyConfigCard(
    engine: AiEngine,
    viewModel: ChatViewModel,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalMidoPalette.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val hasKey = viewModel.securePreferences.hasKeyForEngine(engine)
    val maskedKey = viewModel.securePreferences.getMaskedKey(engine)
    val currentModel = viewModel.securePreferences.getModelForEngine(engine)

    var inputKey by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var inputModel by remember(currentModel) { mutableStateOf(currentModel) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    SettingsSectionCard(
        title = "محرك ${engine.displayName}",
        icon = Icons.Outlined.Key
    ) {
        // Link to free key console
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
                        text = if (engine == AiEngine.NVIDIA_NEMOTRON) {
                            "إدارة مفتاح OpenRouter المستخدم لهذا المحرك"
                        } else {
                            "احصل على مفتاح مجاني من ${engine.keyConsoleName}"
                        },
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
                text = if (hasKey) "المفتاح محفوظ ومشفّر ($maskedKey)" else "لم يتم حفظ مفتاح بعد",
                style = MaterialTheme.typography.bodySmall,
                color = if (hasKey) BrandBlue else palette.textSecondary
            )
        }

        if (engine == AiEngine.NVIDIA_NEMOTRON) {
            Text(
                text = "يستخدم مفتاح OpenRouter المحفوظ نفسه. الطبقة المجانية محدودة بنحو 50 طلباً يومياً وسياق يصل إلى مليون رمز؛ قد تتغير الحدود.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        if (engine != AiEngine.NVIDIA_NEMOTRON) OutlinedTextField(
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

        // Custom Model ID field
        OutlinedTextField(
            value = inputModel,
            onValueChange = {
                inputModel = it
                viewModel.securePreferences.setModelForEngine(engine, it)
            },
            label = { Text("معرّف النموذج (${engine.displayName})") },
            singleLine = true,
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

        // Test status text if any
        if (testStatus != null) {
            Text(
                text = testStatus.orEmpty(),
                style = MaterialTheme.typography.bodySmall.copy(
                    color = if (testStatus?.contains("نجاح") == true) BrandBlue else MaterialTheme.colorScheme.error
                )
            )
        }

        // Action Buttons: Save beside Test Connection
        if (engine == AiEngine.NVIDIA_NEMOTRON) {
            OutlinedButton(
                onClick = {
                    isTesting = true
                    testStatus = "جاري اختبار الاتصال..."
                    scope.launch {
                        val res = viewModel.testConnection(engine)
                        isTesting = false
                        testStatus = res.getOrElse { "فشل الاتصال: ${it.localizedMessage}" }
                    }
                },
                enabled = hasKey && !isTesting,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = engine.stageColor),
                border = BorderStroke(1.dp, engine.stageColor),
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = engine.stageColor
                    )
                } else {
                    Text("اختبار اتصال Nemotron")
                }
            }
        } else Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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

            OutlinedButton(
                onClick = {
                    isTesting = true
                    testStatus = "جاري اختبار الاتصال..."
                    scope.launch {
                        val res = viewModel.testConnection(engine)
                        isTesting = false
                        testStatus = res.getOrElse { "فشل الاتصال: ${it.localizedMessage}" }
                    }
                },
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
                    Text("اختبار الاتصال")
                }
            }

            if (hasKey) {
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
