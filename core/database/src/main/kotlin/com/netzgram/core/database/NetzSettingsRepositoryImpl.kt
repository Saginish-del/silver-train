package com.netzgram.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.ChatDensity
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.LocalCacheStore
import com.netzgram.core.model.NetzSettingsRepository
import com.netzgram.core.model.VideoNoteQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.netzSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "netzgram_settings",
)

class NetzSettingsRepositoryImpl(
    private val context: Context,
    private val localCacheStore: LocalCacheStore,
    private val mediaCacheDir: File,
    private val externalScope: CoroutineScope,
) : NetzSettingsRepository {

    private val secureRandom = SecureRandom()

    @Volatile
    private var cachedChatLockPinHash: String? = null

    override val appearance: StateFlow<AppearanceSettings> = context.netzSettingsDataStore.data
        .catch { throwable ->
            if (throwable is IOException) {
                emit(emptyPreferences())
            } else {
                throw throwable
            }
        }
        .map { prefs ->
            val pinHash = prefs[KEY_CHAT_LOCK_PIN_HASH]
            cachedChatLockPinHash = pinHash
            AppearanceSettings(
                accent = parseAccent(prefs[KEY_ACCENT]),
                density = parseDensity(prefs[KEY_DENSITY]),
                bubbleCornerRadiusDp = (prefs[KEY_BUBBLE_CORNER_RADIUS] ?: DEFAULT_CORNER_RADIUS_DP)
                    .coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP),
                fontScale = (prefs[KEY_FONT_SCALE] ?: DEFAULT_FONT_SCALE)
                    .coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),
                useTrueAmoledBlack = prefs[KEY_TRUE_AMOLED] ?: false,
                stickerSizeDp = (prefs[KEY_STICKER_SIZE_DP] ?: DEFAULT_STICKER_SIZE_DP)
                    .coerceIn(MIN_STICKER_SIZE_DP, MAX_STICKER_SIZE_DP),
                showTimeWithSeconds = prefs[KEY_SHOW_TIME_WITH_SECONDS] ?: false,
                hidePhoneNumber = prefs[KEY_HIDE_PHONE_NUMBER] ?: false,
                doubleTapAction = parseDoubleTapAction(prefs[KEY_DOUBLE_TAP_ACTION]),
                disableNextVoiceAutoplay = prefs[KEY_DISABLE_NEXT_VOICE_AUTOPLAY] ?: false,
                compactMessageMenu = prefs[KEY_COMPACT_MESSAGE_MENU] ?: true,
                autoCacheClear = parseAutoCacheClear(prefs[KEY_AUTO_CACHE_CLEAR]),
                videoNoteQuality = parseVideoNoteQuality(prefs[KEY_VIDEO_NOTE_QUALITY]),
                lockedChatIds = prefs[KEY_LOCKED_CHAT_IDS]
                    ?.mapNotNull { it.toLongOrNull() }
                    ?.toSet()
                    .orEmpty(),
                hasChatLockPin = !pinHash.isNullOrBlank(),
                autoTranslateChats = prefs[KEY_AUTO_TRANSLATE_CHATS] ?: false,
            )
        }
        .stateIn(
            scope = externalScope,
            started = SharingStarted.Eagerly,
            initialValue = AppearanceSettings(),
        )

    override suspend fun updateAccent(accent: EmeraldAccent) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_ACCENT] = accent.name
        }
    }

    override suspend fun updateDensity(density: ChatDensity) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_DENSITY] = density.name
        }
    }

    override suspend fun updateBubbleCornerRadius(radiusDp: Int) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_BUBBLE_CORNER_RADIUS] = radiusDp.coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP)
        }
    }

    override suspend fun updateFontScale(scale: Float) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_FONT_SCALE] = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        }
    }

    override suspend fun updateTrueAmoled(enabled: Boolean) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_TRUE_AMOLED] = enabled
        }
    }

    override suspend fun updateStickerSize(sizeDp: Int) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_STICKER_SIZE_DP] = sizeDp.coerceIn(MIN_STICKER_SIZE_DP, MAX_STICKER_SIZE_DP)
        }
    }

    override suspend fun updateShowTimeWithSeconds(enabled: Boolean) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_SHOW_TIME_WITH_SECONDS] = enabled
        }
    }

    override suspend fun updateHidePhoneNumber(enabled: Boolean) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_HIDE_PHONE_NUMBER] = enabled
        }
    }

    override suspend fun updateDoubleTapAction(action: DoubleTapAction) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_DOUBLE_TAP_ACTION] = action.name
        }
    }

    override suspend fun updateDisableNextVoiceAutoplay(disabled: Boolean) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_DISABLE_NEXT_VOICE_AUTOPLAY] = disabled
        }
    }

    override suspend fun updateCompactMessageMenu(compact: Boolean) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_COMPACT_MESSAGE_MENU] = compact
        }
    }

    override suspend fun updateAutoTranslateChats(enabled: Boolean) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_AUTO_TRANSLATE_CHATS] = enabled
        }
    }

    override suspend fun updateAutoCacheClear(interval: AutoCacheClearInterval) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_AUTO_CACHE_CLEAR] = interval.name
        }
        if (interval.maxAgeHours > 0) {
            externalScope.launch(Dispatchers.IO) {
                localCacheStore.pruneOldMediaCache(interval.maxAgeHours)
            }
        }
    }

    override suspend fun updateVideoNoteQuality(quality: VideoNoteQuality) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[KEY_VIDEO_NOTE_QUALITY] = quality.name
        }
    }

    override suspend fun setChatLocked(chatId: Long, locked: Boolean) {
        context.netzSettingsDataStore.edit { prefs ->
            val current = prefs[KEY_LOCKED_CHAT_IDS]?.toMutableSet() ?: mutableSetOf()
            val idString = chatId.toString()
            if (locked) {
                current.add(idString)
            } else {
                current.remove(idString)
            }
            prefs[KEY_LOCKED_CHAT_IDS] = current
        }
    }

    override suspend fun setChatLockPin(pin: String?) {
        if (pin.isNullOrBlank()) {
            cachedChatLockPinHash = null
            context.netzSettingsDataStore.edit { prefs ->
                prefs.remove(KEY_CHAT_LOCK_PIN_HASH)
            }
        } else {
            val saltedHash = hashPinSalted(pin)
            cachedChatLockPinHash = saltedHash
            context.netzSettingsDataStore.edit { prefs ->
                prefs[KEY_CHAT_LOCK_PIN_HASH] = saltedHash
            }
        }
    }

    override fun verifyChatLockPin(pin: String): Boolean {
        val expected = cachedChatLockPinHash
        if (expected.isNullOrBlank()) return false

        if (expected.startsWith(SALTED_PIN_PREFIX)) {
            val payload = expected.removePrefix(SALTED_PIN_PREFIX)
            val separatorIndex = payload.indexOf(':')
            if (separatorIndex <= 0 || separatorIndex >= payload.lastIndex) return false
            val salt = hexToBytes(payload.substring(0, separatorIndex)) ?: return false
            val expectedHash = hexToBytes(payload.substring(separatorIndex + 1)) ?: return false
            val actualHash = saltedSha256Bytes(salt, pin)
            return MessageDigest.isEqual(actualHash, expectedHash)
        }

        val matchedLegacy = if (isSha256Hex(expected)) {
            val expectedHash = hexToBytes(expected) ?: return false
            val actualHash = sha256Bytes(pin)
            MessageDigest.isEqual(actualHash, expectedHash)
        } else {
            // Legacy plain-text fallback: match in constant time and immediately upgrade to salted SHA-256.
            MessageDigest.isEqual(
                pin.toByteArray(Charsets.UTF_8),
                expected.toByteArray(Charsets.UTF_8),
            )
        }

        if (matchedLegacy) {
            val upgradedHash = hashPinSalted(pin)
            cachedChatLockPinHash = upgradedHash
            externalScope.launch(Dispatchers.IO) {
                context.netzSettingsDataStore.edit { prefs ->
                    prefs[KEY_CHAT_LOCK_PIN_HASH] = upgradedHash
                }
            }
        }
        return matchedLegacy
    }

    override suspend fun isCoreFeatureEnabled(featureId: String, defaultValue: Boolean): Boolean {
        val prefs = context.netzSettingsDataStore.data
            .catch { throwable ->
                if (throwable is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw throwable
                }
            }
            .first()
        return prefs[coreFeatureKey(featureId)] ?: defaultValue
    }

    override suspend fun setCoreFeatureEnabled(featureId: String, enabled: Boolean) {
        context.netzSettingsDataStore.edit { prefs ->
            prefs[coreFeatureKey(featureId)] = enabled
        }
    }

    override suspend fun getCacheStats(): CacheStats = localCacheStore.getCacheStats()

    override suspend fun clearCache(): AppResult<Unit> = withContext(Dispatchers.IO) {
        try {
            localCacheStore.clearAllCache()
            if (mediaCacheDir.exists() && mediaCacheDir.isDirectory) {
                mediaCacheDir.listFiles()?.forEach { child ->
                    child.deleteRecursively()
                }
            }
            AppResult.Success(Unit)
        } catch (throwable: Throwable) {
            AppResult.Error(
                message = throwable.message ?: "Failed to clear cache",
                cause = throwable,
            )
        }
    }

    private fun parseAccent(name: String?): EmeraldAccent = name?.let { raw ->
        EmeraldAccent.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    } ?: EmeraldAccent.EMERALD

    private fun parseDensity(name: String?): ChatDensity = name?.let { raw ->
        ChatDensity.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    } ?: ChatDensity.COMFORTABLE

    private fun parseDoubleTapAction(name: String?): DoubleTapAction = name?.let { raw ->
        DoubleTapAction.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    } ?: DoubleTapAction.REPLY

    private fun parseAutoCacheClear(name: String?): AutoCacheClearInterval = name?.let { raw ->
        AutoCacheClearInterval.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    } ?: AutoCacheClearInterval.NEVER

    private fun parseVideoNoteQuality(name: String?): VideoNoteQuality = name?.let { raw ->
        VideoNoteQuality.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    } ?: VideoNoteQuality.STANDARD

    private fun hashPinSalted(pin: String): String {
        val salt = ByteArray(PIN_SALT_BYTES)
        secureRandom.nextBytes(salt)
        val saltHex = bytesToHex(salt)
        val digestHex = bytesToHex(saltedSha256Bytes(salt, pin))
        return "$SALTED_PIN_PREFIX$saltHex:$digestHex"
    }

    private fun saltedSha256Bytes(salt: ByteArray, pin: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    private fun sha256Bytes(value: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))

    private fun isSha256Hex(value: String): Boolean {
        if (value.length != SHA256_HEX_LENGTH) return false
        return value.all { ch ->
            ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'
        }
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val hex = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        val out = ByteArray(hex.length / 2)
        var i = 0
        while (i < hex.length) {
            val hi = Character.digit(hex[i], 16)
            val lo = Character.digit(hex[i + 1], 16)
            if (hi == -1 || lo == -1) return null
            out[i / 2] = ((hi shl 4) or lo).toByte()
            i += 2
        }
        return out
    }

    private companion object {
        private val KEY_ACCENT = stringPreferencesKey("appearance_accent")
        private val KEY_DENSITY = stringPreferencesKey("appearance_density")
        private val KEY_BUBBLE_CORNER_RADIUS = intPreferencesKey("appearance_bubble_corner_radius")
        private val KEY_FONT_SCALE = floatPreferencesKey("appearance_font_scale")
        private val KEY_TRUE_AMOLED = booleanPreferencesKey("appearance_true_amoled")
        private val KEY_STICKER_SIZE_DP = intPreferencesKey("appearance_sticker_size_dp")
        private val KEY_SHOW_TIME_WITH_SECONDS = booleanPreferencesKey("appearance_show_time_with_seconds")
        private val KEY_HIDE_PHONE_NUMBER = booleanPreferencesKey("appearance_hide_phone_number")
        private val KEY_DOUBLE_TAP_ACTION = stringPreferencesKey("appearance_double_tap_action")
        private val KEY_DISABLE_NEXT_VOICE_AUTOPLAY = booleanPreferencesKey("appearance_disable_next_voice_autoplay")
        private val KEY_COMPACT_MESSAGE_MENU = booleanPreferencesKey("appearance_compact_message_menu")
        private val KEY_AUTO_TRANSLATE_CHATS = booleanPreferencesKey("appearance_auto_translate_chats")
        private val KEY_AUTO_CACHE_CLEAR = stringPreferencesKey("appearance_auto_cache_clear")
        private val KEY_VIDEO_NOTE_QUALITY = stringPreferencesKey("appearance_video_note_quality")
        private val KEY_LOCKED_CHAT_IDS = stringSetPreferencesKey("appearance_locked_chat_ids")
        private val KEY_CHAT_LOCK_PIN_HASH = stringPreferencesKey("appearance_chat_lock_pin_hash")

        private const val DEFAULT_CORNER_RADIUS_DP = 18
        private const val MIN_CORNER_RADIUS_DP = 8
        private const val MAX_CORNER_RADIUS_DP = 28

        private const val DEFAULT_FONT_SCALE = 1.0f
        private const val MIN_FONT_SCALE = 0.85f
        private const val MAX_FONT_SCALE = 1.35f

        private const val DEFAULT_STICKER_SIZE_DP = 160
        private const val MIN_STICKER_SIZE_DP = 100
        private const val MAX_STICKER_SIZE_DP = 220

        private const val SALTED_PIN_PREFIX = "v1:"
        private const val PIN_SALT_BYTES = 16
        private const val SHA256_HEX_LENGTH = 64

        private val HEX_CHARS = "0123456789abcdef".toCharArray()

        private fun coreFeatureKey(featureId: String): Preferences.Key<Boolean> =
            booleanPreferencesKey("core_feature_$featureId")
    }
}
