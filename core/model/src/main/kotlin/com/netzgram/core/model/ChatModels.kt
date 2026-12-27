package com.netzgram.core.model

enum class ChatKind {
    PRIVATE,
    BASIC_GROUP,
    SUPERGROUP,
    CHANNEL,
    SECRET,
}

enum class ChatFilter {
    ALL,
    PRIVATE,
    GROUPS,
    CHANNELS,
    BOTS,
    UNREAD,
}

data class TelegramChatFolder(
    val id: Int,
    val title: String,
    val iconName: String = "",
)

data class ChatMemberInfo(
    val userId: Long,
    val displayName: String,
    val username: String? = null,
    val isAdmin: Boolean = false,
    val isOwner: Boolean = false,
    val roleLabel: String = "",
    val avatar: MediaFile? = null,
)

enum class SharedMediaFilter {
    MEDIA,
    FILES,
    LINKS,
    VOICE,
    MUSIC,
}

data class BotCommandInfo(
    val command: String,
    val description: String,
)

data class InlineBotResult(
    val queryId: Long,
    val resultId: String,
    val type: String,
    val title: String = "",
    val description: String = "",
    val thumbnailUrl: String? = null,
    val thumbnailFile: MediaFile? = null,
    val width: Int = 0,
    val height: Int = 0,
)

data class GlobalSearchResult(
    val localChats: List<ChatSummary> = emptyList(),
    val publicChats: List<ChatSummary> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
)

data class ChatSummary(
    val id: Long,
    val title: String,
    val kind: ChatKind,
    val avatar: MediaFile? = null,
    val lastMessageId: Long = 0L,
    val lastMessagePreview: String = "",
    val lastMessageSenderName: String? = null,
    val lastMessageDateEpochSec: Int = 0,
    val lastMessageIsOutgoing: Boolean = false,
    val lastMessageIsRead: Boolean = false,
    val unreadCount: Int = 0,
    val unreadMentionCount: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isMarkedAsUnread: Boolean = false,
    val isArchived: Boolean = false,
    val folderIds: List<Int> = emptyList(),
    val pinnedMessageId: Long? = null,
    val order: Long = 0L,
    val draftText: String? = null,
    val lastReadInboxMessageId: Long = 0L,
    val lastReadOutboxMessageId: Long = 0L,
    val peerUserId: Long? = null,
    val isBot: Boolean = false,
    val canSendMessages: Boolean = true,
    val typingText: String? = null,
) {
    val initials: String
        get() {
            val parts = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "#"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            }
        }

    val hasUnread: Boolean
        get() = unreadCount > 0 || isMarkedAsUnread
}

data class ChatProfileInfo(
    val chatId: Long,
    val title: String,
    val kind: ChatKind,
    val avatar: MediaFile? = null,
    val username: String? = null,
    val description: String? = null,
    val memberCount: Int? = null,
    val phoneNumber: String? = null,
    val presence: UserPresence = UserPresence.UNKNOWN,
    val lastSeenEpochSec: Int? = null,
    val isVerified: Boolean = false,
    val isMuted: Boolean = false,
    val isPinned: Boolean = false,
    val isBot: Boolean = false,
    val canSendMessages: Boolean = true,
    val isSavedMessages: Boolean = false,
    val dcId: Int? = null,
) {
    val initials: String
        get() {
            val parts = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "#"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            }
        }
}

data class ChatDeleteCapabilities(
    val chatId: Long,
    val title: String,
    val kind: ChatKind,
    val isSavedMessages: Boolean = false,
    val canDeleteOnlyForSelf: Boolean = true,
    val canDeleteForAllUsers: Boolean = false,
    val isOwner: Boolean = false,
    val canClearHistory: Boolean = true,
)
