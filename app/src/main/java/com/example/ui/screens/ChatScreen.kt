package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.ConversationSummary
import com.example.data.model.AiEngine
import com.example.ui.ChatViewModel
import com.example.ui.components.CharacterStage
import com.example.ui.components.ChatComposer
import com.example.ui.components.ChatMessageItem
import com.example.ui.components.ConversationRow
import com.example.ui.components.EmptyChatState
import com.example.ui.components.EngineSwitcherStrip
import com.example.ui.components.GroupChatControlPanel
import com.example.ui.components.rememberReduceMotion
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.LocalMidoPalette
import com.example.ui.theme.NavyText
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onNavigateToMemory: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val palette = LocalMidoPalette.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val selectedEngine by viewModel.selectedEngine.collectAsStateWithLifecycle()
    val stageSizeRatio by viewModel.stageSizeRatio.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val currentConversationId by viewModel.currentConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val activeMode by viewModel.activeMode.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val pendingImagePath by viewModel.pendingImagePath.collectAsStateWithLifecycle()
    val attachmentError by viewModel.attachmentError.collectAsStateWithLifecycle()
    val isStreaming by viewModel.isStreaming.collectAsStateWithLifecycle()
    val engineActivities by viewModel.engineActivities.collectAsStateWithLifecycle()
    val isDiscussionRunning by viewModel.isDiscussionRunning.collectAsStateWithLifecycle()
    val canContinueDiscussion by viewModel.canContinueDiscussion.collectAsStateWithLifecycle()
    val characterAnimationEnabled by viewModel.characterAnimationEnabled.collectAsStateWithLifecycle()
    val reduceMotionSetting by viewModel.reduceMotionSetting.collectAsStateWithLifecycle()
    val reduceMotion = rememberReduceMotion() || reduceMotionSetting
    val hasFirstToken by viewModel.hasReceivedFirstToken.collectAsStateWithLifecycle()
    val isSlowWaiting by viewModel.isSlowWaiting.collectAsStateWithLifecycle()
    val lastErrorType by viewModel.lastErrorType.collectAsStateWithLifecycle()
    val isTapHappy by viewModel.isTapHappy.collectAsStateWithLifecycle()
    val showLaunchGreeting by viewModel.showLaunchGreeting.collectAsStateWithLifecycle()
    val isVoiceListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
    val voiceRms by viewModel.voiceRms.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val groupRoundInfo by viewModel.groupRoundInfo.collectAsStateWithLifecycle()
    val activeSpeakingEngine by viewModel.activeSpeakingEngine.collectAsStateWithLifecycle()
    val talkTokenSequence by viewModel.talkTokenSequence.collectAsStateWithLifecycle()
    val nextStep by viewModel.nextStep.collectAsStateWithLifecycle()
    val tapReactionText by viewModel.tapReactionText.collectAsStateWithLifecycle()
    val shareGreetingText by viewModel.shareGreetingText.collectAsStateWithLifecycle()
    val quotaFailoverPrompt by viewModel.quotaFailoverPrompt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showNextStepDialog by remember { mutableStateOf(false) }
    var nextStepInput by remember(nextStep) { mutableStateOf(nextStep.orEmpty()) }
    val hasApiKey = viewModel.securePreferences.hasKeyForEngine(selectedEngine)

    val baseExpression = viewModel.currentExpression(
        isStreamingNow = isStreaming,
        hasToken = hasFirstToken,
        isSlow = isSlowWaiting,
        errorType = lastErrorType,
        tapHappy = isTapHappy,
        isListeningVoice = isVoiceListening
    )

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImage(uri)
        }
    }
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.attachFile(uri)
    }
    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleVoiceInput()
        } else {
            Toast.makeText(context, "يلزم إذن الميكروفون للإدخال الصوتي.", Toast.LENGTH_SHORT).show()
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(attachmentError) {
        attachmentError?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearAttachmentError()
        }
    }
    LaunchedEffect(voiceError) {
        voiceError?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearVoiceError()
        }
    }
    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = palette.surface0,
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "المحادثات السابقة",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.textPrimary
                        )
                        IconButton(onClick = { scope.launch { drawerState.close() } }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = palette.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            onNavigateToMemory()
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("الذاكرة")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            viewModel.startNewChat()
                            scope.launch { drawerState.close() }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandBlue,
                            contentColor = NavyText
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .testTag("drawer_new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "محادثة جديدة",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = palette.outlineSecondary)
                    Spacer(modifier = Modifier.height(12.dp))

                    if (conversations.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Chat,
                                    contentDescription = null,
                                    tint = palette.textTertiary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "لا توجد محادثات محفوظة لـ ${selectedEngine.displayName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    } else {
                        val grouped = groupConversationsByDate(conversations)
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            grouped.forEach { (header, list) ->
                                item {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = palette.textSecondary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        ),
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                    )
                                }
                                items(list, key = { it.id }) { summary ->
                                    ConversationRow(
                                        summary = summary,
                                        selected = summary.id == currentConversationId,
                                        onClick = {
                                            viewModel.selectConversation(summary.id)
                                            scope.launch { drawerState.close() }
                                        },
                                        onDelete = { viewModel.deleteConversation(summary.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.surface0)
        ) {
            val density = LocalDensity.current
            val layoutDirection = LocalLayoutDirection.current
            val imeBottomPx = WindowInsets.ime.getBottom(density)
            var stableTotalHeight by remember { mutableStateOf(0.dp) }
            if (imeBottomPx == 0 || maxHeight > stableTotalHeight) {
                stableTotalHeight = maxHeight
            }
            val totalHeight = if (stableTotalHeight > 0.dp) stableTotalHeight else maxHeight
            // STAGE SIZE RULE: Stage takes stageSizeRatio of full screen (default 50%), never shrinks when keyboard opens
            val calculatedStageHeight = (totalHeight * stageSizeRatio).coerceIn(180.dp, totalHeight * 0.65f)

            var characterSwipeOffsetPx by remember { mutableFloatStateOf(0f) }
            val maxSwipeRangePx = with(density) { 140.dp.toPx() }
            val swipeSwitchThresholdPx = with(density) { 58.dp.toPx() }

            Column(modifier = Modifier.fillMaxSize()) {
                // Persistent Morphing Stage with Stitch Glow & Sparkles
                CharacterStage(
                    engineActivities = engineActivities,
                    clipsEnabled = characterAnimationEnabled,
                    onLaughFinished = { viewModel.onLaughFinished(it) },
                    engine = selectedEngine,
                    baseExpression = baseExpression,
                    isStreamingTalking = isStreaming && hasFirstToken && !isTapHappy,
                    stageHeight = calculatedStageHeight,
                    showNewChatAction = messages.isNotEmpty(),
                    showLaunchGreeting = showLaunchGreeting,
                    launchGreetingText = viewModel.launchGreetingText,
                    activeSpeakingEngine = activeSpeakingEngine,
                    talkTokenSequence = talkTokenSequence,
                    reduceMotion = reduceMotion,
                    onCharacterTap = { viewModel.onCharacterTapped() },
                    onOpenHistory = { scope.launch { drawerState.open() } },
                    onNewChat = { viewModel.startNewChat() },
                    onOpenSettings = onNavigateToSettings,
                    tapReactionText = tapReactionText,
                    shareGreetingText = shareGreetingText,
                    isVoiceListening = isVoiceListening,
                    voiceRms = voiceRms,
                    swipeOffsetPx = characterSwipeOffsetPx,
                    onSwipeOffsetChanged = { characterSwipeOffsetPx = it },
                    onSwipeRelease = { releaseOffsetPx ->
                        val sign = when {
                            releaseOffsetPx > swipeSwitchThresholdPx -> 1
                            releaseOffsetPx < -swipeSwitchThresholdPx -> -1
                            else -> 0
                        }
                        if (sign != 0) {
                            val engines = AiEngine.selectableEngines
                            val curIndex = engines.indexOf(selectedEngine)
                            val indexDelta = if (layoutDirection == LayoutDirection.Rtl) -sign else sign
                            val target = engines.getOrNull(curIndex + indexDelta)
                            if (target != null) {
                                viewModel.onEngineSelected(target)
                            }
                        }
                        characterSwipeOffsetPx = 0f
                    }
                )

                // Lower Half: Chat Sheet
                Surface(
                    color = palette.surface0,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Engine Switcher Strip above composer with sliding glass bubble
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp)
                        ) {
                            EngineSwitcherStrip(
                                selectedEngine = selectedEngine,
                                onEngineSelected = { viewModel.onEngineSelected(it) },
                                swipeDragOffsetPx = characterSwipeOffsetPx,
                                maxSwipeDragPx = maxSwipeRangePx
                            )
                        }
                        if (selectedEngine == com.example.data.model.AiEngine.GROUP) {
                            GroupChatControlPanel(
                                roundInfo = groupRoundInfo,
                                isStreaming = isDiscussionRunning,
                                onStopRound = { viewModel.stopDiscussion() },
                                onRequestSummary = { viewModel.requestGroupSummary() },
                                onAskEngineDirectly = { viewModel.askEngineDirectly(it) },
                                engineActivities = engineActivities,
                                canContinueDiscussion = canContinueDiscussion,
                                onContinueDiscussion = { viewModel.continueGroupDiscussion() },
                                onStopEngine = { viewModel.stopEngineTask(it) }
                            )
                        }

                        // Scrollable chat conversation or tightened empty state
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                        ) {
                            if (messages.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState()),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    EmptyChatState(
                                        engine = selectedEngine,
                                        activeMode = activeMode,
                                        hasApiKey = hasApiKey,
                                        onSelectMode = { viewModel.onModeSelected(it) },
                                        onSuggestionClick = { prompt ->
                                            viewModel.sendMessage(prompt)
                                        },
                                        onOpenSettings = onNavigateToSettings
                                    )
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(
                                        start = 14.dp,
                                        end = 14.dp,
                                        top = 8.dp,
                                        bottom = 8.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("chat_messages_list")
                                ) {
                                    items(messages, key = { it.id }) { msg ->
                                        ChatMessageItem(
                                            message = msg,
                                            reduceMotion = reduceMotion,
                                            isGroupChat = selectedEngine == com.example.data.model.AiEngine.GROUP,
                                            onRetry = { viewModel.retryErrorMessage(it) },
                                            onAskEngineDirectly = { viewModel.askEngineDirectly(it) },
                                            onOpenSettings = onNavigateToSettings
                                        )
                                    }
                                }
                            }
                        }

                        // Chat Composer area
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (currentConversationId != null) {
                                    Surface(
                                        color = if (nextStep.isNullOrBlank()) palette.surface1 else BrandBlue.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(50.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (nextStep.isNullOrBlank()) palette.outlineSecondary else BrandBlue.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 34.dp)
                                            .clip(RoundedCornerShape(50.dp))
                                            .clickable {
                                                nextStepInput = nextStep.orEmpty()
                                                showNextStepDialog = true
                                            }
                                            .testTag("next_step_chip")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.PushPin,
                                                contentDescription = null,
                                                tint = if (nextStep.isNullOrBlank()) palette.textSecondary else BrandBlue,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (nextStep.isNullOrBlank()) "تثبيت الخطوة التالية" else "الخطوة التالية: $nextStep",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 11.5.sp
                                                ),
                                                color = if (nextStep.isNullOrBlank()) palette.textSecondary else palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                ChatComposer(
                                    engineActivities = engineActivities,
                                    onAssignTask = { viewModel.assignComposerTask(it) },
                                    text = composerText,
                                    pendingImagePath = pendingImagePath,
                                    isStreaming = isStreaming,
                                    isVoiceListening = isVoiceListening,
                                    reduceMotion = reduceMotion,
                                    onTextChanged = { viewModel.onComposerTextChanged(it) },
                                    onPickImage = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onPickFile = {
                                        documentPickerLauncher.launch(
                                            arrayOf(
                                                "application/pdf",
                                                "text/plain",
                                                "text/markdown",
                                                "text/csv",
                                                "application/json",
                                                "image/*"
                                            )
                                        )
                                    },
                                    onToggleVoiceInput = {
                                        if (isVoiceListening) {
                                            viewModel.toggleVoiceInput()
                                        } else if (
                                            ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                        ) {
                                            viewModel.toggleVoiceInput()
                                        } else {
                                            microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    onRemoveImage = { viewModel.removePendingImage() },
                                    onSend = { viewModel.sendMessage() },
                                    onStop = { viewModel.stopStreaming() }
                                )
                            }
                        }
                    }
                }

                quotaFailoverPrompt?.let { request ->
                    AlertDialog(
                        onDismissRequest = { viewModel.resolveQuotaFailover(approved = false) },
                        title = { Text("تم بلوغ حد الاستخدام") },
                        text = {
                            Text("هل تريد إعادة المحاولة باستخدام ${request.fallbackEngine.displayName}؟ لن يتم التبديل دون موافقتك.")
                        },
                        confirmButton = {
                            TextButton(onClick = { viewModel.resolveQuotaFailover(approved = true) }) {
                                Text("إعادة المحاولة")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.resolveQuotaFailover(approved = false) }) {
                                Text("إلغاء")
                            }
                        }
                    )
                }

                if (showNextStepDialog) {
                    AlertDialog(
                        onDismissRequest = { showNextStepDialog = false },
                        title = { Text("الخطوة التالية") },
                        text = {
                            OutlinedTextField(
                                value = nextStepInput,
                                onValueChange = { nextStepInput = it },
                                label = { Text("اكتب ما تريد أن نتابعه لاحقاً") }
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    viewModel.setNextStep(nextStepInput)
                                    showNextStepDialog = false
                                }
                            ) { Text("تثبيت") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showNextStepDialog = false }) { Text("إلغاء") }
                        }
                    )
                }
            }
        }
    }
}

private fun groupConversationsByDate(list: List<ConversationSummary>): Map<String, List<ConversationSummary>> {
    val now = System.currentTimeMillis()
    val todayFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    val todayKey = todayFmt.format(Date(now))

    val result = linkedMapOf<String, MutableList<ConversationSummary>>()
    for (item in list) {
        val itemKey = todayFmt.format(Date(item.updatedAt))
        val group = when {
            itemKey == todayKey -> "اليوم"
            now - item.updatedAt < 24 * 3600 * 1000 * 2 -> "أمس"
            now - item.updatedAt < 24 * 3600 * 1000 * 7 -> "هذا الأسبوع"
            else -> "السابق"
        }
        result.getOrPut(group) { mutableListOf() }.add(item)
    }
    return result
}
