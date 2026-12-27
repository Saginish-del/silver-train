package com.netzgram.feature.chats

import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AuthRepository
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.ChatDensity
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMemberInfo
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatProfileInfo
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.ConnectionStatus
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.GlobalSearchResult
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.MessageThreadSession
import com.netzgram.core.model.NetzCoreCategory
import com.netzgram.core.model.NetzCoreFeatureDescriptor
import com.netzgram.core.model.NetzCoreFeatureIds
import com.netzgram.core.model.NetzCoreFeatureState
import com.netzgram.core.model.NetzCoreInterceptor
import com.netzgram.core.model.NetzCoreRegistry
import com.netzgram.core.model.NetzSettingsRepository
import com.netzgram.core.model.StickerItem
import com.netzgram.core.model.StickerPackInfo
import com.netzgram.core.model.TelegramChatFolder
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.UserRepository
import com.netzgram.core.model.VaultDeletedMessage
import com.netzgram.core.model.VaultEditedMessage
import com.netzgram.core.model.VideoNoteQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatsViewModelGlobalSearchAndGhostTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeChatRepository(initialChats: List<ChatSummary>) : ChatRepository {
        override val chats = MutableStateFlow(initialChats)
        override val archivedChats = MutableStateFlow<List<ChatSummary>>(emptyList())
        override val chatFolders = MutableStateFlow<List<TelegramChatFolder>>(emptyList())
        override val isLoadingMore = MutableStateFlow(false)

        var searchGlobalHandler: (String) -> AppResult<GlobalSearchResult> = {
            AppResult.Success(GlobalSearchResult())
        }
        var searchGlobalCalls = 0

        override suspend fun loadMoreChats(limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun loadArchivedChats(limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun loadFolderChats(folderId: Int, limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun refreshChats(): AppResult<Unit> = AppResult.Success(Unit)
        override fun observeChat(chatId: Long): Flow<ChatSummary?> = flowOf(chats.value.firstOrNull { it.id == chatId })
        override suspend fun getChat(chatId: Long): AppResult<ChatSummary> =
            chats.value.firstOrNull { it.id == chatId }?.let { AppResult.Success(it) }
                ?: AppResult.Error(code = 404, message = "Missing")
        override suspend fun getChatProfile(chatId: Long): AppResult<ChatProfileInfo> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun searchChats(query: String, includeGlobal: Boolean): AppResult<List<ChatSummary>> =
            AppResult.Success(emptyList())
        override suspend fun searchGlobal(query: String, limit: Int): AppResult<GlobalSearchResult> {
            searchGlobalCalls++
            return searchGlobalHandler(query)
        }
        override suspend fun togglePinChat(chatId: Long, isPinned: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun toggleMuteChat(chatId: Long, mute: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun setChatDraft(chatId: Long, text: String?, replyToMessageId: Long?): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getChatMembers(chatId: Long, query: String, limit: Int): AppResult<List<ChatMemberInfo>> = AppResult.Success(emptyList())
        override suspend fun openChat(chatId: Long) {}
        override suspend fun closeChat(chatId: Long) {}
    }

    private class FakeMessageRepository : MessageRepository {
        override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> = flowOf(emptyList())
        override suspend fun loadHistory(chatId: Long, fromMessageId: Long, limit: Int): AppResult<Int> = AppResult.Success(0)
        override suspend fun sendTextMessage(chatId: Long, text: String, replyToMessageId: Long?, disableNotification: Boolean, scheduleDateEpochSec: Int?): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "No")
        override suspend fun sendPhotoMessage(chatId: Long, localPath: String, caption: String, width: Int, height: Int, replyToMessageId: Long?): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "No")
        override suspend fun sendDocumentMessage(chatId: Long, localPath: String, caption: String, replyToMessageId: Long?): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "No")
        override suspend fun sendVoiceMessage(chatId: Long, localPath: String, durationSec: Int, waveform: ByteArray, replyToMessageId: Long?): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "No")
        override suspend fun sendStickerMessage(chatId: Long, fileId: Int, width: Int, height: Int, emoji: String, replyToMessageId: Long?): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "No")
        override suspend fun sendAnimationMessage(chatId: Long, fileId: Int, width: Int, height: Int, durationSec: Int, replyToMessageId: Long?): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "No")
        override suspend fun editTextMessage(chatId: Long, messageId: Long, newText: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun deleteMessages(chatId: Long, messageIds: List<Long>, revokeForAll: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun forwardMessages(fromChatId: Long, toChatId: Long, messageIds: List<Long>, sendCopy: Boolean, removeCaption: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun markMessagesRead(chatId: Long, messageIds: List<Long>) {}
        override suspend fun sendTypingAction(chatId: Long, isTyping: Boolean) {}
        override suspend fun toggleReaction(chatId: Long, messageId: Long, emoji: String, currentlyChosen: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun searchMessagesInChat(chatId: Long, query: String, senderUserId: Long?, limit: Int): AppResult<List<ChatMessage>> = AppResult.Success(emptyList())
        override suspend fun getPinnedMessages(chatId: Long, limit: Int): AppResult<List<ChatMessage>> = AppResult.Success(emptyList())
        override suspend fun pinMessage(chatId: Long, messageId: Long, disableNotification: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun unpinMessage(chatId: Long, messageId: Long): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getFirstMessageId(chatId: Long): AppResult<Long?> = AppResult.Success(null)
        override suspend fun translateText(text: String, toLanguageCode: String): AppResult<String> = AppResult.Success(text)
        override suspend fun getMessageLink(chatId: Long, messageId: Long): AppResult<String> = AppResult.Error(code = -1, message = "No")
        override suspend fun getMessageThread(chatId: Long, messageId: Long): AppResult<MessageThreadSession> = AppResult.Error(code = -1, message = "No")
        override suspend fun getMessageThreadHistory(chatId: Long, messageId: Long, fromMessageId: Long, limit: Int): AppResult<List<ChatMessage>> = AppResult.Success(emptyList())
        override suspend fun sendThreadTextMessage(threadChatId: Long, messageThreadId: Long, text: String): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "No")
        override suspend fun getInstalledStickerPacks(): AppResult<List<StickerPackInfo>> = AppResult.Success(emptyList())
        override suspend fun getStickerPack(setId: Long): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun getRecentStickers(): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun searchStickers(query: String, limit: Int): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun getSavedAnimations(): AppResult<List<AnimationItem>> = AppResult.Success(emptyList())
        override fun observeEditHistory(chatId: Long, messageId: Long): Flow<List<MessageEditRevision>> = flowOf(emptyList())
        override fun observeVaultDeletedMessages(): Flow<List<VaultDeletedMessage>> = flowOf(emptyList())
        override fun observeVaultEditedMessages(): Flow<List<VaultEditedMessage>> = flowOf(emptyList())
    }

    private class FakeAuthRepository : AuthRepository {
        override val authState = MutableStateFlow<AuthState>(AuthState.Ready)
        override val connectionStatus = MutableStateFlow(ConnectionStatus.READY)
        override fun start() {}
        override suspend fun submitPhoneNumber(phoneNumber: String) = AppResult.Success(Unit)
        override suspend fun submitAuthCode(code: String) = AppResult.Success(Unit)
        override suspend fun resendAuthCode() = AppResult.Success(Unit)
        override suspend fun submitPassword(password: String) = AppResult.Success(Unit)
        override suspend fun registerUser(firstName: String, lastName: String) = AppResult.Success(Unit)
        override suspend fun logOut() = AppResult.Success(Unit)
    }

    private class FakeUserRepository : UserRepository {
        override val currentUser = MutableStateFlow<UserProfile?>(null)
        override suspend fun refreshCurrentUser(): AppResult<UserProfile> = AppResult.Error(code = -1, message = "None")
        override fun observeUser(userId: Long): Flow<UserProfile?> = flowOf(null)
        override suspend fun getUser(userId: Long): AppResult<UserProfile> = AppResult.Error(code = -1, message = "None")
        override suspend fun updateProfileName(firstName: String, lastName: String) = AppResult.Success(Unit)
        override suspend fun updateBio(bio: String) = AppResult.Success(Unit)
    }

    private class FakeMediaRepository : MediaRepository {
        override fun observeFile(fileId: Int): Flow<MediaFile> = flowOf()
        override suspend fun downloadFile(fileId: Int, priority: Int): AppResult<MediaFile> = AppResult.Error(code = -1, message = "None")
        override suspend fun cancelDownload(fileId: Int) = AppResult.Success(Unit)
        override suspend fun getLocalPathIfReady(fileId: Int): String? = null
    }

    private class FakeSettingsRepository(
        initial: AppearanceSettings = AppearanceSettings(),
        private val validPin: String = "1234",
    ) : NetzSettingsRepository {
        private val _appearance = MutableStateFlow(initial)
        override val appearance: StateFlow<AppearanceSettings> = _appearance.asStateFlow()

        override suspend fun updateAccent(accent: EmeraldAccent) {}
        override suspend fun updateDensity(density: ChatDensity) {}
        override suspend fun updateBubbleCornerRadius(radiusDp: Int) {}
        override suspend fun updateFontScale(scale: Float) {}
        override suspend fun updateTrueAmoled(enabled: Boolean) {}
        override suspend fun updateStickerSize(sizeDp: Int) {}
        override suspend fun updateShowTimeWithSeconds(enabled: Boolean) {}
        override suspend fun updateHidePhoneNumber(enabled: Boolean) {}
        override suspend fun updateDoubleTapAction(action: DoubleTapAction) {}
        override suspend fun updateDisableNextVoiceAutoplay(disabled: Boolean) {}
        override suspend fun updateCompactMessageMenu(compact: Boolean) {}
        override suspend fun updateAutoCacheClear(interval: AutoCacheClearInterval) {}
        override suspend fun updateVideoNoteQuality(quality: VideoNoteQuality) {}
        override suspend fun setChatLocked(chatId: Long, locked: Boolean) {
            _appearance.update { current ->
                val next = if (locked) current.lockedChatIds + chatId else current.lockedChatIds - chatId
                current.copy(lockedChatIds = next)
            }
        }
        override suspend fun setChatLockPin(pin: String?) {}
        override fun verifyChatLockPin(pin: String): Boolean = pin == validPin
        override suspend fun isCoreFeatureEnabled(featureId: String, defaultValue: Boolean): Boolean = defaultValue
        override suspend fun setCoreFeatureEnabled(featureId: String, enabled: Boolean) {}
        override suspend fun getCacheStats(): CacheStats = CacheStats()
        override suspend fun clearCache(): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeCoreRegistry(initial: List<NetzCoreFeatureState>) : NetzCoreRegistry {
        private val _features = MutableStateFlow(initial)
        override val features: StateFlow<List<NetzCoreFeatureState>> = _features.asStateFlow()
        override fun register(interceptor: NetzCoreInterceptor) {}
        override suspend fun setFeatureEnabled(featureId: String, enabled: Boolean) {
            _features.update { list ->
                list.map { if (it.descriptor.id == featureId) it.copy(enabled = enabled) else it }
            }
        }
        override suspend fun shouldSendReadReceipt(chatId: Long, messageIds: LongArray): Boolean = true
        override suspend fun shouldSendTypingAction(chatId: Long): Boolean = true
        override suspend fun shouldApplyRemoteDelete(chatId: Long, messageIds: LongArray): Boolean = true
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun globalSearch_preservesLocalVsPublicSeparationEvenWhenLocalChatNotInitiallyLoaded() = runTest(testDispatcher) {
        val loadedChat = ChatSummary(id = 1L, title = "Alpha Main", kind = ChatKind.PRIVATE)
        val unloadedLocalChat = ChatSummary(id = 2L, title = "Alpha Older Local", kind = ChatKind.SUPERGROUP)
        val publicChannel = ChatSummary(id = 3L, title = "Alpha News", kind = ChatKind.CHANNEL)

        val chatRepo = FakeChatRepository(listOf(loadedChat)).apply {
            searchGlobalHandler = {
                AppResult.Success(
                    GlobalSearchResult(
                        localChats = listOf(loadedChat, unloadedLocalChat),
                        publicChats = listOf(publicChannel),
                        messages = emptyList(),
                    ),
                )
            }
        }
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        vm.onSearchActiveChange(true)
        vm.onSearchQueryChange("Alpha")
        advanceTimeBy(350L)
        advanceUntilIdle()

        val result = vm.uiState.value.globalSearchResult
        assertEquals(listOf(1L, 2L), result.localChats.map { it.id })
        assertEquals(listOf(3L), result.publicChats.map { it.id })
        assertFalse(vm.uiState.value.isSearching)
    }

    @Test
    fun globalSearch_repeatedOrTrailingSpaceQueryDoesNotStickIsSearchingTrue() = runTest(testDispatcher) {
        val chatRepo = FakeChatRepository(emptyList()).apply {
            searchGlobalHandler = { AppResult.Success(GlobalSearchResult()) }
        }
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        vm.onSearchActiveChange(true)
        vm.onSearchQueryChange("netz")
        advanceTimeBy(350L)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSearching)
        assertEquals(1, chatRepo.searchGlobalCalls)

        // Tapping recent query with identical text or adding trailing whitespace must not hang spinner.
        vm.onSearchQueryChange("netz")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSearching)

        vm.onSearchQueryChange("netz ")
        advanceTimeBy(350L)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSearching)

        // Rapid edit + revert within debounce window must also clear isSearching cleanly.
        vm.onSearchQueryChange("netzg")
        advanceTimeBy(100L)
        vm.onSearchQueryChange("netz")
        advanceTimeBy(350L)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSearching)
    }

    @Test
    fun globalSearch_filtersLockedChatMessagesAndGatesPinForOpenMessage() = runTest(testDispatcher) {
        val unlockedChat = ChatSummary(id = 10L, title = "Public Chat", kind = ChatKind.PRIVATE)
        val lockedChat = ChatSummary(id = 20L, title = "Secret Vault Chat", kind = ChatKind.PRIVATE)

        val chatRepo = FakeChatRepository(listOf(unlockedChat, lockedChat)).apply {
            searchGlobalHandler = {
                AppResult.Success(
                    GlobalSearchResult(
                        messages = listOf(
                            ChatMessage(
                                id = 101L,
                                chatId = 10L,
                                senderId = 1L,
                                senderName = "Alice",
                                isOutgoing = false,
                                dateEpochSec = 1_700_000_000,
                                body = MessageBody.Text("Visible match"),
                            ),
                            ChatMessage(
                                id = 202L,
                                chatId = 20L,
                                senderId = 2L,
                                senderName = "Secret",
                                isOutgoing = false,
                                dateEpochSec = 1_700_000_001,
                                body = MessageBody.Text("Locked match"),
                            ),
                        ),
                    ),
                )
            }
        }
        val settingsRepo = FakeSettingsRepository(
            initial = AppearanceSettings(lockedChatIds = setOf(20L), hasChatLockPin = true),
            validPin = "1234",
        )
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = settingsRepo,
            computeDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        vm.onSearchActiveChange(true)
        vm.onSearchQueryChange("match")
        advanceTimeBy(350L)
        advanceUntilIdle()

        assertEquals(listOf(101L), vm.uiState.value.messageSearchResults.map { it.id })

        vm.requestPinForOpenMessage(chatId = 20L, messageId = 202L)
        val pending = vm.uiState.value.pendingPinAction as PinGateAction.OpenChat
        assertEquals(20L, pending.chat.id)
        assertEquals(202L, pending.targetMessageId)

        assertNull(vm.submitChatLockPin("0000"))
        assertEquals(20L, vm.submitChatLockPin("1234"))
    }

    @Test
    fun recentSearches_deduplicatesAndCapsAndClears() = runTest(testDispatcher) {
        val vm = ChatsViewModel(
            chatRepository = FakeChatRepository(emptyList()),
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        repeat(10) { idx -> vm.recordRecentSearch("q$idx") }
        vm.recordRecentSearch("Q9")
        assertEquals(8, vm.uiState.value.recentSearchQueries.size)
        assertEquals("Q9", vm.uiState.value.recentSearchQueries.first())

        vm.clearRecentSearches()
        assertTrue(vm.uiState.value.recentSearchQueries.isEmpty())
    }

    @Test
    fun ghostMode_togglesAndCountsOnlyAvailableEnabledShields() = runTest(testDispatcher) {
        val registry = FakeCoreRegistry(
            listOf(
                NetzCoreFeatureState(
                    descriptor = NetzCoreFeatureDescriptor(
                        id = NetzCoreFeatureIds.GHOST_READ_MODE,
                        title = "Ghost Read",
                        description = "Hide read receipts",
                        category = NetzCoreCategory.STEALTH,
                        isAvailable = true,
                    ),
                    enabled = false,
                ),
                NetzCoreFeatureState(
                    descriptor = NetzCoreFeatureDescriptor(
                        id = NetzCoreFeatureIds.GHOST_ONLINE,
                        title = "Freeze Online",
                        description = "Stay offline",
                        category = NetzCoreCategory.STEALTH,
                        isAvailable = false,
                    ),
                    enabled = true,
                ),
            ),
        )
        val vm = ChatsViewModel(
            chatRepository = FakeChatRepository(emptyList()),
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            netzCoreRegistry = registry,
            computeDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        assertEquals(0, vm.uiState.value.activeGhostShieldsCount)
        vm.openGhostModeSheet()
        assertTrue(vm.uiState.value.isGhostModeSheetVisible)

        vm.toggleGhostFeature(NetzCoreFeatureIds.GHOST_READ_MODE, true)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.activeGhostShieldsCount)

        vm.dismissGhostModeSheet()
        assertFalse(vm.uiState.value.isGhostModeSheetVisible)
    }
}
