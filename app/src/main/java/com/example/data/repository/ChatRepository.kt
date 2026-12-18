package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.ChatDao
import com.example.data.local.ConversationEntity
import com.example.data.local.ConversationSummary
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageEntity
import com.example.data.local.SecurePreferences
import com.example.data.model.AiEngine
import com.example.data.model.ChatErrorType
import com.example.data.model.ChatMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class ChatRepository(
    private val context: Context,
    private val chatDao: ChatDao,
    val securePreferences: SecurePreferences
) {
    fun observeConversations(engine: AiEngine): Flow<List<ConversationSummary>> =
        if (engine == AiEngine.GROUP) {
            chatDao.observeConversationsByEngine("group")
        } else {
            chatDao.observeConversationsByEngine(engine.id)
        }

    fun observeAllConversations(): Flow<List<ConversationSummary>> =
        chatDao.observeAllConversations()

    val memories: Flow<List<MemoryEntity>> = chatDao.observeMemories()

    suspend fun getMemoriesOnce(): List<MemoryEntity> = chatDao.getMemoriesOnce()

    suspend fun addMemory(note: String): Long {
        val trimmed = note.trim()
        if (trimmed.isEmpty()) return -1L
        return chatDao.insertMemory(
            MemoryEntity(note = trimmed, timestamp = System.currentTimeMillis())
        )
    }

    suspend fun deleteMemory(id: Long) {
        chatDao.deleteMemoryById(id)
    }

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        chatDao.observeMessages(conversationId)

    suspend fun getConversation(id: Long): ConversationEntity? =
        chatDao.getConversationById(id)

    suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity> =
        chatDao.getMessagesOnce(conversationId)

    suspend fun createConversation(title: String, mode: ChatMode, engine: AiEngine): Long {
        val now = System.currentTimeMillis()
        return chatDao.insertConversation(
            ConversationEntity(
                title = title,
                modeName = mode.name,
                engine = engine.id,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateConversationMode(conversationId: Long, mode: ChatMode) {
        chatDao.updateConversationMode(
            id = conversationId,
            modeName = mode.name,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateConversationNextStep(conversationId: Long, nextStep: String?) {
        chatDao.updateConversationNextStep(
            id = conversationId,
            nextStep = nextStep,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun getLatestConversation(): ConversationEntity? {
        return chatDao.getLatestConversation()
    }

    suspend fun deleteConversation(conversationId: Long) {
        val msgs = chatDao.getMessagesOnce(conversationId)
        msgs.mapNotNull { it.imagePath }.forEach { path ->
            runCatching { File(path).delete() }
        }
        chatDao.deleteConversationById(conversationId)
    }

    suspend fun insertUserMessage(
        conversationId: Long,
        text: String,
        imagePath: String?,
        engine: AiEngine
    ): Long {
        val now = System.currentTimeMillis()
        chatDao.touchConversation(conversationId, now)
        return chatDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = ROLE_USER,
                content = text,
                imagePath = imagePath,
                engine = engine.id,
                isStreaming = false,
                timestamp = now
            )
        )
    }

    suspend fun insertModelPlaceholder(conversationId: Long, engine: AiEngine): Long {
        return chatDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = ROLE_MODEL,
                content = "",
                engine = engine.id,
                isStreaming = true,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateModelMessage(messageId: Long, content: String, isStreaming: Boolean) {
        chatDao.updateMessageContent(messageId, content, isStreaming)
    }

    suspend fun deleteMessage(messageId: Long) {
        chatDao.deleteMessageById(messageId)
    }

    suspend fun clearConversationErrors(conversationId: Long) {
        chatDao.deleteErrorMessagesForConversation(conversationId)
    }

    suspend fun insertErrorMessage(
        conversationId: Long,
        errorText: String,
        errorType: ChatErrorType,
        failedPrompt: String?,
        failedImagePath: String?,
        engine: AiEngine
    ): Long {
        return chatDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = ROLE_ERROR,
                content = errorText,
                errorType = errorType.name,
                failedPrompt = failedPrompt,
                failedImagePath = failedImagePath,
                engine = engine.id,
                isStreaming = false,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateTitleIfFirst(conversationId: Long, firstPrompt: String) {
        val clean = firstPrompt.trim().replace("\n", " ")
        val title = if (clean.isEmpty()) {
            "محادثة بالصورة"
        } else if (clean.length > 36) {
            clean.take(36) + "…"
        } else {
            clean
        }
        chatDao.updateConversationTitle(conversationId, title, System.currentTimeMillis())
    }

    /**
     * The whole chat history as one plain-text file: every conversation with its
     * messages in order, then the saved memories.
     *
     * This used to write only the memories under a header that claimed the
     * conversations had been exported, which is exactly the kind of control this app
     * isn't allowed to have. Attachments aren't embedded — a text file can't carry
     * them, and the on-device path would mean nothing to whoever receives the file —
     * so a message that had one says so instead. API keys are never part of this.
     */
    suspend fun exportConversationsAsText(): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        // The DAO only exposes conversations as a flow; its first emission is the
        // current list, newest first.
        val conversations = chatDao.observeAllConversations().first()
        val mems = chatDao.getMemoriesOnce()

        sb.append("=== تصدير محادثات MIDO AI ===\n")
        sb.append("تاريخ التصدير: ${fmt.format(Date())}\n")
        sb.append("عدد المحادثات: ${conversations.size}\n")
        sb.append("الصور والملفات المرفقة ما تدخلش في ملف نصي، والرسالة اللي كان معاها مرفق مكتوب عليها ذلك. مفاتيح API ما تدخلش في التصدير أبداً.\n\n")

        if (conversations.isEmpty()) {
            sb.append("ما كاش حتى محادثة محفوظة لتصديرها.\n\n")
        }

        conversations.forEach { conversation ->
            val engine = AiEngine.fromId(conversation.engine)
            sb.append("----------------------------------------\n")
            sb.append("المحادثة: ${conversation.title}\n")
            sb.append("المحرك: ${engine.displayName}\n")
            sb.append("بدأت: ${fmt.format(Date(conversation.createdAt))}\n")
            sb.append("آخر تحديث: ${fmt.format(Date(conversation.updatedAt))}\n")
            conversation.nextStep?.takeIf { it.isNotBlank() }?.let { nextStep ->
                sb.append("الخطوة الجاية: $nextStep\n")
            }
            sb.append("\n")

            val messages = chatDao.getMessagesOnce(conversation.id)
                // A placeholder still waiting for its first token isn't history.
                .filter { it.content.isNotBlank() || it.imagePath != null }
            if (messages.isEmpty()) {
                sb.append("(محادثة بلا رسائل)\n\n")
            }
            messages.forEach { message ->
                val speaker = when (message.role) {
                    ROLE_USER -> "ميدو"
                    ROLE_ERROR -> "خطأ"
                    else -> AiEngine.fromId(message.engine ?: conversation.engine).displayName
                }
                sb.append("[$speaker] ${fmt.format(Date(message.timestamp))}\n")
                if (message.imagePath != null) {
                    sb.append("(معاها صورة أو ملف مرفق ما يدخلش في الملف النصي)\n")
                }
                if (message.content.isNotBlank()) {
                    sb.append(message.content.trim()).append("\n")
                }
                sb.append("\n")
            }
        }

        sb.append("----------------------------------------\n")
        sb.append("الذاكرة المحفوظة (${mems.size})\n\n")
        if (mems.isEmpty()) {
            sb.append("ما كاش ملاحظات محفوظة في الذاكرة.\n")
        } else {
            mems.forEach { memory ->
                sb.append("• ${memory.note} (${fmt.format(Date(memory.timestamp))})\n")
            }
        }
        sb.toString()
    }

    suspend fun savePickedImageToAppStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val imagesDir = File(context.filesDir, "chat_images").apply { mkdirs() }
            val outFile = File(imagesDir, "${UUID.randomUUID()}.jpg")

            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            val maxDim = 1280
            var sampleSize = 1
            while (options.outWidth / sampleSize > maxDim || options.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            bitmap.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    suspend fun savePickedAttachmentToAppStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = context.contentResolver.query(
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
            if (extension !in setOf("pdf", "txt", "md", "csv", "json")) {
                throw IOException("نوع الملف غير مدعوم.")
            }

            val directory = File(context.filesDir, "chat_attachments").apply { mkdirs() }
            val safeName = displayName
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(80)
            val file = File(directory, "${UUID.randomUUID()}_$safeName")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(file).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        var totalBytes = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            totalBytes += read
                            if (totalBytes > MAX_ATTACHMENT_BYTES) {
                                throw IOException("حجم الملف يتجاوز الحد المسموح.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: throw IOException("تعذر قراءة الملف.")
            } catch (e: Exception) {
                file.delete()
                throw e
            }
            file.absolutePath
        }.getOrNull()
    }

    suspend fun readPickedText(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var totalBytes = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    totalBytes += read
                    if (totalBytes > MAX_TEXT_ATTACHMENT_BYTES) {
                        throw IOException("الملف النصي يتجاوز الحد المسموح.")
                    }
                    output.write(buffer, 0, read)
                }
                output.toByteArray().toString(Charsets.UTF_8)
            } ?: throw IOException("تعذر قراءة الملف النصي.")
        }.getOrNull()
    }

    /**
     * Deletes every conversation and the images and attachments that went with them,
     * and leaves the rest alone: API keys, saved memories and settings all survive.
     * Settings pairs this with [SecurePreferences.clearApiKeysOnly] so that starting
     * the chats fresh never costs Mido his keys, which the single clear-everything
     * button used to do.
     *
     * The caller has to drop its current conversation id first, or the next send would
     * insert into a conversation that no longer exists.
     */
    suspend fun clearConversationsOnly() = withContext(Dispatchers.IO) {
        chatDao.deleteAllConversations()
        File(context.filesDir, "chat_images").deleteRecursively()
        File(context.filesDir, "chat_attachments").deleteRecursively()
        Unit
    }

    suspend fun clearAllData() = withContext(Dispatchers.IO) {
        chatDao.deleteAllConversations()
        chatDao.deleteAllMemories()
        File(context.filesDir, "chat_images").deleteRecursively()
        File(context.filesDir, "chat_attachments").deleteRecursively()
        securePreferences.clearAll()
    }

    companion object {
        private const val MAX_ATTACHMENT_BYTES = 10L * 1024 * 1024
        private const val MAX_TEXT_ATTACHMENT_BYTES = 64 * 1024
        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"
        const val ROLE_ERROR = "error"
    }
}
