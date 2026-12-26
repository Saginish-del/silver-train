package com.netzgram.core.model

import kotlinx.coroutines.flow.StateFlow

enum class EmeraldAccent(val displayName: String, val primaryHex: Long, val glowHex: Long) {
    EMERALD("Emerald Pulse", 0xFF10B981L, 0xFF00E676L),
    NEON_MINT("Neon Matrix", 0xFF00E676L, 0xFF69F0AEL),
    DEEP_JADE("Deep Jade", 0xFF059669L, 0xFF34D399L),
    CYBER_TEAL("Cyber Teal", 0xFF14B8A6L, 0xFF2DD4BFL),
    CYAN("Electric Cyan", 0xFF06B6D4L, 0xFF22D3EEL),
    VIOLET("Neon Violet", 0xFF8B5CF6L, 0xFFA78BFAL),
    AMBER("Warm Amber", 0xFFF59E0BL, 0xFFFBBF24L),
    CRIMSON("Crimson Red", 0xFFEF4444L, 0xFFF87171L),
}

enum class ChatDensity(val displayName: String) {
    COMPACT("Compact"),
    COMFORTABLE("Comfortable"),
    SPACIOUS("Spacious"),
}

enum class DoubleTapAction(val displayName: String) {
    REPLY("Reply"),
    REACT("Quick React (👍)"),
    COPY("Copy Text"),
    EDIT("Edit Message"),
    TRANSLATE("Translate"),
    NONE("Disabled"),
}

enum class AutoCacheClearInterval(val displayName: String, val maxAgeHours: Int) {
    NEVER("Never", 0),
    ONE_DAY("1 Day", 24),
    ONE_WEEK("1 Week", 168),
    ONE_MONTH("1 Month", 720),
}

enum class VideoNoteQuality(val displayName: String, val sizePx: Int) {
    STANDARD("Standard (384p)", 384),
    HIGH("High (480p)", 480),
}

data class AppearanceSettings(
    val accent: EmeraldAccent = EmeraldAccent.EMERALD,
    val density: ChatDensity = ChatDensity.COMFORTABLE,
    val bubbleCornerRadiusDp: Int = 18,
    val fontScale: Float = 1.0f,
    val useTrueAmoledBlack: Boolean = false,
    val stickerSizeDp: Int = 160,
    val showTimeWithSeconds: Boolean = false,
    val hidePhoneNumber: Boolean = false,
    val doubleTapAction: DoubleTapAction = DoubleTapAction.REPLY,
    val disableNextVoiceAutoplay: Boolean = false,
    val compactMessageMenu: Boolean = true,
    val autoCacheClear: AutoCacheClearInterval = AutoCacheClearInterval.NEVER,
    val videoNoteQuality: VideoNoteQuality = VideoNoteQuality.STANDARD,
    val lockedChatIds: Set<Long> = emptySet(),
    val hasChatLockPin: Boolean = false,
    val autoTranslateChats: Boolean = false,
)

data class StorageCategoryStat(
    val category: String,
    val sizeBytes: Long,
    val fileCount: Int,
)

data class StorageStats(
    val totalSizeBytes: Long = 0L,
    val totalFileCount: Int = 0,
    val categories: List<StorageCategoryStat> = emptyList(),
    val coilCacheBytes: Long = 0L,
)

data class CacheStats(
    val cachedChatsCount: Int = 0,
    val cachedMessagesCount: Int = 0,
    val cachedUsersCount: Int = 0,
    val mediaCacheBytes: Long = 0L,
)

enum class NetzCoreCategory(val displayName: String) {
    STEALTH("Stealth"),
    PRIVACY("Privacy"),
    ARCHIVE("Anti-Delete & Vault"),
    NETWORK("Network"),
    EXPERIMENTAL("Experimental"),
}

data class NetzCoreFeatureDescriptor(
    val id: String,
    val title: String,
    val description: String,
    val category: NetzCoreCategory,
    val isAvailable: Boolean = true,
    val badge: String? = null,
)

data class NetzCoreFeatureState(
    val descriptor: NetzCoreFeatureDescriptor,
    val enabled: Boolean,
)

/**
 * Clean extension point for Netz Core stealth, privacy, and anti-delete interceptors.
 * Future modules implement this interface and register into [NetzCoreRegistry].
 */
interface NetzCoreInterceptor {
    val descriptor: NetzCoreFeatureDescriptor

    /** Return false to suppress sending read receipts to Telegram servers. */
    suspend fun onBeforeSendReadReceipt(chatId: Long, messageIds: LongArray, enabled: Boolean): Boolean = true

    /** Return false to suppress broadcasting typing/upload chat actions. */
    suspend fun onBeforeSendTypingAction(chatId: Long, enabled: Boolean): Boolean = true

    /** Return false to preserve remotely deleted messages in the local Room archive. */
    suspend fun onBeforeProcessRemoteDelete(chatId: Long, messageIds: LongArray, enabled: Boolean): Boolean = true

    /** Return false to freeze online presence (suppress SetOption("online", true)). */
    suspend fun onBeforeSendOnlineStatus(enabled: Boolean): Boolean = true

    /** Return false to suppress channel post view count / story read acknowledgements. */
    suspend fun onBeforeMarkPostViewed(chatId: Long, messageIds: LongArray, enabled: Boolean): Boolean = true
}

/**
 * Central registry managing Netz Core modules and evaluating active interceptors.
 */
interface NetzCoreRegistry {
    val features: StateFlow<List<NetzCoreFeatureState>>

    fun register(interceptor: NetzCoreInterceptor)

    suspend fun setFeatureEnabled(featureId: String, enabled: Boolean)

    suspend fun shouldSendReadReceipt(chatId: Long, messageIds: LongArray): Boolean

    suspend fun shouldSendTypingAction(chatId: Long): Boolean

    suspend fun shouldApplyRemoteDelete(chatId: Long, messageIds: LongArray): Boolean

    suspend fun shouldSendOnlineStatus(): Boolean = true

    suspend fun shouldMarkPostViewed(chatId: Long, messageIds: LongArray): Boolean = true
}

object NetzCoreFeatureIds {
    const val GHOST_READ_MODE = "netz_core_ghost_read"
    const val SILENT_TYPING = "netz_core_silent_typing"
    const val ANTI_DELETE_VAULT = "netz_core_anti_delete_vault"
    const val GHOST_ONLINE = "netz_core_ghost_online"
    const val HIDE_VIEW_COUNTS = "netz_core_hide_view_counts"
}
