package com.netzgram.core.model

import kotlinx.coroutines.flow.StateFlow

enum class EmeraldAccent(val displayName: String, val primaryHex: Long, val glowHex: Long) {
    EMERALD("Изумруд", 0xFF10B981L, 0xFF00E676L),
    NEON_MINT("Неоновая мята", 0xFF00E676L, 0xFF69F0AEL),
    DEEP_JADE("Нефрит", 0xFF059669L, 0xFF34D399L),
    CYBER_TEAL("Бирюза", 0xFF14B8A6L, 0xFF2DD4BFL),
    CYAN("Электрик", 0xFF06B6D4L, 0xFF22D3EEL),
    VIOLET("Фиолет", 0xFF8B5CF6L, 0xFFA78BFAL),
    AMBER("Янтарь", 0xFFF59E0BL, 0xFFFBBF24L),
    CRIMSON("Рубин", 0xFFEF4444L, 0xFFF87171L),
}

enum class ChatDensity(val displayName: String) {
    COMPACT("Компактный"),
    COMFORTABLE("Обычный"),
    SPACIOUS("Просторный"),
}

enum class DoubleTapAction(val displayName: String) {
    REPLY("Ответить"),
    REACT("Реакция 👍"),
    COPY("Копировать"),
    EDIT("Изменить"),
    TRANSLATE("Перевести"),
    NONE("Отключено"),
}

enum class AutoCacheClearInterval(val displayName: String, val maxAgeHours: Int) {
    NEVER("Никогда", 0),
    ONE_DAY("1 день", 24),
    ONE_WEEK("1 неделя", 168),
    ONE_MONTH("1 месяц", 720),
}

enum class VideoNoteQuality(val displayName: String, val sizePx: Int) {
    STANDARD("Стандартное (384p)", 384),
    HIGH("Высокое (480p)", 480),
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
    STEALTH("Невидимость"),
    PRIVACY("Конфиденциальность"),
    ARCHIVE("Сейф"),
    NETWORK("Сеть"),
    EXPERIMENTAL("Экспериментальное"),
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
