package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.AiEngine
import com.example.data.model.LanguageDialect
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

    private val _nemotronModel = MutableStateFlow(
        settingsPrefs.getString(KEY_NEMOTRON_MODEL, AiEngine.NVIDIA_NEMOTRON.defaultModel)
            ?: AiEngine.NVIDIA_NEMOTRON.defaultModel
    )
    val nemotronModel: StateFlow<String> = _nemotronModel.asStateFlow()

    private val _hasGeminiKey = MutableStateFlow(loadApiKeyInternal(AiEngine.GEMINI) != null)
    val hasGeminiKey: StateFlow<Boolean> = _hasGeminiKey.asStateFlow()

    private val _hasGroqKey = MutableStateFlow(loadApiKeyInternal(AiEngine.GROQ) != null)
    val hasGroqKey: StateFlow<Boolean> = _hasGroqKey.asStateFlow()

    private val _hasOpenRouterKey = MutableStateFlow(loadApiKeyInternal(AiEngine.OPENROUTER) != null)
    val hasOpenRouterKey: StateFlow<Boolean> = _hasOpenRouterKey.asStateFlow()

    private val _hasCompletedOnboarding = MutableStateFlow(
        settingsPrefs.getBoolean(KEY_ONBOARDING_COMPLETED, false) ||
        (loadApiKeyInternal(AiEngine.GEMINI) != null || loadApiKeyInternal(AiEngine.GROQ) != null || loadApiKeyInternal(AiEngine.OPENROUTER) != null)
    )
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    init {
        migrateRetiredDefaultModels()
    }

    fun setOnboardingCompleted(completed: Boolean) {
        _hasCompletedOnboarding.value = completed
        settingsPrefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    private val _dailyTokens = MutableStateFlow(readTodayTokens())
    val dailyTokens: StateFlow<Int> = _dailyTokens.asStateFlow()

    fun setSelectedEngine(engine: AiEngine) {
        _selectedEngine.value = engine
        settingsPrefs.edit().putString(KEY_SELECTED_ENGINE, engine.id).apply()
    }

    fun setStageSizeRatio(ratio: Float) {
        _stageSizeRatio.value = ratio
        settingsPrefs.edit().putFloat(KEY_STAGE_SIZE_RATIO, ratio).apply()
    }

    fun setCharacterAnimationEnabled(enabled: Boolean) {
        _characterAnimationEnabled.value = enabled
        settingsPrefs.edit().putBoolean(KEY_CHAR_ANIMATION, enabled).apply()
    }

    fun setReduceMotionSetting(reduce: Boolean) {
        _reduceMotionSetting.value = reduce
        settingsPrefs.edit().putBoolean(KEY_REDUCE_MOTION, reduce).apply()
    }

    fun setTemperature(temp: Float) {
        val safeTemperature = if (temp.isFinite()) temp.coerceIn(0f, 2f) else 0.7f
        _temperature.value = safeTemperature
        settingsPrefs.edit().putFloat(KEY_TEMPERATURE, safeTemperature).apply()
    }

    fun setLanguageDialect(dialect: LanguageDialect) {
        _languageDialect.value = dialect
        settingsPrefs.edit().putString(KEY_DIALECT, dialect.name).apply()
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
            AiEngine.NVIDIA_NEMOTRON -> {
                _nemotronModel.value = modelId
                settingsPrefs.edit().putString(KEY_NEMOTRON_MODEL, modelId).apply()
            }
            AiEngine.GROUP -> {}
        }
    }

    fun getModelForEngine(engine: AiEngine): String {
        return when (engine) {
            AiEngine.GEMINI -> _geminiModel.value
            AiEngine.GROQ -> _groqModel.value
            AiEngine.OPENROUTER -> _openRouterModel.value
            AiEngine.NVIDIA_NEMOTRON -> _nemotronModel.value
            AiEngine.GROUP -> AiEngine.GEMINI.defaultModel
        }
    }

    fun saveApiKey(engine: AiEngine, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey(engine)
            return
        }
        val keyOwner = keyOwner(engine)
        val encrypted = keyCipher.encrypt(trimmed)
        securePrefs.edit().putString(engineKeyPref(keyOwner), encrypted).apply()
        updateKeyFlow(keyOwner, true)
    }

    fun clearApiKey(engine: AiEngine) {
        val keyOwner = keyOwner(engine)
        securePrefs.edit().remove(engineKeyPref(keyOwner)).apply()
        updateKeyFlow(keyOwner, false)
    }

    fun getApiKey(engine: AiEngine): String? {
        return loadApiKeyInternal(keyOwner(engine))
    }

    fun getMaskedKey(engine: AiEngine): String? {
        val key = getApiKey(engine) ?: return null
        return if (key.length <= 8) "••••••••" else key.take(4) + "••••••••" + key.takeLast(4)
    }

    fun hasKeyForEngine(engine: AiEngine): Boolean {
        return when (engine) {
            AiEngine.GEMINI -> _hasGeminiKey.value
            AiEngine.GROQ -> _hasGroqKey.value
            AiEngine.OPENROUTER -> _hasOpenRouterKey.value
            AiEngine.NVIDIA_NEMOTRON -> _hasOpenRouterKey.value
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

    fun refreshDailyTokens() {
        _dailyTokens.value = readTodayTokens()
    }

    fun clearAll() {
        securePrefs.edit().clear().apply()
        keyCipher.deleteKey()
        settingsPrefs.edit().clear().apply()
        _selectedEngine.value = AiEngine.GEMINI
        _stageSizeRatio.value = 0.50f
        _geminiModel.value = AiEngine.GEMINI.defaultModel
        _groqModel.value = AiEngine.GROQ.defaultModel
        _openRouterModel.value = AiEngine.OPENROUTER.defaultModel
        _nemotronModel.value = AiEngine.NVIDIA_NEMOTRON.defaultModel
        _hasGeminiKey.value = false
        _hasGroqKey.value = false
        _hasOpenRouterKey.value = false
        _dailyTokens.value = 0
        _temperature.value = 0.7f
        _languageDialect.value = LanguageDialect.SIMPLIFIED_FUSHA
        _characterAnimationEnabled.value = true
        _reduceMotionSetting.value = false
    }

    private fun loadApiKeyInternal(engine: AiEngine): String? {
        val encrypted = securePrefs.getString(engineKeyPref(engine), null) ?: return null
        return runCatching { keyCipher.decrypt(encrypted) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    private fun engineKeyPref(engine: AiEngine): String {
        return "enc_key_${engine.id}"
    }

    private fun keyOwner(engine: AiEngine): AiEngine =
        if (engine == AiEngine.NVIDIA_NEMOTRON) AiEngine.OPENROUTER else engine

    private fun updateKeyFlow(engine: AiEngine, hasKey: Boolean) {
        when (engine) {
            AiEngine.GEMINI -> _hasGeminiKey.value = hasKey
            AiEngine.GROQ -> _hasGroqKey.value = hasKey
            AiEngine.OPENROUTER -> _hasOpenRouterKey.value = hasKey
            AiEngine.NVIDIA_NEMOTRON -> _hasOpenRouterKey.value = hasKey
            AiEngine.GROUP -> {}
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
        private const val KEY_REDUCE_MOTION = "reduce_motion_setting"
        private const val KEY_TEMPERATURE = "temperature_setting"
        private const val KEY_DIALECT = "language_dialect"
        private const val KEY_GEMINI_MODEL = "model_gemini"
        private const val KEY_GROQ_MODEL = "model_groq"
        private const val KEY_OPENROUTER_MODEL = "model_openrouter"
        private const val KEY_NEMOTRON_MODEL = "model_nemotron"
        private const val KEY_TOKEN_DATE = "daily_token_date"
        private const val KEY_TOKEN_COUNT = "daily_token_count"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    }
}
