package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.OpenInNew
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AiEngine
import com.example.data.model.CharacterExpression
import com.example.ui.ChatViewModel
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

    // Steps: 0 = Gemini, 1 = Groq, 2 = OpenRouter
    var currentStep by remember { mutableStateOf(0) }

    var geminiKey by remember { mutableStateOf(viewModel.securePreferences.getApiKey(AiEngine.GEMINI) ?: "") }
    var groqKey by remember { mutableStateOf(viewModel.securePreferences.getApiKey(AiEngine.GROQ) ?: "") }
    var openRouterKey by remember { mutableStateOf(viewModel.securePreferences.getApiKey(AiEngine.OPENROUTER) ?: "") }

    var testStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // success, message
    var isTesting by remember { mutableStateOf(false) }

    val activeEngine = when (currentStep) {
        0 -> AiEngine.GEMINI
        1 -> AiEngine.GROQ
        else -> AiEngine.OPENROUTER
    }

    val currentKey = when (currentStep) {
        0 -> geminiKey
        1 -> groqKey
        else -> openRouterKey
    }

    val signupUrl = when (currentStep) {
        0 -> "https://aistudio.google.com/app/apikey"
        1 -> "https://console.groq.com/keys"
        else -> "https://openrouter.ai/keys"
    }

    val engineDesc = when (currentStep) {
        0 -> "موتور Gemini الأساسي من Google. مجاني وسريع جداً."
        1 -> "موتور Groq فائق السرعة لتوليد النصوص والأكواد."
        else -> "موتور OpenRouter للوصول إلى أحدث الموديلات المجانية."
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.surface0)
    ) {
        val totalHeight = maxHeight
        val stageHeight = totalHeight * 0.42f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Persistent Character Stage waving welcome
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
                modifier = Modifier.fillMaxWidth()
            )

            // Onboarding Steps Sheet
            Surface(
                color = palette.surface0,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Step Indicator dots
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(0, 1, 2).forEach { step ->
                            Box(
                                modifier = Modifier
                                    .size(if (step == currentStep) 24.dp else 10.dp, 10.dp)
                                    .clip(RoundedCornerShape(50.dp))
                                    .background(if (step == currentStep) BrandBlue else palette.surface2)
                            )
                        }
                    }

                    Text(
                        text = "إعداد محرك ${activeEngine.displayName}",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                    )

                    Text(
                        text = engineDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )

                    // Get Key Button
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(signupUrl)))
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue),
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("get_key_url_btn_${activeEngine.id}")
                    ) {
                        Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("الحصول على مفتاح ${activeEngine.displayName} المجاني", fontWeight = FontWeight.Bold)
                    }

                    // Key Input Field
                    var keyVisible by remember { mutableStateOf(false) }
                    OutlinedTextField(
                        value = currentKey,
                        onValueChange = { newVal ->
                            testStatus = null
                            when (currentStep) {
                                0 -> geminiKey = newVal
                                1 -> groqKey = newVal
                                else -> openRouterKey = newVal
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
                                IconButton(onClick = {
                                    clipboard.getText()?.text?.let { pasted ->
                                        val trimmed = pasted.trim()
                                        when (currentStep) {
                                            0 -> geminiKey = trimmed
                                            1 -> groqKey = trimmed
                                            else -> openRouterKey = trimmed
                                        }
                                    }
                                }) {
                                    Icon(Icons.Outlined.ContentPaste, contentDescription = "لصق", tint = BrandBlue)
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
                        Surface(
                            color = if (testStatus!!.first) Color(0xFF10B981).copy(alpha = 0.15f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = testStatus!!.second,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (testStatus!!.first) Color(0xFF10B981) else MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Test Connection & Save Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (currentKey.isBlank()) {
                                    testStatus = false to "يرجى لصق المفتاح أولاً للاختبار."
                                    return@OutlinedButton
                                }
                                scope.launch {
                                    isTesting = true
                                    viewModel.securePreferences.saveApiKey(activeEngine, currentKey)
                                    val res = viewModel.testConnection(activeEngine)
                                    isTesting = false
                                    testStatus = if (res.isSuccess) {
                                        true to "تم الاتصال بنجاح! المفتاح صالح وممتاز. ✨"
                                    } else {
                                        false to "فشل التحقق: ${res.exceptionOrNull()?.localizedMessage ?: "تحقق من صحة المفتاح"}"
                                    }
                                }
                            },
                            enabled = !isTesting && currentKey.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = BrandBlue)
                            } else {
                                Icon(Icons.Outlined.NetworkCheck, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("اختبار الاتصال")
                            }
                        }

                        Button(
                            onClick = {
                                if (currentKey.isNotBlank()) {
                                    viewModel.securePreferences.saveApiKey(activeEngine, currentKey)
                                }
                                if (currentStep < 2) {
                                    currentStep++
                                    testStatus = null
                                } else {
                                    viewModel.securePreferences.setOnboardingCompleted(true)
                                    onCompleteOnboarding()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue, contentColor = NavyText),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .testTag("onboarding_next_btn")
                        ) {
                            Text(if (currentStep < 2) "التالي ➔" else "بدء محادثة 🚀", fontWeight = FontWeight.Bold)
                        }
                    }

                    // Skip option
                    TextButton(
                        onClick = {
                            if (currentStep < 2) {
                                currentStep++
                                testStatus = null
                            } else {
                                viewModel.securePreferences.setOnboardingCompleted(true)
                                onCompleteOnboarding()
                            }
                        },
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Text(
                            text = if (currentStep < 2) "تخطي هذه الخطوة مؤقتاً" else "إنهاء الإعداد وبدء التطبيق",
                            style = MaterialTheme.typography.bodySmall.copy(color = palette.textSecondary)
                        )
                    }
                }
            }
        }
    }
}
