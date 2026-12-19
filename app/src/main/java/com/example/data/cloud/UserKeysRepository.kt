package com.example.data.cloud

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.AiEngine
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class ApiKeyVault(
    @DocumentId val id: String = "",
    val userId: String = "",
    val geminiKey: String = "",
    val groqKey: String = "",
    val openRouterKey: String = "",
    val cohereKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun keyFor(engine: AiEngine): String? = when (engine) {
        AiEngine.GEMINI -> geminiKey
        AiEngine.GROQ -> groqKey
        AiEngine.OPENROUTER -> openRouterKey
        AiEngine.COHERE -> cohereKey
        AiEngine.GROUP -> null
    }?.trim()?.takeIf { it.isNotEmpty() }

    /** Raw stored values, still encrypted. Callers decrypt with VaultCrypto. */
    fun toNonBlankMap(): Map<AiEngine, String> = buildMap {
        AiEngine.keyEntryEngines.forEach { engine ->
            keyFor(engine)?.let { put(engine, it) }
        }
    }
}

/**
 * The real settings, saved to the signed-in account so a reinstall or a new
 * phone brings them back. No keys in here: those stay encrypted in the vault.
 */
@Keep
@IgnoreExtraProperties
data class UserSettings(
    val userId: String = "",
    val selectedEngine: String = "",
    val stageSizeRatio: Double = 0.5,
    val characterAnimationEnabled: Boolean = true,
    val reduceMotion: Boolean = false,
    val temperature: Double = 0.7,
    val languageDialect: String = "",
    val discussionRounds: Long = 1,
    val geminiModel: String = "",
    val groqModel: String = "",
    val openRouterModel: String = "",
    val cohereModel: String = "",
    val themeMode: String = "",
    val accentColor: String = "",
    val fontScale: String = "",
    val updatedAtMillis: Long = 0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class UserKeysRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun vaultRef(userId: String) =
        db.collection("users").document(userId).collection("api_keys").document(VAULT_ID)

    private fun requireOwner(userId: String) {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(currentUid == userId) { "Signed-in user changed; refusing cross-user access." }
    }

    private fun fieldNameFor(engine: AiEngine): String = when (engine) {
        AiEngine.GEMINI -> "geminiKey"
        AiEngine.GROQ -> "groqKey"
        AiEngine.OPENROUTER -> "openRouterKey"
        AiEngine.COHERE -> "cohereKey"
        AiEngine.GROUP -> error("GROUP engine does not have an API key field.")
    }

    private fun sanitizeKey(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.length <= MAX_KEY_LENGTH) { "API key exceeds maximum allowed length ($MAX_KEY_LENGTH)." }
        return trimmed
    }

    suspend fun fetchVault(userId: String): Result<ApiKeyVault?> {
        val docPath = "users/$userId/api_keys/$VAULT_ID"
        return try {
            requireOwner(userId)
            val snapshot = vaultRef(userId).get().await()
            if (!snapshot.exists()) {
                Result.success(null)
            } else {
                val vault = snapshot.toObject(
                    ApiKeyVault::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(vault)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveKey(userId: String, engine: AiEngine, apiKey: String, crypto: VaultCrypto? = null): Result<Unit> {
        if (engine == AiEngine.GROUP) return Result.success(Unit)
        val docPath = "users/$userId/api_keys/$VAULT_ID"
        return try {
            requireOwner(userId)
            // Keys only ever leave the phone encrypted. Clearing needs no passphrase.
            val sanitized = sanitizeKey(apiKey).let { plain ->
                if (plain.isEmpty()) "" else requireNotNull(crypto) {
                    "Refusing to upload an API key without vault encryption."
                }.encrypt(plain)
            }
            val field = fieldNameFor(engine)
            val ref = vaultRef(userId)
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        field to sanitized,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "userId" to userId,
                    field to sanitized,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAllKeys(userId: String, keys: Map<AiEngine, String>, crypto: VaultCrypto): Result<Unit> {
        val docPath = "users/$userId/api_keys/$VAULT_ID"
        return try {
            requireOwner(userId)
            val ref = vaultRef(userId)
            val fieldUpdates = buildMap<String, Any> {
                AiEngine.keyEntryEngines.forEach { engine ->
                    val value = keys[engine]
                    if (value != null) {
                        put(fieldNameFor(engine), crypto.encrypt(sanitizeKey(value)))
                    }
                }
            }
            if (fieldUpdates.isEmpty()) return Result.success(Unit)

            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(fieldUpdates + ("updatedAt" to FieldValue.serverTimestamp())).await()
            } else {
                val createPayload = fieldUpdates + mapOf(
                    "userId" to userId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearKey(userId: String, engine: AiEngine): Result<Unit> {
        if (engine == AiEngine.GROUP) return Result.success(Unit)
        return saveKey(userId, engine, "")
    }

    suspend fun clearAllKeys(userId: String): Result<Unit> {
        val docPath = "users/$userId/api_keys/$VAULT_ID"
        return try {
            requireOwner(userId)
            val ref = vaultRef(userId)
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "geminiKey" to "",
                        "groqKey" to "",
                        "openRouterKey" to "",
                        "cohereKey" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun settingsRef(userId: String) =
        db.collection("users").document(userId).collection("settings").document(VAULT_ID)

    suspend fun fetchSettings(userId: String): Result<UserSettings?> = try {
        requireOwner(userId)
        val snap = settingsRef(userId).get().await()
        Result.success(if (snap.exists()) snap.toObject(UserSettings::class.java) else null)
    } catch (e: CancellationException) { throw e }
      catch (e: Exception) { Result.failure(e) }

    suspend fun saveSettings(userId: String, s: UserSettings): Result<Unit> = try {
        requireOwner(userId)
        settingsRef(userId).set(mapOf(
            "userId" to userId,
            "selectedEngine" to s.selectedEngine.take(32),
            "stageSizeRatio" to s.stageSizeRatio,
            "characterAnimationEnabled" to s.characterAnimationEnabled,
            "reduceMotion" to s.reduceMotion,
            "temperature" to s.temperature,
            "languageDialect" to s.languageDialect.take(32),
            "discussionRounds" to s.discussionRounds,
            "geminiModel" to s.geminiModel.take(200),
            "groqModel" to s.groqModel.take(200),
            "openRouterModel" to s.openRouterModel.take(200),
            "cohereModel" to s.cohereModel.take(200),
            "themeMode" to s.themeMode.take(32),
            "accentColor" to s.accentColor.take(32),
            "fontScale" to s.fontScale.take(32),
            "updatedAtMillis" to s.updatedAtMillis,
            "updatedAt" to FieldValue.serverTimestamp()
        )).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e }
      catch (e: Exception) { Result.failure(e) }

    companion object {
        const val VAULT_ID = "default"
        const val MAX_KEY_LENGTH = 512
    }
}
