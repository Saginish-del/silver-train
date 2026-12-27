package com.netzgram.feature.chat

import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.BotCommandInfo
import com.netzgram.core.model.CacheStats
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
import com.netzgram.core.model.MessageBody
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelAssistAndActionsTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeChatRepository(initialChat: ChatSummary) : ChatRepository {
        private val chatFlow = MutableStateFlow<ChatSummary?>(initialChat)
        override val chats: StateFlow<List<ChatSummary>> = MutableStateFlow(listOf(initialChat))
        override val archivedChats: StateFlow<List<ChatSummary>> = MutableStateFlow(emptyList())
        override val chatFolders: StateFlow<List<TelegramChatFolder>> = MutableStateFlow(emptyList())
        override val isLoadingMore: StateFlow<Boolean> = MutableStateFlow(false)

        var membersToReturn: List<ChatMemberInfo> = emptyList()
        var botCommandsToReturn: List<BotCommandInfo> = emptyList()
        var getChatMembersCalls = 0
        var getBotCommandsCalls = 0
        var lastSavedDraftText: String? = null

        override suspend fun loadMoreChats(limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun loadArchivedChats(limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun loadFolderChats(folderId: Int, limit: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun refreshChats(): AppResult<Unit> = AppResult.Success(Unit)
        override fun observeChat(chatId: Long): Flow<ChatSummary?> = chatFlow
        override suspend fun getChat(chatId: Long): AppResult<ChatSummary> =
            chatFlow.value?.let { AppResult.Success(it) } ?: AppResult.Error(code = 404, message = "Not found")
        override suspend fun getChatProfile(chatId: Long): AppResult<ChatProfileInfo> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun searchChats(query: String, includeGlobal: Boolean): AppResult<List<ChatSummary>> =
            AppResult.Success(emptyList())
        override suspend fun togglePinChat(chatId: Long, isPinned: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun toggleMuteChat(chatId: Long, mute: Boolean): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun setChatDraft(chatId: Long, text: String?, replyToMessageId: Long?): AppResult<Unit> {
            lastSavedDraftText = text
            return AppResult.Success(Unit)
        }
        override suspend fun getChatMembers(chatId: Long, query: String, limit: Int): AppResult<List<ChatMemberInfo>> {
            getChatMembersCalls++
            return AppResult.Success(membersToReturn)
        }
        override suspend fun getBotCommands(chatId: Long): AppResult<List<BotCommandInfo>> {
            getBotCommandsCalls++
            return AppResult.Success(botCommandsToReturn)
        }
        override suspend fun openChat(chatId: Long) {}
        override suspend fun closeChat(chatId: Long) {}
    }

    private class FakeMessageRepository : MessageRepository {
        val messagesFlow = MutableStateFlow<List<ChatMessage>>(emptyList())

        data class SentTextCall(
            val chatId: Long,
            val text: String,
            val replyToMessageId: Long?,
            val disableNotification: Boolean,
            val scheduleDateEpochSec: Int?,
        )

        val sentTextCalls = mutableListOf<SentTextCall>()
        val pollAnswerCalls = mutableListOf<Pair<Long, List<Int>>>()
        var pollAnswerResult: AppResult<Unit> = AppResult.Success(Unit)
        var translatePrefix: String = "[TR] "

        override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> = messagesFlow
        override suspend fun loadHistory(chatId: Long, fromMessageId: Long, limit: Int): AppResult<Int> =
            AppResult.Success(messagesFlow.value.size)
        override suspend fun sendTextMessage(
            chatId: Long,
            text: String,
            replyToMessageId: Long?,
            disableNotification: Boolean,
            scheduleDateEpochSec: Int?,
        ): AppResult<ChatMessage> {
            sentTextCalls.add(SentTextCall(chatId, text, replyToMessageId, disableNotification, scheduleDateEpochSec))
            val msg = ChatMessage(
                id = 100L + sentTextCalls.size,
                chatId = chatId,
                senderId = 1L,
                senderName = "You",
                isOutgoing = true,
                dateEpochSec = 1_700_000_000,
                body = MessageBody.Text(text),
            )
            return AppResult.Success(msg)
        }
        override suspend fun sendPhotoMessage(chatId: Long, localPath: String, caption: String, width: Int, height: Int, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendDocumentMessage(chatId: Long, localPath: String, caption: String, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendVoiceMessage(chatId: Long, localPath: String, durationSec: Int, waveform: ByteArray, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendStickerMessage(chatId: Long, fileId: Int, width: Int, height: Int, emoji: String, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun sendAnimationMessage(chatId: Long, fileId: Int, width: Int, height: Int, durationSec: Int, replyToMessageId: Long?): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Unsupported")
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
        override suspend fun translateText(text: String, toLanguageCode: String): AppResult<String> =
            AppResult.Success("$translatePrefix$text")
        override suspend fun getMessageLink(chatId: Long, messageId: Long): AppResult<String> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun getMessageThread(chatId: Long, messageId: Long): AppResult<MessageThreadSession> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun getMessageThreadHistory(chatId: Long, messageId: Long, fromMessageId: Long, limit: Int): AppResult<List<ChatMessage>> =
            AppResult.Success(emptyList())
        override suspend fun sendThreadTextMessage(threadChatId: Long, messageThreadId: Long, text: String): AppResult<ChatMessage> =
            AppResult.Error(code = -1, message = "Unsupported")
        override suspend fun getInstalledStickerPacks(): AppResult<List<StickerPackInfo>> = AppResult.Success(emptyList())
        override suspend fun getStickerPack(setId: Long): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun getRecentStickers(): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun searchStickers(query: String, limit: Int): AppResult<List<StickerItem>> = AppResult.Success(emptyList())
        override suspend fun setPollAnswer(chatId: Long, messageId: Long, optionIds: List<Int>): AppResult<Unit> {
            pollAnswerCalls.add(messageId to optionIds)
            return pollAnswerResult
        }
        override suspend fun getSavedAnimations(): AppResult<List<AnimationItem>> = AppResult.Success(emptyList())
        override fun observeEditHistory(chatId: Long, messageId: Long): Flow<List<MessageEditRevision>> = flowOf(emptyList())
        override fun observeVaultDeletedMessages(): Flow<List<VaultDeletedMessage>> = flowOf(emptyList())
        override fun observeVaultEditedMessages(): Flow<List<VaultEditedMessage>> = flowOf(emptyList())
    }

    private class FakeMediaRepository : MediaRepository {
        override fun observeFile(fileId: Int): Flow<MediaFile> = flowOf()
        override suspend fun downloadFile(fileId: Int, priority: Int): AppResult<MediaFile> =
            AppResult.Error(code = -1, message = "Unavailable")
        override suspend fun cancelDownload(fileId: Int): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun getLocalPathIfReady(fileId: Int): String? = null
    }

    private class FakeUserRepository : UserRepository {
        override val currentUser: StateFlow<UserProfile?> = MutableStateFlow(null)
        override suspend fun refreshCurrentUser(): AppResult<UserProfile> =
            AppResult.Error(code = -1, message = "No user")
        override fun observeUser(userId: Long): Flow<UserProfile?> = flowOf(null)
        override suspend fun getUser(userId: Long): AppResult<UserProfile> =
            AppResult.Error(code = -1, message = "No user")
        override suspend fun updateProfileName(firstName: String, lastName: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun updateBio(bio: String): AppResult<Unit> = AppResult.Success(Unit)
    }

    private class FakeSettingsRepository(
        initial: AppearanceSettings = AppearanceSettings(),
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
        override suspend fun updateAutoTranslateChats(enabled: Boolean) {
            _appearance.update { it.copy(autoTranslateChats = enabled) }
        }
        override suspend fun updateAutoCacheClear(interval: AutoCacheClearInterval) {}
        override suspend fun updateVideoNoteQuality(quality: VideoNoteQuality) {}
        override suspend fun setChatLocked(chatId: Long, locked: Boolean) {}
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

    private fun createViewModel(
        chat: ChatSummary,
        chatRepo: FakeChatRepository = FakeChatRepository(chat),
        msgRepo: FakeMessageRepository = FakeMessageRepository(),
        settingsRepo: FakeSettingsRepository = FakeSettingsRepository(),
    ): Triple<ChatViewModel, FakeChatRepository, FakeMessageRepository> {
        val vm = ChatViewModel(
            chatId = chat.id,
            chatRepository = chatRepo,
            messageRepository = msgRepo,
            mediaRepository = FakeMediaRepository(),
            userRepository = FakeUserRepository(),
            settingsRepository = settingsRepo,
            computeDispatcher = testDispatcher,
        )
        return Triple(vm, chatRepo, msgRepo)
    }

    @Test
    fun composerMentionTrigger_loadsMembersInGroupChatAndReplacesToken() = runTest(testDispatcher) {
        val group = ChatSummary(id = 77L, title = "Dev Group", kind = ChatKind.SUPERGROUP)
        val chatRepo = FakeChatRepository(group).apply {
            membersToReturn = listOf(
                ChatMemberInfo(userId = 1L, displayName = "Alice", username = "alice"),
                ChatMemberInfo(userId = 2L, displayName = "Bob", username = "bob"),
            )
        }
        val (vm, _, _) = createViewModel(group, chatRepo = chatRepo)
        advanceUntilIdle()

        vm.onComposerTextChanged("Hey @al")
        advanceUntilIdle()

        assertEquals("al", vm.uiState.value.activeMentionQuery)
        assertEquals(2, vm.uiState.value.mentionMembers.size)
        assertEquals(1, chatRepo.getChatMembersCalls)

        vm.selectMentionSuggestion("@alice")
        advanceUntilIdle()

        assertEquals("Hey @alice ", vm.uiState.value.composerText)
        assertNull(vm.uiState.value.activeMentionQuery)
    }

    @Test
    fun composerMentionTrigger_ignoredInPrivateChat() = runTest(testDispatcher) {
        val dm = ChatSummary(id = 12L, title = "Alice", kind = ChatKind.PRIVATE)
        val (vm, chatRepo, _) = createViewModel(dm)
        advanceUntilIdle()

        vm.onComposerTextChanged("Hello @al")
        advanceUntilIdle()

        assertNull(vm.uiState.value.activeMentionQuery)
        assertEquals(0, chatRepo.getChatMembersCalls)
    }

    @Test
    fun composerBotCommandTrigger_loadsCommandsAndReplacesToken() = runTest(testDispatcher) {
        val botChat = ChatSummary(id = 15L, title = "HelperBot", kind = ChatKind.PRIVATE, isBot = true)
        val chatRepo = FakeChatRepository(botChat).apply {
            botCommandsToReturn = listOf(
                BotCommandInfo(command = "start", description = "Start bot"),
                BotCommandInfo(command = "help", description = "Show help"),
            )
        }
        val (vm, _, _) = createViewModel(botChat, chatRepo = chatRepo)
        advanceUntilIdle()

        vm.onComposerTextChanged("/he")
        advanceUntilIdle()

        assertEquals("he", vm.uiState.value.activeBotCommandQuery)
        assertEquals(2, vm.uiState.value.botCommands.size)

        vm.selectBotCommandSuggestion("help")
        advanceUntilIdle()

        assertEquals("/help ", vm.uiState.value.composerText)
        assertNull(vm.uiState.value.activeBotCommandQuery)
    }

    @Test
    fun selectMentionAll_stripsTriggerAndInsertsPublicUsernames() = runTest(testDispatcher) {
        val group = ChatSummary(id = 88L, title = "Team", kind = ChatKind.SUPERGROUP)
        val chatRepo = FakeChatRepository(group).apply {
            membersToReturn = listOf(
                ChatMemberInfo(userId = 1L, displayName = "Alice", username = "alice"),
                ChatMemberInfo(userId = 2L, displayName = "NoUsername", username = null),
                ChatMemberInfo(userId = 3L, displayName = "Carol", username = "@carol"),
            )
        }
        val (vm, _, _) = createViewModel(group, chatRepo = chatRepo)
        advanceUntilIdle()

        vm.onComposerTextChanged("Ping @al")
        advanceUntilIdle()

        vm.selectMentionAll()
        advanceUntilIdle()

        assertEquals("Ping @alice @carol ", vm.uiState.value.composerText)
        assertNull(vm.uiState.value.activeMentionQuery)
    }

    @Test
    fun clearEdit_restoresDraftAndTriggersMemberAndBotCommandLoads() = runTest(testDispatcher) {
        val group = ChatSummary(id = 99L, title = "Ops", kind = ChatKind.SUPERGROUP, draftText = "/st")
        val chatRepo = FakeChatRepository(group).apply {
            botCommandsToReturn = listOf(BotCommandInfo(command = "status", description = "Status"))
        }
        val (vm, _, _) = createViewModel(group, chatRepo = chatRepo)
        advanceUntilIdle()

        val editableMsg = ChatMessage(
            id = 5L,
            chatId = 99L,
            senderId = 1L,
            senderName = "You",
            isOutgoing = true,
            dateEpochSec = 1_700_000_000,
            body = MessageBody.Text("Original"),
            canEdit = true,
        )
        vm.startEdit(editableMsg)
        advanceUntilIdle()
        assertEquals(0, chatRepo.getBotCommandsCalls)

        vm.clearEdit()
        advanceUntilIdle()

        assertEquals("/st", vm.uiState.value.composerText)
        assertEquals("st", vm.uiState.value.activeBotCommandQuery)
        assertEquals(1, chatRepo.getBotCommandsCalls)
        assertEquals(1, vm.uiState.value.botCommands.size)
    }

    @Test
    fun sendComposerMessage_forwardsSilentAndScheduleFlagsWithToasts() = runTest(testDispatcher) {
        val dm = ChatSummary(id = 21L, title = "Bob", kind = ChatKind.PRIVATE)
        val (vm, _, msgRepo) = createViewModel(dm)
        advanceUntilIdle()

        vm.onComposerTextChanged("Quiet hello")
        vm.sendComposerMessage(disableNotification = true)
        advanceUntilIdle()

        assertEquals(1, msgRepo.sentTextCalls.size)
        assertTrue(msgRepo.sentTextCalls[0].disableNotification)
        assertNull(msgRepo.sentTextCalls[0].scheduleDateEpochSec)
        assertEquals("Отправлено без звука", vm.uiState.value.toastMessage)

        vm.clearToast()
        vm.onComposerTextChanged("Scheduled hello")
        vm.sendComposerMessage(scheduleDateEpochSec = 1_800_000_000)
        advanceUntilIdle()

        assertEquals(2, msgRepo.sentTextCalls.size)
        assertFalse(msgRepo.sentTextCalls[1].disableNotification)
        assertEquals(1_800_000_000, msgRepo.sentTextCalls[1].scheduleDateEpochSec)
        assertEquals("Сообщение запланировано", vm.uiState.value.toastMessage)
    }

    @Test
    fun votePollAndRetractVote_forwardAnswersAndSurfaceError() = runTest(testDispatcher) {
        val group = ChatSummary(id = 33L, title = "Polls", kind = ChatKind.SUPERGROUP)
        val (vm, _, msgRepo) = createViewModel(group)
        advanceUntilIdle()

        vm.votePoll(messageId = 500L, optionIds = listOf(0, 2))
        vm.retractPollVote(messageId = 500L)
        advanceUntilIdle()

        assertEquals(
            listOf(500L to listOf(0, 2), 500L to emptyList()),
            msgRepo.pollAnswerCalls,
        )

        msgRepo.pollAnswerResult = AppResult.Error(code = 400, message = "Poll closed")
        vm.votePoll(messageId = 501L, optionIds = listOf(1))
        advanceUntilIdle()

        assertEquals("Poll closed", vm.uiState.value.errorMessage)
    }

    @Test
    fun translateChatMessages_translatesIncomingTextAndSupportsClearAndDismiss() = runTest(testDispatcher) {
        val dm = ChatSummary(id = 44L, title = "International", kind = ChatKind.PRIVATE)
        val msgRepo = FakeMessageRepository()
        msgRepo.messagesFlow.value = listOf(
            ChatMessage(
                id = 1L,
                chatId = 44L,
                senderId = 2L,
                senderName = "Peer",
                isOutgoing = false,
                dateEpochSec = 1_700_000_001,
                body = MessageBody.Text("Bonjour"),
            ),
            ChatMessage(
                id = 2L,
                chatId = 44L,
                senderId = 1L,
                senderName = "You",
                isOutgoing = true,
                dateEpochSec = 1_700_000_002,
                body = MessageBody.Text("My own message"),
            ),
        )
        val settingsRepo = FakeSettingsRepository(AppearanceSettings(autoTranslateChats = true))
        val (vm, _, _) = createViewModel(dm, msgRepo = msgRepo, settingsRepo = settingsRepo)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasTranslatableMessages)
        assertFalse(vm.uiState.value.isChatTranslated)

        vm.translateChatMessages()
        advanceUntilIdle()

        assertEquals("[TR] Bonjour", vm.uiState.value.translations[1L])
        assertNull(vm.uiState.value.translations[2L])
        assertTrue(vm.uiState.value.isChatTranslated)
        assertFalse(vm.uiState.value.isTranslatingChat)

        vm.clearAllTranslations()
        assertFalse(vm.uiState.value.isChatTranslated)

        vm.dismissTranslateBar()
        assertTrue(vm.uiState.value.isTranslateBarDismissed)
    }
}
