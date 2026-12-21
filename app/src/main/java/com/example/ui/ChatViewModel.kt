package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.data.cloud.KeyFile
import com.example.data.cloud.UserKeysRepository
import com.example.data.cloud.UserSettings
import com.example.data.cloud.VaultCrypto
import com.example.data.local.ChatDatabase
import com.example.data.local.ConversationSummary
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageEntity
import com.example.data.local.SecurePreferences
import com.example.data.model.AiEngine
import com.example.data.model.AiFeatures
import com.example.data.model.AppAccentColor
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeMode
import com.example.data.model.CharacterExpression
import com.example.data.model.CharacterState
import com.example.data.model.ChatErrorType
import com.example.data.model.ChatMode
import com.example.data.model.EngineActivity
import com.example.data.model.LanguageDialect
import com.example.data.remote.GeminiStreamingClient
import com.example.data.remote.OpenAiCompatibleStreamingClient
import com.example.data.remote.ServerConfig
import com.example.data.remote.ServerModeClient
import com.example.data.remote.ServerSession
import com.example.data.remote.StreamEvent
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await
import com.example.data.repository.ChatRepository
import com.example.data.update.UpdateInfo
import com.example.data.update.UpdateManager
import com.example.data.update.UpdateUiState
import com.example.ui.voice.VoiceInputManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar

data class QuotaFailoverPrompt(
    val failedMessage: MessageEntity,
    val fallbackEngine: AiEngine
)

sealed interface AccountSyncState {
    data object Idle : AccountSyncState
    data object Syncing : AccountSyncState
    data class Restored(val count: Int, val afterUpdate: Boolean = false) : AccountSyncState
    data object Saved : AccountSyncState
    data class Error(val message: String) : AccountSyncState
}

/** What the app needs from the owner before cloud keys can move either way. */
sealed interface VaultPrompt {
    /** No passphrase yet. Keys stay on this phone until one is set. */
    data object Create : VaultPrompt
    /** Encrypted keys exist in the account; only the passphrase opens them. */
    data class Unlock(val wrongPassphrase: Boolean = false) : VaultPrompt
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel @JvmOverloads constructor(
    application: Application,
    private val userKeysRepository: UserKeysRepository? = null,
    val currentUserId: String? = null,
    val userEmail: String? = null,
    val userDisplayName: String? = null,
    private val localKeysClearedForUpdate: Boolean = false
) : AndroidViewModel(application) {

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
    val useNewCharacterVideos: StateFlow<Boolean> = securePreferences.useNewCharacterVideos
    val reduceMotionSetting: StateFlow<Boolean> = securePreferences.reduceMotionSetting
    val temperature: StateFlow<Float> = securePreferences.temperature
    val languageDialect: StateFlow<LanguageDialect> = securePreferences.languageDialect
    val hasCompletedOnboarding: StateFlow<Boolean> = securePreferences.hasCompletedOnboarding

    private val _accountSyncState = MutableStateFlow<AccountSyncState>(AccountSyncState.Idle)
    val accountSyncState: StateFlow<AccountSyncState> = _accountSyncState.asStateFlow()

    private val _vaultPrompt = MutableStateFlow<VaultPrompt?>(null)
    val vaultPrompt: StateFlow<VaultPrompt?> = _vaultPrompt.asStateFlow()
    // True until the first cloud check for this person settles. Only the
    // first setup waits on it, so a reinstall asks for the passphrase
    // instead of flashing the key wizard; a set-up phone opens straight in.
    private val _accountCheckPending = MutableStateFlow(
        currentUserId != null && userKeysRepository != null
    )
    val accountCheckPending: StateFlow<Boolean> = _accountCheckPending.asStateFlow()

    /** Keys exist but nothing can encrypt them for the account yet. */
    fun needsVaultPassphrase(): Boolean =
        currentUserId != null && userKeysRepository != null && vaultCrypto() == null

    private fun vaultCrypto(): VaultCrypto? =
        securePreferences.getVaultPassphrase()?.let { VaultCrypto(it.toCharArray()) }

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

    private var tapReactionJob: Job? = null

    // Per-engine work registries. These sit above init on purpose: the
    // collectors in init run on Main.immediate and would otherwise read
    // them before Kotlin had initialised them.
    private val engineWork = mutableMapOf<AiEngine, EngineWork>()
    private val engineJobs = mutableMapOf<AiEngine, Job>()
    private val engineErrors = mutableMapOf<AiEngine, Pair<ChatErrorType, Long>>()
    private val engineErrorJobs = mutableMapOf<AiEngine, Job>()
    private val engineLaughs = mutableMapOf<AiEngine, Long>()
    private val engineLaughJobs = mutableMapOf<AiEngine, Job>()
    private val chatQueues = mutableMapOf<AiEngine, MutableList<ChatRequest>>()
    private val discussionQueue = mutableListOf<DiscussionRequest>()
    private var discussionJob: Job? = null
    private var discussionConversationId: Long? = null
    private var typingJob: Job? = null
    private val conversationMutex = Mutex()

    private val _isDiscussionRunning = MutableStateFlow(false)
    val isDiscussionRunning: StateFlow<Boolean> = _isDiscussionRunning.asStateFlow()

    private val _isTyping = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    private val _engineActivities = MutableStateFlow(
        AiEngine.individualEngines.associateWith { EngineActivity() }
    )
    /** What each character is actually doing, resolved per engine. */
    val engineActivities: StateFlow<Map<AiEngine, EngineActivity>> =
        _engineActivities.asStateFlow()

    /** «كملو النقاش» is offered only once an exchange exists and nothing is discussing. */
    val canContinueDiscussion: StateFlow<Boolean> = combine(
        messages,
        _isDiscussionRunning,
        selectedEngine
    ) { currentMessages, running, engine ->
        engine == AiEngine.GROUP && !running &&
            currentMessages.any { it.role == ChatRepository.ROLE_USER } &&
            currentMessages.any {
                it.role == ChatRepository.ROLE_MODEL && it.content.isNotBlank()
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        markStaleStreamingMessages()
        // Listening follows the microphone and whichever chat is open, so the
        // per-engine states need a nudge when either changes.
        viewModelScope.launch { isVoiceListening.collect { refreshActivities() } }
        viewModelScope.launch { selectedEngine.collect { refreshActivities() } }
        viewModelScope.launch {
            updateManager.checkForUpdates(isManualCheck = false)
        }
        if (currentUserId != null && userKeysRepository != null) {
            viewModelScope.launch {
                syncAndRestoreKeysFromCloud(afterUpdate = localKeysClearedForUpdate)
            }
            viewModelScope.launch { syncSettingsWithAccount() }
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

    /**
     * Listening starts on the first keystroke and stays there. It only eases
     * back after a few seconds without one, or when the composer empties or
     * the message sends, so the clip never flickers per keystroke.
     */
    fun onComposerTextChanged(text: String) {
        _composerText.value = text
        typingJob?.cancel()
        typingJob = null
        if (text.isBlank()) {
            if (_isTyping.value) {
                _isTyping.value = false
                refreshActivities()
            }
            return
        }
        if (!_isTyping.value) {
            _isTyping.value = true
            refreshActivities()
        }
        typingJob = viewModelScope.launch {
            delay(TYPING_IDLE_MS)
            _isTyping.value = false
            refreshActivities()
        }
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
        if (selectedEngine.value != AiEngine.GROUP) return
        val question = messages.value.lastOrNull { it.role == ChatRepository.ROLE_USER }
            ?.content
            .orEmpty()
        if (question.isNotBlank()) sendMessage(forcedText = question, targetedEngine = engine)
    }

    fun onEngineSelected(engine: AiEngine) {
        if (selectedEngine.value == engine) return
        // Keep the active conversation, draft attachment, and next step intact so
        // switching models lets Mido continue directly from where he was.
        securePreferences.setSelectedEngine(engine)
        _activeSpeakingEngine.value = if (engine == AiEngine.GROUP) AiEngine.GEMINI else engine
        _lastErrorType.value = null
        if (engine != AiEngine.GROUP) {
            _groupRoundInfo.value = null
        }
    }

    fun setStageSizeRatio(ratio: Float) {
        securePreferences.setStageSizeRatio(ratio)
    }

    fun onCharacterTapped(engine: AiEngine? = null) {
        triggerLaugh(
            engine?.takeIf { it.isSingleEngine }
                ?: selectedEngine.value.takeIf { it.isSingleEngine }
                ?: _activeSpeakingEngine.value
        )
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
        _currentConversationId.value = null
        _lastErrorType.value = null
        _pendingImagePath.value = null
        _groupRoundInfo.value = null
        _nextStep.value = null
    }

    fun selectConversation(conversationId: Long) {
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
            cancelWorkInConversation(conversationId)
            if (_currentConversationId.value == conversationId) {
                _currentConversationId.value = null
                _lastErrorType.value = null
                _groupRoundInfo.value = null
                _nextStep.value = null
            }
            repository.deleteConversation(conversationId)
        }
    }

    // ---------------------------------------------------------------------
    // Per-engine activity
    //
    // There used to be one streamJob and one _isStreaming boolean for the
    // whole app, and sendMessage returned immediately while it was set, so a
    // message typed while an engine answered was silently dropped. Now each
    // engine claims itself in [engineWork] before its coroutine starts, which
    // is also what makes the conflict order hold by construction: an engine
    // can only hold one piece of work at a time, so its own assigned task can
    // never compete with a discussion turn. The discussion checks the claim
    // when the turn arrives and the busy engine sits that round out.
    // ---------------------------------------------------------------------

    private enum class WorkKind { CHAT, DISCUSSION, TASK }

    private data class EngineWork(
        val kind: WorkKind,
        val conversationId: Long,
        val label: String,
        val startedAt: Long,
        // Gemini analysing an image or a PDF. This is the one honest trigger
        // WORKING has until a real computer runner exists; SEARCHING has no
        // trigger at all and nothing emits it.
        val fileAnalysis: Boolean,
        val hasFirstToken: Boolean = false
    )

    private data class ChatRequest(
        val conversationId: Long,
        val engine: AiEngine,
        val baseSystemPrompt: String,
        val label: String,
        val failedPrompt: String?,
        val failedImagePath: String?,
        // User messages newer than this belong to a later queued request, so
        // this request must not answer them too. Model messages always come
        // along: a reply that landed after Mido typed is still context.
        val cutoffUserMessageId: Long = Long.MAX_VALUE,
        // Quota failover is consent-based and solo-only. A substitute in the
        // group would be speaking under the wrong name.
        val allowFailover: Boolean = false,
        val queueNoteId: Long? = null
    )

    private data class DiscussionRequest(
        val conversationId: Long,
        val cutoffUserMessageId: Long,
        val answerRound: Boolean,
        val discussionRounds: Int,
        val isContinue: Boolean = false
    )

    private data class TurnOutcome(
        val errorType: ChatErrorType? = null,
        val errorMessage: String? = null
    ) {
        val succeeded: Boolean get() = errorType == null
    }

    /**
     * Priority, highest first: confusion briefly, then the engine's own work
     * (an assigned task or its discussion turn, which can't both exist), then
     * listening to Mido or to a colleague, then a one-shot laugh, then normal.
     * Typing therefore never drags a busy engine into listening.
     */
    private fun refreshActivities() {
        val speaking = engineWork.entries
            .firstOrNull { it.value.kind == WorkKind.DISCUSSION }?.key
        val listeningToMido: Set<AiEngine> = if (_isTyping.value || isVoiceListening.value) {
            if (selectedEngine.value == AiEngine.GROUP) {
                AiEngine.individualEngines.toSet()
            } else {
                setOf(selectedEngine.value)
            }
        } else {
            emptySet()
        }

        _engineActivities.value = AiEngine.individualEngines.associateWith { engine ->
            val work = engineWork[engine]
            val error = engineErrors[engine]
            when {
                error != null -> EngineActivity(
                    state = CharacterState.CONFUSION,
                    label = confusionLabel(error.first),
                    busy = work != null,
                    startedAt = error.second
                )
                work != null -> EngineActivity(
                    state = when {
                        work.hasFirstToken -> CharacterState.EXPLAINING
                        work.fileAnalysis -> CharacterState.WORKING
                        else -> CharacterState.THINKING
                    },
                    label = work.label,
                    busy = true,
                    startedAt = work.startedAt
                )
                engine in listeningToMido -> EngineActivity(
                    state = CharacterState.LISTENING,
                    label = "تسمع فيك…"
                )
                speaking != null && engine != speaking -> EngineActivity(
                    state = CharacterState.LISTENING,
                    label = "تسمع في ${speaking.displayName}…"
                )
                engineLaughs.containsKey(engine) -> EngineActivity(
                    state = CharacterState.LAUGHING,
                    startedAt = engineLaughs[engine] ?: 0L
                )
                else -> EngineActivity()
            }
        }

        // Legacy single-value flows, kept so the existing stage and composer
        // keep compiling until they read engineActivities. _isStreaming now
        // means "something is running", never "you may not send".
        _isStreaming.value = engineWork.isNotEmpty() || _isDiscussionRunning.value
        _hasReceivedFirstToken.value = engineWork.values.any { it.hasFirstToken }
        val now = System.currentTimeMillis()
        _isSlowWaiting.value = engineWork.values.any {
            !it.hasFirstToken && now - it.startedAt > SLOW_WAITING_MS
        }
    }

    private fun confusionLabel(type: ChatErrorType): String = when (type) {
        ChatErrorType.NO_KEY -> "ما عندوش مفتاح…"
        ChatErrorType.INVALID_KEY -> "المفتاح مرفوض…"
        ChatErrorType.QUOTA_EXCEEDED -> "كملت الحصة…"
        ChatErrorType.NO_NETWORK -> "ما كانش إنترنت…"
        ChatErrorType.API_ERROR -> "صرا مشكل في الرد…"
    }

    /** Claims the engine. False means it is already busy and nothing changed. */
    private fun registerWork(engine: AiEngine, work: EngineWork): Boolean {
        if (engineWork.containsKey(engine)) return false
        engineWork[engine] = work
        engineErrors.remove(engine)
        engineErrorJobs.remove(engine)?.cancel()
        engineLaughs.remove(engine)
        engineLaughJobs.remove(engine)?.cancel()
        // One nudge so slow-waiting becomes true without a polling loop.
        viewModelScope.launch {
            delay(SLOW_WAITING_MS + 100L)
            refreshActivities()
        }
        refreshActivities()
        return true
    }

    private fun unregisterWork(engine: AiEngine) {
        engineWork.remove(engine)
        engineJobs.remove(engine)
        refreshActivities()
    }

    private fun markFirstToken(engine: AiEngine) {
        val work = engineWork[engine] ?: return
        if (!work.hasFirstToken) {
            engineWork[engine] = work.copy(hasFirstToken = true)
            refreshActivities()
        }
    }

    /** Confusion times out rather than looping forever beside an old error. */
    private fun setConfusion(engine: AiEngine, type: ChatErrorType) {
        val at = System.currentTimeMillis()
        engineErrors[engine] = type to at
        engineErrorJobs.remove(engine)?.cancel()
        engineErrorJobs[engine] = viewModelScope.launch {
            delay(CONFUSION_TIMEOUT_MS)
            if (engineErrors[engine]?.second == at) {
                engineErrors.remove(engine)
                refreshActivities()
            }
        }
        refreshActivities()
    }

    /**
     * One shot, in memory only. The marker never reaches the database, so
     * reopening a chat can't replay a laugh.
     */
    private fun triggerLaugh(engine: AiEngine) {
        if (!engine.isSingleEngine) return
        val at = System.currentTimeMillis()
        engineLaughs[engine] = at
        engineLaughJobs.remove(engine)?.cancel()
        engineLaughJobs[engine] = viewModelScope.launch {
            delay(LAUGH_TIMEOUT_MS)
            if (engineLaughs[engine] == at) {
                engineLaughs.remove(engine)
                refreshActivities()
            }
        }
        refreshActivities()
    }

    /** The stage's clip ended, so the laugh is over even if the timeout isn't. */
    fun onLaughFinished(engine: AiEngine) {
        engineLaughs.remove(engine)
        engineLaughJobs.remove(engine)?.cancel()
        refreshActivities()
    }

    private fun clearTyping() {
        typingJob?.cancel()
        typingJob = null
        _isTyping.value = false
    }

    // ---------------------------------------------------------------------
    // Sending
    // ---------------------------------------------------------------------

    fun sendMessage(forcedText: String? = null, targetedEngine: AiEngine? = null) {
        val currentEngine = selectedEngine.value
        val promptText = (forcedText ?: _composerText.value).trim()
        val imagePath = _pendingImagePath.value

        if (promptText.isEmpty() && imagePath == null) return

        _composerText.value = ""
        _pendingImagePath.value = null
        _lastErrorType.value = null
        _quotaFailoverPrompt.value = null
        clearTyping()
        refreshActivities()

        // 1. SMALL MEMORY DETECTION
        val memoryRegex = Regex("^(?:افتكر إن|افتكر ان|تذكر أن|تذكر ان|احفظ عندك|تذكر|افتكر|remember that)\\s*(.+)$", RegexOption.IGNORE_CASE)
        val memoryMatch = memoryRegex.find(promptText)

        viewModelScope.launch {
            val existed = _currentConversationId.value != null
            val convId = ensureConversation(promptText)

            // Old error cards still get cleared on a fresh send, but not while
            // work is running in this chat: a queue note or a "Groq is busy"
            // note has to survive for as long as it is true.
            if (engineWork.values.none { it.conversationId == convId } &&
                discussionConversationId != convId
            ) {
                repository.clearConversationErrors(convId)
            }
            if (existed && repository.getMessagesOnce(convId).none { it.role == ChatRepository.ROLE_USER }) {
                repository.updateTitleIfFirst(convId, promptText)
            }

            val userMessageId = repository.insertUserMessage(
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
                // A second group message during a discussion queues a whole
                // sequence instead of vanishing.
                submitDiscussion(
                    DiscussionRequest(
                        conversationId = convId,
                        cutoffUserMessageId = userMessageId,
                        answerRound = true,
                        discussionRounds = securePreferences.discussionRounds.value.coerceIn(0, 2)
                    )
                )
            } else {
                val requestedEngine = targetedEngine ?: currentEngine
                val needsVision = isVisionAttachment(imagePath)
                val engineToUse = if (
                    needsVision &&
                    requestedEngine != AiEngine.GEMINI &&
                    targetedEngine == null &&
                    securePreferences.hasKeyForEngine(AiEngine.GEMINI)
                ) AiEngine.GEMINI else requestedEngine
                if (needsVision && engineToUse != AiEngine.GEMINI) {
                    setConfusion(AiEngine.GEMINI, ChatErrorType.NO_KEY)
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
                    setConfusion(engineToUse, ChatErrorType.NO_KEY)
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
                _activeSpeakingEngine.value = engineToUse
                submitChatRequest(
                    ChatRequest(
                        conversationId = convId,
                        engine = engineToUse,
                        baseSystemPrompt = if (currentEngine == AiEngine.GROUP) {
                            groupSystemPrompt(engineToUse, answerRound = false, targeted = true)
                        } else {
                            soloSystemPrompt(engineToUse)
                        },
                        label = "يجاوب في المحادثة…",
                        failedPrompt = promptText,
                        failedImagePath = imagePath,
                        cutoffUserMessageId = userMessageId,
                        allowFailover = currentEngine != AiEngine.GROUP
                    )
                )
            }
        }
    }

    private fun isVisionAttachment(path: String?): Boolean =
        path?.substringAfterLast('.', "")?.lowercase() in setOf("jpg", "jpeg", "png", "webp", "pdf")

    /** Concurrent sends and tasks must not create two conversations for one chat. */
    private suspend fun ensureConversation(firstText: String): Long = conversationMutex.withLock {
        _currentConversationId.value?.let { return@withLock it }
        val created = repository.createConversation(
            title = if (firstText.isNotEmpty()) {
                if (firstText.length > 36) firstText.take(36) + "…" else firstText
            } else {
                "محادثة"
            },
            mode = _activeMode.value,
            engine = selectedEngine.value
        )
        _currentConversationId.value = created
        created
    }

    /**
     * Runs now if the engine is free, otherwise queues behind its current work
     * with a note in the chat. The note disappears when the turn starts.
     */
    private suspend fun submitChatRequest(request: ChatRequest) {
        if (startChatRequest(request)) return
        val noteId = repository.insertErrorMessage(
            conversationId = request.conversationId,
            errorText = "${request.engine.displayName} مشغول درك، فخلّيت رسالتك في الانتظار. يجاوب عليها كي يكمّل اللي في يدو، وتقدر تكمل تهدر مع الباقين في نفس الوقت.",
            errorType = ChatErrorType.API_ERROR,
            failedPrompt = null,
            failedImagePath = null,
            engine = request.engine
        )
        chatQueues.getOrPut(request.engine) { mutableListOf() }
            .add(request.copy(queueNoteId = noteId))
        // The engine may have finished while the note was being written.
        processQueue(request.engine)
    }

    private fun processQueue(engine: AiEngine) {
        if (engineWork.containsKey(engine)) return
        val queue = chatQueues[engine] ?: return
        val next = queue.firstOrNull() ?: return
        queue.removeAt(0)
        if (!startChatRequest(next)) queue.add(0, next)
    }

    private fun startChatRequest(request: ChatRequest): Boolean {
        val engine = request.engine
        val claimed = registerWork(
            engine,
            EngineWork(
                kind = WorkKind.CHAT,
                conversationId = request.conversationId,
                label = request.label,
                startedAt = System.currentTimeMillis(),
                fileAnalysis = engine == AiEngine.GEMINI && request.failedImagePath != null
            )
        )
        if (!claimed) return false

        engineJobs[engine] = viewModelScope.launch {
            try {
                request.queueNoteId?.let { repository.deleteMessage(it) }
                _activeSpeakingEngine.value = engine
                val outcome = streamReply(
                    conversationId = request.conversationId,
                    engine = engine,
                    systemPrompt = buildEnrichedSystemPrompt(request.baseSystemPrompt),
                    history = transcriptFor(request.conversationId, request.cutoffUserMessageId)
                )
                if (!outcome.succeeded) {
                    _lastErrorType.value = outcome.errorType
                    val errorId = repository.insertErrorMessage(
                        conversationId = request.conversationId,
                        errorText = outcome.errorMessage ?: "صرا مشكل في الرد.",
                        errorType = outcome.errorType ?: ChatErrorType.API_ERROR,
                        failedPrompt = request.failedPrompt,
                        failedImagePath = request.failedImagePath,
                        engine = engine
                    )
                    if (request.allowFailover &&
                        outcome.errorType == ChatErrorType.QUOTA_EXCEEDED &&
                        !request.failedPrompt.isNullOrBlank()
                    ) {
                        offerQuotaFailover(request, errorId, outcome)
                    }
                }
            } finally {
                unregisterWork(engine)
                processQueue(engine)
            }
        }
        return true
    }

    private fun offerQuotaFailover(request: ChatRequest, errorId: Long, outcome: TurnOutcome) {
        val fallback = AiEngine.individualEngines
            .firstOrNull { it != request.engine && securePreferences.hasKeyForEngine(it) }
            ?: return
        _quotaFailoverPrompt.value = QuotaFailoverPrompt(
            failedMessage = MessageEntity(
                id = errorId,
                conversationId = request.conversationId,
                role = ChatRepository.ROLE_ERROR,
                content = outcome.errorMessage.orEmpty(),
                errorType = ChatErrorType.QUOTA_EXCEEDED.name,
                failedPrompt = request.failedPrompt,
                failedImagePath = request.failedImagePath,
                engine = request.engine.id,
                timestamp = System.currentTimeMillis()
            ),
            fallbackEngine = fallback
        )
    }

    fun resolveQuotaFailover(approved: Boolean) {
        val request = _quotaFailoverPrompt.value ?: return
        _quotaFailoverPrompt.value = null
        if (!approved) return
        // No joining a global job any more: the fallback queues if it's busy.
        retryErrorMessage(request.failedMessage, withEngine = request.fallbackEngine)
    }

    fun requestGroupSummary() {
        val convId = _currentConversationId.value ?: return
        if (selectedEngine.value != AiEngine.GROUP) return

        val keyed = AiEngine.individualEngines.filter { securePreferences.hasKeyForEngine(it) }
        val summarizerEngine = keyed.firstOrNull { !engineWork.containsKey(it) }
            ?: keyed.firstOrNull()
            ?: AiEngine.GEMINI

        viewModelScope.launch {
            if (!securePreferences.hasKeyForEngine(summarizerEngine)) {
                setConfusion(summarizerEngine, ChatErrorType.NO_KEY)
                repository.insertErrorMessage(
                    conversationId = convId,
                    errorText = "ما كانش مفتاح محرك واحد على الأقل، فما يقدر حتى واحد يلخّص النقاش.",
                    errorType = ChatErrorType.NO_KEY,
                    failedPrompt = null,
                    failedImagePath = null,
                    engine = summarizerEngine
                )
                return@launch
            }
            val userMessageId = repository.insertUserMessage(
                convId, "📋 طلب ملخص متفق عليه", null, AiEngine.GROUP
            )
            submitChatRequest(
                ChatRequest(
                    conversationId = convId,
                    engine = summarizerEngine,
                    baseSystemPrompt = "أنت ${summarizerEngine.displayName}، وتلخّص النقاش اللي صار بين Gemini وGroq وOpenRouter وCohere في هذي المحادثة الجماعية. الرسائل معلّمة باسم صاحبها: [ميدو] هو المستخدم، وكل محرك باسمو. اعطي ملخصاً واضحاً بالعربية: النقاط المتفق عليها، والخلافات اللي بقات مع اسم كل واحد وموقفو، وبعدها التوصيات العملية. ما تخترعش اتفاق ما صراش.",
                    label = "يلخّص النقاش…",
                    failedPrompt = null,
                    failedImagePath = null,
                    cutoffUserMessageId = userMessageId,
                    allowFailover = false
                )
            )
        }
    }

    // ---------------------------------------------------------------------
    // Group discussion
    // ---------------------------------------------------------------------

    /** Exactly one more discussion round over the current transcript, then it stops. */
    fun continueGroupDiscussion() {
        val convId = _currentConversationId.value ?: return
        if (selectedEngine.value != AiEngine.GROUP || _isDiscussionRunning.value) return
        viewModelScope.launch {
            val current = repository.getMessagesOnce(convId)
            val latestUser = current.lastOrNull { it.role == ChatRepository.ROLE_USER }
                ?: return@launch
            if (current.none {
                    it.role == ChatRepository.ROLE_MODEL && it.content.isNotBlank()
                }
            ) {
                return@launch
            }
            if (_isDiscussionRunning.value) return@launch
            submitDiscussion(
                DiscussionRequest(
                    conversationId = convId,
                    cutoffUserMessageId = latestUser.id,
                    answerRound = false,
                    discussionRounds = 1,
                    isContinue = true
                )
            )
        }
    }

    private fun submitDiscussion(request: DiscussionRequest) {
        if (_isDiscussionRunning.value) {
            discussionQueue.add(request)
            return
        }
        startDiscussion(request)
    }

    private fun startDiscussion(request: DiscussionRequest) {
        _isDiscussionRunning.value = true
        discussionConversationId = request.conversationId
        refreshActivities()
        discussionJob = viewModelScope.launch {
            try {
                runDiscussion(request)
            } finally {
                _isDiscussionRunning.value = false
                _groupRoundInfo.value = null
                discussionJob = null
                discussionConversationId = null
                refreshActivities()
                // stopDiscussion clears the queue before cancelling, so a
                // stopped sequence never restarts a queued one by surprise.
                discussionQueue.firstOrNull()?.let { next ->
                    discussionQueue.removeAt(0)
                    startDiscussion(next)
                }
            }
        }
    }

    private suspend fun runDiscussion(request: DiscussionRequest) {
        val convId = request.conversationId
        // Failed, keyless or stopped by Mido: out for the rest of this sequence.
        val out = mutableSetOf<AiEngine>()
        val noted = mutableSetOf<AiEngine>()

        suspend fun noteOnce(engine: AiEngine, text: String, type: ChatErrorType) {
            if (!noted.add(engine)) return
            repository.insertErrorMessage(
                conversationId = convId,
                errorText = text,
                errorType = type,
                failedPrompt = null,
                failedImagePath = null,
                engine = engine
            )
        }

        val rounds = mutableListOf<Boolean>()
        if (request.answerRound) rounds.add(true)
        repeat(request.discussionRounds.coerceAtLeast(0)) { rounds.add(false) }

        var discussionIndex = 0
        for (isAnswerRound in rounds) {
            if (!isAnswerRound) discussionIndex++
            // Round 1 is one shared snapshot ending at Mido's message, so the
            // four answers are genuinely independent. Discussion turns reload
            // the transcript instead, which is how an engine sees the replies
            // its colleagues gave earlier in the same round.
            val answerSnapshot = if (isAnswerRound) {
                boundedTranscript(
                    repository.getMessagesOnce(convId)
                        .filter { it.id <= request.cutoffUserMessageId }
                )
            } else {
                null
            }

            for (engine in AiEngine.individualEngines) {
                if (engine in out) continue
                _groupRoundInfo.value = when {
                    isAnswerRound -> "جولة الإجابة • دور: ${engine.displayName}"
                    request.isContinue -> "جولة نقاش إضافية • دور: ${engine.displayName}"
                    else -> "جولة النقاش $discussionIndex من ${request.discussionRounds} • دور: ${engine.displayName}"
                }

                if (!securePreferences.hasKeyForEngine(engine)) {
                    out.add(engine)
                    setConfusion(engine, ChatErrorType.NO_KEY)
                    noteOnce(
                        engine,
                        "${engine.displayName} ما شاركش: ما عندوش مفتاح في الإعدادات. الباقين يكملو بلا بيه.",
                        ChatErrorType.NO_KEY
                    )
                    continue
                }
                // Busy on its own task or a chat turn. It sits this round out
                // rather than answering twice at once under one name, and it
                // can rejoin a later round if it has finished by then.
                if (engineWork.containsKey(engine)) {
                    noteOnce(
                        engine,
                        "${engine.displayName} مشغول بمهمتو، ما شاركش في هذي الجولة.",
                        ChatErrorType.API_ERROR
                    )
                    continue
                }

                val history = answerSnapshot
                    ?: transcriptFor(convId, request.cutoffUserMessageId)
                val claimed = registerWork(
                    engine,
                    EngineWork(
                        kind = WorkKind.DISCUSSION,
                        conversationId = convId,
                        label = if (isAnswerRound) "يجاوب ميدو…" else "يناقش زملاءو…",
                        startedAt = System.currentTimeMillis(),
                        fileAnalysis = engine == AiEngine.GEMINI &&
                            history.any { !it.imagePath.isNullOrBlank() }
                    )
                )
                if (!claimed) continue
                _activeSpeakingEngine.value = engine
                refreshActivities()

                var outcome: TurnOutcome? = null
                var stoppedByMido = false
                try {
                    coroutineScope {
                        // The turn is its own job so the per-engine stop button
                        // cancels this engine's OkHttp call through awaitClose
                        // without killing the whole discussion.
                        val turn = async {
                            streamReply(
                                conversationId = convId,
                                engine = engine,
                                systemPrompt = buildEnrichedSystemPrompt(
                                    groupSystemPrompt(engine, answerRound = isAnswerRound)
                                ),
                                history = history
                            )
                        }
                        engineJobs[engine] = turn
                        outcome = try {
                            turn.await()
                        } catch (e: CancellationException) {
                            if (!isActive) throw e
                            stoppedByMido = true
                            null
                        }
                    }
                } finally {
                    unregisterWork(engine)
                }

                if (stoppedByMido) {
                    out.add(engine)
                    noteOnce(
                        engine,
                        "وقفت ${engine.displayName} في هذي الجولة، فما يكملش النقاش. الباقين يكملو.",
                        ChatErrorType.API_ERROR
                    )
                }
                outcome?.takeIf { !it.succeeded }?.let { failure ->
                    out.add(engine)
                    noteOnce(
                        engine,
                        "${engine.displayName} ما قدرش يكمّل: ${failure.errorMessage} ما نبدلوهش بمحرك آخر، لأن البديل حيهدر باسم غلط. الباقين يكملو.",
                        failure.errorType ?: ChatErrorType.API_ERROR
                    )
                }
                processQueue(engine)
                // Short on purpose: nobody holds the turn during this gap, so a
                // long one would show all four back at normal between speakers.
                delay(200L)
            }
        }
    }

    private fun soloSystemPrompt(engine: AiEngine): String =
        "${_activeMode.value.systemPrompt} أنت ${engine.displayName} داخل تطبيق MIDO AI، والمستخدم اسمو ميدو."

    private fun groupSystemPrompt(
        engine: AiEngine,
        answerRound: Boolean,
        targeted: Boolean = false
    ): String {
        val colleagues = AiEngine.individualEngines
            .filter { it != engine }
            .joinToString(" و") { it.displayName }
        val turnInstruction = when {
            targeted ->
                "ميدو وجّهلك السؤال هذا وحدك داخل النقاش الجماعي، فجاوبو مباشرة. تقدر تشير لما قالوه زملاؤك بالاسم إذا يفيد، بصح ما تهدرش باسمهم."
            answerRound ->
                "هذي جولة الإجابة: زملاؤك يجاوبوا على نفس الرسالة في نفس الوقت وانت ما شفتش ردودهم عليها. جاوب ميدو مباشرة برأيك انت، بلا ما تخمّن واش قالوا وبلا ما تكتب ردود في بلاصتهم."
            else ->
                "هذي جولة نقاش: قدامك ردود زملاؤك كاملة. لازم ترد على زميل واحد على الأقل بالاسم — وافقو، اختلف معاه، صحّحلو نقطة، ولا ابني على كلامو — واذكر النقطة بعينها بدل الكلام العام. ما تعاودش إجابتك الأولى ولا تعاود واش قالوه، وإذا غيّرت رأيك قولها صراحة وعلاش. اختم بما يفيد ميدو عملياً."
        }
        return "${_activeMode.value.systemPrompt} " +
            "أنت ${engine.displayName}، واحد من أربعة محركات في محادثة جماعية داخل تطبيق MIDO AI. زملاؤك هم $colleagues، والمستخدم اسمو ميدو. " +
            "النص اللي يوصلك معلّم باسم صاحب كل رسالة: [ميدو] هو المستخدم، وكل محرك معلّم باسمو بين قوسين، أما رسائلك انت فتوصلك كدورك بلا اسم. " +
            "خاطب زملاؤك بأسمائهم كي ترد عليهم، وما تتكلمش باسم محرك آخر ولا توقّع باسمك في أول الرد لأن التطبيق يعلّمو وحدو. " +
            "خليك مختصر ومفيد، لأن ثلاثة آخرين حيهدرا بعدك وحصة كل واحد مجانية ومحدودة. " +
            turnInstruction
    }

    // ---------------------------------------------------------------------
    // Assigned tasks
    // ---------------------------------------------------------------------

    /**
     * Gives one engine a real request of its own. It streams into its own
     * labelled message in the current chat, so Mido can keep talking to the
     * others and the result still lands under the name that did it. Returns
     * false without changing anything when the engine is busy, because a busy
     * engine can't take a second task.
     *
     * This is an engine request, not a computer: no Actions runner exists, so
     * the prompt says so and nothing here pretends to run code or search.
     */
    fun assignTaskToEngine(engine: AiEngine, task: String): Boolean =
        startAssignedTask(engine, task.trim(), null)

    /** The composer's task chips: same thing, but it takes the text and attachment. */
    fun assignComposerTask(engine: AiEngine): Boolean {
        val text = _composerText.value.trim()
        val attachment = _pendingImagePath.value
        if (text.isEmpty() && attachment == null) return false
        if (engineWork.containsKey(engine)) return false
        // The composer says file analysis is Gemini-only and disables the
        // others; this guard keeps the text intact if it is called anyway.
        if (attachment != null && engine != AiEngine.GEMINI) return false
        val started = startAssignedTask(engine, text, attachment)
        if (started) {
            _composerText.value = ""
            _pendingImagePath.value = null
            clearTyping()
            refreshActivities()
        }
        return started
    }

    private fun startAssignedTask(engine: AiEngine, task: String, attachment: String?): Boolean {
        if (!engine.isSingleEngine || (task.isBlank() && attachment == null)) return false
        val displayTask = task.ifBlank { "حلّل المرفق واعطيني أهم ما فيه." }
        val claimed = registerWork(
            engine,
            EngineWork(
                kind = WorkKind.TASK,
                conversationId = _currentConversationId.value ?: 0L,
                label = "يخدم على مهمة: " + displayTask.replace("\n", " ").take(48) + "…",
                startedAt = System.currentTimeMillis(),
                fileAnalysis = engine == AiEngine.GEMINI && attachment != null
            )
        )
        if (!claimed) return false

        val chatEngine = selectedEngine.value
        engineJobs[engine] = viewModelScope.launch {
            try {
                val convId = ensureConversation(displayTask)
                engineWork[engine]?.let { engineWork[engine] = it.copy(conversationId = convId) }
                val taskMessageId = repository.insertUserMessage(
                    conversationId = convId,
                    text = "📌 مهمة لـ ${engine.displayName}:\n$displayTask",
                    imagePath = attachment,
                    engine = chatEngine
                )

                if (attachment != null && engine != AiEngine.GEMINI) {
                    setConfusion(engine, ChatErrorType.API_ERROR)
                    repository.insertErrorMessage(
                        conversationId = convId,
                        errorText = "تحليل الصور وملفات PDF عند Gemini برك، فما بعتش المهمة لـ ${engine.displayName}. اعطيها لـ Gemini.",
                        errorType = ChatErrorType.API_ERROR,
                        failedPrompt = null,
                        failedImagePath = null,
                        engine = engine
                    )
                    return@launch
                }
                if (!securePreferences.hasKeyForEngine(engine)) {
                    setConfusion(engine, ChatErrorType.NO_KEY)
                    repository.insertErrorMessage(
                        conversationId = convId,
                        errorText = "ما كانش مفتاح ${engine.displayName} في الإعدادات، فما قدرش يبدأ المهمة.",
                        errorType = ChatErrorType.NO_KEY,
                        failedPrompt = displayTask,
                        failedImagePath = attachment,
                        engine = engine
                    )
                    return@launch
                }

                val base = "${_activeMode.value.systemPrompt} " +
                    "أنت ${engine.displayName} داخل تطبيق MIDO AI. ميدو عطاك مهمة وحدك، وهي آخر رسالة معلّمة «📌 مهمة لـ ${engine.displayName}»؛ ركّز عليها هي برك، وباقي المحادثة سياق يفيدك إذا احتجتو. " +
                    "اعطي نتيجة كاملة قابلة للاستعمال مباشرة: الكود كاملاً في كتل Markdown، والمراجعة بنقاط محددة، والتحليل بخلاصة وبعدها التفاصيل. " +
                    "ما عندكش حاسوب ولا إنترنت في هذي المهمة، فما تدّعيش بلي نفّذت كود ولا قلبت في الويب ولا فتحت رابط؛ إذا المهمة تحتاج هذا، قولها صراحة واعطي أحسن ما تقدر بلا بيه."
                val outcome = streamReply(
                    conversationId = convId,
                    engine = engine,
                    systemPrompt = buildEnrichedSystemPrompt(base),
                    history = transcriptFor(convId, taskMessageId)
                )
                if (!outcome.succeeded) {
                    repository.insertErrorMessage(
                        conversationId = convId,
                        errorText = "مهمة ${engine.displayName} ما كملتش: ${outcome.errorMessage}",
                        errorType = outcome.errorType ?: ChatErrorType.API_ERROR,
                        failedPrompt = displayTask,
                        failedImagePath = attachment,
                        engine = engine
                    )
                }
            } finally {
                unregisterWork(engine)
                processQueue(engine)
            }
        }
        return true
    }

    // ---------------------------------------------------------------------
    // Streaming, transcript budget and the laugh marker
    // ---------------------------------------------------------------------

    /**
     * One engine request into its own placeholder. Cancellation reaches the
     * OkHttp call through the client's awaitClose, and the placeholder is
     * always settled, including when Mido stops it before the first token —
     * the old solo path left that one streaming forever.
     */
    private suspend fun streamReply(
        conversationId: Long,
        engine: AiEngine,
        systemPrompt: String,
        history: List<MessageEntity>
    ): TurnOutcome {
        val placeholderId = repository.insertModelPlaceholder(conversationId, engine)
        val buffer = StringBuilder()
        var outcome = TurnOutcome()

        // A person's own key always wins, so nobody who set one up notices
        // any change. Only an engine without a key falls back to the server
        // token, and only for the account that redeemed the code.
        val ownKey = securePreferences.getApiKey(engine)
        val session = if (ownKey.isNullOrBlank() && ServerConfig.isConfigured) {
            securePreferences.serverSessionFor(currentUserId)?.takeIf { it.allows(engine.id) }
        } else null
        val apiKey = ownKey?.takeIf { it.isNotBlank() } ?: session?.token
        val serverBaseUrl = session?.let { ServerConfig.WORKER_BASE_URL }
        val modelId = securePreferences.getModelForEngine(engine)
        val flow = if (engine == AiEngine.GEMINI) {
            geminiClient.streamChat(
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                history = history,
                temperature = temperature.value,
                serverBaseUrl = serverBaseUrl
            )
        } else {
            openAiClient.streamChat(
                engine = engine,
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                history = history,
                temperature = temperature.value,
                serverBaseUrl = serverBaseUrl
            )
        }
        securePreferences.recordEngineRequest(engine)

        try {
            flow.collect { event ->
                when (event) {
                    is StreamEvent.Delta -> {
                        buffer.append(event.text)
                        markFirstToken(engine)
                        _talkTokenSequence.value++
                        repository.updateModelMessage(
                            placeholderId, visibleReply(buffer.toString()), true
                        )
                    }
                    is StreamEvent.Completed ->
                        securePreferences.addEstimatedTokens(event.totalTokens)
                    is StreamEvent.Error -> outcome = TurnOutcome(event.type, event.message)
                }
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                val partial = visibleReply(buffer.toString(), final = true)
                if (partial.isBlank() || partial.trim().equals("null", ignoreCase = true)) {
                    repository.deleteMessage(placeholderId)
                } else {
                    repository.updateModelMessage(
                        placeholderId, "$partial\n\n[وقّفت الرد هنا]", false
                    )
                }
            }
            throw e
        } catch (e: Exception) {
            outcome = TurnOutcome(
                ChatErrorType.API_ERROR,
                "انقطع الرد قبل اكتماله: ${e.localizedMessage ?: "خطأ غير متوقع"}"
            )
        }

        val visible = visibleReply(buffer.toString(), final = true)
        val empty = visible.isBlank() || visible.trim().equals("null", ignoreCase = true)
        if (outcome.succeeded && empty) {
            outcome = TurnOutcome(
                ChatErrorType.API_ERROR,
                "${engine.displayName} رجّع رد فارغ. جرّب مرة أخرى، وإذا عاودها شوف اسم النموذج في الإعدادات."
            )
        }
        if (empty) {
            repository.deleteMessage(placeholderId)
        } else {
            repository.updateModelMessage(placeholderId, visible, false)
        }
        if (outcome.succeeded) {
            if (isPlayfulReply(buffer.toString())) triggerLaugh(engine)
        } else {
            setConfusion(engine, outcome.errorType ?: ChatErrorType.API_ERROR)
        }
        return outcome
    }

    /**
     * Strips the hidden laugh marker before display and storage. While tokens
     * are still arriving it also holds back a partial marker at the end, so
     * «[[MIDO_» never flashes on screen.
     */
    private fun visibleReply(raw: String, final: Boolean = false): String {
        var text = raw.replace(LAUGH_MARKER, "")
        if (!final) {
            val longest = minOf(LAUGH_MARKER.length - 1, text.length)
            for (length in longest downTo 1) {
                if (text.endsWith(LAUGH_MARKER.substring(0, length))) {
                    text = text.dropLast(length)
                    break
                }
            }
        }
        return text.trimEnd()
    }

    /** The marker, or laughter actually written in the reply. No extra API call. */
    private fun isPlayfulReply(raw: String): Boolean =
        raw.contains(LAUGH_MARKER) || LAUGHTER_REGEX.containsMatchIn(raw)

    private suspend fun transcriptFor(
        conversationId: Long,
        cutoffUserMessageId: Long
    ): List<MessageEntity> = boundedTranscript(
        repository.getMessagesOnce(conversationId).filter {
            it.role != ChatRepository.ROLE_USER || it.id <= cutoffUserMessageId
        }
    )

    /**
     * Builds the prompt history from a budget instead of the whole chat.
     * Mido's latest message and everything after it always travel; earlier
     * turns fill what's left of roughly 12,000 characters newest-first. A long
     * exchange shrinks the per-message cap rather than dropping a colleague,
     * because a discussion where one engine silently disappears is worse than
     * one where its reply is truncated. The database keeps the full text, and
     * only the newest attachment is re-encoded.
     */
    private fun boundedTranscript(all: List<MessageEntity>): List<MessageEntity> {
        val usable = all.filter {
            (it.role == ChatRepository.ROLE_USER || it.role == ChatRepository.ROLE_MODEL) &&
                !it.isStreaming &&
                (it.content.isNotBlank() || !it.imagePath.isNullOrBlank()) &&
                !it.content.trim().equals("null", ignoreCase = true)
        }
        if (usable.isEmpty()) return usable

        val latestUserIndex = usable.indexOfLast { it.role == ChatRepository.ROLE_USER }
        val mandatoryRaw = if (latestUserIndex >= 0) {
            usable.subList(latestUserIndex, usable.size)
        } else {
            usable.takeLast(1)
        }
        val earlierRaw = if (latestUserIndex >= 0) {
            usable.subList(0, latestUserIndex)
        } else {
            usable.dropLast(1)
        }

        val modelCount = mandatoryRaw.count { it.role == ChatRepository.ROLE_MODEL }
        val userChars = mandatoryRaw
            .filter { it.role == ChatRepository.ROLE_USER }
            .sumOf { it.content.length.coerceAtMost(PROMPT_MESSAGE_CAP) }
        val modelCap = if (modelCount == 0) {
            PROMPT_MESSAGE_CAP
        } else {
            ((PROMPT_TRANSCRIPT_BUDGET - userChars) / modelCount)
                .coerceIn(PROMPT_MESSAGE_FLOOR, PROMPT_MESSAGE_CAP)
        }
        val mandatory = mandatoryRaw.map {
            capForPrompt(
                it,
                if (it.role == ChatRepository.ROLE_MODEL) modelCap else PROMPT_MESSAGE_CAP
            )
        }

        var budget = PROMPT_TRANSCRIPT_BUDGET - mandatory.sumOf { it.content.length }
        val earlier = mutableListOf<MessageEntity>()
        var droppedOlder = false
        for (message in earlierRaw.asReversed()) {
            val capped = capForPrompt(message, PROMPT_MESSAGE_CAP)
            if (capped.content.length <= budget) {
                earlier.add(capped)
                budget -= capped.content.length
            } else {
                droppedOlder = true
            }
        }
        earlier.reverse()

        var result = earlier + mandatory
        val latestAttachmentId = result.lastOrNull { !it.imagePath.isNullOrBlank() }?.id
        result = result.map {
            if (it.id == latestAttachmentId) it else it.copy(imagePath = null)
        }
        if (droppedOlder) {
            result = listOf(
                MessageEntity(
                    conversationId = usable.first().conversationId,
                    role = ChatRepository.ROLE_USER,
                    content = "[ملاحظة من التطبيق: حُذفت رسائل أقدم من هذا النص باش يبقى الطلب في حدود معقولة. اللي تحت هو أحدث ما يهم، فما تدّعيش بلي شفت اللي تحذف.]",
                    engine = null,
                    timestamp = 0L
                )
            ) + result
        }
        return result
    }

    private fun capForPrompt(message: MessageEntity, cap: Int): MessageEntity =
        if (message.content.length <= cap) {
            message
        } else {
            message.copy(
                content = message.content.take(cap) +
                    "\n…[مختصرة في هذا الطلب برك، والكاملة محفوظة عند ميدو]"
            )
        }

    // ---------------------------------------------------------------------
    // Retry, stopping and launch cleanup
    // ---------------------------------------------------------------------

    fun retryErrorMessage(errorMessage: MessageEntity, withEngine: AiEngine? = null) {
        val convId = errorMessage.conversationId
        val requested = withEngine
            ?: errorMessage.engine?.let { AiEngine.fromId(it) }
            ?: selectedEngine.value
        val targetEngine = if (requested.isSingleEngine) requested else AiEngine.GEMINI
        _lastErrorType.value = null

        viewModelScope.launch {
            repository.deleteMessage(errorMessage.id)
            val conversation = repository.getConversation(convId)
            val inGroup = conversation?.engine == AiEngine.GROUP.id
            val history = repository.getMessagesOnce(convId)
            val hasUserPromptAlready = history.lastOrNull()?.role == ChatRepository.ROLE_USER
            var cutoff = Long.MAX_VALUE
            if (!hasUserPromptAlready &&
                (!errorMessage.failedPrompt.isNullOrBlank() || errorMessage.failedImagePath != null)
            ) {
                cutoff = repository.insertUserMessage(
                    conversationId = convId,
                    text = errorMessage.failedPrompt.orEmpty(),
                    imagePath = errorMessage.failedImagePath,
                    engine = if (inGroup) AiEngine.GROUP else selectedEngine.value
                )
            }
            if (!securePreferences.hasKeyForEngine(targetEngine)) {
                setConfusion(targetEngine, ChatErrorType.NO_KEY)
                repository.insertErrorMessage(
                    conversationId = convId,
                    errorText = "ما كانش مفتاح ${targetEngine.displayName} في الإعدادات، فما قدرناش نعاودوا المحاولة.",
                    errorType = ChatErrorType.NO_KEY,
                    failedPrompt = errorMessage.failedPrompt,
                    failedImagePath = errorMessage.failedImagePath,
                    engine = targetEngine
                )
                return@launch
            }
            submitChatRequest(
                ChatRequest(
                    conversationId = convId,
                    engine = targetEngine,
                    baseSystemPrompt = if (inGroup) {
                        groupSystemPrompt(targetEngine, answerRound = false, targeted = true)
                    } else {
                        soloSystemPrompt(targetEngine)
                    },
                    label = "يعاود المحاولة…",
                    failedPrompt = errorMessage.failedPrompt,
                    failedImagePath = errorMessage.failedImagePath,
                    cutoffUserMessageId = cutoff,
                    allowFailover = !inGroup
                )
            )
        }
    }

    /** Cancels only this engine's job, whether it's a task, a turn or a chat reply. */
    fun stopEngineTask(engine: AiEngine) {
        engineJobs[engine]?.cancel()
    }

    fun stopDiscussion() {
        discussionQueue.clear()
        discussionJob?.cancel()
    }

    /**
     * The composer's stop: the discussion and the chat replies, plus anything
     * queued behind them. Assigned tasks keep running on purpose — they have
     * their own per-engine stop buttons, and killing a task Mido set going
     * because he stopped a discussion would be a surprise.
     */
    fun stopStreaming() {
        stopDiscussion()
        chatQueues.clear()
        engineWork.filterValues { it.kind == WorkKind.CHAT }.keys.toList()
            .forEach { engineJobs[it]?.cancel() }
        _quotaFailoverPrompt.value = null
    }

    private fun stopAllWork() {
        stopDiscussion()
        chatQueues.clear()
        engineJobs.values.toList().forEach { it.cancel() }
    }

    /** Deleting a chat stops the work in that chat and leaves the rest alone. */
    private fun cancelWorkInConversation(conversationId: Long) {
        discussionQueue.removeAll { it.conversationId == conversationId }
        if (discussionConversationId == conversationId) discussionJob?.cancel()
        chatQueues.values.forEach { queue ->
            queue.removeAll { it.conversationId == conversationId }
        }
        engineWork.filterValues { it.conversationId == conversationId }.keys.toList()
            .forEach { engineJobs[it]?.cancel() }
    }

    /**
     * A task that died with the process must not leave a message streaming
     * forever. ChatDao has no query for this and that file isn't mine to edit
     * in this pass, so the discovery is one read-only SQL query and every write
     * goes back through the repository, which keeps Room's flows honest. A DAO
     * query should replace the SELECT when someone next owns that file.
     */
    private fun markStaleStreamingMessages() {
        viewModelScope.launch {
            try {
                val stale = withContext(Dispatchers.IO) {
                    val found = mutableListOf<MessageEntity>()
                    database.openHelper.writableDatabase.query(
                        "SELECT id, conversationId, content, engine FROM messages WHERE isStreaming = 1"
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            found.add(
                                MessageEntity(
                                    id = cursor.getLong(0),
                                    conversationId = cursor.getLong(1),
                                    role = ChatRepository.ROLE_MODEL,
                                    content = cursor.getString(2).orEmpty(),
                                    engine = if (cursor.isNull(3)) null else cursor.getString(3),
                                    isStreaming = true
                                )
                            )
                        }
                    }
                    found
                }
                for (message in stale) {
                    val engine = AiEngine.fromId(message.engine)
                        .takeIf { it.isSingleEngine } ?: AiEngine.GEMINI
                    val latestUser = repository.getMessagesOnce(message.conversationId)
                        .filter { it.role == ChatRepository.ROLE_USER && it.id < message.id }
                        .lastOrNull()
                    if (message.content.isBlank()) {
                        repository.deleteMessage(message.id)
                    } else {
                        repository.updateModelMessage(
                            message.id,
                            message.content + "\n\n⚠️ انقطع الرد هنا، لأن التطبيق تسكّر وهو يخدم.",
                            false
                        )
                    }
                    repository.insertErrorMessage(
                        conversationId = message.conversationId,
                        errorText = "خدمة ${engine.displayName} توقفت في النص لأن التطبيق تسكّر، فما خلّيناهاش معلّقة كأنها ما زالت تكتب. تقدر تعاود المحاولة.",
                        errorType = ChatErrorType.API_ERROR,
                        failedPrompt = latestUser?.content,
                        failedImagePath = latestUser?.imagePath,
                        engine = engine
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Cleanup must never stop the app opening.
            }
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

    fun prepareForManualUpdate() {
        // Nothing is wiped here. If the owner cancels the install, their keys
        // are still on the phone; if they do reinstall, the encrypted cloud
        // vault brings them back once they enter their passphrase.
        stopAllWork()
    }

    fun clearLocalSessionOnSignOut() {
        stopAllWork()
        voiceInputManager.stopListening()
        // Keys and passphrase go, and so does "setup done". Otherwise the
        // next person signing in on this phone lands in an empty chat with
        // no key entry at all. The same person coming back just signs in
        // and unlocks; their cloud keys skip the wizard on their own.
        securePreferences.clearApiKeysOnly()
        securePreferences.vaultPromptDeclined = false
        securePreferences.setOnboardingCompleted(false)
        _vaultPrompt.value = null
    }

    /**
     * Settings follow the account the way keys do, minus the encryption:
     * there's nothing secret in a stage size. Newer wins, so a reinstall
     * restores and a phone already in use doesn't get rolled back.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private suspend fun syncSettingsWithAccount() {
        val uid = currentUserId ?: return
        val repo = userKeysRepository ?: return
        val prefs = securePreferences
        repo.fetchSettings(uid).getOrNull()?.let { cloud ->
            if (cloud.updatedAtMillis > prefs.settingsUpdatedAt()) {
                prefs.applyCloudSettings(cloud.updatedAtMillis) {
                    if (cloud.selectedEngine.isNotBlank()) setSelectedEngine(AiEngine.fromId(cloud.selectedEngine))
                    setStageSizeRatio(cloud.stageSizeRatio.toFloat().coerceIn(0.2f, 0.8f))
                    setCharacterAnimationEnabled(cloud.characterAnimationEnabled)
                    setReduceMotionSetting(cloud.reduceMotion)
                    setTemperature(cloud.temperature.toFloat().coerceIn(0f, 2f))
                    setLanguageDialect(LanguageDialect.fromName(cloud.languageDialect))
                    setDiscussionRounds(cloud.discussionRounds.toInt())
                    listOf(
                        AiEngine.GEMINI to cloud.geminiModel, AiEngine.GROQ to cloud.groqModel,
                        AiEngine.OPENROUTER to cloud.openRouterModel, AiEngine.COHERE to cloud.cohereModel
                    ).forEach { (e, m) -> if (m.isNotBlank()) setModelForEngine(e, m) }
                    setThemeMode(AppThemeMode.fromName(cloud.themeMode))
                    setAccentColor(AppAccentColor.fromName(cloud.accentColor))
                    setFontScale(AppFontScale.fromName(cloud.fontScale))
                }
            }
        }
        // First run on an account with no settings yet: save what's here.
        if (prefs.settingsUpdatedAt() == 0L) pushSettings(uid, repo)
        prefs.settingsRevision.drop(1).debounce(800L).collect { pushSettings(uid, repo) }
    }

    private suspend fun pushSettings(uid: String, repo: UserKeysRepository) {
        val p = securePreferences
        repo.saveSettings(uid, UserSettings(
            userId = uid,
            selectedEngine = p.selectedEngine.value.id,
            stageSizeRatio = p.stageSizeRatio.value.toDouble(),
            characterAnimationEnabled = p.characterAnimationEnabled.value,
            reduceMotion = p.reduceMotionSetting.value,
            temperature = p.temperature.value.toDouble(),
            languageDialect = p.languageDialect.value.name,
            discussionRounds = p.discussionRounds.value.toLong(),
            geminiModel = p.getModelForEngine(AiEngine.GEMINI),
            groqModel = p.getModelForEngine(AiEngine.GROQ),
            openRouterModel = p.getModelForEngine(AiEngine.OPENROUTER),
            cohereModel = p.getModelForEngine(AiEngine.COHERE),
            themeMode = p.themeMode.value.name,
            accentColor = p.accentColor.value.name,
            fontScale = p.fontScale.value.name,
            updatedAtMillis = p.settingsUpdatedAt().takeIf { it > 0 } ?: System.currentTimeMillis()
        ))
    }

    fun saveAndSyncApiKey(engine: AiEngine, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearAndSyncApiKey(engine)
            return
        }
        securePreferences.saveApiKey(engine, trimmed)
        val uid = currentUserId ?: return
        val repo = userKeysRepository ?: return
        val crypto = vaultCrypto()
        if (crypto == null) {
            // Local only until the owner sets a passphrase. Never upload plain.
            // During first setup the wizard asks as its last step, so a dialog
            // mustn't pop up in the middle of entering keys.
            if (!securePreferences.vaultPromptDeclined && hasCompletedOnboarding.value) {
                _vaultPrompt.value = VaultPrompt.Create
            }
            return
        }
        viewModelScope.launch {
            _accountSyncState.value = AccountSyncState.Syncing
            val result = repo.saveKey(uid, engine, trimmed, crypto)
            _accountSyncState.value = if (result.isSuccess) {
                AccountSyncState.Saved
            } else {
                AccountSyncState.Error("حُفظ المفتاح محلياً لكن تعذّرت المزامنة مع حسابك.")
            }
        }
    }

    fun clearAndSyncApiKey(engine: AiEngine) {
        securePreferences.clearApiKey(engine)
        val uid = currentUserId ?: return
        val repo = userKeysRepository ?: return
        viewModelScope.launch {
            _accountSyncState.value = AccountSyncState.Syncing
            val result = repo.clearKey(uid, engine)
            _accountSyncState.value = if (result.isSuccess) {
                AccountSyncState.Saved
            } else {
                AccountSyncState.Error("أُزيل المفتاح محلياً لكن تعذّر تحديث النسخة السحابية.")
            }
        }
    }

    fun clearAllApiKeysAndSync() {
        stopStreaming()
        securePreferences.clearApiKeysOnly()
        val uid = currentUserId ?: return
        val repo = userKeysRepository ?: return
        viewModelScope.launch {
            _accountSyncState.value = AccountSyncState.Syncing
            val result = repo.clearAllKeys(uid)
            _accountSyncState.value = if (result.isSuccess) {
                AccountSyncState.Saved
            } else {
                AccountSyncState.Error("مُسحت المفاتيح محلياً لكن تعذّر مسحها من حسابك.")
            }
        }
    }

    fun submitVaultPassphrase(passphrase: String) {
        _accountCheckPending.value = true
        securePreferences.saveVaultPassphrase(passphrase)
        _vaultPrompt.value = null
        securePreferences.vaultPromptDeclined = false
        viewModelScope.launch { syncAndRestoreKeysFromCloud(afterUpdate = false) }
    }

    fun skipVaultPrompt() {
        _vaultPrompt.value = null
        securePreferences.vaultPromptDeclined = true
        _accountSyncState.value = AccountSyncState.Idle
    }

    /** Forgotten passphrase: the encrypted cloud copy can't be opened by anyone,
     *  so it goes, and the owner enters their keys again under a new passphrase. */
    fun resetVaultAfterForgottenPassphrase() {
        val uid = currentUserId ?: return
        val repo = userKeysRepository ?: return
        securePreferences.clearVaultPassphrase()
        securePreferences.vaultPromptDeclined = false
        _vaultPrompt.value = null
        _accountCheckPending.value = true
        viewModelScope.launch {
            repo.clearAllKeys(uid)
            _accountCheckPending.value = false
            _vaultPrompt.value = VaultPrompt.Create
        }
    }

    /** Ciphertext only, made on this phone and never uploaded. Null if not
     *  signed in, no keys yet, or the chosen code is too short. */
    fun buildEncryptedKeyFile(code: String): String? {
        if (currentUserId == null) return null
        val keys = AiEngine.keyEntryEngines.mapNotNull { engine ->
            securePreferences.getApiKey(engine)?.let { engine to it }
        }.toMap()
        return runCatching { KeyFile.export(keys, code) }.getOrNull()
    }

    /** Validates the whole file first, so a wrong code changes nothing.
     *  Imported keys go through saveAndSyncApiKey, which re-encrypts them
     *  with this person's own passphrase before anything reaches their
     *  account (or asks them to set one). Returns how many landed. */
    fun importEncryptedKeyFile(text: String, code: String): Int? {
        if (currentUserId == null) return null
        val keys = runCatching { KeyFile.import(text, code) }.getOrNull() ?: return null
        keys.forEach { (engine, key) -> saveAndSyncApiKey(engine, key) }
        return keys.size
    }

    fun manualRestoreKeysFromCloud() {
        securePreferences.vaultPromptDeclined = false
        viewModelScope.launch {
            syncAndRestoreKeysFromCloud(afterUpdate = false)
        }
    }

    private suspend fun syncAndRestoreKeysFromCloud(afterUpdate: Boolean) {
        try {
            syncAndRestoreKeys(afterUpdate)
        } finally {
            // Whatever happened, the first setup must not wait forever:
            // offline still reaches the key wizard.
            _accountCheckPending.value = false
        }
    }

    private suspend fun syncAndRestoreKeys(afterUpdate: Boolean) {
        val uid = currentUserId ?: return
        val repo = userKeysRepository ?: return
        _accountSyncState.value = AccountSyncState.Syncing
        val fetchResult = repo.fetchVault(uid)
        fetchResult.onFailure {
            _accountSyncState.value = AccountSyncState.Error("تعذّر استرجاع المفاتيح من حسابك. تحقق من الاتصال.")
            return
        }
        val rawCloud = fetchResult.getOrNull()?.toNonBlankMap().orEmpty()
        val crypto = vaultCrypto()
        val hasEncrypted = rawCloud.values.any { VaultCrypto.isEncrypted(it) }
        if (crypto == null) {
            // Encrypted keys need the owner's passphrase. Legacy plain keys or
            // local-only keys need one created before anything is uploaded.
            val hasLocal = AiEngine.keyEntryEngines.any {
                !securePreferences.getApiKey(it).isNullOrBlank()
            }
            if (!securePreferences.vaultPromptDeclined && (rawCloud.isNotEmpty() || hasLocal)) {
                _vaultPrompt.value =
                    if (hasEncrypted) VaultPrompt.Unlock() else VaultPrompt.Create
            }
            _accountSyncState.value = AccountSyncState.Idle
            return
        }
        val cloudKeys = try {
            rawCloud.mapValues { (_, v) ->
                if (VaultCrypto.isEncrypted(v)) crypto.decrypt(v) else v
            }
        } catch (e: Exception) {
            // GCM tag mismatch: wrong passphrase. Forget it and ask again.
            securePreferences.clearVaultPassphrase()
            _vaultPrompt.value = VaultPrompt.Unlock(wrongPassphrase = true)
            _accountSyncState.value = AccountSyncState.Idle
            return
        }
        var restoredCount = 0
        cloudKeys.forEach { (engine, key) ->
            if (securePreferences.getApiKey(engine) != key) {
                securePreferences.saveApiKey(engine, key)
                restoredCount++
            }
        }
        if (cloudKeys.isNotEmpty()) {
            securePreferences.setOnboardingCompleted(true)
        }

        // Back up any local keys that are not yet saved in the user's cloud vault.
        val missingInCloud = buildMap<AiEngine, String> {
            AiEngine.keyEntryEngines.forEach { engine ->
                val localKey = securePreferences.getApiKey(engine)
                if (!localKey.isNullOrBlank() &&
                    (cloudKeys[engine].isNullOrBlank() ||
                        rawCloud[engine]?.let { !VaultCrypto.isEncrypted(it) } == true)
                ) {
                    put(engine, localKey)
                }
            }
        }
        if (missingInCloud.isNotEmpty()) {
            val saveRes = repo.saveAllKeys(uid, missingInCloud, crypto)
            _accountSyncState.value = if (saveRes.isSuccess) {
                if (restoredCount > 0) AccountSyncState.Restored(restoredCount, afterUpdate) else AccountSyncState.Saved
            } else {
                AccountSyncState.Error("تعذّر حفظ المفاتيح المحلية في حسابك.")
            }
        } else {
            _accountSyncState.value = if (restoredCount > 0 || afterUpdate) {
                AccountSyncState.Restored(cloudKeys.size, afterUpdate)
            } else {
                AccountSyncState.Idle
            }
        }
    }

    private suspend fun buildEnrichedSystemPrompt(base: String): String {
        val sb = StringBuilder(base)
        sb.append("\n").append(languageDialect.value.promptInstruction)
        sb.append(
            "\n\nإذا كان ردّك هذا فيه مزاح حقيقي ولا ضحكة طبيعية — نكتة، تعليق يضحّك، مزاح مع ميدو — اختمو بالعلامة " +
                LAUGH_MARKER +
                " وحدها في آخر سطر، بلا ما تذكرها ولا تشرحها. ما تستعملهاش في الردود العادية ولا التقنية ولا الجدية، حتى لو كانت ودودة."
        )

        // Inject saved memories
        val savedNotes = repository.getMemoriesOnce()
        if (savedNotes.isNotEmpty()) {
            sb.append("\n\n[معلومات وتفضيلات يتذكرها النظام عن المستخدم]:\n")
            savedNotes.forEach { sb.append("- ").append(it.note).append("\n") }
        }
        // Enabled «الميزات» toggles steer the existing engines.
        sb.append(AiFeatures.enabledInstruction(getApplication<Application>()))
        return sb.toString()
    }

    private companion object {
        const val LAUGH_MARKER = "[[MIDO_LAUGH]]"
        // Written laughter only. A lone 😄 is just friendliness, not a laugh.
        val LAUGHTER_REGEX = Regex("😂|🤣|ه{4,}|(ها){3,}|(ha){3,}", RegexOption.IGNORE_CASE)
        const val PROMPT_TRANSCRIPT_BUDGET = 12_000
        const val PROMPT_MESSAGE_CAP = 1_500
        const val PROMPT_MESSAGE_FLOOR = 300
        const val SLOW_WAITING_MS = 1_400L
        const val CONFUSION_TIMEOUT_MS = 10_000L
        // Longer than a laugh clip needs, short enough that she is back to
        // normal by the time Mido has read the joke. The player also hands
        // back on completion, since LAUGHING doesn't loop.
        const val LAUGH_TIMEOUT_MS = 4_500L
        const val TYPING_IDLE_MS = 2_800L
    }

    val serverSession: StateFlow<ServerSession?> = securePreferences.serverSession

    fun activeServerSession(): ServerSession? =
        securePreferences.serverSessionFor(currentUserId)

    /**
     * Redeems a code with the server. The Firebase ID token proves who is
     * asking; the server verifies it and hands back a token for this account
     * only, so the code itself isn't kept on the phone.
     */
    suspend fun redeemServerCode(code: String): Result<ServerSession> {
        if (!ServerConfig.isConfigured) {
            return Result.failure(Exception("وضع السيرفر مازال ما تجهّزش في هذي النسخة."))
        }
        val user = Firebase.auth.currentUser
            ?: return Result.failure(Exception("سجّل دخولك بـ Google الأول، ومن بعد اكتب الكود."))
        val idToken = runCatching { user.getIdToken(false).await().token }.getOrNull()
            ?: return Result.failure(Exception("ما قدرتش نتحقق من حسابك ذرك. تأكد من الإنترنت وعاود جرّب."))
        return ServerModeClient().redeem(code, idToken).onSuccess { session ->
            securePreferences.saveServerSession(session)
            securePreferences.setOnboardingCompleted(true)
        }
    }

    fun leaveServerMode() = securePreferences.clearServerSession()

    /**
     * Deactivates the code for this account on the server first, then clears
     * the local session. If the server cannot be reached the session stays,
     * so the person can retry instead of believing the code was unlinked
     * while its seat is still taken.
     */
    suspend fun deactivateServerCode(): Result<Unit> {
        if (!ServerConfig.isConfigured) {
            return Result.failure(Exception("وضع السيرفر مازال ما تجهّزش في هذي النسخة."))
        }
        val session = activeServerSession()
            ?: return Result.failure(Exception("ما كانش تفعيل خدام في حسابك ذرك."))
        val user = Firebase.auth.currentUser
            ?: return Result.failure(Exception("سجّل دخولك بـ Google الأول، ومن بعد ألغي التفعيل."))
        val idToken = runCatching { user.getIdToken(false).await().token }.getOrNull()
            ?: return Result.failure(Exception("ما قدرتش نتحقق من حسابك ذرك. تأكد من الإنترنت وعاود جرّب."))
        return ServerModeClient().deactivate(session.token, idToken).onSuccess {
            securePreferences.clearServerSession()
        }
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
        stopAllWork()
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
        stopAllWork()
        tapReactionJob?.cancel()
        typingJob?.cancel()
        voiceInputManager.stopListening()
    }
}
