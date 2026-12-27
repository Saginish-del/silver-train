package com.netzgram.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY isPinned DESC, chat_order DESC, lastMessageDateEpochSec DESC")
    fun observeAll(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE isArchived = 0 ORDER BY isPinned DESC, chat_order DESC, lastMessageDateEpochSec DESC")
    fun observeChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE isArchived = 1 ORDER BY isPinned DESC, chat_order DESC, lastMessageDateEpochSec DESC")
    fun observeArchivedChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    fun observeById(chatId: Long): Flow<ChatEntity?>

    @Query("SELECT * FROM chats ORDER BY isPinned DESC, chat_order DESC, lastMessageDateEpochSec DESC")
    suspend fun getAllSnapshot(): List<ChatEntity>

    @Upsert
    suspend fun upsertAll(chats: List<ChatEntity>)

    @Upsert
    suspend fun upsert(chat: ChatEntity)

    @Query("UPDATE chats SET avatarLocalPath = :localPath, avatarIsDownloaded = 1 WHERE avatarFileId = :fileId")
    suspend fun updateAvatarLocalPath(fileId: Int, localPath: String)

    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun deleteById(chatId: Long)

    @Query("SELECT COUNT(*) FROM chats")
    suspend fun count(): Int

    @Query("DELETE FROM chats")
    suspend fun clearAll()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY dateEpochSec ASC, id ASC")
    fun observeByChat(chatId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE chatId = :chatId AND id = :messageId LIMIT 1")
    suspend fun getById(chatId: Long, messageId: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE chatId = :chatId AND id IN (:messageIds)")
    suspend fun getByIds(chatId: Long, messageIds: List<Long>): List<MessageEntity>

    @Upsert
    suspend fun upsertAll(messages: List<MessageEntity>)

    @Upsert
    suspend fun upsert(message: MessageEntity)

    @Query("DELETE FROM messages WHERE chatId = :chatId AND id = :messageId")
    suspend fun deleteById(chatId: Long, messageId: Long)

    @Query("DELETE FROM messages WHERE chatId = :chatId AND id IN (:messageIds)")
    suspend fun deleteByIds(chatId: Long, messageIds: List<Long>)

    @Query("DELETE FROM messages WHERE chatId = :chatId AND isDeletedRemotely = 0 AND editHistoryCount = 0 AND editDateEpochSec = 0")
    suspend fun deleteRegularByChat(chatId: Long)

    @Query("UPDATE messages SET isDeletedRemotely = 1 WHERE chatId = :chatId AND id IN (:messageIds)")
    suspend fun markDeletedRemotely(chatId: Long, messageIds: List<Long>)

    @Query(
        "SELECT m.*, COALESCE(c.title, 'Chat #' || m.chatId) AS chatTitle " +
            "FROM messages m " +
            "LEFT JOIN chats c ON m.chatId = c.id " +
            "WHERE m.isDeletedRemotely = 1 " +
            "ORDER BY m.dateEpochSec DESC, m.id DESC",
    )
    fun observeDeletedVaultMessages(): Flow<List<VaultDeletedMessageRow>>

    @Query(
        "SELECT m.*, COALESCE(c.title, 'Chat #' || m.chatId) AS chatTitle " +
            "FROM messages m " +
            "LEFT JOIN chats c ON m.chatId = c.id " +
            "WHERE m.editHistoryCount > 0 OR m.editDateEpochSec > 0 " +
            "ORDER BY m.dateEpochSec DESC, m.id DESC",
    )
    fun observeEditedVaultMessages(): Flow<List<VaultDeletedMessageRow>>

    @Query("UPDATE messages SET reactionsJson = :reactionsJson WHERE chatId = :chatId AND id = :messageId")
    suspend fun updateReactions(chatId: Long, messageId: Long, reactionsJson: String)

    @Query("UPDATE messages SET editHistoryCount = editHistoryCount + 1 WHERE chatId = :chatId AND id = :messageId")
    suspend fun incrementEditHistoryCount(chatId: Long, messageId: Long)

    @Query("UPDATE messages SET editHistoryCount = :count WHERE chatId = :chatId AND id = :messageId")
    suspend fun updateEditHistoryCount(chatId: Long, messageId: Long, count: Int)

    @Transaction
    suspend fun replacePendingMessage(chatId: Long, oldMessageId: Long, newEntity: MessageEntity) {
        deleteById(chatId, oldMessageId)
        upsert(newEntity)
    }

    @Transaction
    suspend fun markMessagesDeletedRemotely(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        messageIds.chunked(900).forEach { chunk ->
            markDeletedRemotely(chatId, chunk)
        }
    }

    @Transaction
    suspend fun deleteMessagesChunked(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        messageIds.chunked(900).forEach { chunk ->
            deleteByIds(chatId, chunk)
        }
    }

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun count(): Int

    @Query("DELETE FROM messages")
    suspend fun clearAll()
}

@Dao
interface MessageEditHistoryDao {
    @Insert
    suspend fun insert(entity: MessageEditHistoryEntity)

    @Query(
        "SELECT * FROM message_edit_history " +
            "WHERE chatId = :chatId AND messageId = :messageId " +
            "ORDER BY editedAtEpochSec DESC, id DESC LIMIT 1",
    )
    suspend fun getLatest(chatId: Long, messageId: Long): MessageEditHistoryEntity?

    @Query(
        "SELECT * FROM message_edit_history " +
            "WHERE chatId = :chatId AND messageId = :messageId " +
            "ORDER BY editedAtEpochSec DESC, id DESC",
    )
    fun observeHistory(chatId: Long, messageId: Long): Flow<List<MessageEditHistoryEntity>>

    @Query("SELECT * FROM message_edit_history ORDER BY editedAtEpochSec DESC, id DESC")
    fun observeAllHistory(): Flow<List<MessageEditHistoryEntity>>

    @Query("SELECT COUNT(*) FROM message_edit_history WHERE chatId = :chatId AND messageId = :messageId")
    suspend fun countForMessage(chatId: Long, messageId: Long): Int

    @Query("DELETE FROM message_edit_history")
    suspend fun deleteAll()
}

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    fun observeById(userId: Long): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getById(userId: Long): UserEntity?

    @Upsert
    suspend fun upsert(user: UserEntity)

    @Query("UPDATE users SET avatarLocalPath = :localPath, avatarIsDownloaded = 1 WHERE avatarFileId = :fileId")
    suspend fun updateAvatarLocalPath(fileId: Int, localPath: String)

    @Query("SELECT COUNT(*) FROM users")
    suspend fun count(): Int

    @Query("DELETE FROM users")
    suspend fun clearAll()
}
