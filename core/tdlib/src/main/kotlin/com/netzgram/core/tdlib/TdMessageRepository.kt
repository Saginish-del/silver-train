package com.netzgram.core.tdlib

import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.DeliveryStatus
import com.netzgram.core.model.InlineBotResult
import com.netzgram.core.model.LocalCacheStore
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.MessageThreadSession
import com.netzgram.core.model.NetzCoreRegistry
import com.netzgram.core.model.ReplyPreview
import com.netzgram.core.model.SharedMediaFilter
import com.netzgram.core.model.StickerItem
import com.netzgram.core.model.StickerPackDetail
import com.netzgram.core.model.StickerPackInfo
import com.netzgram.core.model.StorageCategoryStat
import com.netzgram.core.model.StorageStats
import com.netzgram.core.model.UserRepository
import com.netzgram.core.model.VaultDeletedMessage
import com.netzgram.core.model.VaultEditedMessage
import com.netzgram.core.model.getOrNull
import com.netzgram.core.model.map
import com.netzgram.core.model.toPreviewText
import com.netzgram.core.tdlib.TdMappers.extractOriginFallbackName
import com.netzgram.core.tdlib.TdMappers.toDomain
import com.netzgram.core.tdlib.TdMappers.toDomainBody
import com.netzgram.core.tdlib.TdMappers.toDomainItem
import com.netzgram.core.tdlib.TdMappers.toDomainPackInfo
import com.netzgram.core.tdlib.TdMappers.toDomainReactions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.util.concurrent.ConcurrentHashMap

class TdMessageRepository(
    private val clientManager: TdClientManager,
    private val localCacheStore: LocalCacheStore,
    private val userRepository: UserRepository,
    private val netzCoreRegistry: NetzCoreRegistry,
    private val externalScope: CoroutineScope,
) : MessageRepository {

    private val outboxReadMap = ConcurrentHashMap<Long, Long>()
    private val senderNameCache = ConcurrentHashMap<Long, String>()

    init {
        externalScope.launch(Dispatchers.Default) {
            clientManager.updates.collect { update ->
                handleUpdate(update)
            }
        }
    }

    private suspend fun handleUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateNewMessage -> {
                val mapped = mapMessage(update.message)
                localCacheStore.upsertMessage(mapped)
            }
            is TdApi.UpdateMessageSendSucceeded -> {
                val confirmed = mapMessage(update.message)
                localCacheStore.replacePendingMessage(
                    chatId = confirmed.chatId,
                    oldMessageId = update.oldMessageId,
                    confirmed = confirmed,
                )
            }
            is TdApi.UpdateMessageSendFailed -> {
                val failed = mapMessage(update.message).copy(
                    deliveryStatus = DeliveryStatus.FAILED,
                    sendErrorMessage = update.error?.message.orEmpty().ifBlank { "Failed to send" },
                )
                localCacheStore.replacePendingMessage(
                    chatId = failed.chatId,
                    oldMessageId = update.oldMessageId,
                    confirmed = failed,
                )
            }
            is TdApi.UpdateMessageContent -> {
                val existing = localCacheStore.getMessageSnapshot(update.chatId, update.messageId) ?: return
                val newBody = update.newContent.toDomainBody()
                val previousText = existing.body.toPreviewText()
                val newText = newBody.toPreviewText()
                val nowEpochSec = (System.currentTimeMillis() / 1000L).toInt()
                val contentChanged = previousText.isNotBlank() && previousText != newText
                if (contentChanged) {
                    localCacheStore.saveEditRevision(
                        chatId = update.chatId,
                        messageId = update.messageId,
                        previousText = previousText,
                        editedAtEpochSec = nowEpochSec,
                    )
                }
                localCacheStore.upsertMessage(
                    existing.copy(
                        body = newBody,
                        editDateEpochSec = if (existing.editDateEpochSec > 0) {
                            existing.editDateEpochSec
                        } else if (contentChanged) {
                            nowEpochSec
                        } else {
                            existing.editDateEpochSec
                        },
                        editHistoryCount = if (contentChanged) {
                            existing.editHistoryCount + 1
                        } else {
                            existing.editHistoryCount
                        },
                    ),
                )
            }
            is TdApi.UpdateMessageEdited -> {
                val existing = localCacheStore.getMessageSnapshot(update.chatId, update.messageId) ?: return
                localCacheStore.upsertMessage(
                    existing.copy(editDateEpochSec = update.editDate),
                )
            }
            is TdApi.UpdateMessageInteractionInfo -> {
                localCacheStore.updateMessageReactions(
                    chatId = update.chatId,
                    messageId = update.messageId,
                    reactions = update.interactionInfo.toDomainReactions(),
                )
            }
            is TdApi.UpdateDeleteMessages -> {
                if (update.fromCache) return
                val messageIds = update.messageIds
                if (messageIds.isEmpty()) return
                val shouldApplyDelete = netzCoreRegistry.shouldApplyRemoteDelete(update.chatId, messageIds)
                if (shouldApplyDelete) {
                    localCacheStore.deleteMessages(update.chatId, messageIds.toList())
                } else {
                    localCacheStore.markMessagesDeletedRemotely(update.chatId, messageIds.toList())
                }
            }
            is TdApi.UpdateChatReadOutbox -> {
                val chatId = update.chatId
                val readUpToId = update.lastReadOutboxMessageId
                outboxReadMap[chatId] = readUpToId
                val cached = localCacheStore.observeMessages(chatId).first()
                val toUpdate = cached.filter {
                    it.isOutgoing && it.id <= readUpToId && it.deliveryStatus == DeliveryStatus.SENT
                }.map { it.copy(deliveryStatus = DeliveryStatus.READ) }
                if (toUpdate.isNotEmpty()) {
                    localCacheStore.upsertMessages(toUpdate)
                }
            }
            else -> Unit
        }
    }

    private suspend fun mapMessage(tdMessage: TdApi.Message): ChatMessage {
        val senderName = resolveSenderName(tdMessage)
        val lastReadOutbox = outboxReadMap[tdMessage.chatId] ?: 0L
        val replyPreview = resolveReplyPreview(tdMessage)
        val forwardSenderName = resolveForwardSenderName(tdMessage.forwardInfo)
        return tdMessage.toDomain(
            senderName = senderName,
            lastReadOutboxMessageId = lastReadOutbox,
            replyPreview = replyPreview,
            forwardSenderName = forwardSenderName,
        )
    }

    private suspend fun resolveForwardSenderName(forwardInfo: TdApi.MessageForwardInfo?): String? {
        val origin = forwardInfo?.origin ?: return null
        return when (origin) {
            is TdApi.MessageOriginUser -> {
                val user = userRepository.getUser(origin.senderUserId).getOrNull()
                user?.fullName?.takeIf { it.isNotBlank() }
            }
            is TdApi.MessageOriginChannel -> {
                resolveChatSenderName(origin.chatId).takeIf { it.isNotBlank() }
                    ?: origin.authorSignature?.takeIf { it.isNotBlank() }
            }
            is TdApi.MessageOriginChat -> {
                resolveChatSenderName(origin.senderChatId).takeIf { it.isNotBlank() }
                    ?: origin.authorSignature?.takeIf { it.isNotBlank() }
            }
            is TdApi.MessageOriginHiddenUser -> origin.senderName?.takeIf { it.isNotBlank() }
            else -> forwardInfo.extractOriginFallbackName()
        }
    }

    private suspend fun resolveSenderName(tdMessage: TdApi.Message): String {
        if (tdMessage.isChannelPost) {
            val signature = tdMessage.authorSignature.orEmpty()
            if (signature.isNotBlank()) {
                return signature
            }
            val sender = tdMessage.senderId
            if (sender is TdApi.MessageSenderChat && sender.chatId != tdMessage.chatId) {
                return resolveChatSenderName(sender.chatId)
            }
            return ""
        }
        if (tdMessage.isOutgoing) {
            return userRepository.currentUser.value?.fullName ?: "You"
        }
        return when (val sender = tdMessage.senderId) {
            is TdApi.MessageSenderUser -> {
                val userId = sender.userId
                if (userId <= 0L) {
                    ""
                } else {
                    senderNameCache[userId]?.let { return it }
                    val user = userRepository.getUser(userId).getOrNull()
                    user?.fullName?.takeIf { it.isNotBlank() }?.also { senderNameCache[userId] = it } ?: ""
                }
            }
            is TdApi.MessageSenderChat -> {
                resolveChatSenderName(sender.chatId)
            }
            else -> ""
        }
    }

    private suspend fun resolveChatSenderName(chatId: Long): String {
        senderNameCache[chatId]?.let { return it }
        val chat = clientManager.send(TdApi.GetChat(chatId)).getOrNull()
        val title = chat?.title?.takeIf { it.isNotBlank() }
        if (title != null) {
            senderNameCache[chatId] = title
            return title
        }
        return ""
    }

    private suspend fun resolveReplyPreview(tdMessage: TdApi.Message): ReplyPreview? {
        val replyToId = (tdMessage.replyTo as? TdApi.MessageReplyToMessage)?.messageId ?: return null
        if (replyToId == 0L) return null

        localCacheStore.getMessageSnapshot(tdMessage.chatId, replyToId)?.let { cached ->
            return ReplyPreview(
                messageId = cached.id,
                senderName = cached.senderName,
                previewText = cached.body.toPreviewText(),
            )
        }

        val tdReply = clientManager.send(TdApi.GetMessage(tdMessage.chatId, replyToId)).getOrNull() ?: return null
        val replySenderName = resolveSenderName(tdReply)
        return ReplyPreview(
            messageId = tdReply.id,
            senderName = replySenderName,
            previewText = tdReply.content.toDomainBody().toPreviewText(),
        )
    }

    override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> {
        return localCacheStore.observeMessages(chatId)
    }

    override suspend fun loadHistory(chatId: Long, fromMessageId: Long, limit: Int): AppResult<Int> =
        withContext(Dispatchers.Default) {
            if (!outboxReadMap.containsKey(chatId)) {
                val chat = clientManager.send(TdApi.GetChat(chatId)).getOrNull()
                if (chat != null) {
                    outboxReadMap[chatId] = chat.lastReadOutboxMessageId
                }
            }
            when (val result = clientManager.send(TdApi.GetChatHistory(chatId, fromMessageId, 0, limit, false))) {
                is AppResult.Error -> result
                is AppResult.Success -> {
                    val mapped = result.data.messages.orEmpty().map { mapMessage(it) }
                    if (mapped.isNotEmpty()) {
                        localCacheStore.upsertMessages(mapped)
                    }
                    AppResult.Success(mapped.size)
                }
            }
        }

    override suspend fun sendTextMessage(
        chatId: Long,
        text: String,
        replyToMessageId: Long?,
        disableNotification: Boolean,
        scheduleDateEpochSec: Int?,
    ): AppResult<ChatMessage> {
        val content = TdApi.InputMessageText(
            TdApi.FormattedText(text, emptyArray()),
            null,
            true,
        )
        val options = TdApi.MessageSendOptions()
        options.disableNotification = disableNotification
        if (scheduleDateEpochSec != null && scheduleDateEpochSec > 0) {
            options.schedulingState = TdApi.MessageSchedulingStateSendAtDate(scheduleDateEpochSec, 0)
        }
        return dispatchMessage(chatId, content, replyToMessageId, options)
    }

    override suspend fun sendPhotoMessage(
        chatId: Long,
        localPath: String,
        caption: String,
        width: Int,
        height: Int,
        replyToMessageId: Long?,
    ): AppResult<ChatMessage> {
        val inputPhoto = TdApi.InputPhoto(
            TdApi.InputFileLocal(localPath),
            null,
            null,
            IntArray(0),
            width,
            height,
        )
        val content = TdApi.InputMessagePhoto(
            inputPhoto,
            TdApi.FormattedText(caption, emptyArray()),
            false,
            null,
            false,
        )
        return dispatchMessage(chatId, content, replyToMessageId)
    }

    override suspend fun sendDocumentMessage(
        chatId: Long,
        localPath: String,
        caption: String,
        replyToMessageId: Long?,
    ): AppResult<ChatMessage> {
        val inputDocument = TdApi.InputDocument(
            TdApi.InputFileLocal(localPath),
            null,
            false,
        )
        val content = TdApi.InputMessageDocument(
            inputDocument,
            TdApi.FormattedText(caption, emptyArray()),
        )
        return dispatchMessage(chatId, content, replyToMessageId)
    }

    override suspend fun sendVoiceMessage(
        chatId: Long,
        localPath: String,
        durationSec: Int,
        waveform: ByteArray,
        replyToMessageId: Long?,
    ): AppResult<ChatMessage> {
        val inputVoiceNote = TdApi.InputVoiceNote(
            TdApi.InputFileLocal(localPath),
            durationSec.coerceAtLeast(1),
            waveform,
        )
        val content = TdApi.InputMessageVoiceNote(
            inputVoiceNote,
            null,
            null,
        )
        return dispatchMessage(chatId, content, replyToMessageId)
    }

    override suspend fun sendStickerMessage(
        chatId: Long,
        fileId: Int,
        width: Int,
        height: Int,
        emoji: String,
        replyToMessageId: Long?,
    ): AppResult<ChatMessage> {
        val content = TdApi.InputMessageSticker(
            TdApi.InputSticker(TdApi.InputFileId(fileId), null, width, height),
            emoji,
        )
        return dispatchMessage(chatId, content, replyToMessageId)
    }

    override suspend fun sendAnimationMessage(
        chatId: Long,
        fileId: Int,
        width: Int,
        height: Int,
        durationSec: Int,
        replyToMessageId: Long?,
    ): AppResult<ChatMessage> {
        val content = TdApi.InputMessageAnimation(
            TdApi.InputAnimation(TdApi.InputFileId(fileId), null, IntArray(0), durationSec, width, height),
            null,
            false,
            false,
        )
        return dispatchMessage(chatId, content, replyToMessageId)
    }

    private suspend fun dispatchMessage(
        chatId: Long,
        content: TdApi.InputMessageContent,
        replyToMessageId: Long?,
        options: TdApi.MessageSendOptions? = null,
    ): AppResult<ChatMessage> = withContext(Dispatchers.Default) {
        val replyTo = replyToMessageId?.takeIf { it != 0L }?.let {
            TdApi.InputMessageReplyToMessage(it, null, 0, "")
        }
        val request = TdApi.SendMessage(
            chatId,
            null,
            replyTo,
            options,
            null,
            content,
        )
        when (val result = clientManager.send(request)) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val mapped = mapMessage(result.data)
                localCacheStore.upsertMessage(mapped)
                AppResult.Success(mapped)
            }
        }
    }

    override suspend fun editTextMessage(chatId: Long, messageId: Long, newText: String): AppResult<Unit> {
        val content = TdApi.InputMessageText(
            TdApi.FormattedText(newText, emptyArray()),
            null,
            false,
        )
        return clientManager
            .send(TdApi.EditMessageText(chatId, messageId, null, content))
            .map { Unit }
    }

    override suspend fun deleteMessages(
        chatId: Long,
        messageIds: List<Long>,
        revokeForAll: Boolean,
    ): AppResult<Unit> {
        if (messageIds.isEmpty()) return AppResult.Success(Unit)
        return clientManager
            .send(TdApi.DeleteMessages(chatId, messageIds.toLongArray(), revokeForAll))
            .map {
                localCacheStore.deleteMessages(chatId, messageIds)
            }
    }

    override suspend fun forwardMessages(
        fromChatId: Long,
        toChatId: Long,
        messageIds: List<Long>,
        sendCopy: Boolean,
        removeCaption: Boolean,
    ): AppResult<Unit> {
        if (messageIds.isEmpty()) return AppResult.Success(Unit)
        return clientManager.send(
            TdApi.ForwardMessages(
                toChatId,
                null,
                fromChatId,
                messageIds.toLongArray(),
                null,
                sendCopy,
                removeCaption,
            ),
        ).map { Unit }
    }

    override suspend fun markMessagesRead(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        val idsArray = messageIds.toLongArray()
        if (!netzCoreRegistry.shouldSendReadReceipt(chatId, idsArray)) return
        if (!netzCoreRegistry.shouldMarkPostViewed(chatId, idsArray)) return
        clientManager.send(TdApi.ViewMessages(chatId, idsArray, null, true))
    }

    override suspend fun sendTypingAction(chatId: Long, isTyping: Boolean) {
        if (isTyping && !netzCoreRegistry.shouldSendTypingAction(chatId)) return
        val action: TdApi.ChatAction = if (isTyping) TdApi.ChatActionTyping() else TdApi.ChatActionCancel()
        clientManager.send(TdApi.SendChatAction(chatId, null, "", action))
    }

    override suspend fun toggleReaction(
        chatId: Long,
        messageId: Long,
        emoji: String,
        currentlyChosen: Boolean,
    ): AppResult<Unit> {
        val reactionType = TdApi.ReactionTypeEmoji(emoji)
        val request: TdApi.Function<TdApi.Ok> = if (currentlyChosen) {
            TdApi.RemoveMessageReaction(chatId, messageId, reactionType)
        } else {
            TdApi.AddMessageReaction(chatId, messageId, reactionType, false, true)
        }
        return clientManager.send(request).map { Unit }
    }

    override suspend fun searchMessagesInChat(
        chatId: Long,
        query: String,
        senderUserId: Long?,
        limit: Int,
    ): AppResult<List<ChatMessage>> = withContext(Dispatchers.Default) {
        val sender = senderUserId?.let { TdApi.MessageSenderUser(it) }
        when (val result = clientManager.send(TdApi.SearchChatMessages(chatId, null, query, sender, 0L, 0, limit, null))) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val mapped = result.data.messages.orEmpty().map { mapMessage(it) }
                AppResult.Success(mapped)
            }
        }
    }

    override suspend fun getPinnedMessages(chatId: Long, limit: Int): AppResult<List<ChatMessage>> =
        withContext(Dispatchers.Default) {
            val filter = TdApi.SearchMessagesFilterPinned()
            when (val result = clientManager.send(TdApi.SearchChatMessages(chatId, null, "", null, 0L, 0, limit, filter))) {
                is AppResult.Error -> result
                is AppResult.Success -> {
                    val mapped = result.data.messages.orEmpty().map { mapMessage(it) }
                    AppResult.Success(mapped)
                }
            }
        }

    override suspend fun pinMessage(
        chatId: Long,
        messageId: Long,
        disableNotification: Boolean,
    ): AppResult<Unit> {
        return clientManager
            .send(TdApi.PinChatMessage(chatId, messageId, disableNotification, false))
            .map { Unit }
    }

    override suspend fun unpinMessage(chatId: Long, messageId: Long): AppResult<Unit> {
        return clientManager
            .send(TdApi.UnpinChatMessage(chatId, messageId))
            .map { Unit }
    }

    override suspend fun getFirstMessageId(chatId: Long): AppResult<Long?> = withContext(Dispatchers.Default) {
        clientManager
            .send(TdApi.GetChatMessageByDate(chatId, 1))
            .map { message -> message.id.takeIf { it != 0L } }
    }

    override suspend fun translateText(text: String, toLanguageCode: String): AppResult<String> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.TranslateText(TdApi.FormattedText(text, emptyArray()), toLanguageCode, ""))
                .map { it.text.orEmpty() }
        }

    override suspend fun getMessageLink(chatId: Long, messageId: Long): AppResult<String> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.GetMessageLink(chatId, messageId, 0, 0, "", false, false))
                .map { it.link.orEmpty() }
        }

    override suspend fun getMessageThread(
        chatId: Long,
        messageId: Long,
    ): AppResult<MessageThreadSession> = withContext(Dispatchers.Default) {
        when (val result = clientManager.send(TdApi.GetMessageThread(chatId, messageId))) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val data = result.data
                val rootMessage = data.messages?.firstOrNull()?.let { mapMessage(it) }
                AppResult.Success(
                    MessageThreadSession(
                        threadChatId = data.chatId,
                        messageThreadId = data.messageThreadId,
                        replyCount = data.replyInfo?.replyCount ?: 0,
                        rootMessage = rootMessage,
                    ),
                )
            }
        }
    }

    override suspend fun getMessageThreadHistory(
        chatId: Long,
        messageId: Long,
        fromMessageId: Long,
        limit: Int,
    ): AppResult<List<ChatMessage>> = withContext(Dispatchers.Default) {
        when (val result = clientManager.send(TdApi.GetMessageThreadHistory(chatId, messageId, fromMessageId, 0, limit))) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val mapped = result.data.messages.orEmpty().map { mapMessage(it) }
                AppResult.Success(mapped)
            }
        }
    }

    override suspend fun sendThreadTextMessage(
        threadChatId: Long,
        messageThreadId: Long,
        text: String,
    ): AppResult<ChatMessage> = withContext(Dispatchers.Default) {
        val content = TdApi.InputMessageText(
            TdApi.FormattedText(text, emptyArray()),
            null,
            true,
        )
        val request = TdApi.SendMessage(
            threadChatId,
            TdApi.MessageTopicThread(messageThreadId),
            null,
            null,
            null,
            content,
        )
        when (val result = clientManager.send(request)) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val mapped = mapMessage(result.data)
                localCacheStore.upsertMessage(mapped)
                AppResult.Success(mapped)
            }
        }
    }

    override suspend fun getInstalledStickerPacks(): AppResult<List<StickerPackInfo>> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.GetInstalledStickerSets(TdApi.StickerTypeRegular()))
                .map { sets -> sets.sets.orEmpty().map { it.toDomainPackInfo() } }
        }

    override suspend fun getStickerPack(setId: Long): AppResult<List<StickerItem>> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.GetStickerSet(setId))
                .map { set -> set.stickers.orEmpty().map { it.toDomainItem() } }
        }

    override suspend fun getRecentStickers(): AppResult<List<StickerItem>> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.GetRecentStickers(false))
                .map { stickers -> stickers.stickers.orEmpty().map { it.toDomainItem() } }
        }

    override suspend fun searchStickers(query: String, limit: Int): AppResult<List<StickerItem>> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.SearchStickers(TdApi.StickerTypeRegular(), "", query, emptyArray(), 0, limit))
                .map { stickers -> stickers.stickers.orEmpty().map { it.toDomainItem() } }
        }

    override suspend fun setPollAnswer(
        chatId: Long,
        messageId: Long,
        optionIds: List<Int>,
    ): AppResult<Unit> = withContext(Dispatchers.Default) {
        clientManager
            .send(TdApi.SetPollAnswer(chatId, messageId, optionIds.toIntArray()))
            .map { Unit }
    }

    override suspend fun stopPoll(
        chatId: Long,
        messageId: Long,
    ): AppResult<Unit> = withContext(Dispatchers.Default) {
        clientManager
            .send(TdApi.StopPoll(chatId, messageId, null))
            .map { Unit }
    }

    override suspend fun searchSharedMedia(
        chatId: Long,
        filter: SharedMediaFilter,
        fromMessageId: Long,
        limit: Int,
    ): AppResult<List<ChatMessage>> = withContext(Dispatchers.Default) {
        val tdFilter: TdApi.SearchMessagesFilter = when (filter) {
            SharedMediaFilter.MEDIA -> TdApi.SearchMessagesFilterPhotoAndVideo()
            SharedMediaFilter.FILES -> TdApi.SearchMessagesFilterDocument()
            SharedMediaFilter.LINKS -> TdApi.SearchMessagesFilterUrl()
            SharedMediaFilter.VOICE -> TdApi.SearchMessagesFilterVoiceNote()
            SharedMediaFilter.MUSIC -> TdApi.SearchMessagesFilterAudio()
        }
        when (val result = clientManager.send(TdApi.SearchChatMessages(chatId, null, "", null, fromMessageId, 0, limit, tdFilter))) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val mapped = result.data.messages.orEmpty().map { mapMessage(it) }
                AppResult.Success(mapped)
            }
        }
    }

    override suspend fun getInlineQueryResults(
        botUsername: String,
        chatId: Long,
        query: String,
        offset: String,
    ): AppResult<List<InlineBotResult>> = withContext(Dispatchers.Default) {
        val cleanUsername = botUsername.trim().removePrefix("@")
        val botChat = when (val chatResult = clientManager.send(TdApi.SearchPublicChat(cleanUsername))) {
            is AppResult.Error -> return@withContext chatResult
            is AppResult.Success -> chatResult.data
        }
        val botUserId = (botChat.type as? TdApi.ChatTypePrivate)?.userId
            ?: return@withContext AppResult.Error(code = -1, message = "Target is not a bot user")
        when (val result = clientManager.send(TdApi.GetInlineQueryResults(botUserId, chatId, null, query, offset))) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val queryId = result.data.inlineQueryId
                val items = result.data.results.orEmpty().mapNotNull { entry ->
                    when (entry) {
                        is TdApi.InlineQueryResultAnimation -> InlineBotResult(
                            queryId = queryId,
                            resultId = entry.id,
                            type = "animation",
                            title = entry.title.orEmpty(),
                            thumbnailFile = entry.animation?.thumbnail?.file?.toDomain()
                                ?: entry.animation?.animation?.toDomain(),
                            width = entry.animation?.width ?: 0,
                            height = entry.animation?.height ?: 0,
                        )
                        is TdApi.InlineQueryResultPhoto -> {
                            val sizes = entry.photo?.sizes.orEmpty()
                            val largest = sizes.maxByOrNull { it.width * it.height }
                            val thumb = sizes.firstOrNull { it.width >= 100 } ?: largest
                            InlineBotResult(
                                queryId = queryId,
                                resultId = entry.id,
                                type = "photo",
                                title = entry.title.orEmpty(),
                                description = entry.description.orEmpty(),
                                thumbnailFile = thumb?.photo?.toDomain(),
                                width = largest?.width ?: 0,
                                height = largest?.height ?: 0,
                            )
                        }
                        is TdApi.InlineQueryResultArticle -> InlineBotResult(
                            queryId = queryId,
                            resultId = entry.id,
                            type = "article",
                            title = entry.title.orEmpty(),
                            description = entry.description.orEmpty(),
                            thumbnailFile = entry.thumbnail?.file?.toDomain(),
                        )
                        is TdApi.InlineQueryResultVideo -> InlineBotResult(
                            queryId = queryId,
                            resultId = entry.id,
                            type = "video",
                            title = entry.title.orEmpty(),
                            description = entry.description.orEmpty(),
                            thumbnailFile = entry.video?.thumbnail?.file?.toDomain(),
                            width = entry.video?.width ?: 0,
                            height = entry.video?.height ?: 0,
                        )
                        else -> null
                    }
                }
                AppResult.Success(items)
            }
        }
    }

    override suspend fun sendInlineQueryResult(
        chatId: Long,
        queryId: Long,
        resultId: String,
        replyToMessageId: Long?,
        disableNotification: Boolean,
    ): AppResult<ChatMessage> = withContext(Dispatchers.Default) {
        val replyTo = replyToMessageId?.takeIf { it != 0L }?.let {
            TdApi.InputMessageReplyToMessage(it, null, 0, "")
        }
        val options = TdApi.MessageSendOptions()
        options.disableNotification = disableNotification
        val request = TdApi.SendInlineQueryResultMessage(
            chatId,
            null,
            replyTo,
            options,
            queryId,
            resultId,
            false,
        )
        when (val result = clientManager.send(request)) {
            is AppResult.Error -> result
            is AppResult.Success -> {
                val mapped = mapMessage(result.data)
                localCacheStore.upsertMessage(mapped)
                AppResult.Success(mapped)
            }
        }
    }

    override suspend fun getStickerSetDetail(setId: Long): AppResult<StickerPackDetail> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.GetStickerSet(setId))
                .map { set ->
                    StickerPackDetail(
                        id = set.id,
                        title = set.title.orEmpty(),
                        name = set.name.orEmpty(),
                        isInstalled = set.isInstalled,
                        stickers = set.stickers.orEmpty().map { it.toDomainItem() },
                    )
                }
        }

    override suspend fun changeStickerSetInstalled(setId: Long, isInstalled: Boolean): AppResult<Unit> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.ChangeStickerSet(setId, isInstalled, false))
                .map { Unit }
        }

    override suspend fun getStorageStatistics(): AppResult<StorageStats> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.GetStorageStatistics(100))
                .map { stats ->
                    val totals = linkedMapOf<String, Long>()
                    val counts = linkedMapOf<String, Int>()
                    stats.byChat.orEmpty().forEach { byChat ->
                        byChat.byFileType.orEmpty().forEach { byType ->
                            val category = when (byType.fileType) {
                                is TdApi.FileTypePhoto,
                                is TdApi.FileTypeProfilePhoto,
                                is TdApi.FileTypeThumbnail,
                                is TdApi.FileTypeWallpaper,
                                -> "Photo"
                                is TdApi.FileTypeVideo,
                                is TdApi.FileTypeVideoNote,
                                is TdApi.FileTypeAnimation,
                                -> "Video"
                                is TdApi.FileTypeSticker -> "Stickers"
                                is TdApi.FileTypeDocument -> "Documents"
                                is TdApi.FileTypeVoiceNote -> "Voice"
                                is TdApi.FileTypeAudio -> "Audio"
                                else -> "Other"
                            }
                            totals[category] = (totals[category] ?: 0L) + byType.size
                            counts[category] = (counts[category] ?: 0) + byType.count
                        }
                    }
                    val categories = totals.entries
                        .map { (category, sizeBytes) ->
                            StorageCategoryStat(
                                category = category,
                                sizeBytes = sizeBytes,
                                fileCount = counts[category] ?: 0,
                            )
                        }
                        .filter { it.sizeBytes > 0L || it.fileCount > 0 }
                        .sortedByDescending { it.sizeBytes }
                    StorageStats(
                        totalSizeBytes = stats.size,
                        totalFileCount = stats.count,
                        categories = categories,
                    )
                }
        }

    override suspend fun optimizeStorage(maxAgeHours: Int): AppResult<Unit> =
        withContext(Dispatchers.Default) {
            val request = TdApi.OptimizeStorage()
            request.immunityDelay = if (maxAgeHours > 0) maxAgeHours * 3600 else 0
            clientManager.send(request).map { Unit }
        }

    override suspend fun getSavedAnimations(): AppResult<List<AnimationItem>> =
        withContext(Dispatchers.Default) {
            clientManager
                .send(TdApi.GetSavedAnimations())
                .map { animations -> animations.animations.orEmpty().map { it.toDomainItem() } }
        }

    override fun observeEditHistory(chatId: Long, messageId: Long): Flow<List<MessageEditRevision>> {
        return localCacheStore.observeEditHistory(chatId, messageId)
    }

    override fun observeVaultDeletedMessages(): Flow<List<VaultDeletedMessage>> {
        return localCacheStore.observeDeletedVaultMessages()
    }

    override fun observeVaultEditedMessages(): Flow<List<VaultEditedMessage>> {
        return localCacheStore.observeEditedVaultMessages()
    }
}
