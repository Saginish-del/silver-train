package com.netzgram.core.model

enum class DeliveryStatus {
    SENDING,
    SENT,
    READ,
    FAILED,
}

enum class TextSpanKind {
    BOLD,
    ITALIC,
    UNDERLINE,
    STRIKETHROUGH,
    CODE,
    PRE,
    SPOILER,
    URL,
    TEXT_URL,
    MENTION,
    HASHTAG,
}

data class TextSpan(
    val start: Int,
    val end: Int,
    val kind: TextSpanKind,
    val url: String? = null,
    val language: String? = null,
)

enum class StickerFormat {
    WEBP,
    WEBM,
    TGS,
    UNKNOWN,
}

data class StickerItem(
    val file: MediaFile,
    val thumbnail: MediaFile? = null,
    val format: StickerFormat = StickerFormat.WEBP,
    val emoji: String = "",
    val width: Int = 512,
    val height: Int = 512,
    val setId: Long = 0L,
)

data class StickerPackInfo(
    val id: Long,
    val title: String,
    val name: String,
    val thumbnail: MediaFile? = null,
    val covers: List<StickerItem> = emptyList(),
    val size: Int = 0,
)

data class AnimationItem(
    val file: MediaFile,
    val thumbnail: MediaFile? = null,
    val width: Int = 0,
    val height: Int = 0,
    val durationSec: Int = 0,
)

data class MessageReactionInfo(
    val emoji: String,
    val count: Int,
    val isChosen: Boolean,
)

data class StickerPackDetail(
    val id: Long,
    val title: String,
    val name: String,
    val isInstalled: Boolean,
    val stickers: List<StickerItem>,
)

data class PollOptionInfo(
    val text: String,
    val voterCount: Int,
    val votePercentage: Int,
    val isChosen: Boolean,
    val isBeingChosen: Boolean = false,
)

data class LinkPreviewInfo(
    val url: String,
    val siteName: String = "",
    val title: String = "",
    val description: String = "",
    val thumbnail: MediaFile? = null,
    val displayUrl: String = "",
)

data class MessageEditRevision(
    val id: Long = 0L,
    val chatId: Long,
    val messageId: Long,
    val previousText: String,
    val editedAtEpochSec: Int,
)

data class VaultDeletedMessage(
    val chatId: Long,
    val chatTitle: String,
    val message: ChatMessage,
)

data class VaultEditedMessage(
    val chatId: Long,
    val chatTitle: String,
    val message: ChatMessage,
    val revisions: List<MessageEditRevision>,
)

data class MessageThreadSession(
    val threadChatId: Long,
    val messageThreadId: Long,
    val replyCount: Int,
    val rootMessage: ChatMessage? = null,
)

enum class GalleryMediaKind {
    PHOTO,
    VIDEO,
    ANIMATION,
}

data class ChatMediaItem(
    val messageId: Long,
    val kind: GalleryMediaKind,
    val file: MediaFile,
    val caption: String = "",
    val senderName: String = "",
    val dateEpochSec: Int = 0,
)

sealed interface MessageBody {
    data class Text(
        val text: String,
        val entities: List<TextSpan> = emptyList(),
        val linkPreview: LinkPreviewInfo? = null,
    ) : MessageBody
    data class Photo(val photo: PhotoAttachment) : MessageBody
    data class Document(val document: DocumentAttachment) : MessageBody
    data class Video(
        val file: MediaFile,
        val thumbnail: MediaFile? = null,
        val minithumbnailBytes: ByteArray? = null,
        val durationSec: Int = 0,
        val width: Int = 0,
        val height: Int = 0,
        val caption: String = "",
    ) : MessageBody {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Video) return false
            return file == other.file &&
                thumbnail == other.thumbnail &&
                minithumbnailBytes.contentEquals(other.minithumbnailBytes) &&
                durationSec == other.durationSec &&
                width == other.width &&
                height == other.height &&
                caption == other.caption
        }

        override fun hashCode(): Int {
            var result = file.hashCode()
            result = 31 * result + (thumbnail?.hashCode() ?: 0)
            result = 31 * result + (minithumbnailBytes?.contentHashCode() ?: 0)
            result = 31 * result + durationSec
            result = 31 * result + width
            result = 31 * result + height
            result = 31 * result + caption.hashCode()
            return result
        }
    }
    data class VideoNote(
        val file: MediaFile,
        val thumbnail: MediaFile? = null,
        val minithumbnailBytes: ByteArray? = null,
        val durationSec: Int = 0,
        val length: Int = 0,
        val isViewed: Boolean = false,
    ) : MessageBody {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is VideoNote) return false
            return file == other.file &&
                thumbnail == other.thumbnail &&
                minithumbnailBytes.contentEquals(other.minithumbnailBytes) &&
                durationSec == other.durationSec &&
                length == other.length &&
                isViewed == other.isViewed
        }

        override fun hashCode(): Int {
            var result = file.hashCode()
            result = 31 * result + (thumbnail?.hashCode() ?: 0)
            result = 31 * result + (minithumbnailBytes?.contentHashCode() ?: 0)
            result = 31 * result + durationSec
            result = 31 * result + length
            result = 31 * result + isViewed.hashCode()
            return result
        }
    }
    data class Voice(
        val file: MediaFile,
        val durationSec: Int = 0,
        val waveform: ByteArray? = null,
        val caption: String = "",
    ) : MessageBody {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Voice) return false
            return file == other.file &&
                durationSec == other.durationSec &&
                waveform.contentEquals(other.waveform) &&
                caption == other.caption
        }

        override fun hashCode(): Int {
            var result = file.hashCode()
            result = 31 * result + durationSec
            result = 31 * result + (waveform?.contentHashCode() ?: 0)
            result = 31 * result + caption.hashCode()
            return result
        }
    }
    data class Audio(
        val file: MediaFile,
        val title: String = "",
        val performer: String = "",
        val durationSec: Int = 0,
    ) : MessageBody
    data class Sticker(
        val file: MediaFile,
        val emoji: String = "",
        val thumbnail: MediaFile? = null,
        val format: StickerFormat = StickerFormat.WEBP,
        val width: Int = 512,
        val height: Int = 512,
        val setId: Long = 0L,
    ) : MessageBody
    data class Animation(
        val file: MediaFile,
        val caption: String = "",
        val thumbnail: MediaFile? = null,
        val minithumbnailBytes: ByteArray? = null,
        val width: Int = 0,
        val height: Int = 0,
        val durationSec: Int = 0,
    ) : MessageBody {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Animation) return false
            return file == other.file &&
                caption == other.caption &&
                thumbnail == other.thumbnail &&
                minithumbnailBytes.contentEquals(other.minithumbnailBytes) &&
                width == other.width &&
                height == other.height &&
                durationSec == other.durationSec
        }

        override fun hashCode(): Int {
            var result = file.hashCode()
            result = 31 * result + caption.hashCode()
            result = 31 * result + (thumbnail?.hashCode() ?: 0)
            result = 31 * result + (minithumbnailBytes?.contentHashCode() ?: 0)
            result = 31 * result + width
            result = 31 * result + height
            result = 31 * result + durationSec
            return result
        }
    }
    data class Poll(
        val pollId: Long,
        val question: String,
        val options: List<PollOptionInfo>,
        val totalVoterCount: Int = 0,
        val isAnonymous: Boolean = true,
        val isMultipleChoice: Boolean = false,
        val isQuiz: Boolean = false,
        val correctOptionId: Int = -1,
        val explanation: String = "",
        val isClosed: Boolean = false,
    ) : MessageBody
    data class Contact(
        val phoneNumber: String,
        val firstName: String,
        val lastName: String = "",
        val userId: Long = 0L,
    ) : MessageBody {
        val fullName: String
            get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { phoneNumber }
    }
    data class Location(
        val latitude: Double,
        val longitude: Double,
        val title: String = "",
        val address: String = "",
        val livePeriodSec: Int = 0,
    ) : MessageBody
    data class Dice(
        val emoji: String,
        val value: Int,
    ) : MessageBody
    data class Call(
        val isVideo: Boolean = false,
        val durationSec: Int = 0,
        val isMissed: Boolean = false,
        val isDeclined: Boolean = false,
        val isIncoming: Boolean = false,
    ) : MessageBody
    data class Service(
        val text: String,
        val kind: String = "generic",
        val targetMessageId: Long? = null,
    ) : MessageBody
    data class Unsupported(val label: String) : MessageBody
}

fun MessageBody.toPreviewText(): String = when (this) {
    is MessageBody.Text -> text
    is MessageBody.Photo -> if (photo.caption.isNotBlank()) "Фото: ${photo.caption}" else "Фото"
    is MessageBody.Document -> if (document.caption.isNotBlank()) "${document.fileName}: ${document.caption}" else "Файл: ${document.fileName}"
    is MessageBody.Video -> if (caption.isNotBlank()) "Видео: $caption" else "Видео"
    is MessageBody.VideoNote -> "Видеосообщение"
    is MessageBody.Voice -> if (caption.isNotBlank()) "Голосовое: $caption" else "Голосовое сообщение"
    is MessageBody.Audio -> listOf(performer, title).filter { it.isNotBlank() }.joinToString(" — ").ifBlank { "Аудио" }
    is MessageBody.Sticker -> if (emoji.isNotBlank()) "$emoji Стикер" else "Стикер"
    is MessageBody.Animation -> if (caption.isNotBlank()) "GIF: $caption" else "GIF"
    is MessageBody.Poll -> "📊 $question"
    is MessageBody.Contact -> "👤 $fullName"
    is MessageBody.Location -> if (title.isNotBlank()) "📍 $title" else "📍 Геопозиция"
    is MessageBody.Dice -> if (value > 0) "$emoji $value" else emoji
    is MessageBody.Call -> {
        val label = if (isVideo) "Видеозвонок" else "Звонок"
        when {
            isMissed -> if (isVideo) "Пропущенный видеозвонок" else "Пропущенный звонок"
            isDeclined -> if (isVideo) "Отклонённый видеозвонок" else "Отклонённый звонок"
            durationSec > 0 -> "$label (${durationSec} с)"
            else -> label
        }
    }
    is MessageBody.Service -> text
    is MessageBody.Unsupported -> label
}

fun MessageBody.toPlainText(): String = when (this) {
    is MessageBody.Text -> text
    is MessageBody.Photo -> photo.caption
    is MessageBody.Document -> document.caption.ifBlank { document.fileName }
    is MessageBody.Video -> caption
    is MessageBody.Voice -> caption
    is MessageBody.Animation -> caption
    is MessageBody.Poll -> question
    is MessageBody.Contact -> "$fullName ($phoneNumber)"
    is MessageBody.Location -> listOf(title, address).filter { it.isNotBlank() }.joinToString(", ")
        .ifBlank { "$latitude, $longitude" }
    is MessageBody.Service -> text
    else -> toPreviewText()
}

data class ReplyPreview(
    val messageId: Long,
    val senderName: String,
    val previewText: String,
)

data class ChatMessage(
    val id: Long,
    val chatId: Long,
    val senderId: Long,
    val senderName: String,
    val isOutgoing: Boolean,
    val dateEpochSec: Int,
    val editDateEpochSec: Int = 0,
    val body: MessageBody,
    val replyToMessageId: Long? = null,
    val replyPreview: ReplyPreview? = null,
    val deliveryStatus: DeliveryStatus = DeliveryStatus.SENT,
    val sendErrorMessage: String? = null,
    val canEdit: Boolean = false,
    val canDelete: Boolean = false,
    val isDeletedRemotely: Boolean = false,
    val reactions: List<MessageReactionInfo> = emptyList(),
    val editHistoryCount: Int = 0,
    val mediaAlbumId: Long = 0L,
    val replyCount: Int = 0,
    val canOpenComments: Boolean = false,
    val isPinned: Boolean = false,
    val viewCount: Int = 0,
    val forwardSenderName: String? = null,
    val captionEntities: List<TextSpan> = emptyList(),
) {
    val isEdited: Boolean
        get() = editDateEpochSec > 0 || editHistoryCount > 0
}
