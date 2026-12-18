package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.migration.Migration
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val modeName: String,
    @ColumnInfo(defaultValue = "gemini")
    val engine: String = "gemini",
    @ColumnInfo(defaultValue = "NULL")
    val nextStep: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ConversationSummary(
    val id: Long,
    val title: String,
    val modeName: String,
    val engine: String,
    val nextStep: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val messageCount: Int
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId"])]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String, // "user", "model", "error"
    val content: String,
    val imagePath: String? = null,
    val errorType: String? = null,
    val failedPrompt: String? = null,
    val failedImagePath: String? = null,
    val engine: String? = null,
    @ColumnInfo(defaultValue = "0")
    val isStreaming: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val note: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ChatDao {
    @Query(
        """
        SELECT c.id, c.title, c.modeName, c.engine, c.nextStep, c.createdAt, c.updatedAt,
               (SELECT COUNT(*) FROM messages m WHERE m.conversationId = c.id AND m.role != 'error') AS messageCount
        FROM conversations c
        WHERE c.engine = :engine
        ORDER BY c.updatedAt DESC
        """
    )
    fun observeConversationsByEngine(engine: String): Flow<List<ConversationSummary>>

    @Query(
        """
        SELECT c.id, c.title, c.modeName, c.engine, c.nextStep, c.createdAt, c.updatedAt,
               (SELECT COUNT(*) FROM messages m WHERE m.conversationId = c.id AND m.role != 'error') AS messageCount
        FROM conversations c
        ORDER BY c.updatedAt DESC
        """
    )
    fun observeAllConversations(): Flow<List<ConversationSummary>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversationById(id: Long): ConversationEntity?

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestConversation(): ConversationEntity?

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ConversationEntity): Long

    @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateConversationTitle(id: Long, title: String, updatedAt: Long)

    @Query("UPDATE conversations SET modeName = :modeName, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateConversationMode(id: Long, modeName: String, updatedAt: Long)

    @Query("UPDATE conversations SET nextStep = :nextStep, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateConversationNextStep(id: Long, nextStep: String?, updatedAt: Long)

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchConversation(id: Long, updatedAt: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversationById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("UPDATE messages SET content = :content, isStreaming = :isStreaming WHERE id = :id")
    suspend fun updateMessageContent(id: Long, content: String, isStreaming: Boolean)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessageById(id: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId AND role = 'error'")
    suspend fun deleteErrorMessagesForConversation(conversationId: Long)

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()

    // Memories
    @Query("SELECT * FROM memories ORDER BY timestamp DESC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories ORDER BY timestamp DESC")
    suspend fun getMemoriesOnce(): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(memory: MemoryEntity): Long

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemoryById(id: Long)

    @Query("DELETE FROM memories")
    suspend fun deleteAllMemories()
}

@Database(
    entities = [ConversationEntity::class, MessageEntity::class, MemoryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class ChatDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "conversations", "engine")) {
                    db.execSQL("ALTER TABLE conversations ADD COLUMN engine TEXT NOT NULL DEFAULT 'gemini'")
                }
                if (!hasColumn(db, "conversations", "nextStep")) {
                    db.execSQL("ALTER TABLE conversations ADD COLUMN nextStep TEXT DEFAULT NULL")
                }
                if (!hasColumn(db, "messages", "engine")) {
                    db.execSQL("ALTER TABLE messages ADD COLUMN engine TEXT")
                }
                if (!hasColumn(db, "messages", "isStreaming")) {
                    db.execSQL("ALTER TABLE messages ADD COLUMN isStreaming INTEGER NOT NULL DEFAULT 0")
                }
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS memories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        note TEXT NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

    }
}

private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
    db.query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndexOrThrow("name")
        while (cursor.moveToNext()) {
            if (cursor.getString(nameIndex) == column) return true
        }
    }
    return false
}
