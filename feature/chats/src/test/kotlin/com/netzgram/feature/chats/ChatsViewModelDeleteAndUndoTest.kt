package com.netzgram.feature.chats

import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AuthRepository
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.ChatDeleteCapabilities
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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class ChatsViewModelDeleteAndUndoTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeChatRepository(initialChats: List<ChatSummary>) : ChatRepository {
        override val chats = MutableStateFlow(initialChats)
        override val archivedChats = MutableStateFlow<List<ChatSummary>>(emptyList())
        override val chatFolders = MutableStateFlow<List<TelegramChatFolder>>(emptyList())
        override val isLoadingMore = MutableStateFlow(false)

        var deleteOrLeaveCalls = mutableListOf<Pair<Long, Boolean>>()
        var clearHistoryCalls = mutableListOf<Long>()
        var deleteCapabilitiesResult: ChatDeleteCapabilities? = null
        var deleteOrLeaveResult: AppResult<Unit> = AppResult.Success(Unit)
        var clearHistoryResult: AppResult<Unit> = AppResult.Success(Unit)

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
        override suspend fun getChatDeleteCapabilities(chatId: Long): AppResult<ChatDeleteCapabilities> {
            if (deleteCapabilitiesResult != null) return AppResult.Success(deleteCapabilitiesResult!!)
            val chat = chats.value.firstOrNull { it.id == chatId } ?: archivedChats.value.firstOrNull { it.id == chatId }
            return AppResult.Success(
                ChatDeleteCapabilities(
                    chatId = chatId,
                    title = chat?.title ?: "",
                    kind = chat?.kind ?: ChatKind.PRIVATE,
                    canDeleteForAllUsers = true,
                    isOwner = true,
                )
            )
        }
        override suspend fun deleteOrLeaveChat(chatId: Long, deleteForAll: Boolean): AppResult<Unit> {
            deleteOrLeaveCalls.add(chatId to deleteForAll)
            if (deleteOrLeaveResult is AppResult.Success) {
                chats.update { list -> list.filterNot { it.id == chatId } }
                archivedChats.update { list -> list.filterNot { it.id == chatId } }
            }
            return deleteOrLeaveResult
        }
        override suspend fun clearChatHistory(chatId: Long, revoke: Boolean): AppResult<Unit> {
            clearHistoryCalls.add(chatId)
            return clearHistoryResult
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

    private class FakeUserRepository(initialUser: UserProfile? = null) : UserRepository {
        override val currentUser = MutableStateFlow(initialUser)
        override suspend fun refreshCurrentUser(): AppResult<UserProfile> = currentUser.value?.let { AppResult.Success(it) } ?: AppResult.Error(code = -1, message = "None")
        override fun observeUser(userId: Long): Flow<UserProfile?> = flowOf(currentUser.value)
        override suspend fun getUser(userId: Long): AppResult<UserProfile> = currentUser.value?.let { AppResult.Success(it) } ?: AppResult.Error(code = -1, message = "None")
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
        private var validPin: String? = "1234",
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
        override suspend fun setChatLockPin(pin: String?) {
            this.validPin = pin
            _appearance.update { it.copy(hasChatLockPin = !pin.isNullOrEmpty()) }
        }
        override fun verifyChatLockPin(pin: String): Boolean = pin == validPin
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
    fun lockedChat_requiresPinBeforeDeleteDialog() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 1L, title = "Secret Chat", kind = ChatKind.PRIVATE)
        val chatRepo = FakeChatRepository(listOf(chat))
        val settingsRepo = FakeSettingsRepository(
            initial = AppearanceSettings(lockedChatIds = setOf(1L), hasChatLockPin = true),
            validPin = "1234"
        )
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = settingsRepo,
            computeDispatcher = testDispatcher,
            undoTickMs = 1_000L,
        )
        advanceUntilIdle()

        vm.requestDeleteChat(chat)
        val state = vm.uiState.value
        assertTrue(state.pendingPinAction is PinGateAction.DeleteChat)
        assertNull(state.deleteDialog)

        vm.submitChatLockPin("0000")
        assertNotNull(vm.uiState.value.pinErrorMessage)
        assertNull(vm.uiState.value.deleteDialog)

        vm.clearPinError()
        val chatIdResult = vm.submitChatLockPin("1234")
        assertNull(chatIdResult)
        advanceUntilIdle()

        assertNull(vm.uiState.value.pendingPinAction)
        assertNotNull(vm.uiState.value.deleteDialog)
    }

    @Test
    fun unlockedChat_opensDeleteDialogDirectly() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 2L, title = "Open Chat", kind = ChatKind.PRIVATE)
        val chatRepo = FakeChatRepository(listOf(chat))
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
            undoTickMs = 1_000L,
        )
        advanceUntilIdle()

        vm.requestDeleteChat(chat)
        advanceUntilIdle()

        assertNull(vm.uiState.value.pendingPinAction)
        assertNotNull(vm.uiState.value.deleteDialog)
    }

    @Test
    fun confirmDelete_hidesChatTicksCountdownAndCommitsAfter5Seconds() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 3L, title = "Delete Me", kind = ChatKind.PRIVATE)
        val chatRepo = FakeChatRepository(listOf(chat))
        val settingsRepo = FakeSettingsRepository(
            initial = AppearanceSettings(lockedChatIds = setOf(3L))
        )
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = settingsRepo,
            computeDispatcher = testDispatcher,
            undoTickMs = 1_000L,
        )
        advanceUntilIdle()

        vm.requestDeleteChat(chat)
        advanceUntilIdle()
        vm.confirmDeleteChat(deleteForAll = true)
        runCurrent()

        assertTrue(vm.uiState.value.displayedChats.none { it.chat.id == 3L })
        assertNotNull(vm.uiState.value.pendingDeletion)
        assertEquals(5, vm.uiState.value.pendingDeletion?.remainingSeconds)

        repeat(4) {
            advanceTimeBy(1_000L)
            runCurrent()
            assertTrue(chatRepo.deleteOrLeaveCalls.isEmpty())
        }

        advanceTimeBy(1_000L)
        runCurrent()

        assertEquals(listOf(3L to true), chatRepo.deleteOrLeaveCalls)
        assertFalse(settingsRepo.appearance.value.lockedChatIds.contains(3L))
        assertNull(vm.uiState.value.pendingDeletion)
    }

    @Test
    fun cancelPendingDeletion_restoresChatAndNeverCommits() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 4L, title = "Undo Chat", kind = ChatKind.PRIVATE)
        val chatRepo = FakeChatRepository(listOf(chat))
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
            undoTickMs = 1_000L,
        )
        advanceUntilIdle()

        vm.requestDeleteChat(chat)
        advanceUntilIdle()
        vm.confirmDeleteChat(deleteForAll = false)
        runCurrent()

        advanceTimeBy(2_000L)
        runCurrent()
        vm.cancelPendingDeletion()
        advanceUntilIdle()

        assertTrue(chatRepo.deleteOrLeaveCalls.isEmpty())
        assertNull(vm.uiState.value.pendingDeletion)
        assertTrue(vm.uiState.value.displayedChats.any { it.chat.id == 4L })
    }

    @Test
    fun deletingSecondChatWhileFirstPending_commitsFirstImmediately() = runTest(testDispatcher) {
        val chatA = ChatSummary(id = 10L, title = "Chat A", kind = ChatKind.PRIVATE)
        val chatB = ChatSummary(id = 20L, title = "Chat B", kind = ChatKind.PRIVATE)
        val chatRepo = FakeChatRepository(listOf(chatA, chatB))
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
            undoTickMs = 1_000L,
        )
        advanceUntilIdle()

        vm.requestDeleteChat(chatA)
        advanceUntilIdle()
        vm.confirmDeleteChat(false)
        runCurrent()

        advanceTimeBy(2_000L)
        runCurrent()

        vm.requestDeleteChat(chatB)
        advanceUntilIdle()
        vm.confirmDeleteChat(false)
        runCurrent()

        assertEquals(listOf(10L to false), chatRepo.deleteOrLeaveCalls)
        assertEquals(20L, vm.uiState.value.pendingDeletion?.chat?.id)

        advanceTimeBy(5_000L)
        runCurrent()

        assertEquals(listOf(10L to false, 20L to false), chatRepo.deleteOrLeaveCalls)
        assertNull(vm.uiState.value.pendingDeletion)
    }

    @Test
    fun savedMessages_usesClearChatHistoryAndStaysVisible() = runTest(testDispatcher) {
        val user = UserProfile(id = 99L, firstName = "Me", lastName = "", phoneNumber = "+")
        val savedChat = ChatSummary(id = 99L, title = "Saved Messages", kind = ChatKind.PRIVATE, peerUserId = 99L)
        val chatRepo = FakeChatRepository(listOf(savedChat))
        val userRepo = FakeUserRepository(user)
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = userRepo,
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
            undoTickMs = 1_000L,
        )
        advanceUntilIdle()

        vm.requestDeleteChat(savedChat)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.deleteDialog?.capabilities?.isSavedMessages == true)

        vm.confirmDeleteChat(false)
        runCurrent()

        assertTrue(vm.uiState.value.displayedChats.any { it.chat.id == 99L })

        advanceTimeBy(5_000L)
        runCurrent()

        assertTrue(chatRepo.deleteOrLeaveCalls.isEmpty())
        assertEquals(listOf(99L), chatRepo.clearHistoryCalls)
        assertNull(vm.uiState.value.pendingDeletion)
    }

    @Test
    fun commitFailure_restoresChatAndShowsError() = runTest(testDispatcher) {
        val chat = ChatSummary(id = 5L, title = "Failing Chat", kind = ChatKind.PRIVATE)
        val chatRepo = FakeChatRepository(listOf(chat)).apply {
            deleteOrLeaveResult = AppResult.Error(code = 500, message = "Сбой TDLib")
        }
        val vm = ChatsViewModel(
            chatRepository = chatRepo,
            messageRepository = FakeMessageRepository(),
            authRepository = FakeAuthRepository(),
            userRepository = FakeUserRepository(),
            mediaRepository = FakeMediaRepository(),
            settingsRepository = FakeSettingsRepository(),
            computeDispatcher = testDispatcher,
            undoTickMs = 1_000L,
        )
        advanceUntilIdle()

        vm.requestDeleteChat(chat)
        advanceUntilIdle()
        vm.confirmDeleteChat(true)
        runCurrent()

        advanceTimeBy(5_000L)
        runCurrent()

        assertEquals("Сбой TDLib", vm.uiState.value.errorMessage)
        assertNull(vm.uiState.value.pendingDeletion)
    }

    @Test
    fun formatUndoDeleteMessage_allChatKindsAndOwnerVariants() {
        val savedPending = PendingChatDeletion(
            chat = ChatSummary(id = 1L, title = "Saved", kind = ChatKind.PRIVATE),
            capabilities = ChatDeleteCapabilities(chatId = 1L, title = "Saved", kind = ChatKind.PRIVATE, isSavedMessages = true),
            deleteForAll = false
        )
        assertEquals("История «Избранного» будет очищена", formatUndoDeleteMessage(savedPending))

        val channelOwnerDelete = PendingChatDeletion(
            chat = ChatSummary(id = 2L, title = "News", kind = ChatKind.CHANNEL),
            capabilities = ChatDeleteCapabilities(chatId = 2L, title = "News", kind = ChatKind.CHANNEL, isOwner = true),
            deleteForAll = true
        )
        assertEquals("Канал «News» будет удалён", formatUndoDeleteMessage(channelOwnerDelete))

        val channelMemberLeave = PendingChatDeletion(
            chat = ChatSummary(id = 2L, title = "News", kind = ChatKind.CHANNEL),
            capabilities = ChatDeleteCapabilities(chatId = 2L, title = "News", kind = ChatKind.CHANNEL, isOwner = false),
            deleteForAll = false
        )
        assertEquals("Вы покинули канал «News»", formatUndoDeleteMessage(channelMemberLeave))

        val groupOwnerDelete = PendingChatDeletion(
            chat = ChatSummary(id = 3L, title = "Devs", kind = ChatKind.SUPERGROUP),
            capabilities = ChatDeleteCapabilities(chatId = 3L, title = "Devs", kind = ChatKind.SUPERGROUP, isOwner = true),
            deleteForAll = true
        )
        assertEquals("Группа «Devs» будет удалена", formatUndoDeleteMessage(groupOwnerDelete))

        val groupMemberLeave = PendingChatDeletion(
            chat = ChatSummary(id = 3L, title = "Devs", kind = ChatKind.SUPERGROUP),
            capabilities = ChatDeleteCapabilities(chatId = 3L, title = "Devs", kind = ChatKind.SUPERGROUP, isOwner = false),
            deleteForAll = false
        )
        assertEquals("Вы покинули группу «Devs»", formatUndoDeleteMessage(groupMemberLeave))

        val privateChat = PendingChatDeletion(
            chat = ChatSummary(id = 4L, title = "Alice", kind = ChatKind.PRIVATE),
            capabilities = ChatDeleteCapabilities(chatId = 4L, title = "Alice", kind = ChatKind.PRIVATE),
            deleteForAll = false
        )
        assertEquals("Чат «Alice» будет удалён", formatUndoDeleteMessage(privateChat))
    }
}
