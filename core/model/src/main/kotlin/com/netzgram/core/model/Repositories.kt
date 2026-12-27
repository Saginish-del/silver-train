package com.netzgram.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    val authState: StateFlow<AuthState>
    val connectionStatus: StateFlow<ConnectionStatus>

    fun start()
    suspend fun submitPhoneNumber(phoneNumber: String): AppResult<Unit>
    suspend fun submitAuthCode(code: String): AppResult<Unit>
    suspend fun resendAuthCode(): AppResult<Unit>
    suspend fun submitPassword(password: String): AppResult<Unit>
    suspend fun registerUser(firstName: String, lastName: String): AppResult<Unit>
    suspend fun logOut(): AppResult<Unit>
}

interface ChatRepository {
    val chats: StateFlow<List<ChatSummary>>
    val archivedChats: StateFlow<List<ChatSummary>>
    val chatFolders: StateFlow<List<TelegramChatFolder>>
    val isLoadingMore: StateFlow<Boolean>

    suspend fun loadMoreChats(limit: Int = 30): AppResult<Unit>
    suspend fun loadArchivedChats(limit: Int = 30): AppResult<Unit>
    suspend fun loadFolderChats(folderId: Int, limit: Int = 30): AppResult<Unit>
    suspend fun refreshChats(): AppResult<Unit>
    fun observeChat(chatId: Long): Flow<ChatSummary?>
    suspend fun getChat(chatId: Long): AppResult<ChatSummary>
    suspend fun getChatProfile(chatId: Long): AppResult<ChatProfileInfo>
    suspend fun searchChats(query: String, includeGlobal: Boolean = true): AppResult<List<ChatSummary>>
    suspend fun togglePinChat(chatId: Long, isPinned: Boolean): AppResult<Unit>
    suspend fun toggleMuteChat(chatId: Long, mute: Boolean): AppResult<Unit>
    suspend fun setChatDraft(chatId: Long, text: String?, replyToMessageId: Long? = null): AppResult<Unit>
    suspend fun getChatMembers(chatId: Long, query: String = "", limit: Int = 50): AppResult<List<ChatMemberInfo>>
    suspend fun getBotCommands(chatId: Long): AppResult<List<BotCommandInfo>> = AppResult.Success(emptyList())
    suspend fun searchGlobal(query: String, limit: Int = 25): AppResult<GlobalSearchResult> = AppResult.Success(GlobalSearchResult())
    suspend fun toggleArchiveChat(chatId: Long, archive: Boolean): AppResult<Unit> = AppResult.Success(Unit)
    suspend fun toggleMarkChatAsUnread(chatId: Long, unread: Boolean): AppResult<Unit> = AppResult.Success(Unit)
    suspend fun getSavedMessagesChatId(): AppResult<Long?> = AppResult.Success(null)
    suspend fun getChatDeleteCapabilities(chatId: Long): AppResult<ChatDeleteCapabilities> =
        AppResult.Success(
            ChatDeleteCapabilities(
                chatId = chatId,
                title = chats.value.firstOrNull { it.id == chatId }?.title
                    ?: archivedChats.value.firstOrNull { it.id == chatId }?.title
                    ?: "",
                kind = chats.value.firstOrNull { it.id == chatId }?.kind
                    ?: archivedChats.value.firstOrNull { it.id == chatId }?.kind
                    ?: ChatKind.PRIVATE,
            ),
        )
    suspend fun deleteOrLeaveChat(chatId: Long, deleteForAll: Boolean = false): AppResult<Unit> = AppResult.Success(Unit)
    suspend fun clearChatHistory(chatId: Long, revoke: Boolean = false): AppResult<Unit> = AppResult.Success(Unit)
    suspend fun openChat(chatId: Long)
    suspend fun closeChat(chatId: Long)
}

interface MessageRepository {
    fun observeMessages(chatId: Long): Flow<List<ChatMessage>>
    suspend fun loadHistory(chatId: Long, fromMessageId: Long = 0L, limit: Int = 40): AppResult<Int>
    suspend fun sendTextMessage(
        chatId: Long,
        text: String,
        replyToMessageId: Long? = null,
        disableNotification: Boolean = false,
        scheduleDateEpochSec: Int? = null,
    ): AppResult<ChatMessage>
    suspend fun sendPhotoMessage(
        chatId: Long,
        localPath: String,
        caption: String = "",
        width: Int = 0,
        height: Int = 0,
        replyToMessageId: Long? = null,
    ): AppResult<ChatMessage>
    suspend fun sendDocumentMessage(
        chatId: Long,
        localPath: String,
        caption: String = "",
        replyToMessageId: Long? = null,
    ): AppResult<ChatMessage>
    suspend fun sendVoiceMessage(
        chatId: Long,
        localPath: String,
        durationSec: Int,
        waveform: ByteArray = ByteArray(0),
        replyToMessageId: Long? = null,
    ): AppResult<ChatMessage>
    suspend fun sendStickerMessage(
        chatId: Long,
        fileId: Int,
        width: Int,
        height: Int,
        emoji: String = "",
        replyToMessageId: Long? = null,
    ): AppResult<ChatMessage>
    suspend fun sendAnimationMessage(
        chatId: Long,
        fileId: Int,
        width: Int,
        height: Int,
        durationSec: Int = 0,
        replyToMessageId: Long? = null,
    ): AppResult<ChatMessage>
    suspend fun editTextMessage(chatId: Long, messageId: Long, newText: String): AppResult<Unit>
    suspend fun deleteMessages(chatId: Long, messageIds: List<Long>, revokeForAll: Boolean = true): AppResult<Unit>
    suspend fun forwardMessages(
        fromChatId: Long,
        toChatId: Long,
        messageIds: List<Long>,
        sendCopy: Boolean = false,
        removeCaption: Boolean = false,
    ): AppResult<Unit>
    suspend fun markMessagesRead(chatId: Long, messageIds: List<Long>)
    suspend fun sendTypingAction(chatId: Long, isTyping: Boolean)
    suspend fun toggleReaction(
        chatId: Long,
        messageId: Long,
        emoji: String,
        currentlyChosen: Boolean,
    ): AppResult<Unit>
    suspend fun searchMessagesInChat(
        chatId: Long,
        query: String,
        senderUserId: Long? = null,
        limit: Int = 50,
    ): AppResult<List<ChatMessage>>
    suspend fun getPinnedMessages(chatId: Long, limit: Int = 20): AppResult<List<ChatMessage>>
    suspend fun pinMessage(chatId: Long, messageId: Long, disableNotification: Boolean = true): AppResult<Unit>
    suspend fun unpinMessage(chatId: Long, messageId: Long): AppResult<Unit>
    suspend fun getFirstMessageId(chatId: Long): AppResult<Long?>
    suspend fun translateText(text: String, toLanguageCode: String = "ru"): AppResult<String>
    suspend fun getMessageLink(chatId: Long, messageId: Long): AppResult<String>
    suspend fun getMessageThread(chatId: Long, messageId: Long): AppResult<MessageThreadSession>
    suspend fun getMessageThreadHistory(
        chatId: Long,
        messageId: Long,
        fromMessageId: Long = 0L,
        limit: Int = 40,
    ): AppResult<List<ChatMessage>>
    suspend fun sendThreadTextMessage(
        threadChatId: Long,
        messageThreadId: Long,
        text: String,
    ): AppResult<ChatMessage>
    suspend fun getInstalledStickerPacks(): AppResult<List<StickerPackInfo>>
    suspend fun getStickerPack(setId: Long): AppResult<List<StickerItem>>
    suspend fun getRecentStickers(): AppResult<List<StickerItem>>
    suspend fun searchStickers(query: String, limit: Int = 24): AppResult<List<StickerItem>>
    suspend fun setPollAnswer(chatId: Long, messageId: Long, optionIds: List<Int>): AppResult<Unit> = AppResult.Success(Unit)
    suspend fun stopPoll(chatId: Long, messageId: Long): AppResult<Unit> = AppResult.Success(Unit)
    suspend fun searchSharedMedia(
        chatId: Long,
        filter: SharedMediaFilter,
        fromMessageId: Long = 0L,
        limit: Int = 40,
    ): AppResult<List<ChatMessage>> = AppResult.Success(emptyList())
    suspend fun getInlineQueryResults(
        botUsername: String,
        chatId: Long,
        query: String,
        offset: String = "",
    ): AppResult<List<InlineBotResult>> = AppResult.Success(emptyList())
    suspend fun sendInlineQueryResult(
        chatId: Long,
        queryId: Long,
        resultId: String,
        replyToMessageId: Long? = null,
        disableNotification: Boolean = false,
    ): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Not supported")
    suspend fun getStickerSetDetail(setId: Long): AppResult<StickerPackDetail> = AppResult.Error(code = -1, message = "Not supported")
    suspend fun changeStickerSetInstalled(setId: Long, isInstalled: Boolean): AppResult<Unit> = AppResult.Success(Unit)
    suspend fun getStorageStatistics(): AppResult<StorageStats> = AppResult.Success(StorageStats())
    suspend fun optimizeStorage(maxAgeHours: Int = 0): AppResult<Unit> = AppResult.Success(Unit)
    suspend fun getSavedAnimations(): AppResult<List<AnimationItem>>
    fun observeEditHistory(chatId: Long, messageId: Long): Flow<List<MessageEditRevision>>
    fun observeVaultDeletedMessages(): Flow<List<VaultDeletedMessage>>
    fun observeVaultEditedMessages(): Flow<List<VaultEditedMessage>>
}

interface MediaRepository {
    fun observeFile(fileId: Int): Flow<MediaFile>
    suspend fun downloadFile(fileId: Int, priority: Int = 16): AppResult<MediaFile>
    suspend fun cancelDownload(fileId: Int): AppResult<Unit>
    suspend fun getLocalPathIfReady(fileId: Int): String?
}

interface UserRepository {
    val currentUser: StateFlow<UserProfile?>

    suspend fun refreshCurrentUser(): AppResult<UserProfile>
    fun observeUser(userId: Long): Flow<UserProfile?>
    suspend fun getUser(userId: Long): AppResult<UserProfile>
    suspend fun updateProfileName(firstName: String, lastName: String): AppResult<Unit>
    suspend fun updateBio(bio: String): AppResult<Unit>
}

interface LocalCacheStore {
    fun observeChats(): Flow<List<ChatSummary>>
    fun observeArchivedChats(): Flow<List<ChatSummary>>
    fun observeChat(chatId: Long): Flow<ChatSummary?>
    suspend fun getCachedChatsSnapshot(): List<ChatSummary>
    suspend fun upsertChats(chats: List<ChatSummary>)
    suspend fun upsertChat(chat: ChatSummary)
    suspend fun deleteChat(chatId: Long)
    suspend fun deleteRegularMessagesByChat(chatId: Long) {}
    suspend fun updateChatAvatarLocalPath(fileId: Int, localPath: String)

    fun observeMessages(chatId: Long): Flow<List<ChatMessage>>
    suspend fun getMessageSnapshot(chatId: Long, messageId: Long): ChatMessage?
    suspend fun upsertMessages(messages: List<ChatMessage>)
    suspend fun upsertMessage(message: ChatMessage)
    suspend fun replacePendingMessage(chatId: Long, oldMessageId: Long, confirmed: ChatMessage)
    suspend fun markMessagesDeletedRemotely(chatId: Long, messageIds: List<Long>)
    suspend fun deleteMessages(chatId: Long, messageIds: List<Long>)
    suspend fun updateMessageReactions(chatId: Long, messageId: Long, reactions: List<MessageReactionInfo>)

    suspend fun saveEditRevision(
        chatId: Long,
        messageId: Long,
        previousText: String,
        editedAtEpochSec: Int,
    )
    fun observeEditHistory(chatId: Long, messageId: Long): Flow<List<MessageEditRevision>>
    fun observeDeletedVaultMessages(): Flow<List<VaultDeletedMessage>>
    fun observeEditedVaultMessages(): Flow<List<VaultEditedMessage>>

    fun observeUser(userId: Long): Flow<UserProfile?>
    suspend fun getUserSnapshot(userId: Long): UserProfile?
    suspend fun upsertUser(user: UserProfile)
    suspend fun updateUserAvatarLocalPath(fileId: Int, localPath: String)

    suspend fun getCacheStats(): CacheStats
    suspend fun pruneOldMediaCache(maxAgeHours: Int): Long
    suspend fun clearAllCache()
}

interface NetzSettingsRepository {
    val appearance: StateFlow<AppearanceSettings>

    suspend fun updateAccent(accent: EmeraldAccent)
    suspend fun updateDensity(density: ChatDensity)
    suspend fun updateBubbleCornerRadius(radiusDp: Int)
    suspend fun updateFontScale(scale: Float)
    suspend fun updateTrueAmoled(enabled: Boolean)
    suspend fun updateStickerSize(sizeDp: Int)
    suspend fun updateShowTimeWithSeconds(enabled: Boolean)
    suspend fun updateHidePhoneNumber(enabled: Boolean)
    suspend fun updateDoubleTapAction(action: DoubleTapAction)
    suspend fun updateDisableNextVoiceAutoplay(disabled: Boolean)
    suspend fun updateCompactMessageMenu(compact: Boolean)
    suspend fun updateAutoTranslateChats(enabled: Boolean) {}
    suspend fun updateAutoCacheClear(interval: AutoCacheClearInterval)
    suspend fun updateVideoNoteQuality(quality: VideoNoteQuality)
    suspend fun setChatLocked(chatId: Long, locked: Boolean)
    suspend fun setChatLockPin(pin: String?)
    fun verifyChatLockPin(pin: String): Boolean
    suspend fun isCoreFeatureEnabled(featureId: String, defaultValue: Boolean = false): Boolean
    suspend fun setCoreFeatureEnabled(featureId: String, enabled: Boolean)
    suspend fun getCacheStats(): CacheStats
    suspend fun clearCache(): AppResult<Unit>
}
