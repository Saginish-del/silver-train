package com.netzgram.feature.settings

import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AuthRepository
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.ChatDensity
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ConnectionStatus
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.MessageThreadSession
import com.netzgram.core.model.NetzCoreFeatureState
import com.netzgram.core.model.NetzCoreInterceptor
import com.netzgram.core.model.NetzCoreRegistry
import com.netzgram.core.model.NetzSettingsRepository
import com.netzgram.core.model.StickerItem
import com.netzgram.core.model.StickerPackInfo
import com.netzgram.core.model.StorageCategoryStat
import com.netzgram.core.model.StorageStats
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.UserRepository
import com.netzgram.core.model.VaultDeletedMessage
import com.netzgram.core.model.VaultEditedMessage
import com.netzgram.core.model.VideoNoteQuality
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelStorageAndAppearanceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    private class FakeUserRepository : UserRepository {
        private val _currentUser = MutableStateFlow<UserProfile?>(null)
        override val currentUser: StateFlow<UserProfile?> = _currentUser.asStateFlow()
        override suspend fun refreshCurrentUser(): AppResult<UserProfile> =
            AppResult.Error(code = -1, message = "No user")
        override fun observeUser(userId: Long): Flow<UserProfile?> = flowOf(null)
        override suspend fun getUser(userId: Long): AppResult<UserProfile> =
            AppResult.Error(code = -1, message = "No user")
        override suspend fun updateProfileName(firstName: String, lastName: String): AppResult<Unit> =
            AppResult.Success(Unit)
        override suspend fun updateBio(bio: String): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeSettingsRepository : NetzSettingsRepository {
        private val _appearance = MutableStateFlow(AppearanceSettings())
        override val appearance: StateFlow<AppearanceSettings> = _appearance.asStateFlow()
        var cacheStats = CacheStats(cachedChatsCount = 4, cachedMessagesCount = 20, cachedUsersCount = 8, mediaCacheBytes = 1024L)
        var clearCacheCalls = 0
        var clearCacheGate: CompletableDeferred<Unit>? = null

        override suspend fun updateAccent(accent: EmeraldAccent) {
            _appearance.update { it.copy(accent = accent) }
        }
        override suspend fun updateDensity(density: ChatDensity) {
            _appearance.update { it.copy(density = density) }
        }
        override suspend fun updateBubbleCornerRadius(radiusDp: Int) {
            _appearance.update { it.copy(bubbleCornerRadiusDp = radiusDp) }
        }
        override suspend fun updateFontScale(scale: Float) {
            _appearance.update { it.copy(fontScale = scale) }
        }
        override suspend fun updateTrueAmoled(enabled: Boolean) {
            _appearance.update { it.copy(useTrueAmoledBlack = enabled) }
        }
        override suspend fun updateStickerSize(sizeDp: Int) {
            _appearance.update { it.copy(stickerSizeDp = sizeDp) }
        }
        override suspend fun updateShowTimeWithSeconds(enabled: Boolean) {
            _appearance.update { it.copy(showTimeWithSeconds = enabled) }
        }
        override suspend fun updateHidePhoneNumber(enabled: Boolean) {
            _appearance.update { it.copy(hidePhoneNumber = enabled) }
        }
        override suspend fun updateDoubleTapAction(action: DoubleTapAction) {
            _appearance.update { it.copy(doubleTapAction = action) }
        }
        override suspend fun updateDisableNextVoiceAutoplay(disabled: Boolean) {
            _appearance.update { it.copy(disableNextVoiceAutoplay = disabled) }
        }
        override suspend fun updateCompactMessageMenu(compact: Boolean) {
            _appearance.update { it.copy(compactMessageMenu = compact) }
        }
        override suspend fun updateAutoTranslateChats(enabled: Boolean) {
            _appearance.update { it.copy(autoTranslateChats = enabled) }
        }
        override suspend fun updateAutoCacheClear(interval: AutoCacheClearInterval) {
            _appearance.update { it.copy(autoCacheClear = interval) }
        }
        override suspend fun updateVideoNoteQuality(quality: VideoNoteQuality) {
            _appearance.update { it.copy(videoNoteQuality = quality) }
        }
        override suspend fun setChatLocked(chatId: Long, locked: Boolean) {}
        override suspend fun setChatLockPin(pin: String?) {}
        override fun verifyChatLockPin(pin: String): Boolean = false
        override suspend fun isCoreFeatureEnabled(featureId: String, defaultValue: Boolean): Boolean = defaultValue
        override suspend fun setCoreFeatureEnabled(featureId: String, enabled: Boolean) {}
        override suspend fun getCacheStats(): CacheStats = cacheStats
        override suspend fun clearCache(): AppResult<Unit> {
            clearCacheCalls++
            clearCacheGate?.await()
            cacheStats = CacheStats()
            return AppResult.Success(Unit)
        }
    }

    private class FakeCoreRegistry : NetzCoreRegistry {
        override val features: StateFlow<List<NetzCoreFeatureState>> = MutableStateFlow(emptyList())
        override fun register(interceptor: NetzCoreInterceptor) {}
        override suspend fun setFeatureEnabled(featureId: String, enabled: Boolean) {}
        override suspend fun shouldSendReadReceipt(chatId: Long, messageIds: LongArray): Boolean = true
        override suspend fun shouldSendTypingAction(chatId: Long): Boolean = true
        override suspend fun shouldApplyRemoteDelete(chatId: Long, messageIds: LongArray): Boolean = true
    }

    private class FakeAuthRepository : AuthRepository {
        override val authState: StateFlow<AuthState> = MutableStateFlow(AuthState.Ready)
        override val connectionStatus: StateFlow<ConnectionStatus> = MutableStateFlow(ConnectionStatus.READY)
        override fun start() {}
        override suspend fun submitPhoneNumber(phoneNumber: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun submitAuthCode(code: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun resendAuthCode(): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun submitPassword(password: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun registerUser(firstName: String, lastName: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun logOut(): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeMediaRepository : MediaRepository {
        override fun observeFile(fileId: Int): Flow<MediaFile> = flowOf()
        override suspend fun downloadFile(fileId: Int, priority: Int): AppResult<MediaFile> =
            AppResult.Error(code = -1, message = "Unavailable")
        override suspend fun cancelDownload(fileId: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getLocalPathIfReady(fileId: Int): String? = null
    }

    private class FakeMessageRepository : MessageRepository {
        var storageStatsResult: AppResult<StorageStats> = AppResult.Success(
            StorageStats(
                totalSizeBytes = 2048L,
                totalFileCount = 3,
                categories = listOf(StorageCategoryStat("Photo", 2048L, 3)),
            ),
        )
        var lastOptimizeMaxAgeHours: Int? = null
        val optimizeMaxAgeHistory = mutableListOf<Int>()
        var optimizeCalls = 0

        override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> = flowOf(emptyList())
        override suspend fun loadHistory(chatId: Long, fromMessageId: Long, limit: Int): AppResult<Int> =
            AppResult.Success(0)
        override suspend fun sendTextMessage(
            chatId: Long,
            text: String,
            replyToMessageId: Long?,
            disableNotification: Boolean,
            scheduleDateEpochSec: Int?,
        ): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendPhotoMessage(
            chatId: Long,
            localPath: String,
            caption: String,
            width: Int,
            height: Int,
            replyToMessageId: Long?,
        ): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendDocumentMessage(
            chatId: Long,
            localPath: String,
            caption: String,
            replyToMessageId: Long?,
        ): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendVoiceMessage(
            chatId: Long,
            localPath: String,
            durationSec: Int,
            waveform: ByteArray,
            replyToMessageId: Long?,
        ): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendStickerMessage(
            chatId: Long,
            fileId: Int,
            width: Int,
            height: Int,
            emoji: String,
            replyToMessageId: Long?,
        ): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendAnimationMessage(
            chatId: Long,
            fileId: Int,
            width: Int,
            height: Int,
            durationSec: Int,
            replyToMessageId: Long?,
        ): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun editTextMessage(chatId: Long, messageId: Long, newText: String): AppResult<Unit> =
            AppResult.Success(Unit)
        override suspend fun deleteMessages(chatId: Long, messageIds: List<Long>, revokeForAll: Boolean): AppResult<Unit> =
            AppResult.Success(Unit)
        override suspend fun forwardMessages(
            fromChatId: Long,
            toChatId: Long,
            messageIds: List<Long>,
            sendCopy: Boolean,
            removeCaption: Boolean,
        ): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun markMessagesRead(chatId: Long, messageIds: List<Long>) {}
        override suspend fun sendTypingAction(chatId: Long, isTyping: Boolean) {}
        override suspend fun toggleReaction(
            chatId: Long,
            messageId: Long,
            emoji: String,
            currentlyChosen: Boolean,
        ): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun searchMessagesInChat(
            chatId: Long,
            query: String,
            senderUserId: Long?,
            limit: Int,
        ): AppResult<List<ChatMessage>> = AppResult.Success(emptyList())
        override suspend fun getPinnedMessages(chatId: Long, limit: Int): AppResult<List<ChatMessage>> =
            AppResult.Success(emptyList())
        override suspend fun pinMessage(chatId: Long, messageId: Long, disableNotification: Boolean): AppResult<Unit> =
            AppResult.Success(Unit)
        override suspend fun unpinMessage(chatId: Long, messageId: Long): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getFirstMessageId(chatId: Long): AppResult<Long?> = AppResult.Success(null)
        override suspend fun translateText(text: String, toLanguageCode: String): AppResult<String> =
            AppResult.Success(text)
        override suspend fun getMessageLink(chatId: Long, messageId: Long): AppResult<String> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun getMessageThread(chatId: Long, messageId: Long): AppResult<MessageThreadSession> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun getMessageThreadHistory(
            chatId: Long,
            messageId: Long,
            fromMessageId: Long,
            limit: Int,
        ): AppResult<List<ChatMessage>> = AppResult.Success(emptyList())
        override suspend fun sendThreadTextMessage(
            threadChatId: Long,
            messageThreadId: Long,
            text: String,
        ): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun getInstalledStickerPacks(): AppResult<List<StickerPackInfo>> =
            AppResult.Success(emptyList())
        override suspend fun getStickerPack(setId: Long): AppResult<List<StickerItem>> =
            AppResult.Success(emptyList())
        override suspend fun getRecentStickers(): AppResult<List<StickerItem>> =
            AppResult.Success(emptyList())
        override suspend fun searchStickers(query: String, limit: Int): AppResult<List<StickerItem>> =
            AppResult.Success(emptyList())
        override suspend fun getSavedAnimations(): AppResult<List<AnimationItem>> =
            AppResult.Success(emptyList())
        override suspend fun getStorageStatistics(): AppResult<StorageStats> = storageStatsResult
        override suspend fun optimizeStorage(maxAgeHours: Int): AppResult<Unit> {
            optimizeCalls++
            lastOptimizeMaxAgeHours = maxAgeHours
            optimizeMaxAgeHistory.add(maxAgeHours)
            return AppResult.Success(Unit)
        }
        override fun observeEditHistory(chatId: Long, messageId: Long): Flow<List<MessageEditRevision>> =
            flowOf(emptyList())
        override fun observeVaultDeletedMessages(): Flow<List<VaultDeletedMessage>> =
            flowOf(emptyList())
        override fun observeVaultEditedMessages(): Flow<List<VaultEditedMessage>> =
            flowOf(emptyList())
    }

    private lateinit var settingsRepo: FakeSettingsRepository
    private lateinit var messageRepo: FakeMessageRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        settingsRepo = FakeSettingsRepository()
        messageRepo = FakeMessageRepository()
        viewModel = SettingsViewModel(
            userRepository = FakeUserRepository(),
            settingsRepository = settingsRepo,
            netzCoreRegistry = FakeCoreRegistry(),
            authRepository = FakeAuthRepository(),
            mediaRepository = FakeMediaRepository(),
            messageRepository = messageRepo,
            ioDispatcher = testDispatcher,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun updateAutoTranslateChats_updatesAppearanceState() = runTest(testDispatcher) {
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.appearance.autoTranslateChats)

        viewModel.updateAutoTranslateChats(true)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.appearance.autoTranslateChats)
    }

    @Test
    fun refreshStorageStats_combinesTdlibAndCoilCacheBytes() = runTest(testDispatcher) {
        val coilDir = tempFolder.newFolder("coil_image_cache")
        File(coilDir, "thumb.bin").writeBytes(ByteArray(512))
        advanceUntilIdle()

        viewModel.refreshStorageStats(coilDir)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoadingStorageStats)
        assertEquals(2048L, state.storageStats.totalSizeBytes)
        assertEquals(3, state.storageStats.totalFileCount)
        assertEquals(512L, state.storageStats.coilCacheBytes)
    }

    @Test
    fun refreshStorageStats_onError_setsErrorAndPreservesCoilBytes() = runTest(testDispatcher) {
        val coilDir = tempFolder.newFolder("coil_err_cache")
        File(coilDir, "thumb.bin").writeBytes(ByteArray(384))
        messageRepo.storageStatsResult = AppResult.Error(code = 500, message = "Storage backend offline")
        advanceUntilIdle()

        viewModel.refreshStorageStats(coilDir)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoadingStorageStats)
        assertEquals(384L, state.storageStats.coilCacheBytes)
        assertEquals("Storage backend offline", state.errorMessage)
    }

    @Test
    fun confirmClearCache_clearsCoilDirAndUsesZeroMaxAgeEvenWhenTtlConfigured() = runTest(testDispatcher) {
        val coilDir = tempFolder.newFolder("coil_image_cache")
        File(coilDir, "avatar.bin").writeBytes(ByteArray(256))
        messageRepo.storageStatsResult = AppResult.Success(StorageStats())
        advanceUntilIdle()

        viewModel.updateAutoCacheClear(AutoCacheClearInterval.ONE_WEEK)
        advanceUntilIdle()
        assertEquals(listOf(168), messageRepo.optimizeMaxAgeHistory)

        viewModel.confirmClearCache(coilDir)
        advanceUntilIdle()

        assertEquals(1, settingsRepo.clearCacheCalls)
        assertEquals(listOf(168, 0), messageRepo.optimizeMaxAgeHistory)
        assertEquals(0L, viewModel.uiState.value.storageStats.coilCacheBytes)
        assertTrue(coilDir.listFiles().isNullOrEmpty())
        assertEquals("Local cache cleared", viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun confirmClearCache_whenStatsReloadFails_preservesTdlibStatsAndUpdatesCoilBytes() = runTest(testDispatcher) {
        val coilDir = tempFolder.newFolder("coil_reload_fail")
        File(coilDir, "avatar.bin").writeBytes(ByteArray(128))
        advanceUntilIdle()

        viewModel.refreshStorageStats(coilDir)
        advanceUntilIdle()
        assertEquals(2048L, viewModel.uiState.value.storageStats.totalSizeBytes)
        assertEquals(128L, viewModel.uiState.value.storageStats.coilCacheBytes)

        messageRepo.storageStatsResult = AppResult.Error(code = 500, message = "Reload failed")
        viewModel.confirmClearCache(coilDir)
        advanceUntilIdle()

        assertEquals(2048L, viewModel.uiState.value.storageStats.totalSizeBytes)
        assertEquals(0L, viewModel.uiState.value.storageStats.coilCacheBytes)
        assertFalse(viewModel.uiState.value.isClearingCache)
    }

    @Test
    fun confirmClearCache_ignoresReentrantTapWhileAlreadyClearing() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        settingsRepo.clearCacheGate = gate
        advanceUntilIdle()

        viewModel.confirmClearCache()
        testScheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isClearingCache)

        viewModel.confirmClearCache()
        testScheduler.runCurrent()

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, settingsRepo.clearCacheCalls)
        assertFalse(viewModel.uiState.value.isClearingCache)
    }
}
