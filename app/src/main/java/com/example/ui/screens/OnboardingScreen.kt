package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AiEngine
import com.example.data.model.CharacterExpression
import com.example.ui.AccountSyncState
import com.example.ui.ChatViewModel
import com.example.ui.VaultPrompt
import com.example.ui.components.CharacterStage
import com.example.ui.components.rememberReduceMotion
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMidoPalette
import com.example.ui.theme.NavyText
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    viewModel: ChatViewModel,
    onCompleteOnboarding: () -> Unit
) {
    val palette = LocalMidoPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current

    // First-launch key wizard: Gemini -> Groq -> OpenRouter -> Cohere (all 4 have free keys)
    val stepEngines = AiEngine.keyEntryEngines
    var currentStep by remember { mutableIntStateOf(0) }

    var geminiKey by remember { mutableStateOf(viewModel.securePreferences.getApiKey(AiEngine.GEMINI) ?: "") }
    var groqKey by remember { mutableStateOf(viewModel.securePreferences.getApiKey(AiEngine.GROQ) ?: "") }
    var openRouterKey by remember { mutableStateOf(viewModel.securePreferences.getApiKey(AiEngine.OPENROUTER) ?: "") }
    var cohereKey by remember { mutableStateOf(viewModel.securePreferences.getApiKey(AiEngine.COHERE) ?: "") }

    val hasGeminiKey by viewModel.securePreferences.hasGeminiKey.collectAsStateWithLifecycle()
    val hasGroqKey by viewModel.securePreferences.hasGroqKey.collectAsStateWithLifecycle()
    val hasOpenRouterKey by viewModel.securePreferences.hasOpenRouterKey.collectAsStateWithLifecycle()
    val hasCohereKey by viewModel.securePreferences.hasCohereKey.collectAsStateWithLifecycle()
    val accountSyncState by viewModel.accountSyncState.collectAsStateWithLifecycle()

    // If saved keys were restored from the user's Google account (e.g. after an update/reinstall),
    // skip the onboarding key wizard automatically and go straight to chat.
    LaunchedEffect(accountSyncState) {
        val restored = accountSyncState as? AccountSyncState.Restored ?: return@LaunchedEffect
        if (restored.count > 0) {
            viewModel.securePreferences.setOnboardingCompleted(true)
            onCompleteOnboarding()
        }
    }

    var testStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var isTesting by remember { mutableStateOf(false) }
    var keyVisible by remember { mutableStateOf(false) }

    val activeEngine = stepEngines[currentStep]
    val currentKey = when (activeEngine) {
        AiEngine.GEMINI -> geminiKey
        AiEngine.GROQ -> groqKey
        AiEngine.OPENROUTER -> openRouterKey
        else -> cohereKey
    }

    val hasAnyReadyKey = hasGeminiKey ||
        hasGroqKey ||
        hasOpenRouterKey ||
        hasCohereKey ||
        geminiKey.isNotBlank() ||
        groqKey.isNotBlank() ||
        openRouterKey.isNotBlank() ||
        cohereKey.isNotBlank()

    val engineDesc = when (activeEngine) {
        AiEngine.GEMINI -> "محرك Gemini الأساسي من Google. مجاني وسريع جداً ويدعم الصور والملفات."
        AiEngine.GROQ -> "محرك Groq فائق السرعة لتوليد النصوص والأكواد مجاناً."
        AiEngine.OPENROUTER -> "محرك OpenRouter للوصول إلى أحدث الموديلات المجانية بمفتاح واحد."
        else -> "محرك Cohere Command R القوي بالعربية والبرمجة مع مفتاح تجريبي مجاني بدون بطاقة بنكية من dashboard.cohere.com."
    }

    fun persistCurrentAndAnyEnteredKeys() {
        if (geminiKey.isNotBlank()) viewModel.saveAndSyncApiKey(AiEngine.GEMINI, geminiKey)
        if (groqKey.isNotBlank()) viewModel.saveAndSyncApiKey(AiEngine.GROQ, groqKey)
        if (openRouterKey.isNotBlank()) viewModel.saveAndSyncApiKey(AiEngine.OPENROUTER, openRouterKey)
        if (cohereKey.isNotBlank()) viewModel.saveAndSyncApiKey(AiEngine.COHERE, cohereKey)
    }

    // The passphrase is the last step of this same setup, not a dialog that
    // ambushes someone halfway through entering keys.
    var askPassphrase by remember { mutableStateOf(false) }

    fun completeAndEnter() {
        viewModel.securePreferences.setOnboardingCompleted(true)
        onCompleteOnboarding()
    }

    fun finishOnboarding() {
        persistCurrentAndAnyEnteredKeys()
        if (hasAnyReadyKey && viewModel.needsVaultPassphrase()) {
            askPassphrase = true
        } else {
            completeAndEnter()
        }
    }

    if (askPassphrase) {
        VaultPassphraseDialog(
            prompt = VaultPrompt.Create,
            onSubmit = { passphrase ->
                askPassphrase = false
                // Setup counts as done first, so the account check that
                // uploads the encrypted keys runs behind the chat.
                completeAndEnter()
                viewModel.submitVaultPassphrase(passphrase)
            },
            onSkip = {
                askPassphrase = false
                viewModel.skipVaultPrompt()
                completeAndEnter()
            },
            onForgot = {}
        )
    }

    BackHandler(enabled = currentStep > 0) {
        currentStep--
        testStatus = null
        keyVisible = false
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surface0)
    ) {
        val imeBottomPx = WindowInsets.ime.getBottom(density)
        var stableTotalHeight by remember { mutableStateOf(0.dp) }
        if (imeBottomPx == 0 || maxHeight > stableTotalHeight) {
            stableTotalHeight = maxHeight
        }
        val totalHeight = if (stableTotalHeight > 0.dp) stableTotalHeight else maxHeight
        // Keep stage size locked cleanly when the soft keyboard opens
        val stageHeight = (totalHeight * 0.45f).coerceIn(180.dp, totalHeight * 0.55f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Persistent Character Stage waving welcome (head + upper body anchored bottom)
            CharacterStage(
                engine = activeEngine,
                baseExpression = CharacterExpression.HAPPY,
                isStreamingTalking = false,
                stageHeight = stageHeight,
                showNewChatAction = false,
                showLaunchGreeting = true,
                launchGreetingText = "أهلاً يا Mido 🌹 مرحباً بك في MIDO AI!",
                reduceMotion = reduceMotion,
                onCharacterTap = { viewModel.onCharacterTapped() },
                onOpenHistory = {},
                onNewChat = {},
                onOpenSettings = {},
                showTopControls = false,
                modifier = Modifier.fillMaxWidth()
            )

            // Onboarding Steps Sheet
            Surface(
                color = palette.surface0,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Step Indicator dots (3 steps: Gemini, Groq, OpenRouter)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        stepEngines.indices.forEach { step ->
                            Box(
                                modifier = Modifier
                                    .size(if (step == currentStep) 24.dp else 10.dp, 10.dp)
                                    .clip(RoundedCornerShape(50.dp))
                                    .background(if (step == currentStep) activeEngine.stageColor else palette.surface2)
                            )
                        }
                    }

                    Text(
                        text = "إعداد محرك ${activeEngine.displayName} (${currentStep + 1}/${stepEngines.size})",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                    )

                    Text(
                        text = "مفتاح واحد يكفي باش تبدا، والباقي تقدر تزيدهم وقت ما تحب من الإعدادات. " +
                            "إذا تخطيت الكل، التطبيق يفتح بصح المحركات ما تجاوبش حتى تدخل مفتاح، إلا إذا عندك كود تفعيل من ميدو، هذاك تكتبو في الإعدادات والتطبيق يخدم بلا مفاتيح. " +
                            "مفاتيحك تتشفر بكلمة سرّ تختارها أنت قبل ما تطلع لحسابك، فترجعلك " +
                            "بعد أي إعادة تثبيت وما يقدر حتى واحد يقراها غيرك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )

                    Text(
                        text = engineDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )

                    // Direct link button to obtain a free key
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeEngine.keyConsoleUrl)))
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = activeEngine.stageColor),
                        border = BorderStroke(1.dp, activeEngine.stageColor.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("get_key_url_btn_${activeEngine.id}")
                    ) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("الحصول على مفتاح ${activeEngine.displayName} المجاني", fontWeight = FontWeight.Bold)
                    }

                    // Masked Key Input Field + Paste + Visibility Toggle
                    OutlinedTextField(
                        value = currentKey,
                        onValueChange = { newVal ->
                            testStatus = null
                            when (activeEngine) {
                                AiEngine.GEMINI -> geminiKey = newVal
                                AiEngine.GROQ -> groqKey = newVal
                                AiEngine.OPENROUTER -> openRouterKey = newVal
                                else -> cohereKey = newVal
                            }
                        },
                        label = { Text("مفتاح ${activeEngine.displayName}") },
                        placeholder = { Text("الصق المفتاح هنا...") },
                        singleLine = true,
                        visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            textDirection = TextDirection.Ltr
                        ),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        clipboard.getText()?.text?.let { pasted ->
                                            val trimmed = pasted.trim()
                                            testStatus = null
                                            when (activeEngine) {
                                                AiEngine.GEMINI -> geminiKey = trimmed
                                                AiEngine.GROQ -> groqKey = trimmed
                                                AiEngine.OPENROUTER -> openRouterKey = trimmed
                                                else -> cohereKey = trimmed
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("onboarding_paste_${activeEngine.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentPaste,
                                        contentDescription = "لصق",
                                        tint = BrandBlue
                                    )
                                }
                                IconButton(
                                    onClick = { keyVisible = !keyVisible },
                                    modifier = Modifier.testTag("onboarding_visibility_${activeEngine.id}")
                                ) {
                                    Icon(
                                        imageVector = if (keyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = stringResource(R.string.cd_toggle_key_visibility),
                                        tint = palette.textSecondary
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandBlue,
                            unfocusedBorderColor = palette.outlineSecondary,
                            focusedLabelColor = BrandBlue
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_key_input_${activeEngine.id}")
                    )

                    if (testStatus != null) {
                        val isSuccess = testStatus?.first == true
                        Surface(
                            color = if (isSuccess) Color(0xFF10B981).copy(alpha = 0.15f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = testStatus?.second.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSuccess) Color(0xFF10B981) else MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Test Connection & Next / Finish Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val trimmed = currentKey.trim()
                                if (trimmed.isEmpty()) {
                                    testStatus = false to "يرجى لصق المفتاح أولاً للاختبار."
                                    return@OutlinedButton
                                }
                                scope.launch {
                                    isTesting = true
                                    val res = viewModel.testConnection(activeEngine, trimmed)
                                    isTesting = false
                                    if (res.isSuccess) {
                                        viewModel.saveAndSyncApiKey(activeEngine, trimmed)
                                        testStatus = true to "تم الاتصال وحُفظ المفتاح في تلفونك! ✨ يطلع لحسابك مشفر كي تكمل الإعداد."
                                    } else {
                                        testStatus = false to "فشل التحقق: ${res.exceptionOrNull()?.localizedMessage ?: "تحقق من صحة المفتاح"}"
                                    }
                                }
                            },
                            enabled = !isTesting && currentKey.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_test_btn_${activeEngine.id}")
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = BrandBlue)
                            } else {
                                Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("اختبار الاتصال")
                            }
                        }

                        Button(
                            onClick = {
                                if (currentKey.isNotBlank()) {
                                    viewModel.saveAndSyncApiKey(activeEngine, currentKey)
                                }
                                if (currentStep < stepEngines.lastIndex) {
                                    currentStep++
                                    testStatus = null
                                    keyVisible = false
                                } else {
                                    finishOnboarding()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = NavyText),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_next_btn")
                        ) {
                            Text(
                                text = if (currentStep < stepEngines.lastIndex) "التالي ➔" else "بدء المحادثة 🚀",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // One key is enough to start chatting immediately
                    if (hasAnyReadyKey && currentStep < stepEngines.lastIndex) {
                        OutlinedButton(
                            onClick = { finishOnboarding() },
                            border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_start_now_btn")
                        ) {
                            Text(
                                text = "مفتاح واحد يكفي — ابدأ الدردشة الآن 🚀",
                                color = BrandBlue,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Clear Skip option (never traps user)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        TextButton(
                            onClick = {
                                if (currentStep < stepEngines.lastIndex) {
                                    currentStep++
                                    testStatus = null
                                    keyVisible = false
                                } else {
                                    finishOnboarding()
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_skip_step_btn")
                        ) {
                            Text(
                                text = if (currentStep < stepEngines.lastIndex) "تخطي هذه الخطوة" else "تخطي والبدء الآن",
                                style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                            )
                        }

                        if (currentStep < stepEngines.lastIndex) {
                            TextButton(
                                onClick = { finishOnboarding() },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_skip_all_btn")
                            ) {
                                Text(
                                    text = "تخطي الكل",
                                    style = MaterialTheme.typography.bodySmall.copy(color = BrandBlue)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
