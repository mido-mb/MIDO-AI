package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.data.local.ChatDatabase
import com.example.data.local.ConversationSummary
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageEntity
import com.example.data.local.SecurePreferences
import com.example.data.model.AiEngine
import com.example.data.model.CharacterExpression
import com.example.data.model.ChatErrorType
import com.example.data.model.ChatMode
import com.example.data.model.LanguageDialect
import com.example.data.remote.GeminiStreamingClient
import com.example.data.remote.OpenAiCompatibleStreamingClient
import com.example.data.remote.StreamEvent
import com.example.data.repository.ChatRepository
import com.example.data.update.UpdateInfo
import com.example.data.update.UpdateManager
import com.example.data.update.UpdateUiState
import com.example.ui.voice.VoiceInputManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class QuotaFailoverPrompt(
    val failedMessage: MessageEntity,
    val fallbackEngine: AiEngine
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val database: ChatDatabase = Room.databaseBuilder(
        application,
        ChatDatabase::class.java,
        "mido_ai_chat.db"
    ).addMigrations(ChatDatabase.MIGRATION_1_2).build()

    val securePreferences = SecurePreferences(application)
    val repository = ChatRepository(
        context = application,
        chatDao = database.chatDao(),
        securePreferences = securePreferences
    )
    val geminiClient = GeminiStreamingClient(application)
    val openAiClient = OpenAiCompatibleStreamingClient(application)
    val voiceInputManager = VoiceInputManager(application)
    val updateManager = UpdateManager(application)
    val updateState: StateFlow<UpdateUiState> = updateManager.uiState

    val selectedEngine: StateFlow<AiEngine> = securePreferences.selectedEngine
    val stageSizeRatio: StateFlow<Float> = securePreferences.stageSizeRatio
    val characterAnimationEnabled: StateFlow<Boolean> = securePreferences.characterAnimationEnabled
    val reduceMotionSetting: StateFlow<Boolean> = securePreferences.reduceMotionSetting
    val temperature: StateFlow<Float> = securePreferences.temperature
    val languageDialect: StateFlow<LanguageDialect> = securePreferences.languageDialect
    val hasCompletedOnboarding: StateFlow<Boolean> = securePreferences.hasCompletedOnboarding

    // Currently speaking engine (for character hoodie and accent on stage in Group Chat)
    private val _activeSpeakingEngine = MutableStateFlow(AiEngine.GEMINI)
    val activeSpeakingEngine: StateFlow<AiEngine> = _activeSpeakingEngine.asStateFlow()

    // Group chat round tracker (e.g. "الجولة 1 من 2 (رد 2/6)")
    private val _groupRoundInfo = MutableStateFlow<String?>(null)
    val groupRoundInfo: StateFlow<String?> = _groupRoundInfo.asStateFlow()
    private val _quotaFailoverPrompt = MutableStateFlow<QuotaFailoverPrompt?>(null)
    val quotaFailoverPrompt: StateFlow<QuotaFailoverPrompt?> = _quotaFailoverPrompt.asStateFlow()

    val conversations: StateFlow<List<ConversationSummary>> = selectedEngine
        .flatMapLatest { engine -> repository.observeConversations(engine) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentConversationId = MutableStateFlow<Long?>(null)
    val currentConversationId: StateFlow<Long?> = _currentConversationId.asStateFlow()
    private val _nextStep = MutableStateFlow<String?>(null)
    val nextStep: StateFlow<String?> = _nextStep.asStateFlow()

    val messages: StateFlow<List<MessageEntity>> = _currentConversationId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList()) else repository.observeMessages(convId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeMode = MutableStateFlow(ChatMode.BALANCED)
    val activeMode: StateFlow<ChatMode> = _activeMode.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _pendingImagePath = MutableStateFlow<String?>(null)
    val pendingImagePath: StateFlow<String?> = _pendingImagePath.asStateFlow()
    private val _attachmentError = MutableStateFlow<String?>(null)
    val attachmentError: StateFlow<String?> = _attachmentError.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _hasReceivedFirstToken = MutableStateFlow(false)
    val hasReceivedFirstToken: StateFlow<Boolean> = _hasReceivedFirstToken.asStateFlow()
    private val _talkTokenSequence = MutableStateFlow(0)
    val talkTokenSequence: StateFlow<Int> = _talkTokenSequence.asStateFlow()

    private val _isSlowWaiting = MutableStateFlow(false)
    val isSlowWaiting: StateFlow<Boolean> = _isSlowWaiting.asStateFlow()

    private val _lastErrorType = MutableStateFlow<ChatErrorType?>(null)
    val lastErrorType: StateFlow<ChatErrorType?> = _lastErrorType.asStateFlow()

    private val _isTapHappy = MutableStateFlow(false)
    val isTapHappy: StateFlow<Boolean> = _isTapHappy.asStateFlow()

    // Tap Reaction speech bubble text and bounce state
    private val _tapReactionText = MutableStateFlow<String?>(null)
    val tapReactionText: StateFlow<String?> = _tapReactionText.asStateFlow()

    // Shared Item reaction speech bubble text
    private val _shareGreetingText = MutableStateFlow<String?>(null)
    val shareGreetingText: StateFlow<String?> = _shareGreetingText.asStateFlow()

    private val tapPhrases = listOf(
        "أنا هنا لمساعدتك! ✨",
        "جاهزة لأي فكرة برمجية! 🚀",
        "تحب نسأل محرك معين؟ 💡",
        "أهلاً يا Mido! 😄",
        "شكراً على اللمسة اللطيفة! 🌸",
        "برمجتك اليوم حتكون رهيبة! 💻"
    )
    private var tapPhraseIndex = 0

    // Voice recognition states
    val isVoiceListening: StateFlow<Boolean> = voiceInputManager.isListening
    val voiceRms: StateFlow<Float> = voiceInputManager.rmsLevel
    val voiceError: StateFlow<String?> = voiceInputManager.errorMessage

    // Launch Moment state (once per app launch)
    private val _showLaunchGreeting = MutableStateFlow(true)
    val showLaunchGreeting: StateFlow<Boolean> = _showLaunchGreeting.asStateFlow()

    private val _dynamicLaunchGreeting = MutableStateFlow<String?>(null)
    val dynamicLaunchGreeting: StateFlow<String?> = _dynamicLaunchGreeting.asStateFlow()

    private val defaultGreetingText: String = run {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour in 5..11 -> "صباح الخير يا Mido 🌹"
            hour in 12..17 -> "أهلاً يا Mido 🌹"
            else -> "مساء الخير يا Mido 🌹"
        }
    }

    val launchGreetingText: String
        get() = _dynamicLaunchGreeting.value ?: defaultGreetingText

    val dailyTokens: StateFlow<Int> = securePreferences.dailyTokens

    private var streamJob: Job? = null
    private var streamGeneration = 0
    private var tapReactionJob: Job? = null
    private var slowWaitingJob: Job? = null

    init {
        viewModelScope.launch {
            updateManager.checkForUpdates(isManualCheck = false)
        }
        viewModelScope.launch {
            val latest = repository.getLatestConversation()
            _nextStep.value = latest?.nextStep
            if (!latest?.nextStep.isNullOrBlank()) {
                _dynamicLaunchGreeting.value = "أهلاً يا Mido 🌹 وقفنا عند: ${latest?.nextStep}"
            }
            delay(3800L)
            _showLaunchGreeting.value = false
        }
    }

    fun currentExpression(
        isStreamingNow: Boolean,
        hasToken: Boolean,
        isSlow: Boolean,
        errorType: ChatErrorType?,
        tapHappy: Boolean,
        isListeningVoice: Boolean
    ): CharacterExpression {
        return when {
            tapHappy -> CharacterExpression.HAPPY
            isListeningVoice -> CharacterExpression.THINKING
            errorType != null -> CharacterExpression.ERROR
            isStreamingNow && hasToken -> CharacterExpression.TALKING
            isStreamingNow && isSlow -> CharacterExpression.WAITING
            isStreamingNow -> CharacterExpression.THINKING
            else -> CharacterExpression.IDLE
        }
    }

    fun onComposerTextChanged(text: String) {
        _composerText.value = text
    }

    fun onModeSelected(mode: ChatMode) {
        _activeMode.value = mode
        val convId = _currentConversationId.value
        if (convId != null) {
            viewModelScope.launch {
                repository.updateConversationMode(convId, mode)
            }
        }
    }

    fun setNextStep(value: String) {
        val conversationId = _currentConversationId.value ?: return
        val cleaned = value.trim().takeIf { it.isNotEmpty() }
        _nextStep.value = cleaned
        viewModelScope.launch {
            repository.updateConversationNextStep(conversationId, cleaned)
        }
    }

    fun askEngineDirectly(engine: AiEngine) {
        if (selectedEngine.value != AiEngine.GROUP || _isStreaming.value) return
        val question = messages.value.lastOrNull { it.role == ChatRepository.ROLE_USER }
            ?.content
            .orEmpty()
        if (question.isNotBlank()) sendMessage(forcedText = question, targetedEngine = engine)
    }

    fun onEngineSelected(engine: AiEngine) {
        if (selectedEngine.value == engine) return
        stopStreaming()
        securePreferences.setSelectedEngine(engine)
        _activeSpeakingEngine.value = if (engine == AiEngine.GROUP) AiEngine.GEMINI else engine
        _currentConversationId.value = null
        _lastErrorType.value = null
        _pendingImagePath.value = null
        _groupRoundInfo.value = null
        _nextStep.value = null
    }

    fun setStageSizeRatio(ratio: Float) {
        securePreferences.setStageSizeRatio(ratio)
    }

    fun onCharacterTapped() {
        tapReactionJob?.cancel()
        tapReactionJob = viewModelScope.launch {
            _isTapHappy.value = true
            _tapReactionText.value = tapPhrases[tapPhraseIndex % tapPhrases.size]
            tapPhraseIndex++
            delay(1300L)
            _isTapHappy.value = false
            _tapReactionText.value = null
        }
    }

    fun handleIncomingShareIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val action = intent.action
        val type = intent.type ?: ""

        if (action == android.content.Intent.ACTION_SEND) {
            if (type.startsWith("text/")) {
                val sharedText = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)
                    ?: intent.getCharSequenceExtra(android.content.Intent.EXTRA_TEXT)?.toString()
                if (!sharedText.isNullOrBlank()) {
                    _composerText.value = sharedText
                    triggerShareGreeting("وصلني النص المشترك 📝 جاهزة لتحليله معك!")
                }
            } else if (type.startsWith("image/")) {
                val uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM)
                } ?: intent.clipData?.getItemAt(0)?.uri

                if (uri != null) {
                    viewModelScope.launch {
                        val saved = repository.savePickedImageToAppStorage(uri)
                        if (saved != null) {
                            _pendingImagePath.value = saved
                            triggerShareGreeting("وصلتني الصورة المشتركة 🖼️✨ جاهزة لمناقشتها!")
                        } else {
                            triggerShareGreeting("تعذر قراءة الصورة المشتركة ⚠️ يرجى التجربة مجدداً")
                        }
                    }
                }
            }
        } else if (action == android.content.Intent.ACTION_SEND_MULTIPLE) {
            val uris: ArrayList<Uri>? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM)
            }
            val firstUri = uris?.firstOrNull() ?: intent.clipData?.getItemAt(0)?.uri
            if (firstUri != null) {
                viewModelScope.launch {
                    val saved = repository.savePickedImageToAppStorage(firstUri)
                    if (saved != null) {
                        _pendingImagePath.value = saved
                        triggerShareGreeting("وصلتني الصور المشتركة 🖼️ أرفقت الصورة الأولى لتحليلها!")
                    } else {
                        triggerShareGreeting("تعذر قراءة الملفات المشتركة ⚠️")
                    }
                }
            }
        }
    }

    private fun triggerShareGreeting(message: String) {
        tapReactionJob?.cancel()
        tapReactionJob = viewModelScope.launch {
            _isTapHappy.value = true
            _shareGreetingText.value = message
            delay(3400L)
            _isTapHappy.value = false
            _shareGreetingText.value = null
        }
    }

    fun toggleVoiceInput() {
        if (isVoiceListening.value) {
            voiceInputManager.stopListening()
        } else {
            val initial = _composerText.value
            voiceInputManager.startListening(
                onPartialResult = { partial ->
                    _composerText.value = if (initial.isBlank()) partial else "$initial $partial"
                },
                onFinalResult = { final ->
                    _composerText.value = if (initial.isBlank()) final else "$initial $final"
                }
            )
        }
    }

    fun clearVoiceError() {
        voiceInputManager.clearError()
    }

    fun addManualMemory(note: String) {
        viewModelScope.launch {
            repository.addMemory(note)
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            repository.deleteMemory(id)
        }
    }

    fun attachImage(uri: Uri) {
        viewModelScope.launch {
            val savedPath = repository.savePickedImageToAppStorage(uri)
            if (savedPath != null) {
                _pendingImagePath.value = savedPath
                _attachmentError.value = null
            } else {
                _attachmentError.value = "تعذر قراءة الصورة المرفقة."
            }
        }
    }

    fun attachFile(uri: Uri) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val mimeType = resolver.getType(uri).orEmpty().lowercase()
            val displayName = resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                } else {
                    null
                }
            }.orEmpty()
            val extension = displayName.substringAfterLast('.', "").lowercase()

            when {
                mimeType.startsWith("image/") -> {
                    val savedPath = repository.savePickedImageToAppStorage(uri)
                    if (savedPath != null) {
                        _pendingImagePath.value = savedPath
                        _attachmentError.value = null
                    } else {
                        _attachmentError.value = "تعذر قراءة الصورة المرفقة."
                    }
                }
                extension in setOf("txt", "md", "csv", "json") -> {
                    val contents = repository.readPickedText(uri)
                    if (contents != null) {
                        _composerText.value = listOf(
                            _composerText.value.trim(),
                            "محتوى الملف $displayName:\n$contents"
                        ).filter { it.isNotBlank() }.joinToString("\n\n")
                        _attachmentError.value = null
                    } else {
                        _attachmentError.value = "تعذر قراءة الملف النصي أو تجاوز حجمه الحد المسموح."
                    }
                }
                extension == "pdf" || mimeType == "application/pdf" -> {
                    val savedPath = repository.savePickedAttachmentToAppStorage(uri)
                    if (savedPath != null) {
                        _pendingImagePath.value = savedPath
                        _attachmentError.value = null
                    } else {
                        _attachmentError.value = "تعذر قراءة ملف PDF أو تجاوز حجمه الحد المسموح."
                    }
                }
                else -> _attachmentError.value = "نوع الملف غير مدعوم. يمكن إرفاق صورة أو PDF أو ملف نصي."
            }
        }
    }

    fun removePendingImage() {
        _pendingImagePath.value = null
    }

    fun clearAttachmentError() {
        _attachmentError.value = null
    }

    fun startNewChat() {
        stopStreaming()
        _currentConversationId.value = null
        _lastErrorType.value = null
        _pendingImagePath.value = null
        _groupRoundInfo.value = null
        _nextStep.value = null
    }

    fun selectConversation(conversationId: Long) {
        stopStreaming()
        _lastErrorType.value = null
        _currentConversationId.value = conversationId
        _groupRoundInfo.value = null
        viewModelScope.launch {
            val conv = repository.getConversation(conversationId)
            if (conv != null) {
                _nextStep.value = conv.nextStep
                _activeMode.value = ChatMode.fromName(conv.modeName)
                val engine = AiEngine.fromId(conv.engine)
                if (selectedEngine.value != engine) {
                    securePreferences.setSelectedEngine(engine)
                }
                _activeSpeakingEngine.value = if (engine == AiEngine.GROUP) AiEngine.GEMINI else engine
            }
        }
    }

    fun deleteConversation(conversationId: Long) {
        viewModelScope.launch {
            if (_currentConversationId.value == conversationId) {
                stopStreaming()
                _currentConversationId.value = null
                _lastErrorType.value = null
                _groupRoundInfo.value = null
                _nextStep.value = null
            }
            repository.deleteConversation(conversationId)
        }
    }

    fun sendMessage(forcedText: String? = null, targetedEngine: AiEngine? = null) {
        if (_isStreaming.value) return
        val currentEngine = selectedEngine.value
        val promptText = (forcedText ?: _composerText.value).trim()
        val imagePath = _pendingImagePath.value

        if (promptText.isEmpty() && imagePath == null) return

        _composerText.value = ""
        _pendingImagePath.value = null
        _lastErrorType.value = null
        _quotaFailoverPrompt.value = null

        // 1. SMALL MEMORY DETECTION
        val memoryRegex = Regex("^(?:افتكر إن|افتكر ان|تذكر أن|تذكر ان|احفظ عندك|تذكر|افتكر|remember that)\\s*(.+)$", RegexOption.IGNORE_CASE)
        val memoryMatch = memoryRegex.find(promptText)

        viewModelScope.launch {
            val existingConvId = _currentConversationId.value
            val isFirstMessage = existingConvId == null
            val convId = existingConvId ?: repository.createConversation(
                title = if (promptText.isNotEmpty()) {
                    if (promptText.length > 36) promptText.take(36) + "…" else promptText
                } else {
                    "محادثة"
                },
                mode = _activeMode.value,
                engine = currentEngine
            ).also { _currentConversationId.value = it }

            repository.clearConversationErrors(convId)
            if (!isFirstMessage && repository.getMessagesOnce(convId).none { it.role == ChatRepository.ROLE_USER }) {
                repository.updateTitleIfFirst(convId, promptText)
            }

            repository.insertUserMessage(
                conversationId = convId,
                text = promptText,
                imagePath = imagePath,
                engine = currentEngine
            )

            // If user asked to remember something, save it and output immediate confirmation!
            if (memoryMatch != null) {
                val note = memoryMatch.groupValues[1].trim()
                if (note.isNotEmpty()) {
                    repository.addMemory(note)
                    val confirmMsg = "حفظتُ ذلك في ذاكرتي 🧠:\n«$note»\nسأتذكر هذه المعلومة دائماً وأراعيها في إجاباتي."
                    val placeholder = repository.insertModelPlaceholder(convId, currentEngine)
                    repository.updateModelMessage(placeholder, confirmMsg, false)
                    return@launch
                }
            }

            if (currentEngine == AiEngine.GROUP && targetedEngine == null) {
                launchGroupChatSequence(conversationId = convId, prompt = promptText)
            } else {
                val requestedEngine = targetedEngine ?: currentEngine
                val fileExtension = imagePath?.substringAfterLast('.', "")?.lowercase()
                val needsVision = fileExtension in setOf("jpg", "jpeg", "png", "webp", "pdf")
                val engineToUse = if (
                    needsVision &&
                    requestedEngine != AiEngine.GEMINI &&
                    targetedEngine == null &&
                    securePreferences.hasKeyForEngine(AiEngine.GEMINI)
                ) AiEngine.GEMINI else requestedEngine
                _activeSpeakingEngine.value = engineToUse
                if (needsVision && engineToUse != AiEngine.GEMINI) {
                    repository.insertErrorMessage(
                        conversationId = convId,
                        errorText = "تحليل الصور وملفات PDF متاح عبر Gemini فقط. أضف مفتاح Gemini أو اختره قبل الإرسال.",
                        errorType = ChatErrorType.NO_KEY,
                        failedPrompt = promptText,
                        failedImagePath = imagePath,
                        engine = AiEngine.GEMINI
                    )
                    return@launch
                }
                if (!securePreferences.hasKeyForEngine(engineToUse)) {
                    repository.insertErrorMessage(
                        conversationId = convId,
                        errorText = "لم يتم إضافة مفتاح ${engineToUse.displayName} بعد. يرجى إضافته في الإعدادات للمتابعة.",
                        errorType = ChatErrorType.NO_KEY,
                        failedPrompt = promptText,
                        failedImagePath = imagePath,
                        engine = engineToUse
                    )
                    return@launch
                }
                launchStreamForEngine(
                    conversationId = convId,
                    engine = engineToUse,
                    failedPrompt = promptText,
                    failedImagePath = imagePath
                )
            }
        }
    }

    fun requestGroupSummary() {
        val convId = _currentConversationId.value ?: return
        if (_isStreaming.value) return
        val currentEngine = selectedEngine.value
        if (currentEngine != AiEngine.GROUP) return

        val summarizerEngine = AiEngine.individualEngines
            .firstOrNull { securePreferences.hasKeyForEngine(it) } ?: AiEngine.GEMINI

        _activeSpeakingEngine.value = summarizerEngine
        _groupRoundInfo.value = "صياغة الملخص المتفق عليه من ${summarizerEngine.displayName}..."

        viewModelScope.launch {
            val prompt = "بصفتك ممثلاً عن المجموعة، لخص بإيجاز النقاط المتفق عليها بين المحركات الأربعة وأهم التوصيات العملية."
            repository.insertUserMessage(convId, "📋 طلب ملخص متفق عليه", null, AiEngine.GROUP)
            val baseSys = "أنت تلخص النقاط المتفق عليها بين المحركات المختلفة في هذه المحادثة الجماعية. قدم ملخصاً تنفيذياً شاملاً وواضحاً باللغة العربية مع نقاط عملية ومحددة."
            val enrichedPrompt = buildEnrichedSystemPrompt(baseSys)
            launchStreamForEngine(
                conversationId = convId,
                engine = summarizerEngine,
                customSystemPrompt = enrichedPrompt,
                failedPrompt = prompt,
                failedImagePath = null
            )
        }
    }

    fun resolveQuotaFailover(approved: Boolean) {
        val request = _quotaFailoverPrompt.value ?: return
        _quotaFailoverPrompt.value = null
        if (!approved) return

        viewModelScope.launch {
            streamJob?.join()
            retryErrorMessage(request.failedMessage, withEngine = request.fallbackEngine)
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch { updateManager.checkForUpdates(isManualCheck = true) }
    }

    fun downloadUpdate(info: UpdateInfo) {
        viewModelScope.launch { updateManager.downloadAndInstallApk(info) }
    }

    fun dismissUpdate() {
        updateManager.dismissUpdate()
    }

    private suspend fun buildEnrichedSystemPrompt(base: String): String {
        val sb = StringBuilder(base)
        sb.append("\n").append(languageDialect.value.promptInstruction)

        // Inject saved memories
        val savedNotes = repository.getMemoriesOnce()
        if (savedNotes.isNotEmpty()) {
            sb.append("\n\n[معلومات وتفضيلات يتذكرها النظام عن المستخدم]:\n")
            savedNotes.forEach { sb.append("- ").append(it.note).append("\n") }
        }
        return sb.toString()
    }

    private fun launchGroupChatSequence(conversationId: Long, prompt: String) {
        val generation = ++streamGeneration
        streamJob?.cancel()
        _isStreaming.value = true
        _lastErrorType.value = null

        val availableEngines = AiEngine.individualEngines
        val maxReplies = availableEngines.size * 2
        var replyCount = 0

        streamJob = viewModelScope.launch {
            try {
                for (round in 1..2) {
                    for (engine in availableEngines) {
                        if (!_isStreaming.value) break

                        replyCount++
                        _groupRoundInfo.value = "الجولة $round من 2 (رد $replyCount من $maxReplies) • دور: ${engine.displayName}"
                        _activeSpeakingEngine.value = engine

                        val hasKey = securePreferences.hasKeyForEngine(engine)
                        if (!hasKey) {
                            repository.insertErrorMessage(
                                conversationId = conversationId,
                                errorText = "تم تخطي ${engine.displayName} لعدم توفر المفتاح في الإعدادات.",
                                errorType = ChatErrorType.NO_KEY,
                                failedPrompt = null,
                                failedImagePath = null,
                                engine = engine
                            )
                            delay(500L)
                            continue
                        }

                        val base = "${_activeMode.value.systemPrompt} أنت في محادثة جماعية ذكية مع المحركات الأخرى (Gemini و Groq و OpenRouter و Nemotron). علّق على ما قاله زملاؤك بروح تعاونية أو نقد بناء، وأضف لمستك ورؤيتك باحترافية وإيجاز دون تكرار ما تم ذكره."
                        val groupSystemPrompt = buildEnrichedSystemPrompt(base)
                        streamSingleEngineTurn(
                            conversationId = conversationId,
                            engine = engine,
                            systemPrompt = groupSystemPrompt
                        )
                        delay(600L)
                    }
                }
            } finally {
                if (generation == streamGeneration) {
                    _isStreaming.value = false
                    _groupRoundInfo.value = null
                    _isSlowWaiting.value = false
                    _hasReceivedFirstToken.value = false
                }
            }
        }
    }

    private suspend fun streamSingleEngineTurn(
        conversationId: Long,
        engine: AiEngine,
        systemPrompt: String
    ) {
        val history = repository.getMessagesOnce(conversationId)
            .filter { it.role == ChatRepository.ROLE_USER || it.role == ChatRepository.ROLE_MODEL }

        val placeholderId = repository.insertModelPlaceholder(conversationId, engine)
        val buffer = StringBuilder()
        _hasReceivedFirstToken.value = false
        _isSlowWaiting.value = false

        val apiKey = securePreferences.getApiKey(engine)
        val modelId = securePreferences.getModelForEngine(engine)

        val flow = if (engine == AiEngine.GEMINI) {
            geminiClient.streamChat(
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                history = history,
                temperature = temperature.value
            )
        } else {
            openAiClient.streamChat(
                engine = engine,
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                history = history,
                temperature = temperature.value
            )
        }

        try {
            flow.collect { event ->
                when (event) {
                    is StreamEvent.Delta -> {
                        _hasReceivedFirstToken.value = true
                        _talkTokenSequence.value++
                        buffer.append(event.text)
                        repository.updateModelMessage(placeholderId, buffer.toString(), true)
                    }
                    is StreamEvent.Completed -> {
                        if (buffer.isEmpty() || buffer.toString().trim().equals("null", ignoreCase = true)) {
                            repository.deleteMessage(placeholderId)
                        } else {
                            repository.updateModelMessage(placeholderId, buffer.toString(), false)
                        }
                        securePreferences.addEstimatedTokens(event.totalTokens)
                    }
                    is StreamEvent.Error -> {
                        if (buffer.isEmpty() || buffer.toString().trim().equals("null", ignoreCase = true)) {
                            repository.deleteMessage(placeholderId)
                        } else {
                            repository.updateModelMessage(placeholderId, buffer.toString(), false)
                        }
                        repository.insertErrorMessage(
                            conversationId = conversationId,
                            errorText = event.message,
                            errorType = event.type,
                            failedPrompt = null,
                            failedImagePath = null,
                            engine = engine
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            if (buffer.isNotEmpty() && !buffer.toString().trim().equals("null", ignoreCase = true)) {
                repository.updateModelMessage(placeholderId, buffer.toString(), false)
            } else {
                repository.deleteMessage(placeholderId)
            }
            throw e
        } catch (e: Exception) {
            if (buffer.isNotEmpty() && !buffer.toString().trim().equals("null", ignoreCase = true)) {
                repository.updateModelMessage(placeholderId, buffer.toString(), false)
            } else {
                repository.deleteMessage(placeholderId)
            }
            repository.insertErrorMessage(
                conversationId = conversationId,
                errorText = "انقطع الرد قبل اكتماله: ${e.localizedMessage ?: "خطأ غير متوقع"}",
                errorType = ChatErrorType.API_ERROR,
                failedPrompt = null,
                failedImagePath = null,
                engine = engine
            )
        }
    }

    private fun launchStreamForEngine(
        conversationId: Long,
        engine: AiEngine,
        customSystemPrompt: String? = null,
        failedPrompt: String?,
        failedImagePath: String?
    ) {
        val generation = ++streamGeneration
        streamJob?.cancel()
        slowWaitingJob?.cancel()

        _isStreaming.value = true
        _hasReceivedFirstToken.value = false
        _isSlowWaiting.value = false
        _lastErrorType.value = null

        slowWaitingJob = viewModelScope.launch {
            delay(1400L)
            if (_isStreaming.value && !_hasReceivedFirstToken.value) {
                _isSlowWaiting.value = true
            }
        }

        streamJob = viewModelScope.launch {
            val history = repository.getMessagesOnce(conversationId)
                .filter { it.role == ChatRepository.ROLE_USER || it.role == ChatRepository.ROLE_MODEL }

            val placeholderId = repository.insertModelPlaceholder(conversationId, engine)
            val buffer = StringBuilder()

            val apiKey = securePreferences.getApiKey(engine)
            val modelId = securePreferences.getModelForEngine(engine)
            val baseSys = customSystemPrompt ?: _activeMode.value.systemPrompt
            val systemPrompt = buildEnrichedSystemPrompt(baseSys)

            val streamFlow = if (engine == AiEngine.GEMINI) {
                geminiClient.streamChat(
                    apiKey = apiKey,
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    history = history,
                    temperature = temperature.value
                )
            } else {
                openAiClient.streamChat(
                    engine = engine,
                    apiKey = apiKey,
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    history = history,
                    temperature = temperature.value
                )
            }

            try {
                streamFlow.collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            if (!_hasReceivedFirstToken.value) {
                                _hasReceivedFirstToken.value = true
                                _isSlowWaiting.value = false
                                slowWaitingJob?.cancel()
                            }
                            _talkTokenSequence.value++
                            buffer.append(event.text)
                            repository.updateModelMessage(
                                messageId = placeholderId,
                                content = buffer.toString(),
                                isStreaming = true
                            )
                        }

                        is StreamEvent.Completed -> {
                            if (buffer.isEmpty() || buffer.toString().trim().equals("null", ignoreCase = true)) {
                                repository.deleteMessage(placeholderId)
                            } else {
                                repository.updateModelMessage(
                                    messageId = placeholderId,
                                    content = buffer.toString(),
                                    isStreaming = false
                                )
                            }
                            securePreferences.addEstimatedTokens(event.totalTokens)
                        }

                        is StreamEvent.Error -> {
                            if (buffer.isEmpty() || buffer.toString().trim().equals("null", ignoreCase = true)) {
                                repository.deleteMessage(placeholderId)
                            } else {
                                repository.updateModelMessage(
                                    messageId = placeholderId,
                                    content = buffer.toString(),
                                    isStreaming = false
                                )
                            }
                            _lastErrorType.value = event.type
                            val errorId = repository.insertErrorMessage(
                                conversationId = conversationId,
                                errorText = event.message,
                                errorType = event.type,
                                failedPrompt = failedPrompt,
                                failedImagePath = failedImagePath,
                                engine = engine
                            )
                            if (event.type == ChatErrorType.QUOTA_EXCEEDED &&
                                !failedPrompt.isNullOrBlank()
                            ) {
                                val fallback = AiEngine.individualEngines
                                    .firstOrNull {
                                        it != engine && securePreferences.hasKeyForEngine(it)
                                    }
                                if (fallback != null) {
                                    _quotaFailoverPrompt.value = QuotaFailoverPrompt(
                                        failedMessage = MessageEntity(
                                            id = errorId,
                                            conversationId = conversationId,
                                            role = ChatRepository.ROLE_ERROR,
                                            content = event.message,
                                            errorType = event.type.name,
                                            failedPrompt = failedPrompt,
                                            failedImagePath = failedImagePath,
                                            engine = engine.id,
                                            timestamp = System.currentTimeMillis()
                                        ),
                                        fallbackEngine = fallback
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (buffer.isEmpty() || buffer.toString().trim().equals("null", ignoreCase = true)) {
                    repository.deleteMessage(placeholderId)
                } else {
                    repository.updateModelMessage(
                        messageId = placeholderId,
                        content = buffer.toString(),
                        isStreaming = false
                    )
                }
                _lastErrorType.value = ChatErrorType.API_ERROR
                repository.insertErrorMessage(
                    conversationId = conversationId,
                    errorText = "انقطع الرد قبل اكتماله: ${e.localizedMessage ?: "خطأ غير متوقع"}",
                    errorType = ChatErrorType.API_ERROR,
                    failedPrompt = failedPrompt,
                    failedImagePath = failedImagePath,
                    engine = engine
                )
            } finally {
                if (generation == streamGeneration) {
                    slowWaitingJob?.cancel()
                    _isStreaming.value = false
                    _hasReceivedFirstToken.value = false
                    _isSlowWaiting.value = false
                }
                if (buffer.isNotEmpty() && !buffer.toString().trim().equals("null", ignoreCase = true)) {
                    repository.updateModelMessage(
                        messageId = placeholderId,
                        content = buffer.toString(),
                        isStreaming = false
                    )
                }
            }
        }
    }

    fun retryErrorMessage(errorMessage: MessageEntity, withEngine: AiEngine? = null) {
        if (_isStreaming.value) return
        val convId = errorMessage.conversationId
        val targetEngine = withEngine ?: errorMessage.engine?.let { AiEngine.fromId(it) } ?: selectedEngine.value
        _lastErrorType.value = null

        viewModelScope.launch {
            repository.deleteMessage(errorMessage.id)
            val history = repository.getMessagesOnce(convId)
            val hasUserPromptAlready = history.lastOrNull()?.role == ChatRepository.ROLE_USER
            if (!hasUserPromptAlready && (!errorMessage.failedPrompt.isNullOrBlank() || errorMessage.failedImagePath != null)) {
                repository.insertUserMessage(
                    conversationId = convId,
                    text = errorMessage.failedPrompt.orEmpty(),
                    imagePath = errorMessage.failedImagePath,
                    engine = selectedEngine.value
                )
            }

            launchStreamForEngine(
                conversationId = convId,
                engine = targetEngine,
                failedPrompt = errorMessage.failedPrompt,
                failedImagePath = errorMessage.failedImagePath
            )
        }
    }

    fun stopStreaming() {
        streamGeneration++
        streamJob?.cancel()
        streamJob = null
        slowWaitingJob?.cancel()
        slowWaitingJob = null
        _isStreaming.value = false
        _hasReceivedFirstToken.value = false
        _isSlowWaiting.value = false
        _groupRoundInfo.value = null
        _quotaFailoverPrompt.value = null
    }

    suspend fun testConnection(engine: AiEngine, apiKeyOverride: String? = null): Result<String> {
        val key = apiKeyOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: securePreferences.getApiKey(engine)
            ?: return Result.failure(Exception("لا يوجد مفتاح محفوظ"))
        val model = securePreferences.getModelForEngine(engine)
        return if (engine == AiEngine.GEMINI) {
            geminiClient.testConnection(key, model)
        } else {
            openAiClient.testConnection(engine, key, model)
        }
    }

    fun clearAllData() {
        stopStreaming()
        voiceInputManager.stopListening()
        viewModelScope.launch {
            _currentConversationId.value = null
            _nextStep.value = null
            _composerText.value = ""
            _pendingImagePath.value = null
            _lastErrorType.value = null
            _groupRoundInfo.value = null
            repository.clearAllData()
        }
    }

    override fun onCleared() {
        super.onCleared()
        streamJob?.cancel()
        tapReactionJob?.cancel()
        slowWaitingJob?.cancel()
        voiceInputManager.stopListening()
    }
}
