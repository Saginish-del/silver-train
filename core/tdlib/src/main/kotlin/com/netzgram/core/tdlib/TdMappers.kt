package com.netzgram.core.tdlib

import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.CodeDeliveryType
import com.netzgram.core.model.ConnectionStatus
import com.netzgram.core.model.DeliveryStatus
import com.netzgram.core.model.DocumentAttachment
import com.netzgram.core.model.LinkPreviewInfo
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageReactionInfo
import com.netzgram.core.model.PhotoAttachment
import com.netzgram.core.model.PollOptionInfo
import com.netzgram.core.model.ReplyPreview
import com.netzgram.core.model.StickerFormat
import com.netzgram.core.model.StickerItem
import com.netzgram.core.model.StickerPackInfo
import com.netzgram.core.model.TelegramChatFolder
import com.netzgram.core.model.TextSpan
import com.netzgram.core.model.TextSpanKind
import com.netzgram.core.model.UserPresence
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.toPreviewText
import org.drinkless.tdlib.TdApi

object TdMappers {

    fun TdApi.AuthorizationState.toDomain(): AuthState = when (this) {
        is TdApi.AuthorizationStateWaitTdlibParameters -> AuthState.Initializing
        is TdApi.AuthorizationStateWaitPhoneNumber -> AuthState.WaitPhoneNumber
        is TdApi.AuthorizationStateWaitCode -> {
            val info = codeInfo
            AuthState.WaitCode(
                phoneNumber = info.phoneNumber.orEmpty(),
                codeLength = info.type.extractCodeLength(),
                deliveryType = info.type.toDomain(),
                nextDeliveryType = info.nextType?.toDomain(),
                timeoutSeconds = info.timeout,
            )
        }
        is TdApi.AuthorizationStateWaitPassword -> AuthState.WaitPassword(
            passwordHint = passwordHint.orEmpty(),
            hasRecoveryEmail = hasRecoveryEmailAddress,
            recoveryEmailPattern = recoveryEmailAddressPattern.orEmpty(),
        )
        is TdApi.AuthorizationStateWaitRegistration -> AuthState.WaitRegistration(
            termsOfServiceText = termsOfService?.text?.text.orEmpty(),
        )
        is TdApi.AuthorizationStateReady -> AuthState.Ready
        is TdApi.AuthorizationStateLoggingOut -> AuthState.LoggingOut
        is TdApi.AuthorizationStateClosing -> AuthState.Closing
        is TdApi.AuthorizationStateClosed -> AuthState.Closed
        else -> AuthState.Initializing
    }

    fun TdApi.AuthenticationCodeType.toDomain(): CodeDeliveryType = when (this) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> CodeDeliveryType.TELEGRAM_MESSAGE
        is TdApi.AuthenticationCodeTypeSms -> CodeDeliveryType.SMS
        is TdApi.AuthenticationCodeTypeCall -> CodeDeliveryType.CALL
        is TdApi.AuthenticationCodeTypeFragment -> CodeDeliveryType.FRAGMENT
        else -> CodeDeliveryType.OTHER
    }

    private fun TdApi.AuthenticationCodeType.extractCodeLength(): Int = when (this) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> length
        is TdApi.AuthenticationCodeTypeSms -> length
        is TdApi.AuthenticationCodeTypeCall -> length
        is TdApi.AuthenticationCodeTypeFragment -> length
        is TdApi.AuthenticationCodeTypeMissedCall -> length
        is TdApi.AuthenticationCodeTypeFlashCall -> 5
        else -> 5
    }

    fun TdApi.ConnectionState.toDomain(): ConnectionStatus = when (this) {
        is TdApi.ConnectionStateWaitingForNetwork -> ConnectionStatus.WAITING_FOR_NETWORK
        is TdApi.ConnectionStateConnectingToProxy -> ConnectionStatus.CONNECTING_TO_PROXY
        is TdApi.ConnectionStateConnecting -> ConnectionStatus.CONNECTING
        is TdApi.ConnectionStateUpdating -> ConnectionStatus.UPDATING
        is TdApi.ConnectionStateReady -> ConnectionStatus.READY
        else -> ConnectionStatus.CONNECTING
    }

    fun TdApi.File.toDomain(): MediaFile = MediaFile(
        fileId = id,
        remoteId = remote?.id.orEmpty(),
        localPath = local?.path?.takeIf { it.isNotBlank() },
        size = size,
        expectedSize = expectedSize,
        downloadedSize = local?.downloadedSize ?: 0L,
        isDownloading = local?.isDownloadingActive == true,
        isDownloaded = local?.isDownloadingCompleted == true,
        canBeDownloaded = local?.canBeDownloaded ?: true,
    )

    fun TdApi.FormattedText?.toDomainSpans(): List<TextSpan> {
        val rawText = this?.text ?: return emptyList()
        val rawEntities = this.entities ?: return emptyList()
        val maxLen = rawText.length
        if (maxLen == 0 || rawEntities.isEmpty()) return emptyList()

        return rawEntities.mapNotNull { entity ->
            val start = entity.offset.coerceIn(0, maxLen)
            val end = (entity.offset + entity.length).coerceIn(0, maxLen)
            if (end <= start) return@mapNotNull null

            when (val t = entity.type) {
                is TdApi.TextEntityTypeBold -> TextSpan(start, end, TextSpanKind.BOLD)
                is TdApi.TextEntityTypeItalic -> TextSpan(start, end, TextSpanKind.ITALIC)
                is TdApi.TextEntityTypeUnderline -> TextSpan(start, end, TextSpanKind.UNDERLINE)
                is TdApi.TextEntityTypeStrikethrough -> TextSpan(start, end, TextSpanKind.STRIKETHROUGH)
                is TdApi.TextEntityTypeCode -> TextSpan(start, end, TextSpanKind.CODE)
                is TdApi.TextEntityTypePre -> TextSpan(start, end, TextSpanKind.PRE)
                is TdApi.TextEntityTypePreCode -> TextSpan(
                    start = start,
                    end = end,
                    kind = TextSpanKind.PRE,
                    language = t.language?.takeIf { it.isNotBlank() },
                )
                is TdApi.TextEntityTypeSpoiler -> TextSpan(start, end, TextSpanKind.SPOILER)
                is TdApi.TextEntityTypeUrl -> TextSpan(
                    start = start,
                    end = end,
                    kind = TextSpanKind.URL,
                    url = rawText.substring(start, end),
                )
                is TdApi.TextEntityTypeTextUrl -> TextSpan(
                    start = start,
                    end = end,
                    kind = TextSpanKind.TEXT_URL,
                    url = t.url?.takeIf { it.isNotBlank() },
                )
                is TdApi.TextEntityTypeMention -> TextSpan(start, end, TextSpanKind.MENTION)
                is TdApi.TextEntityTypeHashtag -> TextSpan(start, end, TextSpanKind.HASHTAG)
                else -> null
            }
        }
    }

    fun TdApi.LinkPreview?.toDomain(): LinkPreviewInfo? {
        val lp = this ?: return null
        val previewUrl = lp.url.orEmpty()
        val previewTitle = lp.title.orEmpty()
        val previewDesc = lp.description?.text.orEmpty()
        val previewSite = lp.siteName.orEmpty()
        val previewDisplayUrl = lp.displayUrl.orEmpty()
        val thumb = lp.type.extractThumbnail()
        if (previewUrl.isBlank() && previewTitle.isBlank() && previewDesc.isBlank() && thumb == null) {
            return null
        }
        return LinkPreviewInfo(
            url = previewUrl,
            siteName = previewSite,
            title = previewTitle,
            description = previewDesc,
            thumbnail = thumb,
            displayUrl = previewDisplayUrl,
        )
    }

    private fun TdApi.LinkPreviewType?.extractThumbnail(): MediaFile? = when (this) {
        is TdApi.LinkPreviewTypeArticle -> photo?.sizes?.lastOrNull()?.photo?.toDomain()
        is TdApi.LinkPreviewTypePhoto -> photo?.sizes?.lastOrNull()?.photo?.toDomain()
        is TdApi.LinkPreviewTypeApp -> photo?.sizes?.lastOrNull()?.photo?.toDomain()
        is TdApi.LinkPreviewTypeEmbeddedVideoPlayer -> thumbnail?.sizes?.lastOrNull()?.photo?.toDomain()
        is TdApi.LinkPreviewTypeEmbeddedAnimationPlayer -> thumbnail?.sizes?.lastOrNull()?.photo?.toDomain()
        is TdApi.LinkPreviewTypeEmbeddedAudioPlayer -> thumbnail?.sizes?.lastOrNull()?.photo?.toDomain()
        is TdApi.LinkPreviewTypeVideo -> video?.thumbnail?.file?.toDomain()
        is TdApi.LinkPreviewTypeAnimation -> animation?.thumbnail?.file?.toDomain()
        is TdApi.LinkPreviewTypeDocument -> document?.thumbnail?.file?.toDomain()
        is TdApi.LinkPreviewTypeSticker -> sticker?.thumbnail?.file?.toDomain()
        is TdApi.LinkPreviewTypeChat -> photo?.sizes?.lastOrNull()?.photo?.toDomain()
        is TdApi.LinkPreviewTypeUser -> photo?.sizes?.lastOrNull()?.photo?.toDomain()
        is TdApi.LinkPreviewTypeChannelBoost -> photo?.sizes?.lastOrNull()?.photo?.toDomain()
        else -> null
    }

    fun TdApi.StickerFormat?.toDomainFormat(): StickerFormat = when (this) {
        is TdApi.StickerFormatWebp -> StickerFormat.WEBP
        is TdApi.StickerFormatWebm -> StickerFormat.WEBM
        is TdApi.StickerFormatTgs -> StickerFormat.TGS
        else -> StickerFormat.UNKNOWN
    }

    fun TdApi.Sticker.toDomainItem(): StickerItem = StickerItem(
        file = sticker.toDomain(),
        thumbnail = thumbnail?.file?.toDomain(),
        format = format.toDomainFormat(),
        emoji = emoji.orEmpty(),
        width = width,
        height = height,
        setId = setId,
    )

    fun TdApi.StickerSetInfo.toDomainPackInfo(): StickerPackInfo = StickerPackInfo(
        id = id,
        title = title.orEmpty(),
        name = name.orEmpty(),
        thumbnail = thumbnail?.file?.toDomain(),
        covers = covers.orEmpty().map { it.toDomainItem() },
        size = size,
    )

    fun TdApi.Animation.toDomainItem(): AnimationItem = AnimationItem(
        file = animation.toDomain(),
        thumbnail = thumbnail?.file?.toDomain(),
        width = width,
        height = height,
        durationSec = duration,
    )

    fun TdApi.ChatFolderInfo.toDomain(): TelegramChatFolder = TelegramChatFolder(
        id = id,
        title = name?.text?.text.orEmpty(),
        iconName = icon?.name.orEmpty(),
    )

    fun TdApi.UserStatus?.toPresence(): Pair<UserPresence, Int?> = when (this) {
        is TdApi.UserStatusOnline -> UserPresence.ONLINE to expires
        is TdApi.UserStatusRecently -> UserPresence.RECENTLY to null
        is TdApi.UserStatusLastWeek -> UserPresence.LAST_WEEK to null
        is TdApi.UserStatusLastMonth -> UserPresence.LAST_MONTH to null
        is TdApi.UserStatusOffline -> UserPresence.OFFLINE to wasOnline
        else -> UserPresence.UNKNOWN to null
    }

    fun TdApi.User.toDomain(fullInfo: TdApi.UserFullInfo? = null): UserProfile {
        val (presence, lastSeen) = status.toPresence()
        return UserProfile(
            id = id,
            firstName = firstName.orEmpty(),
            lastName = lastName.orEmpty(),
            username = usernames?.activeUsernames?.firstOrNull(),
            phoneNumber = phoneNumber?.takeIf { it.isNotBlank() },
            bio = fullInfo?.bio?.text?.takeIf { it.isNotBlank() },
            avatar = profilePhoto?.small?.toDomain(),
            presence = presence,
            lastSeenEpochSec = lastSeen,
            isPremium = isPremium,
            isBot = type is TdApi.UserTypeBot,
            isVerified = verificationStatus?.isVerified == true,
        )
    }

    fun TdApi.MessageSender?.senderId(): Long = when (this) {
        is TdApi.MessageSenderUser -> userId
        is TdApi.MessageSenderChat -> chatId
        else -> 0L
    }

    fun TdApi.ChatType?.toKind(): ChatKind = when (this) {
        is TdApi.ChatTypePrivate -> ChatKind.PRIVATE
        is TdApi.ChatTypeBasicGroup -> ChatKind.BASIC_GROUP
        is TdApi.ChatTypeSupergroup -> if (isChannel) ChatKind.CHANNEL else ChatKind.SUPERGROUP
        is TdApi.ChatTypeSecret -> ChatKind.SECRET
        else -> ChatKind.PRIVATE
    }

    fun computeDefaultCanSend(chat: TdApi.Chat): Boolean = when (val t = chat.type) {
        is TdApi.ChatTypeSupergroup -> {
            if (t.isChannel) false else chat.permissions?.canSendBasicMessages ?: true
        }
        is TdApi.ChatTypePrivate -> {
            if (t.userId == 777000L) false else chat.permissions?.canSendBasicMessages ?: true
        }
        else -> chat.permissions?.canSendBasicMessages ?: true
    }

    fun TdApi.Chat.toDomain(
        senderNameResolver: ((Long) -> String?)? = null,
        typingText: String? = null,
        isBot: Boolean = false,
        canSendMessages: Boolean = computeDefaultCanSend(this),
        pinnedMessageId: Long? = null,
    ): ChatSummary {
        val mainPosition = positions.firstOrNull { it.list is TdApi.ChatListMain }
        val isArchived = positions.any { it.list is TdApi.ChatListArchive }
        val folderIds = positions.mapNotNull { (it.list as? TdApi.ChatListFolder)?.chatFolderId }
        val draftText = (draftMessage?.content as? TdApi.DraftMessageContentText)
            ?.text?.text?.takeIf { it.isNotBlank() }
        val lastMsg = lastMessage
        val lastMsgBody = lastMsg?.content?.toDomainBody()
        val lastMsgSenderId = lastMsg?.senderId.senderId()
        val lastMsgSenderName = when {
            lastMsg == null -> null
            lastMsg.isOutgoing -> "You"
            else -> senderNameResolver?.invoke(lastMsgSenderId)
        }
        val peerUserId = when (val t = type) {
            is TdApi.ChatTypePrivate -> t.userId
            is TdApi.ChatTypeSecret -> t.userId
            else -> null
        }

        return ChatSummary(
            id = id,
            title = title.orEmpty().ifBlank { "Chat #$id" },
            kind = type.toKind(),
            avatar = photo?.small?.toDomain(),
            lastMessageId = lastMsg?.id ?: 0L,
            lastMessagePreview = lastMsgBody?.toPreviewText().orEmpty(),
            lastMessageSenderName = lastMsgSenderName,
            lastMessageDateEpochSec = lastMsg?.date ?: 0,
            lastMessageIsOutgoing = lastMsg?.isOutgoing == true,
            lastMessageIsRead = lastMsg != null && lastMsg.id <= lastReadOutboxMessageId,
            unreadCount = unreadCount,
            unreadMentionCount = unreadMentionCount,
            isPinned = mainPosition?.isPinned == true,
            isMuted = notificationSettings.muteFor > 0,
            isMarkedAsUnread = isMarkedAsUnread,
            isArchived = isArchived,
            folderIds = folderIds,
            pinnedMessageId = pinnedMessageId,
            order = mainPosition?.order ?: 0L,
            draftText = draftText,
            lastReadInboxMessageId = lastReadInboxMessageId,
            lastReadOutboxMessageId = lastReadOutboxMessageId,
            peerUserId = peerUserId,
            isBot = isBot,
            canSendMessages = canSendMessages,
            typingText = typingText,
        )
    }

    fun TdApi.MessageInteractionInfo?.toDomainReactions(): List<MessageReactionInfo> {
        val rawReactions = this?.reactions?.reactions ?: return emptyList()
        return rawReactions.mapNotNull { reaction ->
            val emojiType = reaction.type as? TdApi.ReactionTypeEmoji ?: return@mapNotNull null
            val emoji = emojiType.emoji?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (reaction.totalCount <= 0) return@mapNotNull null
            MessageReactionInfo(
                emoji = emoji,
                count = reaction.totalCount,
                isChosen = reaction.isChosen,
            )
        }
    }

    fun TdApi.MessageContent?.extractCaptionSpans(): List<TextSpan> = when (this) {
        is TdApi.MessagePhoto -> caption.toDomainSpans()
        is TdApi.MessageVideo -> caption.toDomainSpans()
        is TdApi.MessageDocument -> caption.toDomainSpans()
        is TdApi.MessageAnimation -> caption.toDomainSpans()
        is TdApi.MessageVoiceNote -> caption.toDomainSpans()
        else -> emptyList()
    }

    fun TdApi.MessageForwardInfo?.extractOriginFallbackName(): String? = when (val origin = this?.origin) {
        is TdApi.MessageOriginHiddenUser -> origin.senderName?.takeIf { it.isNotBlank() }
        is TdApi.MessageOriginChannel -> origin.authorSignature?.takeIf { it.isNotBlank() }
        is TdApi.MessageOriginChat -> origin.authorSignature?.takeIf { it.isNotBlank() }
        else -> null
    }

    fun TdApi.MessageContent?.toDomainBody(): MessageBody = when (this) {
        is TdApi.MessageText -> MessageBody.Text(
            text = text?.text.orEmpty(),
            entities = text.toDomainSpans(),
            linkPreview = linkPreview.toDomain(),
        )
        is TdApi.MessagePhoto -> {
            val sizes = photo?.sizes
            val largest = sizes?.lastOrNull()
            val smallest = sizes?.firstOrNull()
            val file = largest?.photo?.toDomain() ?: MediaFile(fileId = 0)
            MessageBody.Photo(
                PhotoAttachment(
                    file = file,
                    thumbnailPath = smallest?.photo?.local?.path?.takeIf { it.isNotBlank() },
                    minithumbnailBytes = photo?.minithumbnail?.data,
                    width = largest?.width ?: 0,
                    height = largest?.height ?: 0,
                    caption = caption?.text.orEmpty(),
                ),
            )
        }
        is TdApi.MessageDocument -> {
            MessageBody.Document(
                DocumentAttachment(
                    file = document.document.toDomain(),
                    fileName = document.fileName.orEmpty().ifBlank { "Document" },
                    mimeType = document.mimeType.orEmpty(),
                    caption = caption?.text.orEmpty(),
                ),
            )
        }
        is TdApi.MessageVideo -> MessageBody.Video(
            file = video.video.toDomain(),
            thumbnail = video.thumbnail?.file?.toDomain(),
            minithumbnailBytes = video.minithumbnail?.data,
            durationSec = video.duration,
            width = video.width,
            height = video.height,
            caption = caption?.text.orEmpty(),
        )
        is TdApi.MessageVideoNote -> MessageBody.VideoNote(
            file = videoNote.video.toDomain(),
            thumbnail = videoNote.thumbnail?.file?.toDomain(),
            minithumbnailBytes = videoNote.minithumbnail?.data,
            durationSec = videoNote.duration,
            length = videoNote.length,
            isViewed = isViewed,
        )
        is TdApi.MessageVoiceNote -> MessageBody.Voice(
            file = voiceNote.voice.toDomain(),
            durationSec = voiceNote.duration,
            waveform = voiceNote?.waveform,
            caption = caption?.text.orEmpty(),
        )
        is TdApi.MessageAudio -> MessageBody.Audio(
            file = audio.audio.toDomain(),
            title = audio.title.orEmpty(),
            performer = audio.performer.orEmpty(),
            durationSec = audio.duration,
        )
        is TdApi.MessageSticker -> MessageBody.Sticker(
            file = sticker.sticker.toDomain(),
            emoji = sticker.emoji.orEmpty(),
            thumbnail = sticker.thumbnail?.file?.toDomain(),
            format = sticker.format.toDomainFormat(),
            width = sticker.width,
            height = sticker.height,
            setId = sticker.setId,
        )
        is TdApi.MessageAnimation -> MessageBody.Animation(
            file = animation.animation.toDomain(),
            caption = caption?.text.orEmpty(),
            thumbnail = animation.thumbnail?.file?.toDomain(),
            minithumbnailBytes = animation.minithumbnail?.data,
            width = animation.width,
            height = animation.height,
            durationSec = animation.duration,
        )
        is TdApi.MessagePoll -> {
            val p = poll
            val quiz = p.type as? TdApi.PollTypeQuiz
            val regular = p.type as? TdApi.PollTypeRegular
            MessageBody.Poll(
                pollId = p.id,
                question = p.question?.text.orEmpty(),
                options = p.options.orEmpty().map { option ->
                    PollOptionInfo(
                        text = option.text?.text.orEmpty(),
                        voterCount = option.voterCount,
                        votePercentage = option.votePercentage,
                        isChosen = option.isChosen,
                        isBeingChosen = option.isBeingChosen,
                    )
                },
                totalVoterCount = p.totalVoterCount,
                isAnonymous = p.isAnonymous,
                isMultipleChoice = p.allowsMultipleAnswers,
                isQuiz = quiz != null,
                correctOptionId = quiz?.correctOptionIds?.firstOrNull() ?: -1,
                explanation = quiz?.explanation?.text.orEmpty(),
                isClosed = p.isClosed,
            )
        }
        is TdApi.MessageContact -> MessageBody.Contact(
            phoneNumber = contact.phoneNumber.orEmpty(),
            firstName = contact.firstName.orEmpty(),
            lastName = contact.lastName.orEmpty(),
            userId = contact.userId,
        )
        is TdApi.MessageLocation -> MessageBody.Location(
            latitude = location.latitude,
            longitude = location.longitude,
            livePeriodSec = 0,
        )
        is TdApi.MessageVenue -> MessageBody.Location(
            latitude = venue.location.latitude,
            longitude = venue.location.longitude,
            title = venue.title.orEmpty(),
            address = venue.address.orEmpty(),
        )
        is TdApi.MessageDice -> MessageBody.Dice(
            emoji = emoji.orEmpty(),
            value = value,
        )
        is TdApi.MessageCall -> MessageBody.Call(
            isVideo = isVideo,
            durationSec = duration,
            isMissed = discardReason is TdApi.CallDiscardReasonMissed,
            isDeclined = discardReason is TdApi.CallDiscardReasonDeclined,
            isIncoming = false,
        )
        is TdApi.MessageChatAddMembers -> MessageBody.Service(
            text = "Новые участники присоединились",
            kind = "join",
        )
        is TdApi.MessageChatDeleteMember -> MessageBody.Service(
            text = "Участник покинул чат",
            kind = "leave",
        )
        is TdApi.MessageChatChangeTitle -> MessageBody.Service(
            text = "Название изменено на «$title»",
            kind = "title",
        )
        is TdApi.MessageChatChangePhoto -> MessageBody.Service(
            text = "Фото чата обновлено",
            kind = "photo",
        )
        is TdApi.MessagePinMessage -> MessageBody.Service(
            text = "Сообщение закреплено",
            kind = "pin",
            targetMessageId = messageId,
        )
        is TdApi.MessageScreenshotTaken -> MessageBody.Service(
            text = "Сделан скриншот",
            kind = "screenshot",
        )
        is TdApi.MessageChatJoinByLink -> MessageBody.Service(
            text = "Вступил(а) по ссылке-приглашению",
            kind = "join",
        )
        is TdApi.MessageChatJoinByRequest -> MessageBody.Service(
            text = "Заявка на вступление одобрена",
            kind = "join",
        )
        is TdApi.MessageChatSetMessageAutoDeleteTime -> MessageBody.Service(
            text = "Таймер автоудаления обновлён",
            kind = "autodelete",
        )
        is TdApi.MessageUnsupported -> MessageBody.Unsupported("Неподдерживаемое сообщение")
        null -> MessageBody.Unsupported("Сообщение")
        else -> MessageBody.Unsupported(this::class.java.simpleName.removePrefix("Message").ifBlank { "Сообщение" })
    }

    fun TdApi.Message.toDomain(
        senderName: String,
        lastReadOutboxMessageId: Long = 0L,
        replyPreview: ReplyPreview? = null,
        forwardSenderName: String? = forwardInfo.extractOriginFallbackName(),
    ): ChatMessage {
        val deliveryStatus = when {
            sendingState is TdApi.MessageSendingStatePending -> DeliveryStatus.SENDING
            sendingState is TdApi.MessageSendingStateFailed -> DeliveryStatus.FAILED
            isOutgoing && lastReadOutboxMessageId > 0L && id <= lastReadOutboxMessageId -> DeliveryStatus.READ
            else -> DeliveryStatus.SENT
        }
        val sendError = (sendingState as? TdApi.MessageSendingStateFailed)?.error?.message
        val replyToId = (replyTo as? TdApi.MessageReplyToMessage)?.messageId?.takeIf { it != 0L }
        val replyInfo = interactionInfo?.replyInfo

        return ChatMessage(
            id = id,
            chatId = chatId,
            senderId = senderId.senderId(),
            senderName = senderName,
            isOutgoing = isOutgoing,
            dateEpochSec = date,
            editDateEpochSec = editDate,
            body = content.toDomainBody(),
            replyToMessageId = replyToId,
            replyPreview = replyPreview,
            deliveryStatus = deliveryStatus,
            sendErrorMessage = sendError,
            canEdit = isOutgoing && content is TdApi.MessageText,
            canDelete = isOutgoing || !isChannelPost,
            isDeletedRemotely = false,
            reactions = interactionInfo.toDomainReactions(),
            mediaAlbumId = mediaAlbumId,
            replyCount = replyInfo?.replyCount ?: 0,
            canOpenComments = isChannelPost && replyInfo != null,
            isPinned = isPinned,
            viewCount = interactionInfo?.viewCount ?: 0,
            forwardSenderName = forwardSenderName,
            captionEntities = content.extractCaptionSpans(),
        )
    }

    fun TdApi.ChatAction?.toTypingText(): String? = when (this) {
        is TdApi.ChatActionTyping -> "печатает..."
        is TdApi.ChatActionRecordingVideo -> "записывает видео..."
        is TdApi.ChatActionUploadingVideo -> "отправляет видео..."
        is TdApi.ChatActionRecordingVoiceNote -> "записывает голосовое..."
        is TdApi.ChatActionUploadingVoiceNote -> "отправляет голосовое..."
        is TdApi.ChatActionUploadingPhoto -> "отправляет фото..."
        is TdApi.ChatActionUploadingDocument -> "отправляет файл..."
        is TdApi.ChatActionChoosingSticker -> "выбирает стикер..."
        is TdApi.ChatActionChoosingLocation -> "выбирает геопозицию..."
        is TdApi.ChatActionCancel -> null
        null -> null
        else -> "печатает..."
    }
}
