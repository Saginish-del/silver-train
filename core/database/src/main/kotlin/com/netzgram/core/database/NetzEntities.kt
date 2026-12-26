package com.netzgram.core.database

import android.util.Base64
import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.DeliveryStatus
import com.netzgram.core.model.DocumentAttachment
import com.netzgram.core.model.LinkPreviewInfo
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageReactionInfo
import com.netzgram.core.model.PhotoAttachment
import com.netzgram.core.model.PollOptionInfo
import com.netzgram.core.model.ReplyPreview
import com.netzgram.core.model.StickerFormat
import com.netzgram.core.model.TextSpan
import com.netzgram.core.model.TextSpanKind
import com.netzgram.core.model.UserPresence
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.VaultDeletedMessage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal val netzDatabaseJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
}

@Entity(
    tableName = "chats",
    indices = [
        Index(value = ["isArchived", "isPinned", "chat_order", "lastMessageDateEpochSec"]),
        Index(value = ["avatarFileId"]),
    ],
)
data class ChatEntity(
    @PrimaryKey
    val id: Long,
    val title: String,
    val kind: String,
    val avatarJson: String?,
    val avatarFileId: Int? = null,
    val avatarLocalPath: String? = null,
    val avatarIsDownloaded: Boolean = false,
    val lastMessageId: Long,
    val lastMessagePreview: String,
    val lastMessageSenderName: String?,
    val lastMessageDateEpochSec: Int,
    val lastMessageIsOutgoing: Boolean,
    val lastMessageIsRead: Boolean,
    val unreadCount: Int,
    val unreadMentionCount: Int,
    val isPinned: Boolean,
    val isMuted: Boolean,
    val isMarkedAsUnread: Boolean,
    val isArchived: Boolean = false,
    val folderIdsCsv: String = "",
    val pinnedMessageId: Long? = null,
    @ColumnInfo(name = "chat_order")
    val chatOrder: Long,
    val draftText: String?,
    val lastReadInboxMessageId: Long,
    val lastReadOutboxMessageId: Long,
    val peerUserId: Long?,
    val isBot: Boolean = false,
    val canSendMessages: Boolean = true,
    val typingText: String?,
)

@Entity(
    tableName = "messages",
    primaryKeys = ["chatId", "id"],
    indices = [
        Index(value = ["chatId", "dateEpochSec", "id"]),
        Index(value = ["isDeletedRemotely", "dateEpochSec"]),
    ],
)
data class MessageEntity(
    val id: Long,
    val chatId: Long,
    val senderId: Long,
    val senderName: String,
    val isOutgoing: Boolean,
    val dateEpochSec: Int,
    val editDateEpochSec: Int,
    val bodyJson: String,
    val replyToMessageId: Long?,
    val replyPreviewJson: String?,
    val deliveryStatus: String,
    val sendErrorMessage: String?,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val isDeletedRemotely: Boolean,
    val reactionsJson: String = "[]",
    val editHistoryCount: Int = 0,
    val mediaAlbumId: Long = 0L,
    val replyCount: Int = 0,
    val canOpenComments: Boolean = false,
    val isPinned: Boolean = false,
    val viewCount: Int = 0,
    val forwardSenderName: String? = null,
    val captionEntitiesJson: String = "[]",
)

@Entity(
    tableName = "message_edit_history",
    indices = [
        Index(value = ["chatId", "messageId", "editedAtEpochSec"]),
    ],
)
data class MessageEditHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val chatId: Long,
    val messageId: Long,
    val previousText: String,
    val editedAtEpochSec: Int,
)

data class VaultDeletedMessageRow(
    @Embedded
    val message: MessageEntity,
    val chatTitle: String,
)

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["avatarFileId"]),
    ],
)
data class UserEntity(
    @PrimaryKey
    val id: Long,
    val firstName: String,
    val lastName: String,
    val username: String?,
    val phoneNumber: String?,
    val bio: String?,
    val avatarJson: String?,
    val avatarFileId: Int? = null,
    val avatarLocalPath: String? = null,
    val avatarIsDownloaded: Boolean = false,
    val presence: String,
    val lastSeenEpochSec: Int?,
    val isPremium: Boolean,
    val isBot: Boolean,
    val isVerified: Boolean,
)

@Serializable
internal data class MediaFileDto(
    val fileId: Int,
    val remoteId: String = "",
    val localPath: String? = null,
    val size: Long = 0L,
    val expectedSize: Long = 0L,
    val downloadedSize: Long = 0L,
    val isDownloading: Boolean = false,
    val isDownloaded: Boolean = false,
    val canBeDownloaded: Boolean = true,
)

@Serializable
internal data class PhotoAttachmentDto(
    val file: MediaFileDto,
    val thumbnailPath: String? = null,
    val minithumbnailBase64: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val caption: String = "",
)

@Serializable
internal data class DocumentAttachmentDto(
    val file: MediaFileDto,
    val fileName: String,
    val mimeType: String,
    val caption: String = "",
)

@Serializable
internal data class ReplyPreviewDto(
    val messageId: Long,
    val senderName: String,
    val previewText: String,
)

@Serializable
internal data class ReactionDto(
    val emoji: String,
    val count: Int,
    val isChosen: Boolean,
)

@Serializable
internal data class TextSpanDto(
    val start: Int,
    val end: Int,
    val kind: String,
    val url: String? = null,
    val language: String? = null,
)

@Serializable
internal data class LinkPreviewDto(
    val url: String = "",
    val siteName: String = "",
    val title: String = "",
    val description: String = "",
    val thumbnail: MediaFileDto? = null,
    val displayUrl: String = "",
)

@Serializable
internal data class PollOptionDto(
    val text: String = "",
    val voterCount: Int = 0,
    val votePercentage: Int = 0,
    val isChosen: Boolean = false,
    val isBeingChosen: Boolean = false,
)

@Serializable
internal sealed interface MessageBodyDto {
    @Serializable
    @SerialName("text")
    data class Text(
        val text: String,
        val entities: List<TextSpanDto> = emptyList(),
        val linkPreview: LinkPreviewDto? = null,
    ) : MessageBodyDto

    @Serializable
    @SerialName("photo")
    data class Photo(val photo: PhotoAttachmentDto) : MessageBodyDto

    @Serializable
    @SerialName("document")
    data class Document(val document: DocumentAttachmentDto) : MessageBodyDto

    @Serializable
    @SerialName("video")
    data class Video(
        val file: MediaFileDto,
        val thumbnail: MediaFileDto? = null,
        val minithumbnailBase64: String? = null,
        val durationSec: Int = 0,
        val width: Int = 0,
        val height: Int = 0,
        val caption: String = "",
    ) : MessageBodyDto

    @Serializable
    @SerialName("video_note")
    data class VideoNote(
        val file: MediaFileDto,
        val thumbnail: MediaFileDto? = null,
        val minithumbnailBase64: String? = null,
        val durationSec: Int = 0,
        val length: Int = 0,
        val isViewed: Boolean = false,
    ) : MessageBodyDto

    @Serializable
    @SerialName("voice")
    data class Voice(
        val file: MediaFileDto,
        val durationSec: Int = 0,
        val waveformBase64: String? = null,
        val caption: String = "",
    ) : MessageBodyDto

    @Serializable
    @SerialName("audio")
    data class Audio(
        val file: MediaFileDto,
        val title: String = "",
        val performer: String = "",
        val durationSec: Int = 0,
    ) : MessageBodyDto

    @Serializable
    @SerialName("sticker")
    data class Sticker(
        val file: MediaFileDto,
        val emoji: String = "",
        val thumbnail: MediaFileDto? = null,
        val format: String = StickerFormat.WEBP.name,
        val width: Int = 512,
        val height: Int = 512,
        val setId: Long = 0L,
    ) : MessageBodyDto

    @Serializable
    @SerialName("animation")
    data class Animation(
        val file: MediaFileDto,
        val caption: String = "",
        val thumbnail: MediaFileDto? = null,
        val minithumbnailBase64: String? = null,
        val width: Int = 0,
        val height: Int = 0,
        val durationSec: Int = 0,
    ) : MessageBodyDto

    @Serializable
    @SerialName("poll")
    data class Poll(
        val pollId: Long = 0L,
        val question: String = "",
        val options: List<PollOptionDto> = emptyList(),
        val totalVoterCount: Int = 0,
        val isAnonymous: Boolean = true,
        val isMultipleChoice: Boolean = false,
        val isQuiz: Boolean = false,
        val correctOptionId: Int = -1,
        val explanation: String = "",
        val isClosed: Boolean = false,
    ) : MessageBodyDto

    @Serializable
    @SerialName("contact")
    data class Contact(
        val phoneNumber: String = "",
        val firstName: String = "",
        val lastName: String = "",
        val userId: Long = 0L,
    ) : MessageBodyDto

    @Serializable
    @SerialName("location")
    data class Location(
        val latitude: Double = 0.0,
        val longitude: Double = 0.0,
        val title: String = "",
        val address: String = "",
        val livePeriodSec: Int = 0,
    ) : MessageBodyDto

    @Serializable
    @SerialName("dice")
    data class Dice(
        val emoji: String = "",
        val value: Int = 0,
    ) : MessageBodyDto

    @Serializable
    @SerialName("call")
    data class Call(
        val isVideo: Boolean = false,
        val durationSec: Int = 0,
        val isMissed: Boolean = false,
        val isDeclined: Boolean = false,
        val isIncoming: Boolean = false,
    ) : MessageBodyDto

    @Serializable
    @SerialName("service")
    data class Service(
        val text: String = "",
        val kind: String = "generic",
        val targetMessageId: Long? = null,
    ) : MessageBodyDto

    @Serializable
    @SerialName("unsupported")
    data class Unsupported(val label: String) : MessageBodyDto
}

internal fun MediaFile.toDto(): MediaFileDto = MediaFileDto(
    fileId = fileId,
    remoteId = remoteId,
    localPath = localPath,
    size = size,
    expectedSize = expectedSize,
    downloadedSize = downloadedSize,
    isDownloading = isDownloading,
    isDownloaded = isDownloaded,
    canBeDownloaded = canBeDownloaded,
)

internal fun MediaFileDto.toDomain(): MediaFile = MediaFile(
    fileId = fileId,
    remoteId = remoteId,
    localPath = localPath,
    size = size,
    expectedSize = expectedSize,
    downloadedSize = downloadedSize,
    isDownloading = isDownloading,
    isDownloaded = isDownloaded,
    canBeDownloaded = canBeDownloaded,
)

internal fun LinkPreviewInfo.toDto(): LinkPreviewDto = LinkPreviewDto(
    url = url,
    siteName = siteName,
    title = title,
    description = description,
    thumbnail = thumbnail?.toDto(),
    displayUrl = displayUrl,
)

internal fun LinkPreviewDto.toDomain(): LinkPreviewInfo = LinkPreviewInfo(
    url = url,
    siteName = siteName,
    title = title,
    description = description,
    thumbnail = thumbnail?.toDomain(),
    displayUrl = displayUrl,
)

internal fun PollOptionInfo.toDto(): PollOptionDto = PollOptionDto(
    text = text,
    voterCount = voterCount,
    votePercentage = votePercentage,
    isChosen = isChosen,
    isBeingChosen = isBeingChosen,
)

internal fun PollOptionDto.toDomain(): PollOptionInfo = PollOptionInfo(
    text = text,
    voterCount = voterCount,
    votePercentage = votePercentage,
    isChosen = isChosen,
    isBeingChosen = isBeingChosen,
)

internal fun TextSpan.toDto(): TextSpanDto = TextSpanDto(
    start = start,
    end = end,
    kind = kind.name,
    url = url,
    language = language,
)

internal fun TextSpanDto.toDomain(): TextSpan? {
    val resolvedKind = runCatching { TextSpanKind.valueOf(kind) }.getOrNull() ?: return null
    return TextSpan(
        start = start,
        end = end,
        kind = resolvedKind,
        url = url,
        language = language,
    )
}

internal fun List<TextSpan>.toTextSpansJson(): String = if (isEmpty()) {
    "[]"
} else {
    netzDatabaseJson.encodeToString(map { it.toDto() })
}

internal fun String.toTextSpansDomain(): List<TextSpan> {
    if (isBlank() || this == "[]") return emptyList()
    return runCatching {
        netzDatabaseJson.decodeFromString<List<TextSpanDto>>(this).mapNotNull { it.toDomain() }
    }.getOrDefault(emptyList())
}

internal fun decodeAvatar(
    avatarJson: String?,
    avatarLocalPath: String?,
    avatarIsDownloaded: Boolean,
): MediaFile? {
    val base = avatarJson?.let {
        runCatching { netzDatabaseJson.decodeFromString<MediaFileDto>(it).toDomain() }.getOrNull()
    } ?: return null
    return if (!avatarLocalPath.isNullOrBlank() && avatarIsDownloaded) {
        base.copy(
            localPath = avatarLocalPath,
            isDownloaded = true,
            isDownloading = false,
        )
    } else {
        base
    }
}

internal fun List<MessageReactionInfo>.toReactionsJson(): String = if (isEmpty()) {
    "[]"
} else {
    netzDatabaseJson.encodeToString(
        map {
            ReactionDto(
                emoji = it.emoji,
                count = it.count,
                isChosen = it.isChosen,
            )
        },
    )
}

internal fun String.toReactionsDomain(): List<MessageReactionInfo> {
    if (isBlank() || this == "[]") return emptyList()
    return runCatching {
        netzDatabaseJson.decodeFromString<List<ReactionDto>>(this).map {
            MessageReactionInfo(
                emoji = it.emoji,
                count = it.count,
                isChosen = it.isChosen,
            )
        }
    }.getOrDefault(emptyList())
}

internal fun List<Int>.toFolderIdsCsv(): String = if (isEmpty()) "" else joinToString(",")

internal fun String.toFolderIdsList(): List<Int> {
    if (isBlank()) return emptyList()
    return split(",")
        .mapNotNull { it.trim().toIntOrNull() }
}

internal fun PhotoAttachment.toDto(): PhotoAttachmentDto = PhotoAttachmentDto(
    file = file.toDto(),
    thumbnailPath = thumbnailPath,
    minithumbnailBase64 = minithumbnailBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) },
    width = width,
    height = height,
    caption = caption,
)

internal fun PhotoAttachmentDto.toDomain(): PhotoAttachment = PhotoAttachment(
    file = file.toDomain(),
    thumbnailPath = thumbnailPath,
    minithumbnailBytes = minithumbnailBase64?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() },
    width = width,
    height = height,
    caption = caption,
)

internal fun DocumentAttachment.toDto(): DocumentAttachmentDto = DocumentAttachmentDto(
    file = file.toDto(),
    fileName = fileName,
    mimeType = mimeType,
    caption = caption,
)

internal fun DocumentAttachmentDto.toDomain(): DocumentAttachment = DocumentAttachment(
    file = file.toDomain(),
    fileName = fileName,
    mimeType = mimeType,
    caption = caption,
)

internal fun MessageBody.toDto(): MessageBodyDto = when (this) {
    is MessageBody.Text -> MessageBodyDto.Text(
        text = text,
        entities = entities.map { it.toDto() },
        linkPreview = linkPreview?.toDto(),
    )
    is MessageBody.Photo -> MessageBodyDto.Photo(photo.toDto())
    is MessageBody.Document -> MessageBodyDto.Document(document.toDto())
    is MessageBody.Video -> MessageBodyDto.Video(
        file = file.toDto(),
        thumbnail = thumbnail?.toDto(),
        minithumbnailBase64 = minithumbnailBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) },
        durationSec = durationSec,
        width = width,
        height = height,
        caption = caption,
    )
    is MessageBody.VideoNote -> MessageBodyDto.VideoNote(
        file = file.toDto(),
        thumbnail = thumbnail?.toDto(),
        minithumbnailBase64 = minithumbnailBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) },
        durationSec = durationSec,
        length = length,
        isViewed = isViewed,
    )
    is MessageBody.Voice -> MessageBodyDto.Voice(
        file = file.toDto(),
        durationSec = durationSec,
        waveformBase64 = waveform?.let { Base64.encodeToString(it, Base64.NO_WRAP) },
        caption = caption,
    )
    is MessageBody.Audio -> MessageBodyDto.Audio(file.toDto(), title, performer, durationSec)
    is MessageBody.Sticker -> MessageBodyDto.Sticker(
        file = file.toDto(),
        emoji = emoji,
        thumbnail = thumbnail?.toDto(),
        format = format.name,
        width = width,
        height = height,
        setId = setId,
    )
    is MessageBody.Animation -> MessageBodyDto.Animation(
        file = file.toDto(),
        caption = caption,
        thumbnail = thumbnail?.toDto(),
        minithumbnailBase64 = minithumbnailBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) },
        width = width,
        height = height,
        durationSec = durationSec,
    )
    is MessageBody.Poll -> MessageBodyDto.Poll(
        pollId = pollId,
        question = question,
        options = options.map { it.toDto() },
        totalVoterCount = totalVoterCount,
        isAnonymous = isAnonymous,
        isMultipleChoice = isMultipleChoice,
        isQuiz = isQuiz,
        correctOptionId = correctOptionId,
        explanation = explanation,
        isClosed = isClosed,
    )
    is MessageBody.Contact -> MessageBodyDto.Contact(
        phoneNumber = phoneNumber,
        firstName = firstName,
        lastName = lastName,
        userId = userId,
    )
    is MessageBody.Location -> MessageBodyDto.Location(
        latitude = latitude,
        longitude = longitude,
        title = title,
        address = address,
        livePeriodSec = livePeriodSec,
    )
    is MessageBody.Dice -> MessageBodyDto.Dice(
        emoji = emoji,
        value = value,
    )
    is MessageBody.Call -> MessageBodyDto.Call(
        isVideo = isVideo,
        durationSec = durationSec,
        isMissed = isMissed,
        isDeclined = isDeclined,
        isIncoming = isIncoming,
    )
    is MessageBody.Service -> MessageBodyDto.Service(
        text = text,
        kind = kind,
        targetMessageId = targetMessageId,
    )
    is MessageBody.Unsupported -> MessageBodyDto.Unsupported(label)
}

internal fun MessageBodyDto.toDomain(): MessageBody = when (this) {
    is MessageBodyDto.Text -> MessageBody.Text(
        text = text,
        entities = entities.mapNotNull { it.toDomain() },
        linkPreview = linkPreview?.toDomain(),
    )
    is MessageBodyDto.Photo -> MessageBody.Photo(photo.toDomain())
    is MessageBodyDto.Document -> MessageBody.Document(document.toDomain())
    is MessageBodyDto.Video -> MessageBody.Video(
        file = file.toDomain(),
        thumbnail = thumbnail?.toDomain(),
        minithumbnailBytes = minithumbnailBase64?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() },
        durationSec = durationSec,
        width = width,
        height = height,
        caption = caption,
    )
    is MessageBodyDto.VideoNote -> MessageBody.VideoNote(
        file = file.toDomain(),
        thumbnail = thumbnail?.toDomain(),
        minithumbnailBytes = minithumbnailBase64?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() },
        durationSec = durationSec,
        length = length,
        isViewed = isViewed,
    )
    is MessageBodyDto.Voice -> MessageBody.Voice(
        file = file.toDomain(),
        durationSec = durationSec,
        waveform = waveformBase64?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() },
        caption = caption,
    )
    is MessageBodyDto.Audio -> MessageBody.Audio(file.toDomain(), title, performer, durationSec)
    is MessageBodyDto.Sticker -> MessageBody.Sticker(
        file = file.toDomain(),
        emoji = emoji,
        thumbnail = thumbnail?.toDomain(),
        format = runCatching { StickerFormat.valueOf(format) }.getOrDefault(StickerFormat.WEBP),
        width = width,
        height = height,
        setId = setId,
    )
    is MessageBodyDto.Animation -> MessageBody.Animation(
        file = file.toDomain(),
        caption = caption,
        thumbnail = thumbnail?.toDomain(),
        minithumbnailBytes = minithumbnailBase64?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() },
        width = width,
        height = height,
        durationSec = durationSec,
    )
    is MessageBodyDto.Poll -> MessageBody.Poll(
        pollId = pollId,
        question = question,
        options = options.map { it.toDomain() },
        totalVoterCount = totalVoterCount,
        isAnonymous = isAnonymous,
        isMultipleChoice = isMultipleChoice,
        isQuiz = isQuiz,
        correctOptionId = correctOptionId,
        explanation = explanation,
        isClosed = isClosed,
    )
    is MessageBodyDto.Contact -> MessageBody.Contact(
        phoneNumber = phoneNumber,
        firstName = firstName,
        lastName = lastName,
        userId = userId,
    )
    is MessageBodyDto.Location -> MessageBody.Location(
        latitude = latitude,
        longitude = longitude,
        title = title,
        address = address,
        livePeriodSec = livePeriodSec,
    )
    is MessageBodyDto.Dice -> MessageBody.Dice(
        emoji = emoji,
        value = value,
    )
    is MessageBodyDto.Call -> MessageBody.Call(
        isVideo = isVideo,
        durationSec = durationSec,
        isMissed = isMissed,
        isDeclined = isDeclined,
        isIncoming = isIncoming,
    )
    is MessageBodyDto.Service -> MessageBody.Service(
        text = text,
        kind = kind,
        targetMessageId = targetMessageId,
    )
    is MessageBodyDto.Unsupported -> MessageBody.Unsupported(label)
}

internal fun ChatSummary.toEntity(): ChatEntity = ChatEntity(
    id = id,
    title = title,
    kind = kind.name,
    avatarJson = avatar?.let { netzDatabaseJson.encodeToString(it.toDto()) },
    avatarFileId = avatar?.fileId,
    avatarLocalPath = avatar?.localPath,
    avatarIsDownloaded = avatar?.isDownloaded ?: false,
    lastMessageId = lastMessageId,
    lastMessagePreview = lastMessagePreview,
    lastMessageSenderName = lastMessageSenderName,
    lastMessageDateEpochSec = lastMessageDateEpochSec,
    lastMessageIsOutgoing = lastMessageIsOutgoing,
    lastMessageIsRead = lastMessageIsRead,
    unreadCount = unreadCount,
    unreadMentionCount = unreadMentionCount,
    isPinned = isPinned,
    isMuted = isMuted,
    isMarkedAsUnread = isMarkedAsUnread,
    isArchived = isArchived,
    folderIdsCsv = folderIds.toFolderIdsCsv(),
    pinnedMessageId = pinnedMessageId,
    chatOrder = order,
    draftText = draftText,
    lastReadInboxMessageId = lastReadInboxMessageId,
    lastReadOutboxMessageId = lastReadOutboxMessageId,
    peerUserId = peerUserId,
    isBot = isBot,
    canSendMessages = canSendMessages,
    typingText = typingText,
)

internal fun ChatEntity.toDomain(): ChatSummary = ChatSummary(
    id = id,
    title = title,
    kind = runCatching { ChatKind.valueOf(kind) }.getOrDefault(ChatKind.PRIVATE),
    avatar = decodeAvatar(avatarJson, avatarLocalPath, avatarIsDownloaded),
    lastMessageId = lastMessageId,
    lastMessagePreview = lastMessagePreview,
    lastMessageSenderName = lastMessageSenderName,
    lastMessageDateEpochSec = lastMessageDateEpochSec,
    lastMessageIsOutgoing = lastMessageIsOutgoing,
    lastMessageIsRead = lastMessageIsRead,
    unreadCount = unreadCount,
    unreadMentionCount = unreadMentionCount,
    isPinned = isPinned,
    isMuted = isMuted,
    isMarkedAsUnread = isMarkedAsUnread,
    isArchived = isArchived,
    folderIds = folderIdsCsv.toFolderIdsList(),
    pinnedMessageId = pinnedMessageId,
    order = chatOrder,
    draftText = draftText,
    lastReadInboxMessageId = lastReadInboxMessageId,
    lastReadOutboxMessageId = lastReadOutboxMessageId,
    peerUserId = peerUserId,
    isBot = isBot,
    canSendMessages = canSendMessages,
    typingText = typingText,
)

internal fun ChatMessage.toEntity(): MessageEntity = MessageEntity(
    id = id,
    chatId = chatId,
    senderId = senderId,
    senderName = senderName,
    isOutgoing = isOutgoing,
    dateEpochSec = dateEpochSec,
    editDateEpochSec = editDateEpochSec,
    bodyJson = netzDatabaseJson.encodeToString(body.toDto()),
    replyToMessageId = replyToMessageId,
    replyPreviewJson = replyPreview?.let {
        netzDatabaseJson.encodeToString(
            ReplyPreviewDto(
                messageId = it.messageId,
                senderName = it.senderName,
                previewText = it.previewText,
            ),
        )
    },
    deliveryStatus = deliveryStatus.name,
    sendErrorMessage = sendErrorMessage,
    canEdit = canEdit,
    canDelete = canDelete,
    isDeletedRemotely = isDeletedRemotely,
    reactionsJson = reactions.toReactionsJson(),
    editHistoryCount = editHistoryCount,
    mediaAlbumId = mediaAlbumId,
    replyCount = replyCount,
    canOpenComments = canOpenComments,
    isPinned = isPinned,
    viewCount = viewCount,
    forwardSenderName = forwardSenderName,
    captionEntitiesJson = captionEntities.toTextSpansJson(),
)

internal fun MessageEntity.toDomain(): ChatMessage = ChatMessage(
    id = id,
    chatId = chatId,
    senderId = senderId,
    senderName = senderName,
    isOutgoing = isOutgoing,
    dateEpochSec = dateEpochSec,
    editDateEpochSec = editDateEpochSec,
    body = runCatching {
        netzDatabaseJson.decodeFromString<MessageBodyDto>(bodyJson).toDomain()
    }.getOrElse { MessageBody.Unsupported("Unsupported") },
    replyToMessageId = replyToMessageId,
    replyPreview = replyPreviewJson?.let {
        runCatching { netzDatabaseJson.decodeFromString<ReplyPreviewDto>(it) }.getOrNull()?.let { dto ->
            ReplyPreview(
                messageId = dto.messageId,
                senderName = dto.senderName,
                previewText = dto.previewText,
            )
        }
    },
    deliveryStatus = runCatching { DeliveryStatus.valueOf(deliveryStatus) }.getOrDefault(DeliveryStatus.SENT),
    sendErrorMessage = sendErrorMessage,
    canEdit = canEdit,
    canDelete = canDelete,
    isDeletedRemotely = isDeletedRemotely,
    reactions = reactionsJson.toReactionsDomain(),
    editHistoryCount = editHistoryCount,
    mediaAlbumId = mediaAlbumId,
    replyCount = replyCount,
    canOpenComments = canOpenComments,
    isPinned = isPinned,
    viewCount = viewCount,
    forwardSenderName = forwardSenderName,
    captionEntities = captionEntitiesJson.toTextSpansDomain(),
)

internal fun MessageEditHistoryEntity.toDomain(): MessageEditRevision = MessageEditRevision(
    id = id,
    chatId = chatId,
    messageId = messageId,
    previousText = previousText,
    editedAtEpochSec = editedAtEpochSec,
)

internal fun VaultDeletedMessageRow.toDomain(): VaultDeletedMessage = VaultDeletedMessage(
    chatId = message.chatId,
    chatTitle = chatTitle,
    message = message.toDomain(),
)

internal fun UserProfile.toEntity(): UserEntity = UserEntity(
    id = id,
    firstName = firstName,
    lastName = lastName,
    username = username,
    phoneNumber = phoneNumber,
    bio = bio,
    avatarJson = avatar?.let { netzDatabaseJson.encodeToString(it.toDto()) },
    avatarFileId = avatar?.fileId,
    avatarLocalPath = avatar?.localPath,
    avatarIsDownloaded = avatar?.isDownloaded ?: false,
    presence = presence.name,
    lastSeenEpochSec = lastSeenEpochSec,
    isPremium = isPremium,
    isBot = isBot,
    isVerified = isVerified,
)

internal fun UserEntity.toDomain(): UserProfile = UserProfile(
    id = id,
    firstName = firstName,
    lastName = lastName,
    username = username,
    phoneNumber = phoneNumber,
    bio = bio,
    avatar = decodeAvatar(avatarJson, avatarLocalPath, avatarIsDownloaded),
    presence = runCatching { UserPresence.valueOf(presence) }.getOrDefault(UserPresence.UNKNOWN),
    lastSeenEpochSec = lastSeenEpochSec,
    isPremium = isPremium,
    isBot = isBot,
    isVerified = isVerified,
)
