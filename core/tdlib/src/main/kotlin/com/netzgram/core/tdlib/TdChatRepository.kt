package com.netzgram.core.tdlib

import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.BotCommandInfo
import com.netzgram.core.model.ChatDeleteCapabilities
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMemberInfo
import com.netzgram.core.model.ChatProfileInfo
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.GlobalSearchResult
import com.netzgram.core.model.LocalCacheStore
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.NetzCoreRegistry
import com.netzgram.core.model.TelegramChatFolder
import com.netzgram.core.model.UserPresence
import com.netzgram.core.model.UserRepository
import com.netzgram.core.model.getOrNull
import com.netzgram.core.model.map
import com.netzgram.core.model.toPreviewText
import com.netzgram.core.tdlib.TdMappers.senderId
import com.netzgram.core.tdlib.TdMappers.toDomain
import com.netzgram.core.tdlib.TdMappers.toDomainBody
import com.netzgram.core.tdlib.TdMappers.toKind
import com.netzgram.core.tdlib.TdMappers.toTypingText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.util.concurrent.ConcurrentHashMap

class TdChatRepository(
    private val clientManager: TdClientManager,
    private val localCacheStore: LocalCacheStore,
    private val userRepository: UserRepository,
    private val mediaRepository: MediaRepository,
    private val netzCoreRegistry: NetzCoreRegistry,
    private val externalScope: CoroutineScope,
) : ChatRepository {

    private val chatCache = ConcurrentHashMap<Long, ChatSummary>()
    private val chatTypeCache = ConcurrentHashMap<Long, TdApi.ChatType>()
    private val chatPermissionsCache = ConcurrentHashMap<Long, TdApi.ChatPermissions>()
    private val supergroupCache = ConcurrentHashMap<Long, TdApi.Supergroup>()
    private val basicGroupCache = ConcurrentHashMap<Long, TdApi.BasicGroup>()
    private val typingTexts = ConcurrentHashMap<Long, String>()
    private val typingJobs = ConcurrentHashMap<Long, Job>()
    private val senderNameCache = ConcurrentHashMap<Long, String>()
    private val activeAvatarDownloads = ConcurrentHashMap.newKeySet<Int>()

    private val _isLoadingMore = MutableStateFlow(false)
    override val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _chatFolders = MutableStateFlow<List<TelegramChatFolder>>(emptyList())
    override val chatFolders: StateFlow<List<TelegramChatFolder>> = _chatFolders.asStateFlow()

    private val chatComparator = compareByDescending<ChatSummary> { it.isPinned }
        .thenByDescending { it.order }
        .thenByDescending { it.lastMessageDateEpochSec }

    override val chats: StateFlow<List<ChatSummary>> = localCacheStore.observeChats()
        .map { list ->
            list.map { chat ->
                chatCache[chat.id] = chat
                val typing = typingTexts[chat.id]
                if (typing != null) chat.copy(typingText = typing) else chat
            }.sortedWith(chatComparator)
        }
        .stateIn(externalScope, SharingStarted.Eagerly, emptyList())

    override val archivedChats: StateFlow<List<ChatSummary>> = localCacheStore.observeArchivedChats()
        .map { list ->
            list.map { chat ->
                chatCache[chat.id] = chat
                val typing = typingTexts[chat.id]
                if (typing != null) chat.copy(typingText = typing) else chat
            }.sortedWith(chatComparator)
        }
        .stateIn(externalScope, SharingStarted.Eagerly, emptyList())

    init {
        externalScope.launch(Dispatchers.Default) {
            val snapshot = localCacheStore.getCachedChatsSnapshot()
            snapshot.forEach { chat ->
                chatCache[chat.id] = chat
                maybeDownloadAvatar(chat.avatar)
            }
        }

        externalScope.launch(Dispatchers.Default) {
            clientManager.authState.collect { state ->
                if (state is AuthState.Ready) {
                    loadMoreChats(30)
                }
            }
        }

        externalScope.launch(Dispatchers.Default) {
            clientManager.updates.collect { update ->
                handleUpdate(update)
            }
        }
    }

    private suspend fun handleUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateChatFolders -> {
                _chatFolders.value = update.chatFolders.orEmpty().map { it.toDomain() }
            }
            is TdApi.UpdateNewChat -> {
                val tdChat = update.chat
                cacheChatMetadata(tdChat)
                val peerUserId = extractPeerUserId(tdChat.type)
                val isBot = if (tdChat.type.toKind() == ChatKind.PRIVATE && peerUserId != null) {
                    resolveIsBot(peerUserId)
                } else {
                    false
                }
                val canSend = computeCanSendMessages(tdChat.type, tdChat.permissions, fetchIfMissing = false)
                val mapped = tdChat.toDomain(
                    senderNameResolver = { id -> resolveCachedSenderName(id) },
                    typingText = typingTexts[tdChat.id],
                    isBot = isBot,
                    canSendMessages = canSend,
                )
                upsertAndCache(mapped)
                maybeDownloadAvatar(mapped.avatar)
            }
            is TdApi.UpdateChatTitle -> {
                updateChat(update.chatId) { it.copy(title = update.title.orEmpty().ifBlank { it.title }) }
            }
            is TdApi.UpdateChatPhoto -> {
                val avatar = update.photo?.small?.toDomain()
                updateChat(update.chatId) { it.copy(avatar = avatar) }
                maybeDownloadAvatar(avatar)
            }
            is TdApi.UpdateChatLastMessage -> {
                val lastMsg = update.lastMessage
                val mainPos = update.positions.firstOrNull { it.list is TdApi.ChatListMain }
                val isArchived = update.positions.any { it.list is TdApi.ChatListArchive }
                val folderIds = update.positions.mapNotNull { (it.list as? TdApi.ChatListFolder)?.chatFolderId }
                val senderName = when {
                    lastMsg == null -> null
                    lastMsg.isOutgoing -> "You"
                    else -> resolveSenderName(lastMsg.senderId.senderId())
                }
                updateChat(update.chatId) { current ->
                    current.copy(
                        lastMessageId = lastMsg?.id ?: current.lastMessageId,
                        lastMessagePreview = lastMsg?.content?.toDomainBody()?.toPreviewText().orEmpty(),
                        lastMessageSenderName = senderName,
                        lastMessageDateEpochSec = lastMsg?.date ?: current.lastMessageDateEpochSec,
                        lastMessageIsOutgoing = lastMsg?.isOutgoing == true,
                        lastMessageIsRead = lastMsg != null && lastMsg.id <= current.lastReadOutboxMessageId,
                        isPinned = mainPos?.isPinned ?: current.isPinned,
                        isArchived = isArchived,
                        folderIds = folderIds,
                        order = mainPos?.order ?: current.order,
                    )
                }
            }
            is TdApi.UpdateChatPosition -> {
                when (val list = update.position.list) {
                    is TdApi.ChatListMain -> {
                        updateChat(update.chatId) { current ->
                            current.copy(
                                isPinned = update.position.isPinned,
                                order = update.position.order,
                            )
                        }
                    }
                    is TdApi.ChatListArchive -> {
                        val archived = update.position.order != 0L
                        updateChat(update.chatId) { current ->
                            current.copy(isArchived = archived)
                        }
                    }
                    is TdApi.ChatListFolder -> {
                        val folderId = list.chatFolderId
                        val present = update.position.order != 0L
                        updateChat(update.chatId) { current ->
                            val nextFolders = if (present) {
                                (current.folderIds + folderId).distinct()
                            } else {
                                current.folderIds.filter { it != folderId }
                            }
                            current.copy(folderIds = nextFolders)
                        }
                    }
                }
            }
            is TdApi.UpdateChatReadInbox -> {
                updateChat(update.chatId) { current ->
                    current.copy(
                        lastReadInboxMessageId = update.lastReadInboxMessageId,
                        unreadCount = update.unreadCount,
                    )
                }
            }
            is TdApi.UpdateChatReadOutbox -> {
                updateChat(update.chatId) { current ->
                    current.copy(
                        lastReadOutboxMessageId = update.lastReadOutboxMessageId,
                        lastMessageIsRead = current.lastMessageId > 0L && current.lastMessageId <= update.lastReadOutboxMessageId,
                    )
                }
            }
            is TdApi.UpdateChatDraftMessage -> {
                val draftText = (update.draftMessage?.content as? TdApi.DraftMessageContentText)
                    ?.text?.text?.takeIf { it.isNotBlank() }
                val mainPos = update.positions.firstOrNull { it.list is TdApi.ChatListMain }
                val isArchived = update.positions.any { it.list is TdApi.ChatListArchive }
                val folderIds = update.positions.mapNotNull { (it.list as? TdApi.ChatListFolder)?.chatFolderId }
                updateChat(update.chatId) { current ->
                    current.copy(
                        draftText = draftText,
                        isPinned = mainPos?.isPinned ?: current.isPinned,
                        isArchived = isArchived,
                        folderIds = folderIds,
                        order = mainPos?.order ?: current.order,
                    )
                }
            }
            is TdApi.UpdateChatNotificationSettings -> {
                updateChat(update.chatId) { current ->
                    current.copy(isMuted = update.notificationSettings.muteFor > 0)
                }
            }
            is TdApi.UpdateChatIsMarkedAsUnread -> {
                updateChat(update.chatId) { current ->
                    current.copy(isMarkedAsUnread = update.isMarkedAsUnread)
                }
            }
            is TdApi.UpdateChatPermissions -> {
                chatPermissionsCache[update.chatId] = update.permissions
                val chatType = chatTypeCache[update.chatId]
                val canSend = computeCanSendMessages(chatType, update.permissions, fetchIfMissing = false)
                updateChat(update.chatId) { current ->
                    current.copy(canSendMessages = canSend)
                }
            }
            is TdApi.UpdateSupergroup -> {
                val sg = update.supergroup
                supergroupCache[sg.id] = sg
                val matchingChatIds = chatTypeCache.entries
                    .filter { (_, type) -> type is TdApi.ChatTypeSupergroup && type.supergroupId == sg.id }
                    .map { it.key }
                matchingChatIds.forEach { chatId ->
                    val type = chatTypeCache[chatId]
                    val perms = chatPermissionsCache[chatId]
                    val canSend = computeCanSendMessages(type, perms, fetchIfMissing = false)
                    val existing = chatCache[chatId]
                    if (existing != null && existing.canSendMessages != canSend) {
                        upsertAndCache(existing.copy(canSendMessages = canSend))
                    }
                }
            }
            is TdApi.UpdateBasicGroup -> {
                val bg = update.basicGroup
                basicGroupCache[bg.id] = bg
                val matchingChatIds = chatTypeCache.entries
                    .filter { (_, type) -> type is TdApi.ChatTypeBasicGroup && type.basicGroupId == bg.id }
                    .map { it.key }
                matchingChatIds.forEach { chatId ->
                    val type = chatTypeCache[chatId]
                    val perms = chatPermissionsCache[chatId]
                    val canSend = computeCanSendMessages(type, perms, fetchIfMissing = false)
                    val existing = chatCache[chatId]
                    if (existing != null && existing.canSendMessages != canSend) {
                        upsertAndCache(existing.copy(canSendMessages = canSend))
                    }
                }
            }
            is TdApi.UpdateChatAction -> {
                handleChatAction(update)
            }
            is TdApi.UpdateUser -> {
                val user = update.user
                val isBot = user.type is TdApi.UserTypeBot
                val matchingChats = chatCache.values.filter { it.peerUserId == user.id && it.isBot != isBot }
                matchingChats.forEach { chat ->
                    upsertAndCache(chat.copy(isBot = isBot))
                }
            }
            is TdApi.UpdateFile -> {
                handleFileUpdate(update.file)
            }
            else -> Unit
        }
    }

    private fun cacheChatMetadata(tdChat: TdApi.Chat) {
        tdChat.type?.let { chatTypeCache[tdChat.id] = it }
        tdChat.permissions?.let { chatPermissionsCache[tdChat.id] = it }
    }

    private suspend fun computeCanSendMessages(
        chatType: TdApi.ChatType?,
        permissions: TdApi.ChatPermissions?,
        fetchIfMissing: Boolean,
    ): Boolean = when (chatType) {
        is TdApi.ChatTypeSupergroup -> {
            val sg = supergroupCache[chatType.supergroupId] ?: if (fetchIfMissing) {
                clientManager.send(TdApi.GetSupergroup(chatType.supergroupId)).getOrNull()?.also {
                    supergroupCache[it.id] = it
                }
            } else {
                null
            }
            computeSupergroupCanSend(chatType.isChannel, sg, permissions)
        }
        is TdApi.ChatTypeBasicGroup -> {
            val bg = basicGroupCache[chatType.basicGroupId] ?: if (fetchIfMissing) {
                clientManager.send(TdApi.GetBasicGroup(chatType.basicGroupId)).getOrNull()?.also {
                    basicGroupCache[it.id] = it
                }
            } else {
                null
            }
            computeBasicGroupCanSend(bg, permissions)
        }
        is TdApi.ChatTypePrivate -> {
            if (chatType.userId == TELEGRAM_SYSTEM_USER_ID) false
            else permissions?.canSendBasicMessages ?: true
        }
        else -> permissions?.canSendBasicMessages ?: true
    }

    private fun computeSupergroupCanSend(
        isChannel: Boolean,
        sg: TdApi.Supergroup?,
        permissions: TdApi.ChatPermissions?,
    ): Boolean {
        if (sg == null) {
            return if (isChannel) false else permissions?.canSendBasicMessages ?: true
        }
        val status = sg.status
        return if (isChannel || sg.isChannel) {
            status is TdApi.ChatMemberStatusCreator ||
                (status is TdApi.ChatMemberStatusAdministrator && status.rights?.canPostMessages == true)
        } else {
            when (status) {
                is TdApi.ChatMemberStatusCreator -> true
                is TdApi.ChatMemberStatusAdministrator -> true
                is TdApi.ChatMemberStatusLeft -> false
                is TdApi.ChatMemberStatusBanned -> false
                is TdApi.ChatMemberStatusRestricted -> status.isMember && (status.permissions?.canSendBasicMessages ?: false)
                is TdApi.ChatMemberStatusMember -> permissions?.canSendBasicMessages ?: true
                else -> permissions?.canSendBasicMessages ?: true
            }
        }
    }

    private fun computeBasicGroupCanSend(
        bg: TdApi.BasicGroup?,
        permissions: TdApi.ChatPermissions?,
    ): Boolean {
        if (bg == null) {
            return permissions?.canSendBasicMessages ?: true
        }
        return when (val status = bg.status) {
            is TdApi.ChatMemberStatusCreator -> true
            is TdApi.ChatMemberStatusAdministrator -> true
            is TdApi.ChatMemberStatusLeft -> false
            is TdApi.ChatMemberStatusBanned -> false
            is TdApi.ChatMemberStatusRestricted -> status.isMember && (status.permissions?.canSendBasicMessages ?: false)
            is TdApi.ChatMemberStatusMember -> permissions?.canSendBasicMessages ?: true
            else -> permissions?.canSendBasicMessages ?: true
        }
    }

    private suspend fun handleFileUpdate(tdFile: TdApi.File) {
        val localPath = tdFile.local?.path?.takeIf { it.isNotBlank() } ?: return
        if (tdFile.local?.isDownloadingCompleted != true) return
        applyDownloadedAvatar(tdFile.id, localPath, tdFile.local?.downloadedSize ?: 0L)
    }

    private suspend fun applyDownloadedAvatar(fileId: Int, localPath: String, downloadedSize: Long) {
        localCacheStore.updateChatAvatarLocalPath(fileId, localPath)
        chatCache.entries.forEach { (chatId, chat) ->
            val avatar = chat.avatar
            if (avatar != null && avatar.fileId == fileId) {
                val updated = chat.copy(
                    avatar = avatar.copy(
                        localPath = localPath,
                        downloadedSize = if (downloadedSize > 0L) downloadedSize else avatar.downloadedSize,
                        isDownloading = false,
                        isDownloaded = true,
                    ),
                )
                chatCache[chatId] = updated
            }
        }
    }

    private fun maybeDownloadAvatar(avatar: MediaFile?, priority: Int = 8) {
        if (avatar == null || avatar.fileId <= 0 || avatar.hasUsableLocalFile) return
        val fileId = avatar.fileId
        if (!activeAvatarDownloads.add(fileId)) return

        externalScope.launch(Dispatchers.Default) {
            try {
                val result = mediaRepository.downloadFile(fileId, priority = priority)
                val downloaded = result.getOrNull()
                val localPath = downloaded?.localPath?.takeIf { it.isNotBlank() }
                if (downloaded != null && downloaded.hasUsableLocalFile && localPath != null) {
                    applyDownloadedAvatar(fileId, localPath, downloaded.downloadedSize)
                }
            } finally {
                activeAvatarDownloads.remove(fileId)
            }
        }
    }

    private fun extractPeerUserId(chatType: TdApi.ChatType?): Long? = when (chatType) {
        is TdApi.ChatTypePrivate -> chatType.userId
        is TdApi.ChatTypeSecret -> chatType.userId
        else -> null
    }

    private suspend fun resolveIsBot(peerUserId: Long?): Boolean {
        if (peerUserId == null || peerUserId <= 0L) return false
        return userRepository.getUser(peerUserId).getOrNull()?.isBot == true
    }

    private suspend fun resolveCurrentUserId(): Long? {
        userRepository.currentUser.value?.id?.takeIf { it > 0L }?.let { return it }
        return clientManager.send(TdApi.GetMe()).getOrNull()?.id?.takeIf { it > 0L }
    }

    private suspend fun handleChatAction(update: TdApi.UpdateChatAction) {
        val text = update.action.toTypingText()
        val chatId = update.chatId
        typingJobs.remove(chatId)?.cancel()

        if (text == null) {
            typingTexts.remove(chatId)
            updateChat(chatId) { it.copy(typingText = null) }
            return
        }

        typingTexts[chatId] = text
        updateChat(chatId) { it.copy(typingText = text) }

        typingJobs[chatId] = externalScope.launch(Dispatchers.Default) {
            delay(6_000L)
            typingTexts.remove(chatId)
            updateChat(chatId) { it.copy(typingText = null) }
        }
    }

    private suspend fun updateChat(chatId: Long, transform: (ChatSummary) -> ChatSummary) {
        val existing = chatCache[chatId] ?: run {
            val fetched = fetchChatFromTd(chatId, fetchGroupStatus = false) ?: return
            upsertAndCache(fetched)
            fetched
        }
        val updated = transform(existing)
        upsertAndCache(updated)
    }

    private suspend fun upsertAndCache(chat: ChatSummary) {
        chatCache[chat.id] = chat
        localCacheStore.upsertChat(chat)
    }

    private suspend fun fetchChatFromTd(
        chatId: Long,
        fetchGroupStatus: Boolean = false,
    ): ChatSummary? {
        val tdChat = clientManager.send(TdApi.GetChat(chatId)).getOrNull() ?: return null
        return mapTdChat(tdChat, fetchGroupStatus = fetchGroupStatus)
    }

    private suspend fun mapTdChat(
        tdChat: TdApi.Chat,
        fetchGroupStatus: Boolean,
    ): ChatSummary {
        cacheChatMetadata(tdChat)
        val lastSenderId = tdChat.lastMessage?.senderId?.senderId() ?: 0L
        val senderName = when {
            tdChat.lastMessage == null -> null
            tdChat.lastMessage?.isOutgoing == true -> "You"
            lastSenderId > 0L -> resolveSenderName(lastSenderId)
            else -> null
        }
        val peerUserId = extractPeerUserId(tdChat.type)
        val isBot = if (tdChat.type.toKind() == ChatKind.PRIVATE && peerUserId != null) {
            resolveIsBot(peerUserId)
        } else {
            false
        }
        if (fetchGroupStatus) {
            refreshGroupStatus(tdChat.type)
        }
        val canSend = computeCanSendMessages(tdChat.type, tdChat.permissions, fetchIfMissing = fetchGroupStatus)
        val mapped = tdChat.toDomain(
            senderNameResolver = { senderName ?: resolveCachedSenderName(it) },
            typingText = typingTexts[tdChat.id],
            isBot = isBot,
            canSendMessages = canSend,
        )
        maybeDownloadAvatar(mapped.avatar)
        return mapped
    }

    private suspend fun refreshGroupStatus(chatType: TdApi.ChatType?) {
        when (chatType) {
            is TdApi.ChatTypeSupergroup -> {
                clientManager.send(TdApi.GetSupergroup(chatType.supergroupId)).getOrNull()?.let {
                    supergroupCache[it.id] = it
                }
            }
            is TdApi.ChatTypeBasicGroup -> {
                clientManager.send(TdApi.GetBasicGroup(chatType.basicGroupId)).getOrNull()?.let {
                    basicGroupCache[it.id] = it
                }
            }
            else -> Unit
        }
    }

    private fun resolveCachedSenderName(senderId: Long): String? {
        if (senderId <= 0L) return null
        return senderNameCache[senderId]
    }

    private suspend fun resolveSenderName(senderId: Long): String? {
        if (senderId <= 0L) return null
        senderNameCache[senderId]?.let { return it }
        val user = userRepository.getUser(senderId).getOrNull() ?: return null
        return user.fullName.also { senderNameCache[senderId] = it }
    }

    private suspend fun loadChatsForList(chatList: TdApi.ChatList, limit: Int): AppResult<Unit> =
        withContext(Dispatchers.Default) {
            val loadResult = clientManager.send(TdApi.LoadChats(chatList, limit))
            if (loadResult is AppResult.Error && loadResult.code != 404) {
                return@withContext loadResult
            }
            val idsResult = clientManager.send(TdApi.GetChats(chatList, limit))
            when (idsResult) {
                is AppResult.Error -> idsResult
                is AppResult.Success -> {
                    val fetched = idsResult.data.chatIds.toList().mapNotNull { chatId ->
                        fetchChatFromTd(chatId, fetchGroupStatus = false)
                    }
                    if (fetched.isNotEmpty()) {
                        fetched.forEach { chatCache[it.id] = it }
                        localCacheStore.upsertChats(fetched)
                    }
                    AppResult.Success(Unit)
                }
            }
        }

    override suspend fun loadMoreChats(limit: Int): AppResult<Unit> = withContext(Dispatchers.Default) {
        if (_isLoadingMore.value) return@withContext AppResult.Success(Unit)
        _isLoadingMore.value = true
        try {
            loadChatsForList(TdApi.ChatListMain(), limit)
        } finally {
            _isLoadingMore.value = false
        }
    }

    override suspend fun loadArchivedChats(limit: Int): AppResult<Unit> =
        loadChatsForList(TdApi.ChatListArchive(), limit)

    override suspend fun loadFolderChats(folderId: Int, limit: Int): AppResult<Unit> =
        loadChatsForList(TdApi.ChatListFolder(folderId), limit)

    override suspend fun refreshChats(): AppResult<Unit> {
        return loadMoreChats(50)
    }

    override fun observeChat(chatId: Long): Flow<ChatSummary?> {
        return localCacheStore.observeChat(chatId).map { chat ->
            if (chat == null) {
                null
            } else {
                val typing = typingTexts[chat.id]
                if (typing != null) chat.copy(typingText = typing) else chat
            }
        }
    }

    override suspend fun getChat(chatId: Long): AppResult<ChatSummary> = withContext(Dispatchers.Default) {
        when (val result = clientManager.send(TdApi.GetChat(chatId))) {
            is AppResult.Error -> {
                chatCache[chatId]?.let { return@withContext AppResult.Success(it) }
                result
            }
            is AppResult.Success -> {
                val mapped = mapTdChat(result.data, fetchGroupStatus = true)
                upsertAndCache(mapped)
                AppResult.Success(mapped)
            }
        }
    }

    override suspend fun getChatProfile(chatId: Long): AppResult<ChatProfileInfo> = withContext(Dispatchers.Default) {
        val tdChat = when (val chatResult = clientManager.send(TdApi.GetChat(chatId))) {
            is AppResult.Error -> return@withContext chatResult
            is AppResult.Success -> chatResult.data
        }
        cacheChatMetadata(tdChat)

        val mainPosition = tdChat.positions.firstOrNull { it.list is TdApi.ChatListMain }
        val isPinned = mainPosition?.isPinned == true
        val isMuted = tdChat.notificationSettings.muteFor > 0
        val kind = tdChat.type.toKind()
        val title = tdChat.title.orEmpty().ifBlank { "Chat #$chatId" }

        val avatarTdFile = tdChat.photo?.big ?: tdChat.photo?.small
        val avatar = avatarTdFile?.toDomain()
        maybeDownloadAvatar(avatar, priority = 16)

        val dcId = (clientManager.send(TdApi.GetOption("main_dc_id")).getOrNull() as? TdApi.OptionValueInteger)
            ?.value?.toInt()

        val profile = when (val chatType = tdChat.type) {
            is TdApi.ChatTypeSupergroup -> {
                val sg = clientManager.send(TdApi.GetSupergroup(chatType.supergroupId)).getOrNull()?.also {
                    supergroupCache[it.id] = it
                } ?: supergroupCache[chatType.supergroupId]
                val full = clientManager.send(TdApi.GetSupergroupFullInfo(chatType.supergroupId)).getOrNull()
                val canSend = computeSupergroupCanSend(chatType.isChannel, sg, tdChat.permissions)
                ChatProfileInfo(
                    chatId = chatId,
                    title = title,
                    kind = kind,
                    avatar = avatar,
                    username = sg?.usernames?.activeUsernames?.firstOrNull(),
                    description = full?.description?.takeIf { it.isNotBlank() },
                    memberCount = full?.memberCount?.takeIf { it > 0 } ?: sg?.memberCount?.takeIf { it > 0 },
                    isVerified = sg?.verificationStatus?.isVerified == true,
                    isMuted = isMuted,
                    isPinned = isPinned,
                    canSendMessages = canSend,
                    dcId = dcId,
                )
            }
            is TdApi.ChatTypeBasicGroup -> {
                val bg = clientManager.send(TdApi.GetBasicGroup(chatType.basicGroupId)).getOrNull()?.also {
                    basicGroupCache[it.id] = it
                } ?: basicGroupCache[chatType.basicGroupId]
                val full = clientManager.send(TdApi.GetBasicGroupFullInfo(chatType.basicGroupId)).getOrNull()
                val canSend = computeBasicGroupCanSend(bg, tdChat.permissions)
                ChatProfileInfo(
                    chatId = chatId,
                    title = title,
                    kind = kind,
                    avatar = avatar,
                    description = full?.description?.takeIf { it.isNotBlank() },
                    memberCount = bg?.memberCount?.takeIf { it > 0 },
                    isMuted = isMuted,
                    isPinned = isPinned,
                    canSendMessages = canSend,
                    dcId = dcId,
                )
            }
            is TdApi.ChatTypePrivate -> {
                val user = userRepository.getUser(chatType.userId).getOrNull()
                val full = clientManager.send(TdApi.GetUserFullInfo(chatType.userId)).getOrNull()
                val canSend = computeCanSendMessages(chatType, tdChat.permissions, fetchIfMissing = false)
                val myUserId = resolveCurrentUserId()
                val isSavedMessages = myUserId != null && chatType.userId == myUserId
                ChatProfileInfo(
                    chatId = chatId,
                    title = user?.fullName?.takeIf { it.isNotBlank() } ?: title,
                    kind = kind,
                    avatar = avatar,
                    username = user?.username,
                    description = full?.bio?.text?.takeIf { it.isNotBlank() } ?: user?.bio,
                    phoneNumber = user?.phoneNumber,
                    presence = user?.presence ?: UserPresence.UNKNOWN,
                    lastSeenEpochSec = user?.lastSeenEpochSec,
                    isVerified = user?.isVerified == true,
                    isMuted = isMuted,
                    isPinned = isPinned,
                    isBot = user?.isBot == true,
                    canSendMessages = canSend,
                    isSavedMessages = isSavedMessages,
                    dcId = dcId,
                )
            }
            is TdApi.ChatTypeSecret -> {
                val user = userRepository.getUser(chatType.userId).getOrNull()
                val full = clientManager.send(TdApi.GetUserFullInfo(chatType.userId)).getOrNull()
                val canSend = computeCanSendMessages(chatType, tdChat.permissions, fetchIfMissing = false)
                ChatProfileInfo(
                    chatId = chatId,
                    title = user?.fullName?.takeIf { it.isNotBlank() } ?: title,
                    kind = kind,
                    avatar = avatar,
                    username = user?.username,
                    description = full?.bio?.text?.takeIf { it.isNotBlank() } ?: user?.bio,
                    phoneNumber = user?.phoneNumber,
                    presence = user?.presence ?: UserPresence.UNKNOWN,
                    lastSeenEpochSec = user?.lastSeenEpochSec,
                    isVerified = user?.isVerified == true,
                    isMuted = isMuted,
                    isPinned = isPinned,
                    isBot = user?.isBot == true,
                    canSendMessages = canSend,
                    dcId = dcId,
                )
            }
            else -> ChatProfileInfo(
                chatId = chatId,
                title = title,
                kind = kind,
                avatar = avatar,
                isMuted = isMuted,
                isPinned = isPinned,
                canSendMessages = computeCanSendMessages(tdChat.type, tdChat.permissions, fetchIfMissing = false),
                dcId = dcId,
            )
        }

        chatCache[chatId]?.let { existing ->
            if (existing.canSendMessages != profile.canSendMessages) {
                upsertAndCache(existing.copy(canSendMessages = profile.canSendMessages))
            }
        }

        AppResult.Success(profile)
    }

    override suspend fun searchChats(query: String, includeGlobal: Boolean): AppResult<List<ChatSummary>> =
        withContext(Dispatchers.Default) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                return@withContext AppResult.Success(chats.value)
            }

            val collectedIds = LinkedHashSet<Long>()

            clientManager.send(TdApi.SearchChats(trimmed, null, 30)).getOrNull()?.chatIds?.forEach {
                collectedIds.add(it)
            }
            clientManager.send(TdApi.SearchChatsOnServer(trimmed, null, 30)).getOrNull()?.chatIds?.forEach {
                collectedIds.add(it)
            }
            if (includeGlobal) {
                clientManager.send(TdApi.SearchPublicChats(trimmed, null)).getOrNull()?.chatIds?.forEach {
                    collectedIds.add(it)
                }
            }

            val results = collectedIds.mapNotNull { chatId ->
                chatCache[chatId] ?: fetchChatFromTd(chatId, fetchGroupStatus = false)
            }
            AppResult.Success(results)
        }

    override suspend fun searchGlobal(query: String, limit: Int): AppResult<GlobalSearchResult> =
        withContext(Dispatchers.Default) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                return@withContext AppResult.Success(GlobalSearchResult())
            }

            val safeLimit = limit.coerceAtLeast(1)

            val localIds = LinkedHashSet<Long>()
            clientManager.send(TdApi.SearchChats(trimmed, null, safeLimit)).getOrNull()?.chatIds?.forEach {
                localIds.add(it)
            }
            val localChats = localIds.mapNotNull { chatId ->
                chatCache[chatId] ?: fetchChatFromTd(chatId, fetchGroupStatus = false)
            }

            val publicIds = LinkedHashSet<Long>()
            clientManager.send(TdApi.SearchPublicChats(trimmed, null)).getOrNull()?.chatIds?.forEach {
                if (it !in localIds) {
                    publicIds.add(it)
                }
            }
            val publicChats = publicIds.mapNotNull { chatId ->
                chatCache[chatId] ?: fetchChatFromTd(chatId, fetchGroupStatus = false)
            }

            val messageSearchRequest = TdApi.SearchMessages().apply {
                this.query = trimmed
                this.offset = ""
                this.limit = safeLimit
                this.filter = TdApi.SearchMessagesFilterEmpty()
            }
            val foundMessages = clientManager.send(messageSearchRequest).getOrNull()?.messages.orEmpty()
            val messages = foundMessages.map { tdMsg ->
                val senderName = when (val sender = tdMsg.senderId) {
                    is TdApi.MessageSenderUser -> {
                        if (tdMsg.isOutgoing) "You"
                        else resolveSenderName(sender.userId) ?: "User"
                    }
                    is TdApi.MessageSenderChat -> {
                        chatCache[sender.chatId]?.title
                            ?: clientManager.send(TdApi.GetChat(sender.chatId)).getOrNull()?.title
                            ?: "Chat"
                    }
                    else -> if (tdMsg.isOutgoing) "You" else "Unknown"
                }
                val lastReadOutbox = chatCache[tdMsg.chatId]?.lastReadOutboxMessageId ?: 0L
                tdMsg.toDomain(
                    senderName = senderName,
                    lastReadOutboxMessageId = lastReadOutbox,
                )
            }

            AppResult.Success(
                GlobalSearchResult(
                    localChats = localChats,
                    publicChats = publicChats,
                    messages = messages,
                ),
            )
        }

    override suspend fun togglePinChat(chatId: Long, isPinned: Boolean): AppResult<Unit> {
        return clientManager
            .send(TdApi.ToggleChatIsPinned(TdApi.ChatListMain(), chatId, isPinned))
            .map {
                updateChat(chatId) { current -> current.copy(isPinned = isPinned) }
            }
    }

    override suspend fun toggleMuteChat(chatId: Long, mute: Boolean): AppResult<Unit> {
        val tdChat = when (val result = clientManager.send(TdApi.GetChat(chatId))) {
            is AppResult.Error -> return result
            is AppResult.Success -> result.data
        }
        val settings = tdChat.notificationSettings
        settings.useDefaultMuteFor = false
        settings.muteFor = if (mute) Int.MAX_VALUE else 0

        return clientManager
            .send(TdApi.SetChatNotificationSettings(chatId, settings))
            .map {
                updateChat(chatId) { current -> current.copy(isMuted = mute) }
            }
    }

    override suspend fun toggleArchiveChat(chatId: Long, archive: Boolean): AppResult<Unit> {
        val targetList: TdApi.ChatList = if (archive) TdApi.ChatListArchive() else TdApi.ChatListMain()
        return clientManager
            .send(TdApi.AddChatToList(chatId, targetList))
            .map {
                updateChat(chatId) { current -> current.copy(isArchived = archive) }
            }
    }

    override suspend fun toggleMarkChatAsUnread(chatId: Long, unread: Boolean): AppResult<Unit> {
        return clientManager
            .send(TdApi.ToggleChatIsMarkedAsUnread(chatId, unread))
            .map {
                updateChat(chatId) { current -> current.copy(isMarkedAsUnread = unread) }
            }
    }

    override suspend fun getSavedMessagesChatId(): AppResult<Long?> = withContext(Dispatchers.Default) {
        val me = when (val meResult = clientManager.send(TdApi.GetMe())) {
            is AppResult.Error -> return@withContext meResult
            is AppResult.Success -> meResult.data
        }
        when (val chatResult = clientManager.send(TdApi.CreatePrivateChat(me.id, false))) {
            is AppResult.Error -> chatResult
            is AppResult.Success -> {
                val mapped = mapTdChat(chatResult.data, fetchGroupStatus = false)
                upsertAndCache(mapped)
                AppResult.Success(chatResult.data.id)
            }
        }
    }

    override suspend fun getChatDeleteCapabilities(chatId: Long): AppResult<ChatDeleteCapabilities> =
        withContext(Dispatchers.Default) {
            val tdChat = when (val result = clientManager.send(TdApi.GetChat(chatId))) {
                is AppResult.Error -> return@withContext result
                is AppResult.Success -> result.data
            }
            cacheChatMetadata(tdChat)
            val myUserId = resolveCurrentUserId()
            val kind = tdChat.type.toKind()
            val rawTitle = tdChat.title.orEmpty()

            val capabilities = when (val chatType = tdChat.type) {
                is TdApi.ChatTypePrivate -> {
                    val isSavedMessages = myUserId != null && chatType.userId == myUserId
                    if (isSavedMessages) {
                        ChatDeleteCapabilities(
                            chatId = chatId,
                            title = rawTitle.ifBlank { "Избранное" },
                            kind = kind,
                            isSavedMessages = true,
                            canDeleteOnlyForSelf = false,
                            canDeleteForAllUsers = false,
                            isOwner = false,
                            canClearHistory = true,
                        )
                    } else {
                        ChatDeleteCapabilities(
                            chatId = chatId,
                            title = rawTitle.ifBlank { "Чат #$chatId" },
                            kind = kind,
                            isSavedMessages = false,
                            canDeleteOnlyForSelf = tdChat.canBeDeletedOnlyForSelf,
                            canDeleteForAllUsers = tdChat.canBeDeletedForAllUsers,
                            isOwner = false,
                            canClearHistory = true,
                        )
                    }
                }
                is TdApi.ChatTypeSecret -> {
                    ChatDeleteCapabilities(
                        chatId = chatId,
                        title = rawTitle.ifBlank { "Чат #$chatId" },
                        kind = kind,
                        isSavedMessages = false,
                        canDeleteOnlyForSelf = true,
                        canDeleteForAllUsers = false,
                        isOwner = false,
                        canClearHistory = true,
                    )
                }
                is TdApi.ChatTypeSupergroup -> {
                    val sg = clientManager.send(TdApi.GetSupergroup(chatType.supergroupId)).getOrNull()?.also {
                        supergroupCache[it.id] = it
                    } ?: supergroupCache[chatType.supergroupId]
                    val isOwner = sg?.status is TdApi.ChatMemberStatusCreator
                    ChatDeleteCapabilities(
                        chatId = chatId,
                        title = rawTitle.ifBlank { "Чат #$chatId" },
                        kind = kind,
                        isSavedMessages = false,
                        canDeleteOnlyForSelf = true,
                        canDeleteForAllUsers = isOwner,
                        isOwner = isOwner,
                        canClearHistory = true,
                    )
                }
                is TdApi.ChatTypeBasicGroup -> {
                    val bg = clientManager.send(TdApi.GetBasicGroup(chatType.basicGroupId)).getOrNull()?.also {
                        basicGroupCache[it.id] = it
                    } ?: basicGroupCache[chatType.basicGroupId]
                    val isOwner = bg?.status is TdApi.ChatMemberStatusCreator
                    ChatDeleteCapabilities(
                        chatId = chatId,
                        title = rawTitle.ifBlank { "Чат #$chatId" },
                        kind = kind,
                        isSavedMessages = false,
                        canDeleteOnlyForSelf = true,
                        canDeleteForAllUsers = isOwner,
                        isOwner = isOwner,
                        canClearHistory = true,
                    )
                }
                else -> {
                    ChatDeleteCapabilities(
                        chatId = chatId,
                        title = rawTitle.ifBlank { "Чат #$chatId" },
                        kind = kind,
                    )
                }
            }
            AppResult.Success(capabilities)
        }

    override suspend fun deleteOrLeaveChat(chatId: Long, deleteForAll: Boolean): AppResult<Unit> =
        withContext(Dispatchers.Default) {
            val tdChat = when (val result = clientManager.send(TdApi.GetChat(chatId))) {
                is AppResult.Error -> return@withContext result
                is AppResult.Success -> result.data
            }
            cacheChatMetadata(tdChat)
            val myUserId = resolveCurrentUserId()

            val actionResult: AppResult<*> = when (val chatType = tdChat.type) {
                is TdApi.ChatTypePrivate -> {
                    if (myUserId != null && chatType.userId == myUserId) {
                        return@withContext clearChatHistory(chatId, revoke = false)
                    }
                    val revoke = deleteForAll && tdChat.canBeDeletedForAllUsers
                    clientManager.send(TdApi.DeleteChatHistory(chatId, true, revoke))
                }
                is TdApi.ChatTypeSecret -> {
                    clientManager.send(TdApi.CloseSecretChat(chatType.secretChatId))
                    clientManager.send(TdApi.DeleteChatHistory(chatId, true, false))
                }
                is TdApi.ChatTypeBasicGroup -> {
                    val bg = clientManager.send(TdApi.GetBasicGroup(chatType.basicGroupId)).getOrNull()?.also {
                        basicGroupCache[it.id] = it
                    } ?: basicGroupCache[chatType.basicGroupId]
                    val isOwner = bg?.status is TdApi.ChatMemberStatusCreator
                    if (deleteForAll && isOwner) {
                        clientManager.send(TdApi.DeleteChat(chatId))
                    } else {
                        val leaveResult = clientManager.send(TdApi.LeaveChat(chatId))
                        if (leaveResult is AppResult.Success) {
                            clientManager.send(TdApi.DeleteChatHistory(chatId, true, false))
                        }
                        leaveResult
                    }
                }
                is TdApi.ChatTypeSupergroup -> {
                    val sg = clientManager.send(TdApi.GetSupergroup(chatType.supergroupId)).getOrNull()?.also {
                        supergroupCache[it.id] = it
                    } ?: supergroupCache[chatType.supergroupId]
                    val isOwner = sg?.status is TdApi.ChatMemberStatusCreator
                    if (deleteForAll && isOwner) {
                        clientManager.send(TdApi.DeleteChat(chatId))
                    } else {
                        clientManager.send(TdApi.LeaveChat(chatId))
                    }
                }
                else -> {
                    clientManager.send(TdApi.DeleteChatHistory(chatId, true, false))
                }
            }

            if (actionResult is AppResult.Error) {
                return@withContext actionResult
            }

            chatCache.remove(chatId)
            chatTypeCache.remove(chatId)
            chatPermissionsCache.remove(chatId)
            typingTexts.remove(chatId)
            typingJobs.remove(chatId)?.cancel()
            localCacheStore.deleteChat(chatId)
            localCacheStore.deleteRegularMessagesByChat(chatId)
            AppResult.Success(Unit)
        }

    override suspend fun clearChatHistory(chatId: Long, revoke: Boolean): AppResult<Unit> =
        withContext(Dispatchers.Default) {
            val result = clientManager.send(TdApi.DeleteChatHistory(chatId, false, revoke))
            if (result is AppResult.Error) {
                return@withContext result
            }
            localCacheStore.deleteRegularMessagesByChat(chatId)
            val existing = chatCache[chatId]
            if (existing != null) {
                upsertAndCache(
                    existing.copy(
                        lastMessagePreview = "",
                        lastMessageId = 0L,
                        lastMessageSenderName = null,
                        unreadCount = 0,
                    ),
                )
            }
            AppResult.Success(Unit)
        }

    override suspend fun setChatDraft(
        chatId: Long,
        text: String?,
        replyToMessageId: Long?,
    ): AppResult<Unit> = withContext(Dispatchers.Default) {
        val draft = if (text.isNullOrBlank()) {
            null
        } else {
            val replyTo = replyToMessageId?.takeIf { it != 0L }?.let {
                TdApi.InputMessageReplyToMessage(it, null, 0, "")
            }
            TdApi.DraftMessage(
                replyTo,
                0,
                TdApi.DraftMessageContentText(TdApi.FormattedText(text, emptyArray()), null),
                0L,
                null,
            )
        }
        clientManager.send(TdApi.SetChatDraftMessage(chatId, null, draft)).map {
            updateChat(chatId) { current ->
                current.copy(draftText = text?.takeIf { it.isNotBlank() })
            }
        }
    }

    override suspend fun getChatMembers(
        chatId: Long,
        query: String,
        limit: Int,
    ): AppResult<List<ChatMemberInfo>> = withContext(Dispatchers.Default) {
        val tdChat = when (val result = clientManager.send(TdApi.GetChat(chatId))) {
            is AppResult.Error -> return@withContext result
            is AppResult.Success -> result.data
        }
        cacheChatMetadata(tdChat)
        val trimmedQuery = query.trim()

        when (val chatType = tdChat.type) {
            is TdApi.ChatTypeSupergroup -> {
                val filter: TdApi.SupergroupMembersFilter = if (trimmedQuery.isBlank()) {
                    TdApi.SupergroupMembersFilterRecent()
                } else {
                    TdApi.SupergroupMembersFilterSearch(trimmedQuery)
                }
                when (val result = clientManager.send(TdApi.GetSupergroupMembers(chatType.supergroupId, filter, 0, limit))) {
                    is AppResult.Error -> result
                    is AppResult.Success -> {
                        val members = result.data.members.orEmpty().mapNotNull { member ->
                            val userId = (member.memberId as? TdApi.MessageSenderUser)?.userId ?: return@mapNotNull null
                            val user = userRepository.getUser(userId).getOrNull()
                            val displayName = user?.fullName?.takeIf { it.isNotBlank() } ?: "User #$userId"
                            val status = member.status
                            val isOwner = status is TdApi.ChatMemberStatusCreator
                            val isAdmin = isOwner || status is TdApi.ChatMemberStatusAdministrator
                            val roleLabel = when (status) {
                                is TdApi.ChatMemberStatusCreator -> "Owner"
                                is TdApi.ChatMemberStatusAdministrator -> "Admin"
                                else -> ""
                            }
                            ChatMemberInfo(
                                userId = userId,
                                displayName = displayName,
                                username = user?.username,
                                isAdmin = isAdmin,
                                isOwner = isOwner,
                                roleLabel = roleLabel,
                                avatar = user?.avatar,
                            )
                        }
                        AppResult.Success(members)
                    }
                }
            }
            is TdApi.ChatTypeBasicGroup -> {
                when (val result = clientManager.send(TdApi.GetBasicGroupFullInfo(chatType.basicGroupId))) {
                    is AppResult.Error -> result
                    is AppResult.Success -> {
                        val members = result.data.members.orEmpty().mapNotNull { member ->
                            val userId = (member.memberId as? TdApi.MessageSenderUser)?.userId ?: return@mapNotNull null
                            val user = userRepository.getUser(userId).getOrNull()
                            val displayName = user?.fullName?.takeIf { it.isNotBlank() } ?: "User #$userId"
                            val username = user?.username
                            if (trimmedQuery.isNotBlank() &&
                                !displayName.contains(trimmedQuery, ignoreCase = true) &&
                                username?.contains(trimmedQuery, ignoreCase = true) != true
                            ) {
                                return@mapNotNull null
                            }
                            val status = member.status
                            val isOwner = status is TdApi.ChatMemberStatusCreator
                            val isAdmin = isOwner || status is TdApi.ChatMemberStatusAdministrator
                            val roleLabel = when (status) {
                                is TdApi.ChatMemberStatusCreator -> "Owner"
                                is TdApi.ChatMemberStatusAdministrator -> "Admin"
                                else -> ""
                            }
                            ChatMemberInfo(
                                userId = userId,
                                displayName = displayName,
                                username = username,
                                isAdmin = isAdmin,
                                isOwner = isOwner,
                                roleLabel = roleLabel,
                                avatar = user?.avatar,
                            )
                        }.take(limit)
                        AppResult.Success(members)
                    }
                }
            }
            else -> AppResult.Success(emptyList())
        }
    }

    override suspend fun getBotCommands(chatId: Long): AppResult<List<BotCommandInfo>> = withContext(Dispatchers.Default) {
        val tdChat = when (val result = clientManager.send(TdApi.GetChat(chatId))) {
            is AppResult.Error -> return@withContext result
            is AppResult.Success -> result.data
        }
        cacheChatMetadata(tdChat)

        when (val chatType = tdChat.type) {
            is TdApi.ChatTypePrivate -> {
                when (val full = clientManager.send(TdApi.GetUserFullInfo(chatType.userId))) {
                    is AppResult.Error -> full
                    is AppResult.Success -> {
                        AppResult.Success(full.data.botInfo?.commands.toDomainBotCommands())
                    }
                }
            }
            is TdApi.ChatTypeSupergroup -> {
                when (val full = clientManager.send(TdApi.GetSupergroupFullInfo(chatType.supergroupId))) {
                    is AppResult.Error -> full
                    is AppResult.Success -> {
                        val commands = full.data.botCommands.orEmpty()
                            .flatMap { it.commands.toDomainBotCommands() }
                            .distinctBy { it.command }
                        AppResult.Success(commands)
                    }
                }
            }
            is TdApi.ChatTypeBasicGroup -> {
                when (val full = clientManager.send(TdApi.GetBasicGroupFullInfo(chatType.basicGroupId))) {
                    is AppResult.Error -> full
                    is AppResult.Success -> {
                        val commands = full.data.botCommands.orEmpty()
                            .flatMap { it.commands.toDomainBotCommands() }
                            .distinctBy { it.command }
                        AppResult.Success(commands)
                    }
                }
            }
            else -> AppResult.Success(emptyList())
        }
    }

    private fun Array<TdApi.BotCommand>?.toDomainBotCommands(): List<BotCommandInfo> =
        orEmpty().mapNotNull { cmd ->
            val name = cmd.command.orEmpty().trim()
            if (name.isEmpty()) null
            else BotCommandInfo(
                command = name,
                description = cmd.description.orEmpty(),
            )
        }

    override suspend fun openChat(chatId: Long) {
        withContext(Dispatchers.Default) {
            if (!netzCoreRegistry.shouldSendOnlineStatus()) {
                clientManager.send(TdApi.SetOption("online", TdApi.OptionValueBoolean(false)))
            }
            clientManager.send(TdApi.OpenChat(chatId))
            val tdChat = clientManager.send(TdApi.GetChat(chatId)).getOrNull() ?: return@withContext
            val mapped = mapTdChat(tdChat, fetchGroupStatus = true)
            upsertAndCache(mapped)
        }
    }

    override suspend fun closeChat(chatId: Long) {
        clientManager.send(TdApi.CloseChat(chatId))
    }

    companion object {
        private const val TELEGRAM_SYSTEM_USER_ID = 777000L
    }
}
