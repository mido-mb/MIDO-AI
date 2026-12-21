package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.AiEngine
import com.example.data.model.AppAccentColor
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeMode
import com.example.data.model.LanguageDialect
import com.example.data.remote.ServerSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface KeyCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String
    fun deleteKey()
}

class AndroidKeyStoreCipher : KeyCipher {
    companion object {
        private const val KEY_ALIAS = "mido_ai_aes_master_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun getOrCreateSecretKey(): SecretKey {
        if (keyStore.containsAlias(KEY_ALIAS)) {
            val entry = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
            if (entry != null) return entry.secretKey
        }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        keyGenerator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return keyGenerator.generateKey()
    }

    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val byteBuffer = ByteBuffer.allocate(4 + iv.size + encryptedBytes.size)
        byteBuffer.putInt(iv.size)
        byteBuffer.put(iv)
        byteBuffer.put(encryptedBytes)
        return Base64.encodeToString(byteBuffer.array(), Base64.NO_WRAP)
    }

    override fun decrypt(cipherText: String): String {
        val decoded = Base64.decode(cipherText, Base64.NO_WRAP)
        val byteBuffer = ByteBuffer.wrap(decoded)
        val ivSize = byteBuffer.int
        val iv = ByteArray(ivSize)
        byteBuffer.get(iv)
        val encryptedBytes = byteBuffer.remaining().let { size ->
            ByteArray(size).also { byteBuffer.get(it) }
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
        val decryptedBytes = cipher.doFinal(encryptedBytes)
        return String(decryptedBytes, Charsets.UTF_8)
    }

    override fun deleteKey() {
        runCatching {
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        }
    }
}

class SecurePreferences(
    context: Context,
    private val keyCipher: KeyCipher = AndroidKeyStoreCipher()
) {
    private val securePrefs = context.getSharedPreferences(PREFS_SECURE, Context.MODE_PRIVATE)
    private val settingsPrefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)

    private val _selectedEngine = MutableStateFlow(
        AiEngine.fromId(settingsPrefs.getString(KEY_SELECTED_ENGINE, AiEngine.GEMINI.id))
    )
    val selectedEngine: StateFlow<AiEngine> = _selectedEngine.asStateFlow()

    private val _stageSizeRatio = MutableStateFlow(
        settingsPrefs.getFloat(KEY_STAGE_SIZE_RATIO, 0.50f)
    )
    val stageSizeRatio: StateFlow<Float> = _stageSizeRatio.asStateFlow()

    private val _characterAnimationEnabled = MutableStateFlow(
        settingsPrefs.getBoolean(KEY_CHAR_ANIMATION, true)
    )
    val characterAnimationEnabled: StateFlow<Boolean> = _characterAnimationEnabled.asStateFlow()

    private val _useNewCharacterVideos = MutableStateFlow(
        settingsPrefs.getBoolean(KEY_NEW_CHAR_VIDEOS, false)
    )
    val useNewCharacterVideos: StateFlow<Boolean> = _useNewCharacterVideos.asStateFlow()

    private val _reduceMotionSetting = MutableStateFlow(
        settingsPrefs.getBoolean(KEY_REDUCE_MOTION, false)
    )
    val reduceMotionSetting: StateFlow<Boolean> = _reduceMotionSetting.asStateFlow()

    private val _temperature = MutableStateFlow(
        settingsPrefs.getFloat(KEY_TEMPERATURE, 0.7f)
    )
    val temperature: StateFlow<Float> = _temperature.asStateFlow()

    private val _languageDialect = MutableStateFlow(
        LanguageDialect.fromName(settingsPrefs.getString(KEY_DIALECT, null))
    )
    val languageDialect: StateFlow<LanguageDialect> = _languageDialect.asStateFlow()

    /**
     * How many discussion rounds a group message runs on its own after the
     * independent answer round: 0 = answers only, 1 = answers plus one
     * discussion round (the default), 2 = answers plus two. Capped at 2 so a
     * setting can't spend free daily requests; asking for
     * more is the explicit «كملو النقاش» button, one round per press.
     */
    private val _discussionRounds = MutableStateFlow(
        settingsPrefs.getInt(KEY_DISCUSSION_ROUNDS, DEFAULT_DISCUSSION_ROUNDS)
            .coerceIn(MIN_DISCUSSION_ROUNDS, MAX_DISCUSSION_ROUNDS)
    )
    val discussionRounds: StateFlow<Int> = _discussionRounds.asStateFlow()

    private val _geminiModel = MutableStateFlow(
        settingsPrefs.getString(KEY_GEMINI_MODEL, AiEngine.GEMINI.defaultModel) ?: AiEngine.GEMINI.defaultModel
    )
    val geminiModel: StateFlow<String> = _geminiModel.asStateFlow()

    private val _groqModel = MutableStateFlow(
        settingsPrefs.getString(KEY_GROQ_MODEL, AiEngine.GROQ.defaultModel) ?: AiEngine.GROQ.defaultModel
    )
    val groqModel: StateFlow<String> = _groqModel.asStateFlow()

    private val _openRouterModel = MutableStateFlow(
        settingsPrefs.getString(KEY_OPENROUTER_MODEL, AiEngine.OPENROUTER.defaultModel) ?: AiEngine.OPENROUTER.defaultModel
    )
    val openRouterModel: StateFlow<String> = _openRouterModel.asStateFlow()

    private val _cohereModel = MutableStateFlow(
        settingsPrefs.getString(KEY_COHERE_MODEL, AiEngine.COHERE.defaultModel) ?: AiEngine.COHERE.defaultModel
    )
    val cohereModel: StateFlow<String> = _cohereModel.asStateFlow()

    private val _themeMode = MutableStateFlow(
        AppThemeMode.fromName(settingsPrefs.getString(KEY_THEME_MODE, AppThemeMode.NAVY.name))
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _accentColor = MutableStateFlow(
        AppAccentColor.fromName(settingsPrefs.getString(KEY_ACCENT_COLOR, AppAccentColor.CYAN.name))
    )
    val accentColor: StateFlow<AppAccentColor> = _accentColor.asStateFlow()

    private val _fontScale = MutableStateFlow(
        AppFontScale.fromName(settingsPrefs.getString(KEY_FONT_SCALE, AppFontScale.MEDIUM.name))
    )
    val fontScale: StateFlow<AppFontScale> = _fontScale.asStateFlow()

    // Keep every SecurePreferences instance in sync: MainActivity and the
    // ViewModel each create their own instance, so without this listener a
    // theme/accent/font change made in Settings never reached the UI.
    private val appearanceSyncListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                KEY_THEME_MODE -> _themeMode.value = AppThemeMode.fromName(
                    settingsPrefs.getString(KEY_THEME_MODE, AppThemeMode.NAVY.name)
                )
                KEY_ACCENT_COLOR -> _accentColor.value = AppAccentColor.fromName(
                    settingsPrefs.getString(KEY_ACCENT_COLOR, AppAccentColor.CYAN.name)
                )
                KEY_FONT_SCALE -> _fontScale.value = AppFontScale.fromName(
                    settingsPrefs.getString(KEY_FONT_SCALE, AppFontScale.MEDIUM.name)
                )
                KEY_NEW_CHAR_VIDEOS -> _useNewCharacterVideos.value =
                    settingsPrefs.getBoolean(KEY_NEW_CHAR_VIDEOS, false)
            }
        }

    init {
        settingsPrefs.registerOnSharedPreferenceChangeListener(appearanceSyncListener)
    }

    private val _hasGeminiKey = MutableStateFlow(loadApiKeyInternal(AiEngine.GEMINI) != null)
    val hasGeminiKey: StateFlow<Boolean> = _hasGeminiKey.asStateFlow()

    private val _hasGroqKey = MutableStateFlow(loadApiKeyInternal(AiEngine.GROQ) != null)
    val hasGroqKey: StateFlow<Boolean> = _hasGroqKey.asStateFlow()

    private val _hasOpenRouterKey = MutableStateFlow(loadApiKeyInternal(AiEngine.OPENROUTER) != null)
    val hasOpenRouterKey: StateFlow<Boolean> = _hasOpenRouterKey.asStateFlow()

    private val _hasCohereKey = MutableStateFlow(loadApiKeyInternal(AiEngine.COHERE) != null)
    val hasCohereKey: StateFlow<Boolean> = _hasCohereKey.asStateFlow()

    private val _hasCompletedOnboarding = MutableStateFlow(
        settingsPrefs.getBoolean(KEY_ONBOARDING_COMPLETED, false) ||
        (loadApiKeyInternal(AiEngine.GEMINI) != null ||
            loadApiKeyInternal(AiEngine.GROQ) != null ||
            loadApiKeyInternal(AiEngine.OPENROUTER) != null ||
            loadApiKeyInternal(AiEngine.COHERE) != null)
    )
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    // Bumped on every local settings change so the ViewModel can push one
    // debounced copy to the signed-in account. Applying cloud settings
    // doesn't bump it, or a restore would echo straight back up.
    private val _settingsRevision = MutableStateFlow(0L)
    val settingsRevision: StateFlow<Long> = _settingsRevision.asStateFlow()
    @Volatile private var applyingCloudSettings = false
    fun settingsUpdatedAt(): Long = settingsPrefs.getLong(KEY_SETTINGS_UPDATED_AT, 0L)
    private fun touchSettings() {
        if (applyingCloudSettings) return
        settingsPrefs.edit().putLong(KEY_SETTINGS_UPDATED_AT, System.currentTimeMillis()).apply()
        _settingsRevision.value += 1
    }
    fun applyCloudSettings(updatedAt: Long, block: SecurePreferences.() -> Unit) {
        applyingCloudSettings = true
        try { block() } finally { applyingCloudSettings = false }
        settingsPrefs.edit().putLong(KEY_SETTINGS_UPDATED_AT, updatedAt).apply()
    }

    init {
        migrateRetiredDefaultModels()
    }

    fun setOnboardingCompleted(completed: Boolean) {
        _hasCompletedOnboarding.value = completed
        settingsPrefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    private val _dailyTokens = MutableStateFlow(readTodayTokens())
    val dailyTokens: StateFlow<Int> = _dailyTokens.asStateFlow()

    /**
     * Requests this app actually sent today, per engine. Counts are keyed by engine id
     * and share one date stamp, and a stale date reads as empty.
     */
    private val _dailyRequests = MutableStateFlow(readTodayRequests())
    val dailyRequests: StateFlow<Map<AiEngine, Int>> = _dailyRequests.asStateFlow()

    fun setSelectedEngine(engine: AiEngine) {
        _selectedEngine.value = engine
        settingsPrefs.edit().putString(KEY_SELECTED_ENGINE, engine.id).apply()
        touchSettings()
    }

    fun setStageSizeRatio(ratio: Float) {
        _stageSizeRatio.value = ratio
        settingsPrefs.edit().putFloat(KEY_STAGE_SIZE_RATIO, ratio).apply()
        touchSettings()
    }

    fun setCharacterAnimationEnabled(enabled: Boolean) {
        _characterAnimationEnabled.value = enabled
        settingsPrefs.edit().putBoolean(KEY_CHAR_ANIMATION, enabled).apply()
        touchSettings()
    }

    fun setUseNewCharacterVideos(enabled: Boolean) {
        _useNewCharacterVideos.value = enabled
        settingsPrefs.edit().putBoolean(KEY_NEW_CHAR_VIDEOS, enabled).apply()
        touchSettings()
    }

    fun setReduceMotionSetting(reduce: Boolean) {
        _reduceMotionSetting.value = reduce
        settingsPrefs.edit().putBoolean(KEY_REDUCE_MOTION, reduce).apply()
        touchSettings()
    }

    fun setTemperature(temp: Float) {
        _temperature.value = temp
        settingsPrefs.edit().putFloat(KEY_TEMPERATURE, temp).apply()
        touchSettings()
    }

    fun setLanguageDialect(dialect: LanguageDialect) {
        _languageDialect.value = dialect
        settingsPrefs.edit().putString(KEY_DIALECT, dialect.name).apply()
        touchSettings()
    }

    fun setDiscussionRounds(rounds: Int) {
        val clamped = rounds.coerceIn(MIN_DISCUSSION_ROUNDS, MAX_DISCUSSION_ROUNDS)
        _discussionRounds.value = clamped
        settingsPrefs.edit().putInt(KEY_DISCUSSION_ROUNDS, clamped).apply()
        touchSettings()
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        settingsPrefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        touchSettings()
    }

    fun setAccentColor(accent: AppAccentColor) {
        _accentColor.value = accent
        settingsPrefs.edit().putString(KEY_ACCENT_COLOR, accent.name).apply()
        touchSettings()
    }

    fun setFontScale(scale: AppFontScale) {
        _fontScale.value = scale
        settingsPrefs.edit().putString(KEY_FONT_SCALE, scale.name).apply()
        touchSettings()
    }

    fun setModelForEngine(engine: AiEngine, modelId: String) {
        when (engine) {
            AiEngine.GEMINI -> {
                _geminiModel.value = modelId
                settingsPrefs.edit().putString(KEY_GEMINI_MODEL, modelId).apply()
            }
            AiEngine.GROQ -> {
                _groqModel.value = modelId
                settingsPrefs.edit().putString(KEY_GROQ_MODEL, modelId).apply()
            }
            AiEngine.OPENROUTER -> {
                _openRouterModel.value = modelId
                settingsPrefs.edit().putString(KEY_OPENROUTER_MODEL, modelId).apply()
            }
            AiEngine.COHERE -> {
                _cohereModel.value = modelId
                settingsPrefs.edit().putString(KEY_COHERE_MODEL, modelId).apply()
            }
            AiEngine.GROUP -> return
        }
        touchSettings()
    }

    /**
     * Puts an engine back on the model id it ships with. The model fields are free
     * text on purpose, but a typo there breaks an engine with an error that doesn't
     * say "you mistyped the model", so settings offers this as the way back.
     */
    fun resetModelForEngine(engine: AiEngine) {
        if (engine == AiEngine.GROUP) return
        setModelForEngine(engine, engine.defaultModel)
    }

    fun getModelForEngine(engine: AiEngine): String {
        return when (engine) {
            AiEngine.GEMINI -> _geminiModel.value
            AiEngine.GROQ -> _groqModel.value
            AiEngine.OPENROUTER -> _openRouterModel.value
            AiEngine.COHERE -> _cohereModel.value
            AiEngine.GROUP -> AiEngine.GEMINI.defaultModel
        }
    }

    fun saveApiKey(engine: AiEngine, apiKey: String) {
        val owner = keyOwner(engine)
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey(owner)
            return
        }
        val encrypted = keyCipher.encrypt(trimmed)
        securePrefs.edit().putString(engineKeyPref(owner), encrypted).apply()
        updateKeyFlow(owner, true)
    }

    fun clearApiKey(engine: AiEngine) {
        val owner = keyOwner(engine)
        securePrefs.edit().remove(engineKeyPref(owner)).apply()
        updateKeyFlow(owner, false)
    }

    fun getApiKey(engine: AiEngine): String? {
        return loadApiKeyInternal(keyOwner(engine))
    }

    fun getMaskedKey(engine: AiEngine): String? {
        val key = getApiKey(engine) ?: return null
        return if (key.length <= 8) "••••••••" else key.take(4) + "••••••••" + key.takeLast(4)
    }

    // ---- Server mode -----------------------------------------------------
    // The token lives encrypted beside the keys, so clearApiKeysOnly() wipes
    // it on sign-out and the next person on this phone inherits nothing.
    private val _serverSession = MutableStateFlow(loadServerSession())
    val serverSession: StateFlow<ServerSession?> = _serverSession.asStateFlow()

    private fun loadServerSession(): ServerSession? =
        securePrefs.getString(KEY_SERVER_SESSION, null)
            ?.let { runCatching { keyCipher.decrypt(it) }.getOrNull() }
            ?.let { ServerSession.fromJson(it) }

    fun saveServerSession(session: ServerSession) {
        securePrefs.edit().putString(KEY_SERVER_SESSION, keyCipher.encrypt(session.toJson())).apply()
        _serverSession.value = session
    }

    fun clearServerSession() {
        securePrefs.edit().remove(KEY_SERVER_SESSION).apply()
        _serverSession.value = null
    }

    /** A session only counts for the account it was redeemed by. */
    fun serverSessionFor(uid: String?): ServerSession? =
        _serverSession.value?.takeIf { it.isUsableFor(uid) }

    /**
     * Whether an engine can answer at all: the person's own key, or a server
     * session that covers that engine. Callers gate chat on this, so server
     * mode doesn't need a second path through the ViewModel.
     */
    fun hasKeyForEngine(engine: AiEngine): Boolean {
        if (engine != AiEngine.GROUP &&
            _serverSession.value?.let { it.expiresAtMillis > System.currentTimeMillis() && it.allows(engine.id) } == true
        ) return true
        return when (engine) {
            AiEngine.GEMINI -> _hasGeminiKey.value
            AiEngine.GROQ -> _hasGroqKey.value
            AiEngine.OPENROUTER -> _hasOpenRouterKey.value
            AiEngine.COHERE -> _hasCohereKey.value
            AiEngine.GROUP -> true // Group checks individual engine keys dynamically
        }
    }

    fun addEstimatedTokens(count: Int) {
        recordTokenUsage(count)
    }

    fun recordTokenUsage(count: Int) {
        val today = currentDateStamp()
        val storedDate = settingsPrefs.getString(KEY_TOKEN_DATE, null)
        val current = if (storedDate == today) settingsPrefs.getInt(KEY_TOKEN_COUNT, 0) else 0
        val updated = current + count
        settingsPrefs.edit()
            .putString(KEY_TOKEN_DATE, today)
            .putInt(KEY_TOKEN_COUNT, updated)
            .apply()
        _dailyTokens.value = updated
    }

    /**
     * Records one request actually sent to [engine] today.
     *
     * Call this once per request as it's dispatched — right before collecting the
     * stream, not on success — because a request that comes back as a quota error or
     * a rejected key still counted against the free limit. Test-connection presses in
     * settings call it too, for the same reason. [AiEngine.GROUP] isn't a provider and
     * is ignored; a group message records each engine it really called.
     */
    fun recordEngineRequest(engine: AiEngine) {
        if (engine == AiEngine.GROUP) return
        val today = currentDateStamp()
        val counts = if (settingsPrefs.getString(KEY_REQUEST_DATE, null) == today) {
            readStoredRequests().toMutableMap()
        } else {
            mutableMapOf()
        }
        counts[engine] = (counts[engine] ?: 0) + 1
        val editor = settingsPrefs.edit().putString(KEY_REQUEST_DATE, today)
        AiEngine.individualEngines.forEach { candidate ->
            editor.putInt(requestCountPref(candidate), counts[candidate] ?: 0)
        }
        editor.apply()
        _dailyRequests.value = counts.toMap()
    }

    fun refreshDailyTokens() {
        _dailyTokens.value = readTodayTokens()
        _dailyRequests.value = readTodayRequests()
    }

    /**
     * Removes the API keys and the Keystore key that encrypts them, and nothing else.
     * Conversations, memories and settings survive, which is the whole point of
     * splitting this from clearing conversations.
     */
    fun clearApiKeysOnly() {
        securePrefs.edit().clear().apply()
        keyCipher.deleteKey()
        _hasGeminiKey.value = false
        _hasGroqKey.value = false
        _hasOpenRouterKey.value = false
        _hasCohereKey.value = false
        _serverSession.value = null
    }

    /**
     * Records the installed versionCode. Local keys survive updates.
     */
    fun checkAndHandleAppUpdate(currentVersionCode: Int): Boolean {
        val lastSeen = settingsPrefs.getInt(KEY_LAST_SEEN_VERSION_CODE, -1)
        if (lastSeen == -1) {
            settingsPrefs.edit().putInt(KEY_LAST_SEEN_VERSION_CODE, currentVersionCode).apply()
            return false
        }
        // An update keeps the app's data when the signature is stable, so the
        // keys and the vault passphrase stay put. Wiping them here only forced
        // a cloud restore, and it lost everything for anyone who had skipped
        // cloud backup.
        if (currentVersionCode != lastSeen) {
            settingsPrefs.edit().putInt(KEY_LAST_SEEN_VERSION_CODE, currentVersionCode).apply()
        }
        return false
    }

    /**
     * The vault passphrase, kept only on this phone under the Android Keystore
     * key so the owner isn't asked for it at every launch. It is never uploaded,
     * and clearApiKeysOnly() wipes it, so signing out leaves nothing of the
     * previous person behind. After a reinstall it's gone, which is exactly
     * when the app asks for it again.
     */
    fun getVaultPassphrase(): String? =
        securePrefs.getString(KEY_VAULT_PASSPHRASE, null)
            ?.let { runCatching { keyCipher.decrypt(it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }

    fun saveVaultPassphrase(passphrase: String) {
        securePrefs.edit().putString(KEY_VAULT_PASSPHRASE, keyCipher.encrypt(passphrase)).apply()
    }

    fun clearVaultPassphrase() {
        securePrefs.edit().remove(KEY_VAULT_PASSPHRASE).apply()
    }

    /**
     * The owner said "not now" to the passphrase. Remembered on disk, not just
     * for the session, or every launch would ask again. A manual sync from
     * settings clears it, and signing out clears it so the next person on
     * this phone gets their own clean first setup.
     */
    var vaultPromptDeclined: Boolean
        get() = settingsPrefs.getBoolean(KEY_VAULT_PROMPT_DECLINED, false)
        set(value) { settingsPrefs.edit().putBoolean(KEY_VAULT_PROMPT_DECLINED, value).apply() }

    fun clearAll() {
        securePrefs.edit().clear().apply()
        keyCipher.deleteKey()
        settingsPrefs.edit().clear().apply()
        _selectedEngine.value = AiEngine.GEMINI
        _stageSizeRatio.value = 0.50f
        _geminiModel.value = AiEngine.GEMINI.defaultModel
        _groqModel.value = AiEngine.GROQ.defaultModel
        _openRouterModel.value = AiEngine.OPENROUTER.defaultModel
        _cohereModel.value = AiEngine.COHERE.defaultModel
        _hasGeminiKey.value = false
        _hasGroqKey.value = false
        _hasOpenRouterKey.value = false
        _hasCohereKey.value = false
        _dailyTokens.value = 0
        _dailyRequests.value = emptyMap()
        _temperature.value = 0.7f
        _languageDialect.value = LanguageDialect.SIMPLIFIED_FUSHA
        _discussionRounds.value = DEFAULT_DISCUSSION_ROUNDS
        _characterAnimationEnabled.value = true
        _useNewCharacterVideos.value = false
        _reduceMotionSetting.value = false
        _themeMode.value = AppThemeMode.NAVY
        _accentColor.value = AppAccentColor.CYAN
        _fontScale.value = AppFontScale.MEDIUM
        _serverSession.value = null
    }

    fun keyOwner(engine: AiEngine): AiEngine = engine

    private fun loadApiKeyInternal(engine: AiEngine): String? {
        val encrypted = securePrefs.getString(engineKeyPref(keyOwner(engine)), null) ?: return null
        return runCatching { keyCipher.decrypt(encrypted) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    private fun engineKeyPref(engine: AiEngine): String {
        return "enc_key_${keyOwner(engine).id}"
    }

    private fun updateKeyFlow(engine: AiEngine, hasKey: Boolean) {
        when (keyOwner(engine)) {
            AiEngine.GEMINI -> _hasGeminiKey.value = hasKey
            AiEngine.GROQ -> _hasGroqKey.value = hasKey
            AiEngine.OPENROUTER -> _hasOpenRouterKey.value = hasKey
            AiEngine.COHERE -> _hasCohereKey.value = hasKey
            AiEngine.GROUP -> {}
        }
    }

    private fun requestCountPref(engine: AiEngine): String {
        return "daily_requests_${engine.id}"
    }

    private fun readStoredRequests(): Map<AiEngine, Int> {
        return AiEngine.individualEngines
            .associateWith { engine -> settingsPrefs.getInt(requestCountPref(engine), 0) }
            .filterValues { it > 0 }
    }

    private fun readTodayRequests(): Map<AiEngine, Int> {
        return if (settingsPrefs.getString(KEY_REQUEST_DATE, null) == currentDateStamp()) {
            readStoredRequests()
        } else {
            emptyMap()
        }
    }

    private fun readTodayTokens(): Int {
        val today = currentDateStamp()
        val storedDate = settingsPrefs.getString(KEY_TOKEN_DATE, null)
        return if (storedDate == today) {
            settingsPrefs.getInt(KEY_TOKEN_COUNT, 0)
        } else {
            0
        }
    }

    private fun currentDateStamp(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(Date())
    }

    private fun migrateRetiredDefaultModels() {
        val replacements = listOf(
            Triple(KEY_GEMINI_MODEL, "gemini-2.5-flash", AiEngine.GEMINI.defaultModel),
            Triple(KEY_GROQ_MODEL, "llama-3.3-70b-versatile", AiEngine.GROQ.defaultModel),
            Triple(
                KEY_OPENROUTER_MODEL,
                "meta-llama/llama-3.3-70b-instruct:free",
                AiEngine.OPENROUTER.defaultModel
            )
        )
        val editor = settingsPrefs.edit()
        replacements.forEach { (key, retiredModel, replacement) ->
            if (settingsPrefs.getString(key, null) == retiredModel) {
                editor.putString(key, replacement)
                when (key) {
                    KEY_GEMINI_MODEL -> _geminiModel.value = replacement
                    KEY_GROQ_MODEL -> _groqModel.value = replacement
                    KEY_OPENROUTER_MODEL -> _openRouterModel.value = replacement
                }
            }
        }
        editor.apply()
    }

    companion object {
        private const val PREFS_SECURE = "mido_secure_prefs"
        private const val PREFS_SETTINGS = "mido_settings_prefs"
        private const val KEY_SELECTED_ENGINE = "selected_engine"
        private const val KEY_STAGE_SIZE_RATIO = "stage_size_ratio"
        private const val KEY_CHAR_ANIMATION = "char_animation_enabled"
        private const val KEY_NEW_CHAR_VIDEOS = "new_char_videos_enabled_v2"
        private const val KEY_REDUCE_MOTION = "reduce_motion_setting"
        private const val KEY_TEMPERATURE = "temperature_setting"
        private const val KEY_DIALECT = "language_dialect"
        private const val KEY_GEMINI_MODEL = "model_gemini"
        private const val KEY_GROQ_MODEL = "model_groq"
        private const val KEY_OPENROUTER_MODEL = "model_openrouter"
        private const val KEY_COHERE_MODEL = "model_cohere"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_ACCENT_COLOR = "app_accent_color"
        private const val KEY_FONT_SCALE = "app_font_scale"
        private const val KEY_TOKEN_DATE = "daily_token_date"
        private const val KEY_TOKEN_COUNT = "daily_token_count"
        private const val KEY_REQUEST_DATE = "daily_request_date"
        private const val KEY_DISCUSSION_ROUNDS = "discussion_rounds"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
        private const val KEY_VAULT_PASSPHRASE = "enc_vault_passphrase"
        private const val KEY_SETTINGS_UPDATED_AT = "settings_updated_at"
        private const val KEY_SERVER_SESSION = "enc_server_session"
        private const val KEY_VAULT_PROMPT_DECLINED = "vault_prompt_declined"

        const val MIN_DISCUSSION_ROUNDS = 0
        const val MAX_DISCUSSION_ROUNDS = 2
        const val DEFAULT_DISCUSSION_ROUNDS = 1
    }
}
