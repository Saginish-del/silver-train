package com.netzgram.feature.chat

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.netzgram.core.designsystem.BubbleGroupPosition
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.BotCommandInfo
import com.netzgram.core.model.ChatDeleteCapabilities
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMediaItem
import com.netzgram.core.model.ChatMemberInfo
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.GalleryMediaKind
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MediaType
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.MessageThreadSession
import com.netzgram.core.model.NetzSettingsRepository
import com.netzgram.core.model.PendingAttachment
import com.netzgram.core.model.StickerItem
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.UserRepository
import com.netzgram.core.model.toPlainText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
sealed interface ChatTimelineItem {
    val key: String
    val dateLabel: String

    @Immutable
    data class MessageRow(
        val message: ChatMessage,
        val formattedTime: String,
        val showSenderHeader: Boolean,
        val showSenderAvatar: Boolean,
        val groupPosition: BubbleGroupPosition = BubbleGroupPosition.SINGLE,
        override val dateLabel: String = "",
    ) : ChatTimelineItem {
        override val key: String = "msg_${message.id}"
    }

    @Immutable
    data class AlbumRow(
        val albumId: Long,
        val messages: List<ChatMessage>,
        val formattedTime: String,
        val showSenderHeader: Boolean,
        val showSenderAvatar: Boolean,
        val groupPosition: BubbleGroupPosition = BubbleGroupPosition.SINGLE,
        override val dateLabel: String = "",
    ) : ChatTimelineItem {
        override val key: String = "album_${albumId}_${messages.first().id}"
        val primaryMessage: ChatMessage get() = messages.first()
        val latestMessage: ChatMessage get() = messages.last()
    }

    @Immutable
    data class DateDivider(
        val id: String,
        val label: String,
    ) : ChatTimelineItem {
        override val key: String = id
        override val dateLabel: String get() = label
    }
}

@Immutable
data class ChatSearchState(
    val isActive: Boolean = false,
    val query: String = "",
    val selectedMember: ChatMemberInfo? = null,
    val results: List<ChatMessage> = emptyList(),
    val currentResultIndex: Int = 0,
    val isSearching: Boolean = false,
    val isMemberPickerOpen: Boolean = false,
    val memberQuery: String = "",
    val members: List<ChatMemberInfo> = emptyList(),
    val isLoadingMembers: Boolean = false,
)

@Immutable
data class CommentsSheetState(
    val postMessage: ChatMessage,
    val session: MessageThreadSession? = null,
    val comments: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = true,
    val isSending: Boolean = false,
    val errorMessage: String? = null,
)

@Immutable
data class MessageDetailsState(
    val message: ChatMessage,
    val link: String? = null,
    val isLoadingLink: Boolean = true,
)

@Immutable
data class ForwardSheetState(
    val messageIds: List<Long>,
    val hideSenderDefault: Boolean = false,
    val isForwarding: Boolean = false,
)

@Immutable
data class ScrollRequest(
    val targetMessageId: Long,
    val highlight: Boolean = true,
    val fallbackToOldest: Boolean = false,
    val token: Long = System.nanoTime(),
)

@Immutable
data class ChatUiState(
    val chat: ChatSummary? = null,
    val peerUser: UserProfile? = null,
    val avatarPath: String? = null,
    val senderAvatars: Map<Long, String> = emptyMap(),
    val appearance: AppearanceSettings = AppearanceSettings(),
    val messages: List<ChatMessage> = emptyList(),
    val timelineItems: List<ChatTimelineItem> = emptyList(),
    val galleryMediaItems: List<ChatMediaItem> = emptyList(),
    val activeGalleryIndex: Int? = null,
    val isInitialLoading: Boolean = true,
    val isLoadingOlder: Boolean = false,
    val reachedHistoryStart: Boolean = false,
    val isSending: Boolean = false,
    val composerText: String = "",
    val replyTarget: ChatMessage? = null,
    val editingMessage: ChatMessage? = null,
    val pendingAttachment: PendingAttachment? = null,
    val editHistoryMessage: ChatMessage? = null,
    val editHistoryRevisions: List<MessageEditRevision> = emptyList(),
    val pinnedMessages: List<ChatMessage> = emptyList(),
    val currentPinnedIndex: Int = 0,
    val selectedMessageIds: Set<Long> = emptySet(),
    val forwardSheet: ForwardSheetState? = null,
    val commentsSheet: CommentsSheetState? = null,
    val messageDetails: MessageDetailsState? = null,
    val searchState: ChatSearchState = ChatSearchState(),
    val translations: Map<Long, String> = emptyMap(),
    val translatingMessageIds: Set<Long> = emptySet(),
    val isTranslatingChat: Boolean = false,
    val isTranslateBarDismissed: Boolean = false,
    val mentionMembers: List<ChatMemberInfo> = emptyList(),
    val botCommands: List<BotCommandInfo> = emptyList(),
    val activeMentionQuery: String? = null,
    val activeBotCommandQuery: String? = null,
    val pendingScrollRequest: ScrollRequest? = null,
    val isSavedMessages: Boolean = false,
    val deleteCapabilities: ChatDeleteCapabilities? = null,
    val isDeletingChat: Boolean = false,
    val chatDeleted: Boolean = false,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
) {
    val isSelectionMode: Boolean
        get() = selectedMessageIds.isNotEmpty()

    val hasTranslatableMessages: Boolean
        get() = messages.any { !it.isOutgoing && it.body.toPlainText().isNotBlank() }

    val isChatTranslated: Boolean
        get() = translations.isNotEmpty()

    val pinnedMessageIds: Set<Long>
        get() = pinnedMessages.mapTo(HashSet()) { it.id }

    val activePinnedMessage: ChatMessage?
        get() = pinnedMessages.getOrNull(currentPinnedIndex.coerceIn(0, (pinnedMessages.size - 1).coerceAtLeast(0)))
}

class ChatViewModel(
    private val chatId: Long,
    private val chatRepository: ChatRepository,
    internal val messageRepository: MessageRepository,
    private val mediaRepository: MediaRepository,
    private val userRepository: UserRepository,
    private val settingsRepository: NetzSettingsRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState(appearance = settingsRepository.appearance.value))
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    val availableChats: StateFlow<List<ChatSummary>>
        get() = chatRepository.chats

    private var observedPeerUserId: Long? = null
    private var peerObserverJob: Job? = null
    private var observedAvatarFileId: Int? = null
    private var avatarObserverJob: Job? = null
    private var editHistoryJob: Job? = null
    private var timelineJob: Job? = null
    private var lastTimelineChatKind: ChatKind? = null
    private var lastTimelineShowSeconds: Boolean = settingsRepository.appearance.value.showTimeWithSeconds
    private var typingStopJob: Job? = null
    private var draftSaveJob: Job? = null
    private var searchJob: Job? = null
    private var memberSearchJob: Job? = null
    private var commentsJob: Job? = null
    private var detailsLinkJob: Job? = null
    private var mentionMembersLoadJob: Job? = null
    private var botCommandsLoadJob: Job? = null
    private var mentionAllJob: Job? = null
    private var jumpToMessageJob: Job? = null
    private var translateChatJob: Job? = null
    private var deleteCapabilitiesJob: Job? = null
    private val deleteHelper = ChatDeleteHelper(
        chatId = chatId,
        chatRepository = chatRepository,
        settingsRepository = settingsRepository,
    )
    private var hasLoadedMentionMembers = false
    private var hasLoadedBotCommands = false
    private var isTypingActive = false
    private var draftInitialized = false
    private var lastSavedDraftText: String? = null
    private var lastSavedDraftReplyId: Long? = null
    private val markedReadIds = mutableSetOf<Long>()
    private val observedSenderIds = mutableSetOf<Long>()
    private val senderAvatarJobs = mutableMapOf<Long, Job>()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        observeAppearance()
        observeCurrentUser()
        observeChat()
        observeMessages()
        openAndLoadInitial()
    }

    private fun observeCurrentUser() {
        viewModelScope.launch {
            userRepository.currentUser.collect { currentUser ->
                val currentUserId = currentUser?.id
                _uiState.update { state ->
                    val chat = state.chat
                    val isSaved = chat != null &&
                        chat.kind == ChatKind.PRIVATE &&
                        currentUserId != null &&
                        chat.peerUserId == currentUserId
                    if (state.isSavedMessages == isSaved) state else state.copy(isSavedMessages = isSaved)
                }
            }
        }
    }

    private fun observeAppearance() {
        viewModelScope.launch {
            settingsRepository.appearance.collect { appearance ->
                val showSecondsChanged = appearance.showTimeWithSeconds != lastTimelineShowSeconds
                _uiState.update { it.copy(appearance = appearance) }
                if (showSecondsChanged && _uiState.value.messages.isNotEmpty()) {
                    rebuildTimeline(
                        messages = _uiState.value.messages,
                        chatKind = _uiState.value.chat?.kind,
                        showTimeWithSeconds = appearance.showTimeWithSeconds,
                    )
                } else {
                    lastTimelineShowSeconds = appearance.showTimeWithSeconds
                }
            }
        }
    }

    private fun openAndLoadInitial() {
        viewModelScope.launch {
            chatRepository.openChat(chatId)

            when (val chatResult = chatRepository.getChat(chatId)) {
                is AppResult.Success -> {
                    val summary = chatResult.data
                    val myUserId = userRepository.currentUser.value?.id
                    _uiState.update { state ->
                        val effectiveChat = state.chat ?: summary
                        state.copy(
                            chat = effectiveChat,
                            isSavedMessages = effectiveChat.kind == ChatKind.PRIVATE &&
                                myUserId != null &&
                                effectiveChat.peerUserId == myUserId,
                        )
                    }
                    maybeInitializeDraft(summary)
                    val effectiveKind = _uiState.value.chat?.kind
                    if (effectiveKind != lastTimelineChatKind && _uiState.value.messages.isNotEmpty()) {
                        rebuildTimeline(
                            messages = _uiState.value.messages,
                            chatKind = effectiveKind,
                            showTimeWithSeconds = _uiState.value.appearance.showTimeWithSeconds,
                        )
                    }
                    maybeObservePeerUser(summary.peerUserId)
                    maybeObserveAvatar(_uiState.value.peerUser?.avatar ?: summary.avatar)
                }
                is AppResult.Error -> {
                    if (_uiState.value.chat == null) {
                        _uiState.update { it.copy(errorMessage = chatResult.message) }
                    }
                }
            }

            launch { loadPinnedMessages() }

            when (val historyResult = messageRepository.loadHistory(chatId, fromMessageId = 0L, limit = HISTORY_PAGE_SIZE)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isInitialLoading = false,
                            reachedHistoryStart = historyResult.data <= 0 && state.messages.isEmpty(),
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            isInitialLoading = false,
                            errorMessage = historyResult.message,
                        )
                    }
                }
            }
        }
    }

    private fun maybeInitializeDraft(summary: ChatSummary) {
        if (draftInitialized) return
        val incomingDraft = summary.draftText?.takeIf { it.isNotBlank() }
        draftInitialized = true
        lastSavedDraftText = incomingDraft
        if (incomingDraft != null && _uiState.value.composerText.isEmpty() && _uiState.value.editingMessage == null) {
            _uiState.update { it.copy(composerText = incomingDraft) }
        }
    }

    private fun observeChat() {
        viewModelScope.launch {
            chatRepository.observeChat(chatId).collect { summary ->
                if (summary != null) {
                    val previousKind = _uiState.value.chat?.kind
                    val myUserId = userRepository.currentUser.value?.id
                    _uiState.update {
                        it.copy(
                            chat = summary,
                            isSavedMessages = summary.kind == ChatKind.PRIVATE &&
                                myUserId != null &&
                                summary.peerUserId == myUserId,
                        )
                    }
                    maybeInitializeDraft(summary)
                    if (summary.kind != previousKind && _uiState.value.messages.isNotEmpty()) {
                        rebuildTimeline(
                            messages = _uiState.value.messages,
                            chatKind = summary.kind,
                            showTimeWithSeconds = _uiState.value.appearance.showTimeWithSeconds,
                        )
                    }
                    maybeObservePeerUser(summary.peerUserId)
                    val preferredAvatar = _uiState.value.peerUser?.avatar ?: summary.avatar
                    maybeObserveAvatar(preferredAvatar)
                    if (isGroupChatKind(summary.kind)) {
                        observeSenderAvatarsForMessages(_uiState.value.messages)
                    }
                }
            }
        }
    }

    private fun observeMessages() {
        viewModelScope.launch {
            messageRepository.observeMessages(chatId)
                .distinctUntilChanged()
                .collect { list ->
                    val chatKind = _uiState.value.chat?.kind
                    val showSeconds = _uiState.value.appearance.showTimeWithSeconds
                    val computed = withContext(computeDispatcher) {
                        val sorted = list.sortedWith(
                            compareBy<ChatMessage> { it.dateEpochSec }.thenBy { it.id },
                        )
                        val timeline = buildReversedTimelineItems(sorted, chatKind, showSeconds)
                        val gallery = buildGalleryMediaItems(sorted)
                        Triple(sorted, timeline, gallery)
                    }
                    val (sorted, timeline, gallery) = computed
                    lastTimelineChatKind = chatKind
                    lastTimelineShowSeconds = showSeconds
                    _uiState.update { state ->
                        val updatedActiveGallery = state.activeGalleryIndex?.let { currentIdx ->
                            if (gallery.isEmpty()) null else currentIdx.coerceIn(0, gallery.lastIndex)
                        }
                        state.copy(
                            messages = sorted,
                            timelineItems = timeline,
                            galleryMediaItems = gallery,
                            activeGalleryIndex = updatedActiveGallery,
                            isInitialLoading = if (sorted.isNotEmpty()) false else state.isInitialLoading,
                            editHistoryMessage = state.editHistoryMessage?.let { current ->
                                sorted.find { it.id == current.id } ?: current
                            },
                            messageDetails = state.messageDetails?.let { current ->
                                val fresh = sorted.find { it.id == current.message.id }
                                if (fresh != null) current.copy(message = fresh) else current
                            },
                        )
                    }
                    if (isGroupChatKind(chatKind)) {
                        observeSenderAvatarsForMessages(sorted)
                    }
                }
        }
    }

    private fun rebuildTimeline(
        messages: List<ChatMessage>,
        chatKind: ChatKind?,
        showTimeWithSeconds: Boolean,
    ) {
        timelineJob?.cancel()
        timelineJob = viewModelScope.launch {
            val timeline = withContext(computeDispatcher) {
                buildReversedTimelineItems(messages, chatKind, showTimeWithSeconds)
            }
            lastTimelineChatKind = chatKind
            lastTimelineShowSeconds = showTimeWithSeconds
            _uiState.update { state ->
                state.copy(timelineItems = timeline)
            }
        }
    }

    private fun maybeObservePeerUser(peerUserId: Long?) {
        if (peerUserId == null || peerUserId <= 0L || peerUserId == observedPeerUserId) return
        observedPeerUserId = peerUserId
        peerObserverJob?.cancel()
        peerObserverJob = viewModelScope.launch {
            launch { userRepository.getUser(peerUserId) }
            userRepository.observeUser(peerUserId).collect { profile ->
                if (profile != null) {
                    _uiState.update { it.copy(peerUser = profile) }
                    val preferredAvatar = profile.avatar ?: _uiState.value.chat?.avatar
                    maybeObserveAvatar(preferredAvatar)
                }
            }
        }
    }

    private fun maybeObserveAvatar(avatar: MediaFile?) {
        val validInitialPath = avatar?.localPath
            ?.takeIf { it.isNotBlank() }
            ?.takeIf { File(it).exists() && File(it).length() > 0L }
        if (validInitialPath != null) {
            _uiState.update { it.copy(avatarPath = validInitialPath) }
        }

        val fileId = avatar?.fileId ?: return
        if (fileId <= 0 || fileId == observedAvatarFileId) return
        observedAvatarFileId = fileId
        avatarObserverJob?.cancel()
        avatarObserverJob = viewModelScope.launch {
            mediaRepository.getLocalPathIfReady(fileId)?.let { readyPath ->
                if (File(readyPath).exists() && File(readyPath).length() > 0L) {
                    _uiState.update { it.copy(avatarPath = readyPath) }
                }
            }
            if (avatar.canBeDownloaded && !avatar.isDownloaded && !avatar.isDownloading) {
                launch { mediaRepository.downloadFile(fileId, priority = 8) }
            }
            mediaRepository.observeFile(fileId).collect { file ->
                val validPath = file.localPath
                    ?.takeIf { it.isNotBlank() && file.isDownloaded }
                    ?.takeIf { File(it).exists() && File(it).length() > 0L }
                if (validPath != null) {
                    _uiState.update { it.copy(avatarPath = validPath) }
                } else if (file.canBeDownloaded && !file.isDownloading && !file.isDownloaded) {
                    mediaRepository.downloadFile(fileId, priority = 8)
                }
            }
        }
    }

    private fun observeSenderAvatarsForMessages(messages: List<ChatMessage>) {
        messages.asSequence()
            .filter { !it.isOutgoing && it.senderId > 0L }
            .map { it.senderId }
            .distinct()
            .forEach { senderId ->
                if (!observedSenderIds.add(senderId)) return@forEach
                viewModelScope.launch {
                    launch { userRepository.getUser(senderId) }
                    userRepository.observeUser(senderId).collect { profile ->
                        val avatar = profile?.avatar ?: return@collect
                        val initialPath = avatar.localPath
                            ?.takeIf { it.isNotBlank() }
                            ?.takeIf { File(it).exists() && File(it).length() > 0L }
                        if (initialPath != null) {
                            _uiState.update { state ->
                                if (state.senderAvatars[senderId] == initialPath) state
                                else state.copy(senderAvatars = state.senderAvatars + (senderId to initialPath))
                            }
                        }
                        val fileId = avatar.fileId
                        if (fileId <= 0 || senderAvatarJobs.containsKey(senderId)) return@collect
                        senderAvatarJobs[senderId] = viewModelScope.launch {
                            mediaRepository.getLocalPathIfReady(fileId)?.let { readyPath ->
                                if (File(readyPath).exists() && File(readyPath).length() > 0L) {
                                    _uiState.update { state ->
                                        state.copy(senderAvatars = state.senderAvatars + (senderId to readyPath))
                                    }
                                }
                            }
                            if (avatar.canBeDownloaded && !avatar.isDownloaded && !avatar.isDownloading) {
                                launch { mediaRepository.downloadFile(fileId, priority = 4) }
                            }
                            mediaRepository.observeFile(fileId).collect { file ->
                                val validPath = file.localPath
                                    ?.takeIf { it.isNotBlank() && file.isDownloaded }
                                    ?.takeIf { File(it).exists() && File(it).length() > 0L }
                                if (validPath != null) {
                                    _uiState.update { state ->
                                        if (state.senderAvatars[senderId] == validPath) state
                                        else state.copy(senderAvatars = state.senderAvatars + (senderId to validPath))
                                    }
                                } else if (file.canBeDownloaded && !file.isDownloading && !file.isDownloaded) {
                                    mediaRepository.downloadFile(fileId, priority = 4)
                                }
                            }
                        }
                    }
                }
            }
    }

    private fun isGroupChatKind(kind: ChatKind?): Boolean =
        kind == ChatKind.BASIC_GROUP || kind == ChatKind.SUPERGROUP

    fun toggleMute() {
        val currentChat = _uiState.value.chat ?: return
        val previousMuted = currentChat.isMuted
        val nextMuted = !previousMuted
        _uiState.update { state ->
            state.copy(
                chat = state.chat?.copy(isMuted = nextMuted),
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            when (val result = chatRepository.toggleMuteChat(chatId, nextMuted)) {
                is AppResult.Success -> Unit
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            chat = state.chat?.copy(isMuted = previousMuted),
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun retryInitialLoad() {
        _uiState.update { it.copy(isInitialLoading = true, errorMessage = null, reachedHistoryStart = false) }
        openAndLoadInitial()
    }

    fun loadOlderMessages() {
        val currentState = _uiState.value
        if (currentState.isLoadingOlder || currentState.reachedHistoryStart || currentState.isInitialLoading) {
            return
        }
        val oldestId = currentState.messages
            .filter { it.id > 0L }
            .minByOrNull { it.id }
            ?.id
            ?: return

        _uiState.update { it.copy(isLoadingOlder = true) }
        viewModelScope.launch {
            when (val result = messageRepository.loadHistory(chatId, fromMessageId = oldestId, limit = HISTORY_PAGE_SIZE)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoadingOlder = false,
                            reachedHistoryStart = result.data <= 0,
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoadingOlder = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun onComposerTextChanged(text: String) {
        val isEditing = _uiState.value.editingMessage != null
        val chat = _uiState.value.chat
        val isGroup = isGroupChatKind(chat?.kind)
        val mentionQuery = if (!isEditing && isGroup) extractActiveMentionQuery(text) else null
        val botCommandQuery = if (!isEditing) extractActiveBotCommandQuery(text) else null

        _uiState.update {
            it.copy(
                composerText = text,
                activeMentionQuery = mentionQuery,
                activeBotCommandQuery = botCommandQuery,
            )
        }
        if (mentionQuery != null) {
            ensureMentionMembersLoaded()
        }
        if (botCommandQuery != null) {
            ensureBotCommandsLoaded()
        }
        if (isEditing) {
            stopTypingIfNeeded()
            return
        }

        scheduleDraftSave()

        if (text.isBlank()) {
            stopTypingIfNeeded()
            return
        }

        if (!isTypingActive) {
            isTypingActive = true
            viewModelScope.launch {
                messageRepository.sendTypingAction(chatId, true)
            }
        }

        typingStopJob?.cancel()
        typingStopJob = viewModelScope.launch {
            delay(TYPING_DEBOUNCE_MS)
            if (isTypingActive) {
                isTypingActive = false
                messageRepository.sendTypingAction(chatId, false)
            }
        }
    }

    fun insertEmoji(emoji: String) {
        if (emoji.isEmpty()) return
        onComposerTextChanged(_uiState.value.composerText + emoji)
    }

    fun insertText(addition: String) {
        if (addition.isEmpty()) return
        val current = _uiState.value.composerText
        val separator = if (current.isNotEmpty() && !current.endsWith(" ") && !current.endsWith("\n")) " " else ""
        onComposerTextChanged(current + separator + addition)
    }

    fun selectMentionSuggestion(mentionToken: String) {
        val updated = replaceTrailingToken(
            text = _uiState.value.composerText,
            trigger = '@',
            replacement = "$mentionToken ",
        )
        _uiState.update { it.copy(activeMentionQuery = null) }
        onComposerTextChanged(updated)
    }

    fun selectMentionAll() {
        val current = _uiState.value.composerText
        val withoutTrigger = replaceTrailingToken(
            text = current,
            trigger = '@',
            replacement = "",
        ).trimEnd()
        _uiState.update {
            it.copy(
                composerText = withoutTrigger,
                activeMentionQuery = null,
            )
        }
        scheduleDraftSave()
        if (withoutTrigger.isBlank()) {
            stopTypingIfNeeded()
        }
        mentionAllGroupMembers()
    }

    fun selectBotCommandSuggestion(command: String) {
        val normalized = if (command.startsWith("/")) command else "/$command"
        val updated = replaceTrailingToken(
            text = _uiState.value.composerText,
            trigger = '/',
            replacement = "$normalized ",
        )
        _uiState.update { it.copy(activeBotCommandQuery = null) }
        onComposerTextChanged(updated)
    }

    private fun ensureMentionMembersLoaded() {
        if (hasLoadedMentionMembers || mentionMembersLoadJob?.isActive == true) return
        mentionMembersLoadJob = viewModelScope.launch {
            when (val result = chatRepository.getChatMembers(chatId, query = "", limit = 50)) {
                is AppResult.Success -> {
                    hasLoadedMentionMembers = true
                    _uiState.update { it.copy(mentionMembers = result.data) }
                }
                is AppResult.Error -> Unit
            }
        }
    }

    private fun ensureBotCommandsLoaded() {
        if (hasLoadedBotCommands || botCommandsLoadJob?.isActive == true) return
        botCommandsLoadJob = viewModelScope.launch {
            when (val result = chatRepository.getBotCommands(chatId)) {
                is AppResult.Success -> {
                    hasLoadedBotCommands = true
                    _uiState.update { it.copy(botCommands = result.data) }
                }
                is AppResult.Error -> Unit
            }
        }
    }

    private fun scheduleDraftSave() {
        val canSend = _uiState.value.chat?.canSendMessages ?: (_uiState.value.chat?.kind != ChatKind.CHANNEL)
        if (!canSend || _uiState.value.editingMessage != null) return
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(DRAFT_DEBOUNCE_MS)
            persistCurrentDraft()
        }
    }

    private suspend fun persistCurrentDraft() {
        val state = _uiState.value
        if (state.editingMessage != null) return
        val normalized = state.composerText.takeIf { it.isNotBlank() }
        val replyId = if (normalized != null) state.replyTarget?.id else null
        if (normalized == lastSavedDraftText && replyId == lastSavedDraftReplyId) return
        lastSavedDraftText = normalized
        lastSavedDraftReplyId = replyId
        chatRepository.setChatDraft(chatId, normalized, replyId)
    }

    private fun clearPersistedDraftAsync() {
        draftSaveJob?.cancel()
        if (lastSavedDraftText != null || lastSavedDraftReplyId != null) {
            lastSavedDraftText = null
            lastSavedDraftReplyId = null
            viewModelScope.launch {
                chatRepository.setChatDraft(chatId, null, null)
            }
        }
    }

    private fun stopTypingIfNeeded() {
        typingStopJob?.cancel()
        if (isTypingActive) {
            isTypingActive = false
            viewModelScope.launch {
                messageRepository.sendTypingAction(chatId, false)
            }
        }
    }

    fun sendComposerMessage(
        disableNotification: Boolean = false,
        scheduleDateEpochSec: Int? = null,
    ) {
        val state = _uiState.value
        val text = state.composerText.trim()
        if (text.isEmpty() || state.isSending) return

        stopTypingIfNeeded()
        val editing = state.editingMessage
        if (editing != null) {
            _uiState.update { it.copy(isSending = true, errorMessage = null) }
            viewModelScope.launch {
                when (val result = messageRepository.editTextMessage(chatId, editing.id, text)) {
                    is AppResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isSending = false,
                                composerText = "",
                                editingMessage = null,
                            )
                        }
                    }
                    is AppResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isSending = false,
                                errorMessage = result.message,
                            )
                        }
                    }
                }
            }
            return
        }

        val replyToId = state.replyTarget?.id
        _uiState.update {
            it.copy(
                isSending = true,
                composerText = "",
                activeMentionQuery = null,
                activeBotCommandQuery = null,
                replyTarget = null,
                errorMessage = null,
            )
        }
        clearPersistedDraftAsync()
        viewModelScope.launch {
            when (
                val result = messageRepository.sendTextMessage(
                    chatId = chatId,
                    text = text,
                    replyToMessageId = replyToId,
                    disableNotification = disableNotification,
                    scheduleDateEpochSec = scheduleDateEpochSec,
                )
            ) {
                is AppResult.Success -> {
                    val toast = when {
                        scheduleDateEpochSec != null && scheduleDateEpochSec > 0 -> "Сообщение запланировано"
                        disableNotification -> "Отправлено без звука"
                        else -> null
                    }
                    _uiState.update {
                        it.copy(
                            isSending = false,
                            toastMessage = toast ?: it.toastMessage,
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { current ->
                        current.copy(
                            isSending = false,
                            composerText = if (current.composerText.isEmpty()) text else current.composerText,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun sendAttachment(attachment: PendingAttachment, caption: String) {
        val replyToId = _uiState.value.replyTarget?.id
        _uiState.update {
            it.copy(
                pendingAttachment = null,
                replyTarget = null,
                isSending = true,
                errorMessage = null,
            )
        }
        stopTypingIfNeeded()

        viewModelScope.launch {
            val result = if (attachment.type == MediaType.PHOTO) {
                messageRepository.sendPhotoMessage(
                    chatId = chatId,
                    localPath = attachment.localPath,
                    caption = caption,
                    width = attachment.width,
                    height = attachment.height,
                    replyToMessageId = replyToId,
                )
            } else {
                messageRepository.sendDocumentMessage(
                    chatId = chatId,
                    localPath = attachment.localPath,
                    caption = caption,
                    replyToMessageId = replyToId,
                )
            }
            when (result) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isSending = false) }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSending = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun sendVoiceMessage(
        localPath: String,
        durationSec: Int,
        waveform: ByteArray,
    ) {
        val replyToId = _uiState.value.replyTarget?.id
        _uiState.update {
            it.copy(
                replyTarget = null,
                isSending = true,
                errorMessage = null,
            )
        }
        stopTypingIfNeeded()

        viewModelScope.launch {
            when (
                val result = messageRepository.sendVoiceMessage(
                    chatId = chatId,
                    localPath = localPath,
                    durationSec = durationSec,
                    waveform = waveform,
                    replyToMessageId = replyToId,
                )
            ) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isSending = false) }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSending = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun sendSticker(sticker: StickerItem) {
        val replyToId = _uiState.value.replyTarget?.id
        _uiState.update {
            it.copy(
                replyTarget = null,
                editingMessage = null,
                isSending = true,
                errorMessage = null,
            )
        }
        stopTypingIfNeeded()
        viewModelScope.launch {
            when (
                val result = messageRepository.sendStickerMessage(
                    chatId = chatId,
                    fileId = sticker.file.fileId,
                    width = sticker.width,
                    height = sticker.height,
                    emoji = sticker.emoji,
                    replyToMessageId = replyToId,
                )
            ) {
                is AppResult.Success -> _uiState.update { it.copy(isSending = false) }
                is AppResult.Error -> _uiState.update {
                    it.copy(isSending = false, errorMessage = result.message)
                }
            }
        }
    }

    fun sendAnimation(animation: AnimationItem) {
        val replyToId = _uiState.value.replyTarget?.id
        _uiState.update {
            it.copy(
                replyTarget = null,
                editingMessage = null,
                isSending = true,
                errorMessage = null,
            )
        }
        stopTypingIfNeeded()
        viewModelScope.launch {
            when (
                val result = messageRepository.sendAnimationMessage(
                    chatId = chatId,
                    fileId = animation.file.fileId,
                    width = animation.width,
                    height = animation.height,
                    durationSec = animation.durationSec,
                    replyToMessageId = replyToId,
                )
            ) {
                is AppResult.Success -> _uiState.update { it.copy(isSending = false) }
                is AppResult.Error -> _uiState.update {
                    it.copy(isSending = false, errorMessage = result.message)
                }
            }
        }
    }

    fun toggleReaction(messageId: Long, emoji: String, currentlyChosen: Boolean) {
        viewModelScope.launch {
            when (val result = messageRepository.toggleReaction(chatId, messageId, emoji, currentlyChosen)) {
                is AppResult.Success -> Unit
                is AppResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.message) }
                }
            }
        }
    }

    fun votePoll(messageId: Long, optionIds: List<Int>) {
        if (optionIds.isEmpty()) return
        viewModelScope.launch {
            when (val result = messageRepository.setPollAnswer(chatId, messageId, optionIds)) {
                is AppResult.Success -> Unit
                is AppResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.message) }
                }
            }
        }
    }

    fun retractPollVote(messageId: Long) {
        viewModelScope.launch {
            when (val result = messageRepository.setPollAnswer(chatId, messageId, emptyList())) {
                is AppResult.Success -> Unit
                is AppResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.message) }
                }
            }
        }
    }

    fun openEditHistory(message: ChatMessage) {
        editHistoryJob?.cancel()
        _uiState.update {
            it.copy(
                editHistoryMessage = message,
                editHistoryRevisions = emptyList(),
            )
        }
        editHistoryJob = viewModelScope.launch {
            messageRepository.observeEditHistory(chatId, message.id)
                .distinctUntilChanged()
                .collect { revisions ->
                    _uiState.update { it.copy(editHistoryRevisions = revisions) }
                }
        }
    }

    fun dismissEditHistory() {
        editHistoryJob?.cancel()
        editHistoryJob = null
        _uiState.update {
            it.copy(
                editHistoryMessage = null,
                editHistoryRevisions = emptyList(),
            )
        }
    }

    fun deleteMessage(messageId: Long, revokeForAll: Boolean) {
        deleteMessages(listOf(messageId), revokeForAll)
    }

    fun deleteMessages(messageIds: List<Long>, revokeForAll: Boolean) {
        if (messageIds.isEmpty()) return
        val idSet = messageIds.toSet()
        viewModelScope.launch {
            when (val result = messageRepository.deleteMessages(chatId, messageIds, revokeForAll)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            replyTarget = state.replyTarget?.takeIf { it.id !in idSet },
                            editingMessage = state.editingMessage?.takeIf { it.id !in idSet },
                            selectedMessageIds = state.selectedMessageIds - idSet,
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.message) }
                }
            }
        }
    }

    fun markMessagesRead(messageIds: List<Long>) {
        val newIds = messageIds.filter { id -> id > 0L && markedReadIds.add(id) }
        if (newIds.isEmpty()) return
        viewModelScope.launch {
            messageRepository.markMessagesRead(chatId, newIds)
        }
    }

    fun startReply(message: ChatMessage) {
        _uiState.update {
            it.copy(
                replyTarget = message,
                editingMessage = null,
            )
        }
        scheduleDraftSave()
    }

    fun clearReply() {
        _uiState.update { it.copy(replyTarget = null) }
        scheduleDraftSave()
    }

    fun startEdit(message: ChatMessage) {
        val currentText = when (val body = message.body) {
            is MessageBody.Text -> body.text
            else -> return
        }
        stopTypingIfNeeded()
        draftSaveJob?.cancel()
        _uiState.update {
            it.copy(
                editingMessage = message,
                replyTarget = null,
                composerText = currentText,
                activeMentionQuery = null,
                activeBotCommandQuery = null,
            )
        }
    }

    fun clearEdit() {
        val restoredDraft = lastSavedDraftText.orEmpty()
        val isGroup = isGroupChatKind(_uiState.value.chat?.kind)
        val mentionQuery = if (isGroup) extractActiveMentionQuery(restoredDraft) else null
        val botCommandQuery = extractActiveBotCommandQuery(restoredDraft)
        _uiState.update {
            it.copy(
                editingMessage = null,
                composerText = restoredDraft,
                activeMentionQuery = mentionQuery,
                activeBotCommandQuery = botCommandQuery,
            )
        }
        if (mentionQuery != null) {
            ensureMentionMembersLoaded()
        }
        if (botCommandQuery != null) {
            ensureBotCommandsLoaded()
        }
    }

    fun setPendingAttachment(attachment: PendingAttachment?) {
        _uiState.update { it.copy(pendingAttachment = attachment) }
    }

    // --- Media Gallery ---

    fun openMediaGallery(messageId: Long) {
        val items = _uiState.value.galleryMediaItems
        val index = items.indexOfFirst { it.messageId == messageId }
        if (index >= 0) {
            _uiState.update { it.copy(activeGalleryIndex = index) }
        }
    }

    fun dismissMediaGallery() {
        _uiState.update { it.copy(activeGalleryIndex = null) }
    }

    // --- Multi-Select & Forwarding ---

    fun enterSelectionMode(messageIds: Collection<Long>) {
        if (messageIds.isEmpty()) return
        _uiState.update { state ->
            state.copy(selectedMessageIds = state.selectedMessageIds + messageIds)
        }
    }

    fun toggleSelection(messageIds: Collection<Long>) {
        if (messageIds.isEmpty()) return
        _uiState.update { state ->
            val allSelected = messageIds.all { it in state.selectedMessageIds }
            val updated = if (allSelected) {
                state.selectedMessageIds - messageIds.toSet()
            } else {
                state.selectedMessageIds + messageIds
            }
            state.copy(selectedMessageIds = updated)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedMessageIds = emptySet()) }
    }

    fun openForwardPicker(messageIds: Collection<Long>, hideSenderByDefault: Boolean = false) {
        if (messageIds.isEmpty()) return
        val orderMap = _uiState.value.messages.withIndex().associate { it.value.id to it.index }
        val sortedIds = messageIds.distinct().sortedBy { orderMap[it] ?: Int.MAX_VALUE }
        _uiState.update {
            it.copy(
                forwardSheet = ForwardSheetState(
                    messageIds = sortedIds,
                    hideSenderDefault = hideSenderByDefault,
                ),
            )
        }
    }

    fun dismissForwardPicker() {
        _uiState.update { it.copy(forwardSheet = null) }
    }

    fun forwardMessagesTo(targetChat: ChatSummary, sendCopy: Boolean) {
        val sheet = _uiState.value.forwardSheet ?: return
        if (sheet.isForwarding || sheet.messageIds.isEmpty()) return
        _uiState.update { it.copy(forwardSheet = sheet.copy(isForwarding = true), errorMessage = null) }
        viewModelScope.launch {
            when (
                val result = messageRepository.forwardMessages(
                    fromChatId = chatId,
                    toChatId = targetChat.id,
                    messageIds = sheet.messageIds,
                    sendCopy = sendCopy,
                )
            ) {
                is AppResult.Success -> {
                    val verb = if (sendCopy) "Отправлено как копия" else "Переслано"
                    _uiState.update {
                        it.copy(
                            forwardSheet = null,
                            selectedMessageIds = emptySet(),
                            toastMessage = "$verb в «${targetChat.title}»",
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            forwardSheet = sheet.copy(isForwarding = false),
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    // --- Channel Comments ---

    fun openComments(postMessage: ChatMessage) {
        commentsJob?.cancel()
        _uiState.update {
            it.copy(
                commentsSheet = CommentsSheetState(
                    postMessage = postMessage,
                    isLoading = true,
                ),
            )
        }
        commentsJob = viewModelScope.launch {
            val threadResult = messageRepository.getMessageThread(chatId, postMessage.id)
            val session = when (threadResult) {
                is AppResult.Success -> threadResult.data
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            commentsSheet = state.commentsSheet?.copy(
                                isLoading = false,
                                errorMessage = threadResult.message,
                            ),
                        )
                    }
                    return@launch
                }
            }

            _uiState.update { state ->
                state.copy(
                    commentsSheet = state.commentsSheet?.copy(session = session),
                )
            }

            when (
                val historyResult = messageRepository.getMessageThreadHistory(
                    chatId = chatId,
                    messageId = postMessage.id,
                    fromMessageId = 0L,
                    limit = HISTORY_PAGE_SIZE,
                )
            ) {
                is AppResult.Success -> {
                    val sorted = withContext(Dispatchers.Default) {
                        historyResult.data.sortedWith(
                            compareBy<ChatMessage> { it.dateEpochSec }.thenBy { it.id },
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            commentsSheet = state.commentsSheet?.copy(
                                comments = sorted,
                                isLoading = false,
                                errorMessage = null,
                            ),
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            commentsSheet = state.commentsSheet?.copy(
                                isLoading = false,
                                errorMessage = historyResult.message,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun reloadComments() {
        val post = _uiState.value.commentsSheet?.postMessage ?: return
        openComments(post)
    }

    fun sendComment(rawText: String) {
        val text = rawText.trim()
        val sheet = _uiState.value.commentsSheet ?: return
        val session = sheet.session ?: return
        if (text.isEmpty() || sheet.isSending) return

        _uiState.update { state ->
            state.copy(
                commentsSheet = state.commentsSheet?.copy(isSending = true, errorMessage = null),
            )
        }
        viewModelScope.launch {
            when (
                val result = messageRepository.sendThreadTextMessage(
                    threadChatId = session.threadChatId,
                    messageThreadId = session.messageThreadId,
                    text = text,
                )
            ) {
                is AppResult.Success -> {
                    val newComment = result.data
                    _uiState.update { state ->
                        val current = state.commentsSheet ?: return@update state
                        val updatedComments = (current.comments.filterNot { it.id == newComment.id } + newComment)
                            .sortedWith(compareBy<ChatMessage> { it.dateEpochSec }.thenBy { it.id })
                        state.copy(
                            commentsSheet = current.copy(
                                comments = updatedComments,
                                session = current.session?.copy(
                                    replyCount = maxOf(current.session.replyCount + 1, updatedComments.size),
                                ),
                                isSending = false,
                                errorMessage = null,
                            ),
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            commentsSheet = state.commentsSheet?.copy(
                                isSending = false,
                                errorMessage = result.message,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun dismissComments() {
        commentsJob?.cancel()
        commentsJob = null
        _uiState.update { it.copy(commentsSheet = null) }
    }

    // --- In-Chat Search + Group Member Filter ---

    fun openSearch(initialQuery: String = "") {
        _uiState.update { state ->
            state.copy(
                searchState = state.searchState.copy(
                    isActive = true,
                    query = initialQuery,
                ),
            )
        }
        if (initialQuery.isNotBlank()) {
            triggerInChatSearch(query = initialQuery, member = _uiState.value.searchState.selectedMember, immediate = true)
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        memberSearchJob?.cancel()
        _uiState.update { it.copy(searchState = ChatSearchState()) }
    }

    fun onSearchQueryChanged(query: String) {
        val member = _uiState.value.searchState.selectedMember
        _uiState.update { state ->
            state.copy(
                searchState = state.searchState.copy(
                    query = query,
                    currentResultIndex = 0,
                ),
            )
        }
        triggerInChatSearch(query = query, member = member, immediate = false)
    }

    private fun triggerInChatSearch(query: String, member: ChatMemberInfo?, immediate: Boolean) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty() && member == null) {
            _uiState.update { state ->
                state.copy(
                    searchState = state.searchState.copy(
                        results = emptyList(),
                        currentResultIndex = 0,
                        isSearching = false,
                    ),
                )
            }
            return
        }

        _uiState.update { state ->
            state.copy(searchState = state.searchState.copy(isSearching = true))
        }

        searchJob = viewModelScope.launch {
            if (!immediate) {
                delay(SEARCH_DEBOUNCE_MS)
            }
            when (
                val result = messageRepository.searchMessagesInChat(
                    chatId = chatId,
                    query = trimmed,
                    senderUserId = member?.userId,
                    limit = 50,
                )
            ) {
                is AppResult.Success -> {
                    val sorted = withContext(Dispatchers.Default) {
                        result.data.sortedWith(
                            compareByDescending<ChatMessage> { it.dateEpochSec }.thenByDescending { it.id },
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            searchState = state.searchState.copy(
                                results = sorted,
                                currentResultIndex = 0,
                                isSearching = false,
                            ),
                        )
                    }
                    sorted.firstOrNull()?.let { firstMatch ->
                        jumpToMessage(firstMatch.id, highlight = true)
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            searchState = state.searchState.copy(
                                results = emptyList(),
                                currentResultIndex = 0,
                                isSearching = false,
                            ),
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun navigateSearchResult(delta: Int) {
        val search = _uiState.value.searchState
        if (search.results.isEmpty()) return
        val nextIndex = (search.currentResultIndex + delta).coerceIn(0, search.results.lastIndex)
        if (nextIndex == search.currentResultIndex) return
        _uiState.update { state ->
            state.copy(searchState = state.searchState.copy(currentResultIndex = nextIndex))
        }
        val target = search.results[nextIndex]
        jumpToMessage(target.id, highlight = true)
    }

    fun openMemberFilterPicker() {
        _uiState.update { state ->
            state.copy(
                searchState = state.searchState.copy(
                    isMemberPickerOpen = true,
                    memberQuery = "",
                ),
            )
        }
        loadChatMembersForFilter("")
    }

    fun closeMemberFilterPicker() {
        memberSearchJob?.cancel()
        _uiState.update { state ->
            state.copy(searchState = state.searchState.copy(isMemberPickerOpen = false))
        }
    }

    fun onMemberFilterQueryChanged(query: String) {
        _uiState.update { state ->
            state.copy(searchState = state.searchState.copy(memberQuery = query))
        }
        loadChatMembersForFilter(query)
    }

    private fun loadChatMembersForFilter(query: String) {
        memberSearchJob?.cancel()
        _uiState.update { state ->
            state.copy(searchState = state.searchState.copy(isLoadingMembers = true))
        }
        memberSearchJob = viewModelScope.launch {
            if (query.isNotBlank()) {
                delay(250L)
            }
            when (val result = chatRepository.getChatMembers(chatId, query = query.trim(), limit = 50)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            searchState = state.searchState.copy(
                                members = result.data,
                                isLoadingMembers = false,
                            ),
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            searchState = state.searchState.copy(isLoadingMembers = false),
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun selectMemberFilter(member: ChatMemberInfo) {
        val currentQuery = _uiState.value.searchState.query
        _uiState.update { state ->
            state.copy(
                searchState = state.searchState.copy(
                    selectedMember = member,
                    isMemberPickerOpen = false,
                    currentResultIndex = 0,
                ),
            )
        }
        triggerInChatSearch(query = currentQuery, member = member, immediate = true)
    }

    fun clearMemberFilter() {
        val currentQuery = _uiState.value.searchState.query
        _uiState.update { state ->
            state.copy(
                searchState = state.searchState.copy(
                    selectedMember = null,
                    currentResultIndex = 0,
                ),
            )
        }
        triggerInChatSearch(query = currentQuery, member = null, immediate = true)
    }

    // --- Pinned Messages ---

    fun loadPinnedMessages() {
        viewModelScope.launch {
            when (val result = messageRepository.getPinnedMessages(chatId, limit = 20)) {
                is AppResult.Success -> {
                    val sorted = withContext(Dispatchers.Default) {
                        result.data.sortedWith(
                            compareByDescending<ChatMessage> { it.dateEpochSec }.thenByDescending { it.id },
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            pinnedMessages = sorted,
                            currentPinnedIndex = 0,
                        )
                    }
                }
                is AppResult.Error -> Unit
            }
        }
    }

    fun onPinnedBannerClick() {
        val pinned = _uiState.value.pinnedMessages
        if (pinned.isEmpty()) return
        val currentIndex = _uiState.value.currentPinnedIndex.coerceIn(0, pinned.lastIndex)
        val target = pinned[currentIndex]
        jumpToMessage(target.id, highlight = true)
        if (pinned.size > 1) {
            val nextIndex = (currentIndex + 1) % pinned.size
            _uiState.update { it.copy(currentPinnedIndex = nextIndex) }
        }
    }

    fun pinMessage(messageId: Long) {
        viewModelScope.launch {
            when (val result = messageRepository.pinMessage(chatId, messageId, disableNotification = true)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(toastMessage = "Сообщение закреплено") }
                    loadPinnedMessages()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.message) }
                }
            }
        }
    }

    fun unpinMessage(messageId: Long) {
        viewModelScope.launch {
            when (val result = messageRepository.unpinMessage(chatId, messageId)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            pinnedMessages = state.pinnedMessages.filterNot { it.id == messageId },
                            currentPinnedIndex = 0,
                            toastMessage = "Сообщение откреплено",
                        )
                    }
                    loadPinnedMessages()
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.message) }
                }
            }
        }
    }

    // --- Translator ---

    fun translateMessage(message: ChatMessage) {
        val plainText = message.body.toPlainText().trim()
        if (plainText.isEmpty()) return
        if (message.id in _uiState.value.translatingMessageIds) return

        val targetLang = Locale.getDefault().language.ifBlank { "ru" }
        _uiState.update { state ->
            state.copy(translatingMessageIds = state.translatingMessageIds + message.id)
        }
        viewModelScope.launch {
            when (val result = messageRepository.translateText(plainText, targetLang)) {
                is AppResult.Success -> {
                    val translated = result.data.trim()
                    _uiState.update { state ->
                        state.copy(
                            translatingMessageIds = state.translatingMessageIds - message.id,
                            translations = if (translated.isNotEmpty()) {
                                state.translations + (message.id to translated)
                            } else {
                                state.translations
                            },
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            translatingMessageIds = state.translatingMessageIds - message.id,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun dismissTranslation(messageId: Long) {
        _uiState.update { state ->
            state.copy(translations = state.translations - messageId)
        }
    }

    fun translateChatMessages() {
        if (_uiState.value.isTranslatingChat) return
        val existing = _uiState.value.translations
        val candidates = _uiState.value.messages
            .asReversed()
            .filter { !it.isOutgoing && it.id !in existing && it.body.toPlainText().isNotBlank() }
            .take(AUTO_TRANSLATE_BATCH_LIMIT)
        if (candidates.isEmpty()) return

        val targetLang = Locale.getDefault().language.ifBlank { "ru" }
        translateChatJob?.cancel()
        translateChatJob = viewModelScope.launch {
            _uiState.update { it.copy(isTranslatingChat = true) }
            var translatedAny = false
            var lastError: String? = null
            try {
                for (msg in candidates) {
                    val plainText = msg.body.toPlainText().trim()
                    if (plainText.isEmpty()) continue
                    _uiState.update { it.copy(translatingMessageIds = it.translatingMessageIds + msg.id) }
                    when (val result = messageRepository.translateText(plainText, targetLang)) {
                        is AppResult.Success -> {
                            val translated = result.data.trim()
                            if (translated.isNotEmpty()) {
                                translatedAny = true
                            }
                            _uiState.update { state ->
                                state.copy(
                                    translatingMessageIds = state.translatingMessageIds - msg.id,
                                    translations = if (translated.isNotEmpty()) {
                                        state.translations + (msg.id to translated)
                                    } else {
                                        state.translations
                                    },
                                )
                            }
                        }
                        is AppResult.Error -> {
                            lastError = result.message
                            _uiState.update { state ->
                                state.copy(translatingMessageIds = state.translatingMessageIds - msg.id)
                            }
                        }
                    }
                }
                if (!translatedAny && !lastError.isNullOrBlank()) {
                    _uiState.update { it.copy(errorMessage = lastError) }
                }
            } finally {
                _uiState.update { state ->
                    state.copy(
                        isTranslatingChat = false,
                        translatingMessageIds = state.translatingMessageIds - candidates.map { it.id }.toSet(),
                    )
                }
            }
        }
    }

    fun clearAllTranslations() {
        translateChatJob?.cancel()
        translateChatJob = null
        _uiState.update {
            it.copy(
                translations = emptyMap(),
                translatingMessageIds = emptySet(),
                isTranslatingChat = false,
            )
        }
    }

    fun dismissTranslateBar() {
        translateChatJob?.cancel()
        translateChatJob = null
        _uiState.update {
            it.copy(
                isTranslateBarDismissed = true,
                isTranslatingChat = false,
            )
        }
    }

    // --- Message Details ---

    fun openMessageDetails(message: ChatMessage) {
        detailsLinkJob?.cancel()
        _uiState.update {
            it.copy(
                messageDetails = MessageDetailsState(
                    message = message,
                    link = null,
                    isLoadingLink = true,
                ),
            )
        }
        detailsLinkJob = viewModelScope.launch {
            val link = when (val result = messageRepository.getMessageLink(chatId, message.id)) {
                is AppResult.Success -> result.data.takeIf { it.isNotBlank() }
                is AppResult.Error -> null
            }
            _uiState.update { state ->
                val current = state.messageDetails
                if (current != null && current.message.id == message.id) {
                    state.copy(
                        messageDetails = current.copy(
                            link = link,
                            isLoadingLink = false,
                        ),
                    )
                } else {
                    state
                }
            }
        }
    }

    fun dismissMessageDetails() {
        detailsLinkJob?.cancel()
        detailsLinkJob = null
        _uiState.update { it.copy(messageDetails = null) }
    }

    // --- Quick Actions (Jump to First, Mention All) ---

    fun jumpToFirstMessage() {
        viewModelScope.launch {
            when (val result = messageRepository.getFirstMessageId(chatId)) {
                is AppResult.Success -> {
                    val firstId = result.data
                    if (firstId != null && firstId > 0L) {
                        jumpToMessage(firstId, highlight = true, fallbackToOldest = true)
                    } else {
                        _uiState.update { it.copy(toastMessage = "Более ранних сообщений нет") }
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.message) }
                }
            }
        }
    }

    fun mentionAllGroupMembers() {
        mentionAllJob?.cancel()
        mentionAllJob = viewModelScope.launch {
            when (val result = chatRepository.getChatMembers(chatId, query = "", limit = 50)) {
                is AppResult.Success -> {
                    val mentions = result.data
                        .mapNotNull { member ->
                            member.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                        }
                        .distinct()
                    if (mentions.isEmpty()) {
                        _uiState.update { it.copy(toastMessage = "Нет участников с публичными @именами") }
                    } else {
                        insertText(mentions.joinToString(" ") + " ")
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.message) }
                }
            }
        }
    }

    fun jumpToMessage(
        messageId: Long,
        highlight: Boolean = true,
        fallbackToOldest: Boolean = false,
    ) {
        jumpToMessageJob?.cancel()
        val request = ScrollRequest(
            targetMessageId = messageId,
            highlight = highlight,
            fallbackToOldest = false,
        )
        val alreadyLoaded = _uiState.value.messages.any { it.id == messageId }
        if (alreadyLoaded) {
            _uiState.update { it.copy(pendingScrollRequest = request) }
            return
        }

        _uiState.update { it.copy(pendingScrollRequest = request) }
        jumpToMessageJob = viewModelScope.launch {
            messageRepository.loadHistory(chatId, fromMessageId = messageId + 1L, limit = HISTORY_PAGE_SIZE)
            delay(180L)
            if (_uiState.value.messages.none { it.id == messageId }) {
                messageRepository.loadHistory(chatId, fromMessageId = messageId, limit = HISTORY_PAGE_SIZE)
                delay(180L)
                if (_uiState.value.messages.none { it.id == messageId }) {
                    _uiState.update { state ->
                        if (state.pendingScrollRequest?.token == request.token) {
                            if (fallbackToOldest) {
                                state.copy(
                                    pendingScrollRequest = request.copy(
                                        fallbackToOldest = true,
                                        token = System.nanoTime(),
                                    ),
                                )
                            } else {
                                state.copy(
                                    pendingScrollRequest = null,
                                    toastMessage = "Сообщение вне загруженной истории",
                                )
                            }
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    fun consumeScrollRequest(token: Long) {
        _uiState.update { state ->
            if (state.pendingScrollRequest?.token == token) {
                state.copy(pendingScrollRequest = null)
            } else {
                state
            }
        }
    }

    fun setError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun requestDeleteOrLeaveChat() {
        if (deleteCapabilitiesJob?.isActive == true || _uiState.value.isDeletingChat) return
        deleteCapabilitiesJob = viewModelScope.launch {
            when (val result = deleteHelper.loadCapabilities(_uiState.value.isSavedMessages)) {
                is AppResult.Success -> _uiState.update { it.copy(deleteCapabilities = result.data) }
                is AppResult.Error -> _uiState.update {
                    it.copy(toastMessage = result.message.ifBlank { "Не удалось получить данные о чате" })
                }
            }
        }
    }

    fun dismissDeleteDialog() {
        if (_uiState.value.isDeletingChat) return
        _uiState.update { it.copy(deleteCapabilities = null) }
    }

    fun confirmDeleteOrLeaveChat(deleteForAll: Boolean) {
        val capabilities = _uiState.value.deleteCapabilities ?: return
        if (_uiState.value.isDeletingChat) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingChat = true) }
            when (val outcome = deleteHelper.executeDeleteOrLeave(capabilities, deleteForAll)) {
                is ChatDeleteOutcome.HistoryCleared -> _uiState.update {
                    it.copy(deleteCapabilities = null, isDeletingChat = false, toastMessage = outcome.message)
                }
                ChatDeleteOutcome.ChatRemoved -> _uiState.update {
                    it.copy(deleteCapabilities = null, isDeletingChat = false, chatDeleted = true)
                }
                is ChatDeleteOutcome.Failed -> _uiState.update {
                    it.copy(deleteCapabilities = null, isDeletingChat = false, toastMessage = outcome.message)
                }
            }
        }
    }

    override fun onCleared() {
        typingStopJob?.cancel()
        draftSaveJob?.cancel()
        searchJob?.cancel()
        memberSearchJob?.cancel()
        commentsJob?.cancel()
        detailsLinkJob?.cancel()
        editHistoryJob?.cancel()
        timelineJob?.cancel()
        mentionMembersLoadJob?.cancel()
        botCommandsLoadJob?.cancel()
        mentionAllJob?.cancel()
        jumpToMessageJob?.cancel()
        translateChatJob?.cancel()
        deleteCapabilitiesJob?.cancel()
        senderAvatarJobs.values.forEach { it.cancel() }
        senderAvatarJobs.clear()

        val wasTyping = isTypingActive
        isTypingActive = false

        val stateSnapshot = _uiState.value
        val canSend = stateSnapshot.chat?.canSendMessages ?: (stateSnapshot.chat?.kind != ChatKind.CHANNEL)
        val shouldPersistDraft = !stateSnapshot.chatDeleted && canSend && stateSnapshot.editingMessage == null
        val draftTextToSave = stateSnapshot.composerText.takeIf { it.isNotBlank() }
        val draftReplyToSave = if (draftTextToSave != null) stateSnapshot.replyTarget?.id else null
        val draftChanged = shouldPersistDraft &&
            (draftTextToSave != lastSavedDraftText || draftReplyToSave != lastSavedDraftReplyId)

        cleanupScope.launch {
            withContext(NonCancellable) {
                if (draftChanged) {
                    chatRepository.setChatDraft(chatId, draftTextToSave, draftReplyToSave)
                }
                if (wasTyping && !stateSnapshot.chatDeleted) {
                    messageRepository.sendTypingAction(chatId, false)
                }
                chatRepository.closeChat(chatId)
            }
        }
        super.onCleared()
    }

    companion object {
        private const val HISTORY_PAGE_SIZE = 40
        private const val AUTO_TRANSLATE_BATCH_LIMIT = 20
        private const val TYPING_DEBOUNCE_MS = 4000L
        private const val DRAFT_DEBOUNCE_MS = 800L
        private const val SEARCH_DEBOUNCE_MS = 300L

        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        private val TIME_WITH_SECONDS_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

        private fun isAlbumEligible(body: MessageBody): Boolean =
            body is MessageBody.Photo || body is MessageBody.Video

        internal fun extractActiveMentionQuery(text: String): String? {
            if (text.isEmpty() || text.last().isWhitespace()) return null
            val tokenStart = text.indexOfLast { it.isWhitespace() } + 1
            val token = text.substring(tokenStart)
            if (!token.startsWith('@')) return null
            val query = token.substring(1)
            return if (query.contains('@')) null else query
        }

        internal fun extractActiveBotCommandQuery(text: String): String? {
            if (text.isEmpty() || !text.startsWith('/')) return null
            if (text.any { it.isWhitespace() }) return null
            val query = text.substring(1)
            return if (query.contains('/')) null else query
        }

        internal fun replaceTrailingToken(
            text: String,
            trigger: Char,
            replacement: String,
        ): String {
            if (text.isEmpty()) return replacement
            val tokenStart = text.indexOfLast { it.isWhitespace() } + 1
            val token = text.substring(tokenStart)
            if (!token.startsWith(trigger)) return text
            return text.substring(0, tokenStart) + replacement
        }

        internal fun buildGalleryMediaItems(messagesAscending: List<ChatMessage>): List<ChatMediaItem> {
            return messagesAscending.mapNotNull { msg ->
                when (val body = msg.body) {
                    is MessageBody.Photo -> ChatMediaItem(
                        messageId = msg.id,
                        kind = GalleryMediaKind.PHOTO,
                        file = body.photo.file,
                        caption = body.photo.caption,
                        senderName = msg.senderName,
                        dateEpochSec = msg.dateEpochSec,
                    )
                    is MessageBody.Video -> ChatMediaItem(
                        messageId = msg.id,
                        kind = GalleryMediaKind.VIDEO,
                        file = body.file,
                        caption = body.caption,
                        senderName = msg.senderName,
                        dateEpochSec = msg.dateEpochSec,
                    )
                    is MessageBody.Animation -> ChatMediaItem(
                        messageId = msg.id,
                        kind = GalleryMediaKind.ANIMATION,
                        file = body.file,
                        caption = body.caption,
                        senderName = msg.senderName,
                        dateEpochSec = msg.dateEpochSec,
                    )
                    else -> null
                }
            }
        }

        /**
         * Builds flat timeline items ordered for LazyColumn(reverseLayout = true):
         * index 0 is newest message/album (bottom), and each day's DateDivider immediately follows
         * the oldest message/album of that day so it renders visually above it.
         */
        internal fun buildReversedTimelineItems(
            messagesAscending: List<ChatMessage>,
            chatKind: ChatKind?,
            showTimeWithSeconds: Boolean = false,
        ): List<ChatTimelineItem> {
            if (messagesAscending.isEmpty()) return emptyList()
            val isChannel = chatKind == ChatKind.CHANNEL
            val isGroup = chatKind == ChatKind.BASIC_GROUP || chatKind == ChatKind.SUPERGROUP
            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val yesterday = today.minusDays(1)
            val timeFormatter = if (showTimeWithSeconds) TIME_WITH_SECONDS_FORMATTER else TIME_FORMATTER

            val groupedAscending = ArrayList<List<ChatMessage>>(messagesAscending.size)
            var idx = 0
            while (idx < messagesAscending.size) {
                val current = messagesAscending[idx]
                val albumId = current.mediaAlbumId
                if (albumId != 0L && isAlbumEligible(current.body)) {
                    val group = ArrayList<ChatMessage>(4)
                    group.add(current)
                    var nextIdx = idx + 1
                    while (nextIdx < messagesAscending.size) {
                        val candidate = messagesAscending[nextIdx]
                        if (candidate.mediaAlbumId == albumId && isAlbumEligible(candidate.body)) {
                            group.add(candidate)
                            nextIdx++
                        } else {
                            break
                        }
                    }
                    groupedAscending.add(group)
                    idx = nextIdx
                } else {
                    groupedAscending.add(listOf(current))
                    idx++
                }
            }

            val items = ArrayList<ChatTimelineItem>(groupedAscending.size + 8)
            val descendingGroups = groupedAscending.asReversed()
            val groupDates = descendingGroups.map { grp ->
                Instant.ofEpochSecond(grp.last().dateEpochSec.toLong()).atZone(zoneId).toLocalDate()
            }
            var previousDay: LocalDate? = null

            fun canGroupTogether(olderIdx: Int, newerIdx: Int): Boolean {
                if (olderIdx !in descendingGroups.indices || newerIdx !in descendingGroups.indices) return false
                if (groupDates[olderIdx] != groupDates[newerIdx]) return false
                val olderMsg = descendingGroups[olderIdx].last()
                val newerMsg = descendingGroups[newerIdx].first()
                if (olderMsg.body is MessageBody.Service || newerMsg.body is MessageBody.Service) return false
                if (olderMsg.isOutgoing != newerMsg.isOutgoing) return false
                if (!olderMsg.isOutgoing && (olderMsg.senderId <= 0L || olderMsg.senderId != newerMsg.senderId)) {
                    return false
                }
                val gapSec = newerMsg.dateEpochSec - olderMsg.dateEpochSec
                return gapSec in 0..300
            }

            for (i in descendingGroups.indices) {
                val group = descendingGroups[i]
                val firstMsg = group.first()
                val latestMsg = group.last()
                val zonedDateTime = Instant.ofEpochSecond(latestMsg.dateEpochSec.toLong()).atZone(zoneId)
                val msgDate = groupDates[i]
                val formattedTime = timeFormatter.format(zonedDateTime)
                val dateLabel = NetzRussianFormat.formatDateDivider(msgDate, today)

                val sameAsOlder = canGroupTogether(olderIdx = i + 1, newerIdx = i)
                val sameAsNewer = canGroupTogether(olderIdx = i, newerIdx = i - 1)
                val groupPosition = when {
                    !sameAsOlder && !sameAsNewer -> BubbleGroupPosition.SINGLE
                    !sameAsOlder && sameAsNewer -> BubbleGroupPosition.FIRST
                    sameAsOlder && sameAsNewer -> BubbleGroupPosition.MIDDLE
                    else -> BubbleGroupPosition.LAST
                }

                val showSenderHeader = isGroup &&
                    !sameAsOlder &&
                    !firstMsg.isOutgoing &&
                    firstMsg.senderName.isNotBlank() &&
                    !firstMsg.senderName.equals("Unknown", ignoreCase = true)
                val showSenderAvatar = !isChannel && isGroup && !firstMsg.isOutgoing && !sameAsNewer

                if (group.size >= 2 && firstMsg.mediaAlbumId != 0L) {
                    items.add(
                        ChatTimelineItem.AlbumRow(
                            albumId = firstMsg.mediaAlbumId,
                            messages = group,
                            formattedTime = formattedTime,
                            showSenderHeader = showSenderHeader,
                            showSenderAvatar = showSenderAvatar,
                            groupPosition = groupPosition,
                            dateLabel = dateLabel,
                        ),
                    )
                } else {
                    items.add(
                        ChatTimelineItem.MessageRow(
                            message = firstMsg,
                            formattedTime = formattedTime,
                            showSenderHeader = showSenderHeader,
                            showSenderAvatar = showSenderAvatar,
                            groupPosition = groupPosition,
                            dateLabel = dateLabel,
                        ),
                    )
                }

                val nextDate = groupDates.getOrNull(i + 1)
                if (nextDate != msgDate && msgDate != previousDay) {
                    items.add(
                        ChatTimelineItem.DateDivider(
                            id = "date_$msgDate",
                            label = dateLabel,
                        ),
                    )
                    previousDay = msgDate
                }
            }
            return items
        }

        fun factory(
            chatId: Long,
            chatRepository: ChatRepository,
            messageRepository: MessageRepository,
            mediaRepository: MediaRepository,
            userRepository: UserRepository,
            settingsRepository: NetzSettingsRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(ChatViewModel::class.java)) {
                    return ChatViewModel(
                        chatId = chatId,
                        chatRepository = chatRepository,
                        messageRepository = messageRepository,
                        mediaRepository = mediaRepository,
                        userRepository = userRepository,
                        settingsRepository = settingsRepository,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
