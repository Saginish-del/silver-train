package com.netzgram.feature.chat

import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.BotCommandInfo
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.ChatDeleteCapabilities
import com.netzgram.core.model.ChatDensity
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMemberInfo
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatProfileInfo
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.MessageThreadSession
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatAndProfileDeleteTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeChatRepository(
        initialChat: ChatSummary,
        private val initialProfile: ChatProfileInfo? = null,
    ) : ChatRepository {
        private val chatFlow = MutableStateFlow<ChatSummary?>(initialChat)
        override val chats: StateFlow<List<ChatSummary>> = MutableStateFlow(listOf(initialChat))
        override val archivedChats: StateFlow<List<ChatSummary>> = MutableStateFlow(emptyList())
        override val chatFolders: StateFlow<List<TelegramChatFolder>> = MutableStateFlow(emptyList())
        override val isLoadingMore: StateFlow<Boolean> = MutableStateFlow(false)

        data class DeleteOrLeaveCall(val chatId: Long, val deleteForAll: Boolean)
        data class ClearHistoryCall(val chatId: Long, val revoke: Boolean)

        val deleteOrLeaveCalls = mutableListOf<DeleteOrLeaveCall>()
        val clearHistoryCalls = mutableListOf<ClearHistoryCall>()

        var deleteOrLeaveResult: AppResult<Unit> = AppResult.Success(Unit)
        var clearHistoryResult: AppResult<Unit> = AppResult.Success(Unit)
        var deleteCapabilitiesResult: AppResult<ChatDeleteCapabilities>? = null
        var profileResult: AppResult<ChatProfileInfo>? = initialProfile?.let { AppResult.Success(it) }

        override suspend fun loadMoreChats(limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun loadArchivedChats(limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun loadFolderChats(folderId: Int, limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun refreshChats(): AppResult<Unit> = AppResult.Success(Unit)
        override fun observeChat(chatId: Long): Flow<ChatSummary?> = chatFlow
        override suspend fun getChat(chatId: Long): AppResult<ChatSummary> =
            chatFlow.value?.let { AppResult.Success(it) } ?: AppResult.Error(code = 404, message = "Not found")
        override suspend fun getChatProfile(chatId: Long): AppResult<ChatProfileInfo> =
            profileResult ?: AppResult.Error(code = 404, message = "Profile not found")
        override suspend fun searchChats(query: String, includeGlobal: Boolean): AppResult<List<ChatSummary>> =
            AppResult.Success(emptyList())
        override suspend fun togglePinChat(chatId: Long, isPinned: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun toggleMuteChat(chatId: Long, mute: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun setChatDraft(chatId: Long, text: String?, replyToMessageId: Long?): AppResult<Unit> =
            AppResult.Success(Unit)
        override suspend fun getChatMembers(chatId: Long, query: String, limit: Int): AppResult<List<ChatMemberInfo>> =
            AppResult.Success(emptyList())
        override suspend fun getChatDeleteCapabilities(chatId: Long): AppResult<ChatDeleteCapabilities> {
            if (deleteCapabilitiesResult != null) return deleteCapabilitiesResult!!
            val chat = chatFlow.value
            return AppResult.Success(
                ChatDeleteCapabilities(
                    chatId = chatId,
                    title = chat?.title ?: "",
                    kind = chat?.kind ?: ChatKind.PRIVATE,
                    isSavedMessages = chat?.peerUserId != null && chat.peerUserId == 1L,
                )
            )
        }
        override suspend fun deleteOrLeaveChat(chatId: Long, deleteForAll: Boolean): AppResult<Unit> {
            deleteOrLeaveCalls.add(DeleteOrLeaveCall(chatId, deleteForAll))
            return deleteOrLeaveResult
        }
        override suspend fun clearChatHistory(chatId: Long, revoke: Boolean): AppResult<Unit> {
            clearHistoryCalls.add(ClearHistoryCall(chatId, revoke))
            return clearHistoryResult
        }
        override suspend fun openChat(chatId: Long) {}
        override suspend fun closeChat(chatId: Long) {}
    }

    private class FakeMessageRepository : MessageRepository {
        override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> = flowOf(emptyList())
        override suspend fun loadHistory(chatId: Long, fromMessageId: Long, limit: Int): AppResult<Int> = AppResult.Success(0)
        override suspend fun sendTextMessage(chatId: Long, text: String, replyToMessageId: Long?, disableNotification: Boolean, scheduleDateEpochSec: Int?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Not supported")
        override suspend fun sendPhotoMessage(chatId: Long, localPath: String, caption: String, width: Int, height: Int, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Not supported")
        override suspend fun sendDocumentMessage(chatId: Long, localPath: String, caption: String, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Not supported")
        override suspend fun sendVoiceMessage(chatId: Long, localPath: String, durationSec: Int, waveform: ByteArray, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Not supported")
        override suspend fun sendStickerMessage(chatId: Long, fileId: Int, width: Int, height: Int, emoji: String, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Not supported")
        override suspend fun sendAnimationMessage(chatId: Long, fileId: Int, width: Int, height: Int, durationSec: Int, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Not supported")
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
        override suspend fun getMessageLink(chatId: Long, messageId: Long): AppResult<String> = AppResult.Error(code = -1, message = "Not supported")
        override suspend fun getMessageThread(chatId: Long, messageId: Long): AppResult<MessageThreadSession> = AppResult.Error(code = -1, message = "Not supported")
        override suspend fun getMessageThreadHistory(chatId: Long, messageId: Long, fromMessageId: Long, limit: Int): AppResult<List<ChatMessage>> = AppResult.Success(emptyList())
        override suspend fun sendThreadTextMessage(threadChatId: Long, messageThreadId: Long, text: String): AppResult<ChatMessage> = AppResult.Error(code = -1, message = "Not supported")
        override suspend fun getInstalledStickerPacks(): AppResult<List<StickerPackInfo>> = AppResult.Success(emptyList())
        override suspend fun getStickerPack(setId: Long): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun getRecentStickers(): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun searchStickers(query: String, limit: Int): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun getSavedAnimations(): AppResult<List<AnimationItem>> = AppResult.Success(emptyList())
        override fun observeEditHistory(chatId: Long, messageId: Long): Flow<List<MessageEditRevision>> = flowOf(emptyList())
        override fun observeVaultDeletedMessages(): Flow<List<VaultDeletedMessage>> = flowOf(emptyList())
        override fun observeVaultEditedMessages(): Flow<List<VaultEditedMessage>> = flowOf(emptyList())
    }

    private class FakeMediaRepository : MediaRepository {
        override fun observeFile(fileId: Int): Flow<MediaFile> = flowOf()
        override suspend fun downloadFile(fileId: Int, priority: Int): AppResult<MediaFile> = AppResult.Error(code = -1, message = "Unavailable")
        override suspend fun cancelDownload(fileId: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getLocalPathIfReady(fileId: Int): String? = null
    }

    private class FakeUserRepository(initialUser: UserProfile?) : UserRepository {
        private val userFlow = MutableStateFlow(initialUser)
        override val currentUser: StateFlow<UserProfile?> = userFlow.asStateFlow()
        override suspend fun refreshCurrentUser(): AppResult<UserProfile> = userFlow.value?.let { AppResult.Success(it) } ?: AppResult.Error(-1, "No user")
        override fun observeUser(userId: Long): Flow<UserProfile?> = userFlow
        override suspend fun getUser(userId: Long): AppResult<UserProfile> = userFlow.value?.let { AppResult.Success(it) } ?: AppResult.Error(-1, "No user")
        override suspend fun updateProfileName(firstName: String, lastName: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun updateBio(bio: String): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeSettingsRepository(
        initialAppearance: AppearanceSettings = AppearanceSettings(),
    ) : NetzSettingsRepository {
        private val _appearance = MutableStateFlow(initialAppearance)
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
                val newLocked = if (locked) current.lockedChatIds + chatId else current.lockedChatIds - chatId
                current.copy(lockedChatIds = newLocked)
            }
        }
        override suspend fun setChatLockPin(pin: String?) {}
        override fun verifyChatLockPin(pin: String): Boolean = false
        override suspend fun isCoreFeatureEnabled(featureId: String, defaultValue: Boolean): Boolean = defaultValue
        override suspend fun setCoreFeatureEnabled(featureId: String, enabled: Boolean) {}
        override suspend fun getCacheStats(): CacheStats = CacheStats()
        override suspend fun clearCache(): AppResult<Unit> = AppResult.Success(Unit)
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
    fun chatViewModel_deletePrivateChatForAll_marksDeletedAndUnlocksChat() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 10L, title = "Private Chat", kind = ChatKind.PRIVATE, peerUserId = 20L)
        val settingsRepo = FakeSettingsRepository(AppearanceSettings(lockedChatIds = setOf(10L)))
        val userRepo = FakeUserRepository(UserProfile(id = 1L, firstName = "Me"))
        val chatRepo = FakeChatRepository(chat)

        val vm = ChatViewModel(
            chatId = 10L,
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            mediaRepository = FakeMediaRepository(),
            userRepository = userRepo,
            settingsRepository = settingsRepo,
            computeDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        vm.requestDeleteOrLeaveChat()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.deleteCapabilities)
        assertFalse(vm.uiState.value.deleteCapabilities!!.isSavedMessages)

        vm.confirmDeleteOrLeaveChat(deleteForAll = true)
        advanceUntilIdle()

        assertEquals(1, chatRepo.deleteOrLeaveCalls.size)
        assertEquals(FakeChatRepository.DeleteOrLeaveCall(10L, true), chatRepo.deleteOrLeaveCalls[0])
        assertEquals(0, chatRepo.clearHistoryCalls.size)
        assertTrue(vm.uiState.value.chatDeleted)
        assertNull(vm.uiState.value.deleteCapabilities)
        assertFalse(10L in settingsRepo.appearance.value.lockedChatIds)
    }

    @Test
    fun chatViewModel_savedMessages_clearsHistoryWithoutDeletingChat() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 15L, title = "Saved Messages", kind = ChatKind.PRIVATE, peerUserId = 1L)
        val userRepo = FakeUserRepository(UserProfile(id = 1L, firstName = "Me"))
        val chatRepo = FakeChatRepository(chat)

        val vm = ChatViewModel(
            chatId = 15L,
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            mediaRepository = FakeMediaRepository(),
            userRepository = userRepo,
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isSavedMessages)

        vm.requestDeleteOrLeaveChat()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.deleteCapabilities)
        assertTrue(vm.uiState.value.deleteCapabilities!!.isSavedMessages)

        vm.confirmDeleteOrLeaveChat(deleteForAll = false)
        advanceUntilIdle()

        assertEquals(1, chatRepo.clearHistoryCalls.size)
        assertEquals(FakeChatRepository.ClearHistoryCall(15L, false), chatRepo.clearHistoryCalls[0])
        assertEquals(0, chatRepo.deleteOrLeaveCalls.size)
        assertFalse(vm.uiState.value.chatDeleted)
        assertEquals("История «Избранного» очищена", vm.uiState.value.toastMessage)
    }

    @Test
    fun chatViewModel_deleteFailure_showsToastAndStaysOpen() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 20L, title = "Chat", kind = ChatKind.PRIVATE, peerUserId = 30L)
        val chatRepo = FakeChatRepository(chat).apply {
            deleteOrLeaveResult = AppResult.Error(code = 400, message = "Ошибка сервера")
        }

        val vm = ChatViewModel(
            chatId = 20L,
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            mediaRepository = FakeMediaRepository(),
            userRepository = FakeUserRepository(UserProfile(id = 1L, firstName = "Me")),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        vm.requestDeleteOrLeaveChat()
        advanceUntilIdle()

        vm.confirmDeleteOrLeaveChat(deleteForAll = false)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.chatDeleted)
        assertFalse(vm.uiState.value.isDeletingChat)
        assertNull(vm.uiState.value.deleteCapabilities)
        assertEquals("Ошибка сервера", vm.uiState.value.toastMessage)
    }

    @Test
    fun chatProfileViewModel_leaveGroupAndOwnerDelete_setsChatDeletedAndUnlocks() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 55L, title = "Команда", kind = ChatKind.SUPERGROUP)
        val profileInfo = ChatProfileInfo(chatId = 55L, title = "Команда", kind = ChatKind.SUPERGROUP)
        val settingsRepo = FakeSettingsRepository(AppearanceSettings(lockedChatIds = setOf(55L)))
        val chatRepo = FakeChatRepository(chat, initialProfile = profileInfo)

        val vm = ChatProfileViewModel(
            chatId = 55L,
            chatRepository = chatRepo,
            mediaRepository = FakeMediaRepository(),
            settingsRepository = settingsRepo,
        )
        advanceUntilIdle()

        vm.requestDeleteOrLeaveChat()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.deleteCapabilities)

        vm.confirmDeleteOrLeaveChat(deleteForAll = true)
        advanceUntilIdle()

        assertEquals(1, chatRepo.deleteOrLeaveCalls.size)
        assertEquals(FakeChatRepository.DeleteOrLeaveCall(55L, true), chatRepo.deleteOrLeaveCalls[0])
        assertTrue(vm.uiState.value.chatDeleted)
        assertFalse(55L in settingsRepo.appearance.value.lockedChatIds)
    }

    @Test
    fun chatProfileViewModel_savedMessages_clearsHistoryWithSnackbar() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 77L, title = "Избранное", kind = ChatKind.PRIVATE)
        val profileInfo = ChatProfileInfo(chatId = 77L, title = "Избранное", kind = ChatKind.PRIVATE, isSavedMessages = true)
        val chatRepo = FakeChatRepository(chat, initialProfile = profileInfo)

        val vm = ChatProfileViewModel(
            chatId = 77L,
            chatRepository = chatRepo,
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
        )
        advanceUntilIdle()

        vm.requestDeleteOrLeaveChat()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.deleteCapabilities)
        assertTrue(vm.uiState.value.deleteCapabilities!!.isSavedMessages)

        vm.confirmDeleteOrLeaveChat(deleteForAll = false)
        advanceUntilIdle()

        assertEquals(1, chatRepo.clearHistoryCalls.size)
        assertEquals(FakeChatRepository.ClearHistoryCall(77L, false), chatRepo.clearHistoryCalls[0])
        assertEquals(0, chatRepo.deleteOrLeaveCalls.size)
        assertFalse(vm.uiState.value.chatDeleted)
        assertEquals("История «Избранного» очищена", vm.uiState.value.snackbarMessage)
    }

    @Test
    fun chatProfileViewModel_capabilitiesError_showsSnackbar() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 99L, title = "Chat", kind = ChatKind.PRIVATE)
        val chatRepo = FakeChatRepository(chat).apply {
            deleteCapabilitiesResult = AppResult.Error(code = 500, message = "")
        }

        val vm = ChatProfileViewModel(
            chatId = 99L,
            chatRepository = chatRepo,
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
        )
        advanceUntilIdle()

        vm.requestDeleteOrLeaveChat()
        advanceUntilIdle()

        assertNull(vm.uiState.value.deleteCapabilities)
        assertEquals("Не удалось получить данные о чате", vm.uiState.value.snackbarMessage)
    }
}
