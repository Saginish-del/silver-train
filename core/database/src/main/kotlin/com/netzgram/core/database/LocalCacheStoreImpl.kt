package com.netzgram.core.database

import androidx.room.withTransaction
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.LocalCacheStore
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageReactionInfo
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.VaultDeletedMessage
import com.netzgram.core.model.VaultEditedMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class LocalCacheStoreImpl(
    private val database: NetzDatabase,
    private val mediaCacheDir: File,
) : LocalCacheStore {

    override fun observeChats(): Flow<List<ChatSummary>> =
        database.chatDao()
            .observeChats()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    override fun observeArchivedChats(): Flow<List<ChatSummary>> =
        database.chatDao()
            .observeArchivedChats()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    override fun observeChat(chatId: Long): Flow<ChatSummary?> =
        database.chatDao()
            .observeById(chatId)
            .map { it?.toDomain() }
            .flowOn(Dispatchers.IO)

    override suspend fun getCachedChatsSnapshot(): List<ChatSummary> = withContext(Dispatchers.IO) {
        database.chatDao().getAllSnapshot().map { it.toDomain() }
    }

    override suspend fun upsertChats(chats: List<ChatSummary>) {
        if (chats.isEmpty()) return
        withContext(Dispatchers.IO) {
            database.chatDao().upsertAll(chats.map { it.toEntity() })
        }
    }

    override suspend fun upsertChat(chat: ChatSummary) {
        withContext(Dispatchers.IO) {
            database.chatDao().upsert(chat.toEntity())
        }
    }

    override suspend fun deleteChat(chatId: Long) {
        withContext(Dispatchers.IO) {
            database.chatDao().deleteById(chatId)
        }
    }

    override suspend fun deleteRegularMessagesByChat(chatId: Long) {
        withContext(Dispatchers.IO) {
            database.messageDao().deleteRegularByChat(chatId)
        }
    }

    override suspend fun updateChatAvatarLocalPath(fileId: Int, localPath: String) {
        if (localPath.isBlank()) return
        withContext(Dispatchers.IO) {
            database.chatDao().updateAvatarLocalPath(fileId, localPath)
        }
    }

    override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> =
        database.messageDao()
            .observeByChat(chatId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    override suspend fun getMessageSnapshot(chatId: Long, messageId: Long): ChatMessage? = withContext(Dispatchers.IO) {
        database.messageDao().getById(chatId, messageId)?.toDomain()
    }

    override suspend fun upsertMessages(messages: List<ChatMessage>) {
        if (messages.isEmpty()) return
        withContext(Dispatchers.IO) {
            val dao = database.messageDao()
            database.withTransaction {
                val merged = ArrayList<MessageEntity>(messages.size)
                messages.groupBy { it.chatId }.forEach { (chatId, chatMessages) ->
                    val existingById = HashMap<Long, MessageEntity>(chatMessages.size)
                    chatMessages.map { it.id }.distinct().chunked(900).forEach { chunk ->
                        dao.getByIds(chatId, chunk).forEach { existing ->
                            existingById[existing.id] = existing
                        }
                    }
                    chatMessages.forEach { message ->
                        val incoming = message.toEntity()
                        val existing = existingById[incoming.id]
                        merged.add(
                            if (existing != null) {
                                incoming.copy(
                                    isDeletedRemotely = existing.isDeletedRemotely || incoming.isDeletedRemotely,
                                    editHistoryCount = maxOf(existing.editHistoryCount, incoming.editHistoryCount),
                                )
                            } else {
                                incoming
                            },
                        )
                    }
                }
                dao.upsertAll(merged)
            }
        }
    }

    override suspend fun upsertMessage(message: ChatMessage) {
        withContext(Dispatchers.IO) {
            val dao = database.messageDao()
            database.withTransaction {
                val existing = dao.getById(message.chatId, message.id)
                val incoming = message.toEntity()
                val merged = if (existing != null) {
                    incoming.copy(
                        isDeletedRemotely = existing.isDeletedRemotely || incoming.isDeletedRemotely,
                        editHistoryCount = maxOf(existing.editHistoryCount, incoming.editHistoryCount),
                    )
                } else {
                    incoming
                }
                dao.upsert(merged)
            }
        }
    }

    override suspend fun replacePendingMessage(chatId: Long, oldMessageId: Long, confirmed: ChatMessage) {
        withContext(Dispatchers.IO) {
            database.messageDao().replacePendingMessage(chatId, oldMessageId, confirmed.toEntity())
        }
    }

    override suspend fun markMessagesDeletedRemotely(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            database.messageDao().markMessagesDeletedRemotely(chatId, messageIds)
        }
    }

    override suspend fun deleteMessages(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            database.messageDao().deleteMessagesChunked(chatId, messageIds)
        }
    }

    override suspend fun updateMessageReactions(
        chatId: Long,
        messageId: Long,
        reactions: List<MessageReactionInfo>,
    ) {
        withContext(Dispatchers.IO) {
            database.messageDao().updateReactions(chatId, messageId, reactions.toReactionsJson())
        }
    }

    override suspend fun saveEditRevision(
        chatId: Long,
        messageId: Long,
        previousText: String,
        editedAtEpochSec: Int,
    ) {
        if (previousText.isBlank()) return
        withContext(Dispatchers.IO) {
            val historyDao = database.editHistoryDao()
            val messageDao = database.messageDao()
            database.withTransaction {
                val latest = historyDao.getLatest(chatId, messageId)
                if (latest?.previousText == previousText) {
                    return@withTransaction
                }
                historyDao.insert(
                    MessageEditHistoryEntity(
                        chatId = chatId,
                        messageId = messageId,
                        previousText = previousText,
                        editedAtEpochSec = editedAtEpochSec,
                    ),
                )
                val count = historyDao.countForMessage(chatId, messageId)
                messageDao.updateEditHistoryCount(chatId, messageId, count)
            }
        }
    }

    override fun observeEditHistory(chatId: Long, messageId: Long): Flow<List<MessageEditRevision>> =
        database.editHistoryDao()
            .observeHistory(chatId, messageId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    override fun observeDeletedVaultMessages(): Flow<List<VaultDeletedMessage>> =
        database.messageDao()
            .observeDeletedVaultMessages()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)

    override fun observeEditedVaultMessages(): Flow<List<VaultEditedMessage>> =
        combine(
            database.messageDao().observeEditedVaultMessages(),
            database.editHistoryDao().observeAllHistory(),
        ) { rows, allRevisions ->
            val revisionsByKey = allRevisions
                .map { it.toDomain() }
                .groupBy { it.chatId to it.messageId }
            rows.map { row ->
                VaultEditedMessage(
                    chatId = row.message.chatId,
                    chatTitle = row.chatTitle,
                    message = row.message.toDomain(),
                    revisions = revisionsByKey[row.message.chatId to row.message.id].orEmpty(),
                )
            }
        }.flowOn(Dispatchers.IO)

    override fun observeUser(userId: Long): Flow<UserProfile?> =
        database.userDao()
            .observeById(userId)
            .map { it?.toDomain() }
            .flowOn(Dispatchers.IO)

    override suspend fun getUserSnapshot(userId: Long): UserProfile? = withContext(Dispatchers.IO) {
        database.userDao().getById(userId)?.toDomain()
    }

    override suspend fun upsertUser(user: UserProfile) {
        withContext(Dispatchers.IO) {
            database.userDao().upsert(user.toEntity())
        }
    }

    override suspend fun updateUserAvatarLocalPath(fileId: Int, localPath: String) {
        if (localPath.isBlank()) return
        withContext(Dispatchers.IO) {
            database.userDao().updateAvatarLocalPath(fileId, localPath)
        }
    }

    override suspend fun getCacheStats(): CacheStats = withContext(Dispatchers.IO) {
        CacheStats(
            cachedChatsCount = database.chatDao().count(),
            cachedMessagesCount = database.messageDao().count(),
            cachedUsersCount = database.userDao().count(),
            mediaCacheBytes = calculateDirectorySize(mediaCacheDir),
        )
    }

    override suspend fun pruneOldMediaCache(maxAgeHours: Int): Long {
        if (maxAgeHours <= 0) return 0L
        return withContext(Dispatchers.IO) {
            if (!mediaCacheDir.exists() || !mediaCacheDir.isDirectory) return@withContext 0L
            val cutoffMillis = System.currentTimeMillis() - maxAgeHours.toLong() * 3_600_000L
            var freedBytes = 0L
            val dirsToPrune = ArrayDeque<File>()
            val stack = ArrayDeque<File>()
            stack.addLast(mediaCacheDir)
            while (stack.isNotEmpty()) {
                val current = stack.removeLast()
                val children = current.listFiles() ?: continue
                for (child in children) {
                    if (child.isDirectory) {
                        stack.addLast(child)
                        dirsToPrune.addLast(child)
                    } else if (child.isFile && child.lastModified() < cutoffMillis) {
                        val size = child.length()
                        if (child.delete()) {
                            freedBytes += size
                        }
                    }
                }
            }
            while (dirsToPrune.isNotEmpty()) {
                val dir = dirsToPrune.removeLast()
                if (dir.isDirectory && dir.listFiles().isNullOrEmpty()) {
                    dir.delete()
                }
            }
            freedBytes
        }
    }

    override suspend fun clearAllCache() {
        withContext(Dispatchers.IO) {
            database.clearAllTables()
            clearDirectoryContents(mediaCacheDir)
        }
    }

    private fun calculateDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var totalBytes = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    stack.addLast(child)
                } else if (child.isFile) {
                    totalBytes += child.length()
                }
            }
        }
        return totalBytes
    }

    private fun clearDirectoryContents(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            child.deleteRecursively()
        }
    }
}
