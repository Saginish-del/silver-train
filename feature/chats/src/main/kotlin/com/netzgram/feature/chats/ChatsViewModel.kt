package com.netzgram.feature.chats

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AuthRepository
import com.netzgram.core.model.ChatDeleteCapabilities
import com.netzgram.core.model.ChatFilter
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.ConnectionStatus
import com.netzgram.core.model.GlobalSearchResult
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.NetzCoreFeatureState
import com.netzgram.core.model.NetzCoreRegistry
import com.netzgram.core.model.NetzSettingsRepository
import com.netzgram.core.model.TelegramChatFolder
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.UserRepository
import com.netzgram.core.model.toPreviewText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@Immutable
sealed interface ChatTab {
    val stableKey: String
    val label: String

    @Immutable
    data class BuiltIn(val filter: ChatFilter) : ChatTab {
        override val stableKey: String = "builtin_${filter.name}"
        override val label: String = when (filter) {
            ChatFilter.ALL -> "Все"
            ChatFilter.PRIVATE -> "Личные"
            ChatFilter.GROUPS -> "Группы"
            ChatFilter.CHANNELS -> "Каналы"
            ChatFilter.BOTS -> "Боты"
            ChatFilter.UNREAD -> "Непрочитанные"
        }
    }

    @Immutable
    data class TelegramFolder(val folder: TelegramChatFolder) : ChatTab {
        override val stableKey: String = "folder_${folder.id}"
        override val label: String = folder.title.ifBlank { "Папка" }
    }
}

@Immutable
data class ChatTabItem(
    val tab: ChatTab,
    val unreadCount: Int,
)

@Immutable
data class ChatRowUiModel(
    val chat: ChatSummary,
    val avatarPath: String?,
    val formattedTime: String,
    val isLocked: Boolean = false,
)

@Immutable
data class PreviewMessageUiModel(
    val id: Long,
    val senderName: String,
    val previewText: String,
    val formattedTime: String,
    val isOutgoing: Boolean,
    val isEdited: Boolean,
    val isDeletedRemotely: Boolean,
)

@Immutable
data class ChatPreviewState(
    val chat: ChatSummary,
    val avatarPath: String?,
    val isLocked: Boolean,
    val messages: List<PreviewMessageUiModel> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

@Immutable
data class DeleteChatDialogState(
    val chat: ChatSummary,
    val avatarPath: String?,
    val capabilities: ChatDeleteCapabilities,
)

@Immutable
data class PendingChatDeletion(
    val chat: ChatSummary,
    val capabilities: ChatDeleteCapabilities,
    val deleteForAll: Boolean,
    val remainingSeconds: Int = ChatsViewModel.UNDO_TIMEOUT_SECONDS,
    val totalSeconds: Int = ChatsViewModel.UNDO_TIMEOUT_SECONDS,
)

@Immutable
sealed interface PinGateAction {
    val chat: ChatSummary

    @Immutable
    data class OpenChat(
        override val chat: ChatSummary,
        val targetMessageId: Long? = null,
    ) : PinGateAction

    @Immutable
    data class UnlockChat(override val chat: ChatSummary) : PinGateAction

    @Immutable
    data class DeleteChat(override val chat: ChatSummary) : PinGateAction
}

@Immutable
data class ChatsUiState(
    val displayedChats: List<ChatRowUiModel> = emptyList(),
    val tabs: List<ChatTabItem> = ChatsViewModel.DEFAULT_TABS,
    val selectedTab: ChatTab = ChatTab.BuiltIn(ChatFilter.ALL),
    val isViewingArchive: Boolean = false,
    val archivedChatsCount: Int = 0,
    val archivedUnreadCount: Int = 0,
    val archivedPreviewTitles: String = "",
    val lockedChatIds: Set<Long> = emptySet(),
    val hasChatLockPin: Boolean = false,
    val showTimeWithSeconds: Boolean = false,
    val isInitialLoading: Boolean = true,
    val isFolderLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val localSearchResults: List<ChatRowUiModel> = emptyList(),
    val globalSearchResults: List<ChatRowUiModel> = emptyList(),
    val messageSearchResults: List<ChatMessage> = emptyList(),
    val recentSearchQueries: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTING,
    val currentUser: UserProfile? = null,
    val currentUserAvatarPath: String? = null,
    val errorMessage: String? = null,
    val chatPreview: ChatPreviewState? = null,
    val pendingPinAction: PinGateAction? = null,
    val pinErrorMessage: String? = null,
    val deleteDialog: DeleteChatDialogState? = null,
    val isPreparingDelete: Boolean = false,
    val pendingDeletion: PendingChatDeletion? = null,
    val ghostModeFeatures: List<NetzCoreFeatureState> = emptyList(),
    val isGhostModeSheetVisible: Boolean = false,
) {
    val activeGhostShieldsCount: Int
        get() = ghostModeFeatures.count { it.enabled && it.descriptor.isAvailable }

    val globalSearchResult: GlobalSearchResult
        get() = GlobalSearchResult(
            localChats = localSearchResults.map { it.chat },
            publicChats = globalSearchResults.map { it.chat },
            messages = messageSearchResults,
        )
}

private data class ChatSourcesSlice(
    val chats: List<ChatSummary>,
    val archivedChats: List<ChatSummary>,
    val chatFolders: List<TelegramChatFolder>,
)

private data class NavigationSlice(
    val selectedTab: ChatTab,
    val isViewingArchive: Boolean,
    val avatarPaths: Map<Int, String>,
    val hiddenPendingChatId: Long?,
)

private data class RemoteSearchPayload(
    val query: String = "",
    val localChats: List<ChatSummary> = emptyList(),
    val publicChats: List<ChatSummary> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
)

private data class SearchSlice(
    val isSearchActive: Boolean,
    val rawQuery: String,
    val remotePayload: RemoteSearchPayload,
)

private data class AppearanceSlice(
    val lockedChatIds: Set<Long>,
    val hasChatLockPin: Boolean,
    val showTimeWithSeconds: Boolean,
)

private data class DerivedChatsSnapshot(
    val hasAnyChats: Boolean,
    val displayedChats: List<ChatRowUiModel>,
    val tabs: List<ChatTabItem>,
    val effectiveSelectedTab: ChatTab,
    val isViewingArchive: Boolean,
    val archivedChatsCount: Int,
    val archivedUnreadCount: Int,
    val archivedPreviewTitles: String,
    val lockedChatIds: Set<Long>,
    val hasChatLockPin: Boolean,
    val showTimeWithSeconds: Boolean,
    val localSearchResults: List<ChatRowUiModel>,
    val globalSearchResults: List<ChatRowUiModel>,
    val messageSearchResults: List<ChatMessage>,
    val chatById: Map<Long, ChatSummary>,
    val avatarPaths: Map<Int, String>,
)

@OptIn(FlowPreview::class)
class ChatsViewModel(
    private val chatRepository: ChatRepository,
    private val messageRepository: MessageRepository,
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val mediaRepository: MediaRepository,
    private val settingsRepository: NetzSettingsRepository,
    private val netzCoreRegistry: NetzCoreRegistry? = null,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val undoTickMs: Long = DEFAULT_UNDO_TICK_MS,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatsUiState())
    val uiState: StateFlow<ChatsUiState> = _uiState.asStateFlow()

    private val selectedTabFlow = MutableStateFlow<ChatTab>(ChatTab.BuiltIn(ChatFilter.ALL))
    private val isViewingArchiveFlow = MutableStateFlow(false)
    private val avatarPathsFlow = MutableStateFlow<Map<Int, String>>(emptyMap())
    private val hiddenPendingChatIdFlow = MutableStateFlow<Long?>(null)
    private val searchQueryFlow = MutableStateFlow("")
    private val isSearchActiveFlow = MutableStateFlow(false)
    private val remoteSearchPayloadFlow = MutableStateFlow(RemoteSearchPayload())

    private val requestedAvatarFileIds = ConcurrentHashMap.newKeySet<Int>()
    private val avatarObservationJobs = mutableMapOf<Int, Job>()
    private val avatarDownloadSemaphore = Semaphore(MAX_CONCURRENT_AVATAR_DOWNLOADS)

    private var remoteSearchJob: Job? = null
    private var folderLoadJob: Job? = null
    private var previewObserveJob: Job? = null
    private var previewLoadJob: Job? = null
    private var deleteCapabilitiesJob: Job? = null
    private var pendingDeleteTimerJob: Job? = null
    private var activePendingDeletionId: Long = 0L
    private var hasTriggeredInitialLoad = false

    init {
        observeDerivedChats()
        observeChatsForAvatars()
        observeLoadingMore()
        observeConnectionStatus()
        observeCurrentUser()
        observeSearchDebounce()
        observeGhostModeFeatures()
        bootstrapInitialChats()
    }

    private fun bootstrapInitialChats() {
        if (hasTriggeredInitialLoad) return
        hasTriggeredInitialLoad = true
        viewModelScope.launch {
            if (chatRepository.chats.value.isEmpty()) {
                val result = chatRepository.loadMoreChats(limit = INITIAL_PAGE_SIZE)
                if (result is AppResult.Error && chatRepository.chats.value.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isInitialLoading = false,
                            errorMessage = result.message,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isInitialLoading = false) }
                }
            } else {
                _uiState.update { it.copy(isInitialLoading = false) }
            }
        }
        viewModelScope.launch {
            chatRepository.loadArchivedChats(limit = ARCHIVE_INITIAL_PAGE_SIZE)
        }
    }

    private fun observeDerivedChats() {
        viewModelScope.launch {
            val sourcesFlow = combine(
                chatRepository.chats,
                chatRepository.archivedChats,
                chatRepository.chatFolders,
            ) { chats, archivedChats, chatFolders ->
                ChatSourcesSlice(
                    chats = chats,
                    archivedChats = archivedChats,
                    chatFolders = chatFolders,
                )
            }
            val navigationFlow = combine(
                selectedTabFlow,
                isViewingArchiveFlow,
                avatarPathsFlow,
                hiddenPendingChatIdFlow,
            ) { selectedTab, isViewingArchive, avatarPaths, hiddenPendingChatId ->
                NavigationSlice(
                    selectedTab = selectedTab,
                    isViewingArchive = isViewingArchive,
                    avatarPaths = avatarPaths,
                    hiddenPendingChatId = hiddenPendingChatId,
                )
            }
            val searchFlow = combine(
                isSearchActiveFlow,
                searchQueryFlow,
                remoteSearchPayloadFlow,
            ) { isSearchActive, rawQuery, remotePayload ->
                SearchSlice(
                    isSearchActive = isSearchActive,
                    rawQuery = rawQuery,
                    remotePayload = remotePayload,
                )
            }
            val appearanceFlow = settingsRepository.appearance
                .map { appearance ->
                    AppearanceSlice(
                        lockedChatIds = appearance.lockedChatIds,
                        hasChatLockPin = appearance.hasChatLockPin,
                        showTimeWithSeconds = appearance.showTimeWithSeconds,
                    )
                }
                .distinctUntilChanged()

            combine(
                sourcesFlow,
                navigationFlow,
                searchFlow,
                appearanceFlow,
            ) { sources, nav, search, appearance ->
                val hiddenId = nav.hiddenPendingChatId
                val mainChats = if (hiddenId != null) {
                    sources.chats.filter { it.id != hiddenId }
                } else {
                    sources.chats
                }
                val archivedChats = if (hiddenId != null) {
                    sources.archivedChats.filter { it.id != hiddenId }
                } else {
                    sources.archivedChats
                }
                val chatFolders = sources.chatFolders

                val chatById = LinkedHashMap<Long, ChatSummary>(mainChats.size + archivedChats.size)
                mainChats.forEach { chat -> chatById[chat.id] = chat }
                archivedChats.forEach { archived ->
                    if (!chatById.containsKey(archived.id)) {
                        chatById[archived.id] = archived
                    }
                }
                val allKnownChats = chatById.values.toList()

                val tabs = buildTabs(
                    mainChats = mainChats,
                    allKnownChats = allKnownChats,
                    chatFolders = chatFolders,
                )

                val effectiveSelectedTab = when (val tab = nav.selectedTab) {
                    is ChatTab.BuiltIn -> tab
                    is ChatTab.TelegramFolder -> {
                        val updatedFolder = chatFolders.firstOrNull { it.id == tab.folder.id }
                        if (updatedFolder != null) {
                            ChatTab.TelegramFolder(updatedFolder)
                        } else {
                            ChatTab.BuiltIn(ChatFilter.ALL)
                        }
                    }
                }

                val zoneId = ZoneId.systemDefault()
                val today = LocalDate.now(zoneId)
                val timestampCache = HashMap<Int, String>(allKnownChats.size.coerceAtLeast(16))

                fun toRowModel(chat: ChatSummary): ChatRowUiModel {
                    val epochSec = chat.lastMessageDateEpochSec
                    val formattedTime = timestampCache.getOrPut(epochSec) {
                        formatChatTimestamp(
                            epochSec = epochSec,
                            today = today,
                            zoneId = zoneId,
                            showTimeWithSeconds = appearance.showTimeWithSeconds,
                        )
                    }
                    val avatarPath = resolveAvatarPathFromMap(chat.avatar, nav.avatarPaths)
                    return ChatRowUiModel(
                        chat = chat,
                        avatarPath = avatarPath,
                        formattedTime = formattedTime,
                        isLocked = chat.id in appearance.lockedChatIds,
                    )
                }

                val displayed = if (nav.isViewingArchive) {
                    archivedChats.map(::toRowModel)
                } else {
                    when (effectiveSelectedTab) {
                        is ChatTab.BuiltIn -> {
                            mainChats
                                .filter { matchesFilter(it, effectiveSelectedTab.filter) }
                                .map(::toRowModel)
                        }
                        is ChatTab.TelegramFolder -> {
                            val folderId = effectiveSelectedTab.folder.id
                            allKnownChats
                                .filter { folderId in it.folderIds }
                                .map(::toRowModel)
                        }
                    }
                }

                val archivedUnreadCount = archivedChats.count { it.hasUnread }
                val archivedPreviewTitles = archivedChats
                    .take(3)
                    .joinToString(", ") { it.title }

                val trimmedQuery = search.rawQuery.trim()
                val localResults: List<ChatRowUiModel>
                val globalResults: List<ChatRowUiModel>
                val messageResults: List<ChatMessage>
                if (search.isSearchActive && trimmedQuery.isNotEmpty()) {
                    val activePayload = if (search.remotePayload.query == trimmedQuery) {
                        search.remotePayload
                    } else {
                        RemoteSearchPayload()
                    }
                    val instantLocal = filterLocalChats(
                        chats = allKnownChats,
                        query = trimmedQuery,
                        lockedChatIds = appearance.lockedChatIds,
                    )
                    val remoteLocal = if (hiddenId != null) {
                        activePayload.localChats.filter { it.id != hiddenId }
                    } else {
                        activePayload.localChats
                    }
                    val mergedLocal = (instantLocal + remoteLocal)
                        .distinctBy { it.id }
                    val localResultIds = mergedLocal.mapTo(HashSet()) { it.id }
                    localResults = mergedLocal.map(::toRowModel)
                    globalResults = activePayload.publicChats
                        .filter { it.id != hiddenId && it.id !in localResultIds }
                        .distinctBy { it.id }
                        .map(::toRowModel)
                    messageResults = activePayload.messages
                        .filter { it.chatId != hiddenId && it.chatId !in appearance.lockedChatIds }
                } else {
                    localResults = emptyList()
                    globalResults = emptyList()
                    messageResults = emptyList()
                }

                DerivedChatsSnapshot(
                    hasAnyChats = sources.chats.isNotEmpty() || sources.archivedChats.isNotEmpty(),
                    displayedChats = displayed,
                    tabs = tabs,
                    effectiveSelectedTab = effectiveSelectedTab,
                    isViewingArchive = nav.isViewingArchive,
                    archivedChatsCount = archivedChats.size,
                    archivedUnreadCount = archivedUnreadCount,
                    archivedPreviewTitles = archivedPreviewTitles,
                    lockedChatIds = appearance.lockedChatIds,
                    hasChatLockPin = appearance.hasChatLockPin,
                    showTimeWithSeconds = appearance.showTimeWithSeconds,
                    localSearchResults = localResults,
                    globalSearchResults = globalResults,
                    messageSearchResults = messageResults,
                    chatById = chatById,
                    avatarPaths = nav.avatarPaths,
                )
            }
                .flowOn(computeDispatcher)
                .collect { snapshot ->
                    if (selectedTabFlow.value.stableKey != snapshot.effectiveSelectedTab.stableKey) {
                        selectedTabFlow.value = snapshot.effectiveSelectedTab
                    }
                    var chatIdToStartPreview: Long? = null
                    var shouldCancelPreview = false
                    _uiState.update { current ->
                        chatIdToStartPreview = null
                        shouldCancelPreview = false
                        val syncedPreview = current.chatPreview?.let { preview ->
                            val freshChat = snapshot.chatById[preview.chat.id] ?: preview.chat
                            val freshLocked = freshChat.id in snapshot.lockedChatIds
                            val freshAvatar = resolveAvatarPathFromMap(freshChat.avatar, snapshot.avatarPaths)
                            val justUnlocked = preview.isLocked && !freshLocked
                            val justLocked = !preview.isLocked && freshLocked
                            if (justUnlocked) {
                                chatIdToStartPreview = freshChat.id
                            } else if (justLocked) {
                                shouldCancelPreview = true
                            }
                            preview.copy(
                                chat = freshChat,
                                avatarPath = freshAvatar,
                                isLocked = freshLocked,
                                messages = if (freshLocked) emptyList() else preview.messages,
                                isLoading = when {
                                    freshLocked -> false
                                    justUnlocked -> true
                                    else -> preview.isLoading
                                },
                                errorMessage = if (freshLocked || justUnlocked) null else preview.errorMessage,
                            )
                        }
                        current.copy(
                            displayedChats = snapshot.displayedChats,
                            tabs = snapshot.tabs,
                            selectedTab = snapshot.effectiveSelectedTab,
                            isViewingArchive = snapshot.isViewingArchive,
                            archivedChatsCount = snapshot.archivedChatsCount,
                            archivedUnreadCount = snapshot.archivedUnreadCount,
                            archivedPreviewTitles = snapshot.archivedPreviewTitles,
                            lockedChatIds = snapshot.lockedChatIds,
                            hasChatLockPin = snapshot.hasChatLockPin,
                            showTimeWithSeconds = snapshot.showTimeWithSeconds,
                            localSearchResults = snapshot.localSearchResults,
                            globalSearchResults = snapshot.globalSearchResults,
                            messageSearchResults = snapshot.messageSearchResults,
                            chatPreview = syncedPreview,
                            isInitialLoading = if (snapshot.hasAnyChats) false else current.isInitialLoading,
                        )
                    }
                    val startChatId = chatIdToStartPreview
                    if (shouldCancelPreview) {
                        previewObserveJob?.cancel()
                        previewLoadJob?.cancel()
                    } else if (startChatId != null) {
                        startPreviewMessageStream(startChatId)
                    }
                }
        }
    }

    private fun observeChatsForAvatars() {
        viewModelScope.launch {
            chatRepository.chats.collect { chats ->
                ensureAvatarsLoaded(chats)
            }
        }
        viewModelScope.launch {
            chatRepository.archivedChats.collect { archived ->
                ensureAvatarsLoaded(archived)
            }
        }
    }

    private fun observeLoadingMore() {
        viewModelScope.launch {
            chatRepository.isLoadingMore.collect { loading ->
                _uiState.update { it.copy(isLoadingMore = loading) }
            }
        }
    }

    private fun observeConnectionStatus() {
        viewModelScope.launch {
            authRepository.connectionStatus.collect { status ->
                _uiState.update { it.copy(connectionStatus = status) }
            }
        }
    }

    private fun observeCurrentUser() {
        viewModelScope.launch {
            userRepository.currentUser.collect { user ->
                val avatar = user?.avatar
                val resolvedAvatar = resolveAvatarPathFromMap(avatar, avatarPathsFlow.value)
                _uiState.update { current ->
                    current.copy(
                        currentUser = user,
                        currentUserAvatarPath = resolvedAvatar,
                    )
                }
                avatar?.let { ensureAvatarLoaded(it, isCurrentUser = true) }
            }
        }
        viewModelScope.launch {
            if (userRepository.currentUser.value == null) {
                userRepository.refreshCurrentUser()
            }
        }
    }

    private fun observeSearchDebounce() {
        viewModelScope.launch {
            searchQueryFlow
                .map { it.trim() }
                .debounce(SEARCH_DEBOUNCE_MS)
                .collectLatest { query ->
                    if (query.isEmpty()) {
                        remoteSearchJob?.cancel()
                        remoteSearchPayloadFlow.value = RemoteSearchPayload()
                        _uiState.update {
                            it.copy(
                                messageSearchResults = emptyList(),
                                isSearching = false,
                                searchError = null,
                            )
                        }
                        return@collectLatest
                    }
                    val currentPayload = remoteSearchPayloadFlow.value
                    if (currentPayload.query == query && _uiState.value.searchError == null && remoteSearchJob?.isActive != true) {
                        _uiState.update { it.copy(isSearching = false) }
                        return@collectLatest
                    }
                    performRemoteSearch(query)
                }
        }
    }

    private fun observeGhostModeFeatures() {
        val registry = netzCoreRegistry ?: return
        _uiState.update { it.copy(ghostModeFeatures = registry.features.value) }
        viewModelScope.launch {
            registry.features.collect { features ->
                _uiState.update { it.copy(ghostModeFeatures = features) }
            }
        }
    }

    fun openGhostModeSheet() {
        if (netzCoreRegistry == null) return
        _uiState.update { it.copy(isGhostModeSheetVisible = true) }
    }

    fun dismissGhostModeSheet() {
        _uiState.update { it.copy(isGhostModeSheetVisible = false) }
    }

    fun toggleGhostFeature(featureId: String, enabled: Boolean) {
        val registry = netzCoreRegistry ?: return
        viewModelScope.launch {
            registry.setFeatureEnabled(featureId, enabled)
        }
    }

    private fun performRemoteSearch(query: String) {
        remoteSearchJob?.cancel()
        remoteSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, searchError = null) }
            when (val result = chatRepository.searchGlobal(query = query, limit = GLOBAL_SEARCH_LIMIT)) {
                is AppResult.Success -> {
                    val globalResult = result.data
                    val combinedChats = (globalResult.localChats + globalResult.publicChats).distinctBy { it.id }
                    ensureAvatarsLoaded(combinedChats)
                    if (_uiState.value.searchQuery.trim() == query) {
                        val lockedIds = _uiState.value.lockedChatIds
                        val hiddenId = hiddenPendingChatIdFlow.value
                        remoteSearchPayloadFlow.value = RemoteSearchPayload(
                            query = query,
                            localChats = globalResult.localChats,
                            publicChats = globalResult.publicChats,
                            messages = globalResult.messages,
                        )
                        _uiState.update {
                            it.copy(
                                messageSearchResults = globalResult.messages.filter {
                                    msg -> msg.chatId != hiddenId && msg.chatId !in lockedIds
                                },
                                isSearching = false,
                                searchError = null,
                            )
                        }
                    }
                }
                is AppResult.Error -> {
                    if (_uiState.value.searchQuery.trim() == query) {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchError = result.message,
                            )
                        }
                    }
                }
            }
        }
    }

    fun recordRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { current ->
            val updated = (listOf(trimmed) + current.recentSearchQueries.filterNot { it.equals(trimmed, ignoreCase = true) })
                .take(MAX_RECENT_SEARCHES)
            current.copy(recentSearchQueries = updated)
        }
    }

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearchQueries = emptyList()) }
    }

    fun onTabSelected(tab: ChatTab) {
        if (selectedTabFlow.value.stableKey == tab.stableKey) return
        folderLoadJob?.cancel()
        selectedTabFlow.value = tab
        _uiState.update {
            it.copy(
                selectedTab = tab,
                isFolderLoading = tab is ChatTab.TelegramFolder,
            )
        }
        if (tab is ChatTab.TelegramFolder) {
            val folderId = tab.folder.id
            folderLoadJob = viewModelScope.launch {
                val result = chatRepository.loadFolderChats(folderId = folderId, limit = PAGE_SIZE)
                _uiState.update { current ->
                    val stillSameFolder = (current.selectedTab as? ChatTab.TelegramFolder)?.folder?.id == folderId
                    if (!stillSameFolder) {
                        current
                    } else if (result is AppResult.Error) {
                        current.copy(
                            isFolderLoading = false,
                            errorMessage = result.message,
                        )
                    } else {
                        current.copy(isFolderLoading = false)
                    }
                }
            }
        }
    }

    fun setArchiveView(viewingArchive: Boolean) {
        if (isViewingArchiveFlow.value == viewingArchive) return
        isViewingArchiveFlow.value = viewingArchive
        _uiState.update { it.copy(isViewingArchive = viewingArchive) }
        if (viewingArchive) {
            viewModelScope.launch {
                chatRepository.loadArchivedChats(limit = ARCHIVE_INITIAL_PAGE_SIZE)
            }
        }
    }

    fun onSearchActiveChange(active: Boolean) {
        if (!active) {
            remoteSearchJob?.cancel()
            isSearchActiveFlow.value = false
            searchQueryFlow.value = ""
            remoteSearchPayloadFlow.value = RemoteSearchPayload()
            _uiState.update {
                it.copy(
                    isSearchActive = false,
                    searchQuery = "",
                    localSearchResults = emptyList(),
                    globalSearchResults = emptyList(),
                    messageSearchResults = emptyList(),
                    isSearching = false,
                    searchError = null,
                )
            }
        } else {
            isSearchActiveFlow.value = true
            _uiState.update { it.copy(isSearchActive = true) }
        }
    }

    fun onSearchQueryChange(query: String) {
        val trimmed = query.trim()
        val previousPayload = remoteSearchPayloadFlow.value
        val hasFreshResultForQuery = trimmed.isNotEmpty() &&
            previousPayload.query == trimmed &&
            _uiState.value.searchError == null
        if (trimmed.isEmpty()) {
            remoteSearchJob?.cancel()
            remoteSearchPayloadFlow.value = RemoteSearchPayload()
        } else if (previousPayload.query != trimmed) {
            remoteSearchPayloadFlow.value = RemoteSearchPayload()
        }
        val shouldRetryImmediately = trimmed.isNotEmpty() &&
            searchQueryFlow.value.trim() == trimmed &&
            _uiState.value.searchError != null
        _uiState.update { current ->
            current.copy(
                searchQuery = query,
                messageSearchResults = if (hasFreshResultForQuery) current.messageSearchResults else emptyList(),
                isSearching = trimmed.isNotEmpty() && !hasFreshResultForQuery,
                searchError = null,
            )
        }
        searchQueryFlow.value = query
        if (shouldRetryImmediately) {
            performRemoteSearch(trimmed)
        }
    }

    fun retrySearch() {
        val query = _uiState.value.searchQuery.trim()
        if (query.isNotEmpty()) {
            performRemoteSearch(query)
        }
    }

    fun loadMoreChats() {
        val state = _uiState.value
        if (state.isLoadingMore || state.isSearchActive) return
        viewModelScope.launch {
            val result = when {
                state.isViewingArchive -> chatRepository.loadArchivedChats(limit = PAGE_SIZE)
                state.selectedTab is ChatTab.TelegramFolder -> {
                    chatRepository.loadFolderChats(
                        folderId = state.selectedTab.folder.id,
                        limit = PAGE_SIZE,
                    )
                }
                else -> chatRepository.loadMoreChats(limit = PAGE_SIZE)
            }
            if (result is AppResult.Error) {
                _uiState.update { it.copy(errorMessage = result.message) }
            }
        }
    }

    fun refreshChats() {
        if (_uiState.value.isRefreshing) return
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = when {
                state.isViewingArchive -> chatRepository.loadArchivedChats(limit = ARCHIVE_INITIAL_PAGE_SIZE)
                state.selectedTab is ChatTab.TelegramFolder -> {
                    val folderResult = chatRepository.loadFolderChats(
                        folderId = state.selectedTab.folder.id,
                        limit = PAGE_SIZE,
                    )
                    if (folderResult is AppResult.Error) folderResult else chatRepository.refreshChats()
                }
                else -> {
                    val mainResult = chatRepository.refreshChats()
                    chatRepository.loadArchivedChats(limit = ARCHIVE_INITIAL_PAGE_SIZE)
                    mainResult
                }
            }
            if (result is AppResult.Error) {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        errorMessage = result.message,
                    )
                }
            } else {
                _uiState.update { it.copy(isRefreshing = false, isInitialLoading = false) }
            }
        }
    }

    fun retryInitialLoad() {
        _uiState.update { it.copy(errorMessage = null, isInitialLoading = true) }
        viewModelScope.launch {
            val result = chatRepository.loadMoreChats(limit = INITIAL_PAGE_SIZE)
            chatRepository.loadArchivedChats(limit = ARCHIVE_INITIAL_PAGE_SIZE)
            if (result is AppResult.Error) {
                _uiState.update {
                    it.copy(
                        isInitialLoading = false,
                        errorMessage = result.message,
                    )
                }
            } else {
                _uiState.update { it.copy(isInitialLoading = false) }
            }
        }
    }

    fun openChatPreview(chat: ChatSummary) {
        previewObserveJob?.cancel()
        previewLoadJob?.cancel()
        val isLocked = chat.id in settingsRepository.appearance.value.lockedChatIds
        _uiState.update {
            it.copy(
                chatPreview = ChatPreviewState(
                    chat = chat,
                    avatarPath = resolveAvatarPath(chat),
                    isLocked = isLocked,
                    messages = emptyList(),
                    isLoading = !isLocked,
                    errorMessage = null,
                ),
            )
        }
        if (!isLocked) {
            startPreviewMessageStream(chat.id)
        }
    }

    fun retryChatPreviewLoad() {
        val preview = _uiState.value.chatPreview ?: return
        if (preview.isLocked) return
        _uiState.update { current ->
            val active = current.chatPreview
            if (active != null && active.chat.id == preview.chat.id) {
                current.copy(
                    chatPreview = active.copy(
                        isLoading = true,
                        errorMessage = null,
                    ),
                )
            } else {
                current
            }
        }
        startPreviewMessageStream(preview.chat.id)
    }

    fun dismissChatPreview() {
        previewObserveJob?.cancel()
        previewLoadJob?.cancel()
        previewObserveJob = null
        previewLoadJob = null
        _uiState.update { it.copy(chatPreview = null) }
    }

    private fun startPreviewMessageStream(chatId: Long) {
        previewObserveJob?.cancel()
        previewLoadJob?.cancel()

        val showSecondsFlow = settingsRepository.appearance
            .map { it.showTimeWithSeconds }
            .distinctUntilChanged()

        previewObserveJob = viewModelScope.launch {
            combine(
                messageRepository.observeMessages(chatId),
                showSecondsFlow,
            ) { messages, showSeconds ->
                val zoneId = ZoneId.systemDefault()
                messages
                    .sortedWith(compareBy<ChatMessage> { it.dateEpochSec }.thenBy { it.id })
                    .takeLast(PREVIEW_MESSAGE_LIMIT)
                    .map { msg ->
                        PreviewMessageUiModel(
                            id = msg.id,
                            senderName = msg.senderName,
                            previewText = msg.body.toPreviewText(),
                            formattedTime = formatPreviewMessageTime(
                                epochSec = msg.dateEpochSec,
                                zoneId = zoneId,
                                showTimeWithSeconds = showSeconds,
                            ),
                            isOutgoing = msg.isOutgoing,
                            isEdited = msg.isEdited,
                            isDeletedRemotely = msg.isDeletedRemotely,
                        )
                    }
            }
                .flowOn(computeDispatcher)
                .collect { previewMessages ->
                    _uiState.update { current ->
                        val active = current.chatPreview
                        if (active != null && active.chat.id == chatId && !active.isLocked) {
                            current.copy(
                                chatPreview = active.copy(
                                    messages = previewMessages,
                                    isLoading = if (previewMessages.isNotEmpty()) false else active.isLoading,
                                ),
                            )
                        } else {
                            current
                        }
                    }
                }
        }

        previewLoadJob = viewModelScope.launch {
            val result = messageRepository.loadHistory(
                chatId = chatId,
                fromMessageId = 0L,
                limit = PREVIEW_HISTORY_LIMIT,
            )
            _uiState.update { current ->
                val active = current.chatPreview
                if (active != null && active.chat.id == chatId && !active.isLocked) {
                    when (result) {
                        is AppResult.Success -> current.copy(
                            chatPreview = active.copy(
                                isLoading = false,
                                errorMessage = null,
                            ),
                        )
                        is AppResult.Error -> current.copy(
                            chatPreview = active.copy(
                                isLoading = false,
                                errorMessage = if (active.messages.isEmpty()) result.message else null,
                            ),
                        )
                    }
                } else {
                    current
                }
            }
        }
    }

    fun togglePinChat(chat: ChatSummary) {
        val targetPin = !chat.isPinned
        viewModelScope.launch {
            val result = chatRepository.togglePinChat(chat.id, targetPin)
            if (result is AppResult.Error) {
                _uiState.update { it.copy(errorMessage = result.message) }
            }
        }
    }

    fun toggleMuteChat(chat: ChatSummary) {
        val targetMute = !chat.isMuted
        viewModelScope.launch {
            val result = chatRepository.toggleMuteChat(chat.id, targetMute)
            if (result is AppResult.Error) {
                _uiState.update { it.copy(errorMessage = result.message) }
            }
        }
    }

    fun toggleLockChat(chat: ChatSummary) {
        val appearance = settingsRepository.appearance.value
        val isCurrentlyLocked = chat.id in appearance.lockedChatIds
        if (!isCurrentlyLocked) {
            previewObserveJob?.cancel()
            previewLoadJob?.cancel()
            viewModelScope.launch {
                settingsRepository.setChatLocked(chat.id, true)
            }
            _uiState.update { current ->
                val active = current.chatPreview
                if (active != null && active.chat.id == chat.id) {
                    current.copy(
                        chatPreview = active.copy(
                            isLocked = true,
                            messages = emptyList(),
                            isLoading = false,
                            errorMessage = null,
                        ),
                    )
                } else {
                    current
                }
            }
        } else if (appearance.hasChatLockPin) {
            _uiState.update {
                it.copy(
                    pendingPinAction = PinGateAction.UnlockChat(chat),
                    pinErrorMessage = null,
                )
            }
        } else {
            viewModelScope.launch {
                settingsRepository.setChatLocked(chat.id, false)
            }
        }
    }

    fun isSavedMessagesChat(chat: ChatSummary): Boolean {
        val currentUserId = _uiState.value.currentUser?.id ?: return false
        return chat.kind == ChatKind.PRIVATE && chat.peerUserId == currentUserId
    }

    fun requestDeleteChat(chat: ChatSummary) {
        dismissChatPreview()
        val appearance = settingsRepository.appearance.value
        if (chat.id in appearance.lockedChatIds && appearance.hasChatLockPin) {
            _uiState.update {
                it.copy(
                    pendingPinAction = PinGateAction.DeleteChat(chat),
                    pinErrorMessage = null,
                )
            }
            return
        }
        openDeleteDialog(chat)
    }

    fun dismissDeleteDialog() {
        deleteCapabilitiesJob?.cancel()
        deleteCapabilitiesJob = null
        _uiState.update {
            it.copy(
                deleteDialog = null,
                isPreparingDelete = false,
            )
        }
    }

    private fun openDeleteDialog(chat: ChatSummary) {
        deleteCapabilitiesJob?.cancel()
        _uiState.update { it.copy(isPreparingDelete = true) }
        deleteCapabilitiesJob = viewModelScope.launch {
            when (val result = chatRepository.getChatDeleteCapabilities(chat.id)) {
                is AppResult.Success -> {
                    val rawCapabilities = result.data
                    val capabilities = if (isSavedMessagesChat(chat)) {
                        rawCapabilities.copy(isSavedMessages = true)
                    } else {
                        rawCapabilities
                    }
                    _uiState.update {
                        it.copy(
                            isPreparingDelete = false,
                            deleteDialog = DeleteChatDialogState(
                                chat = chat,
                                avatarPath = resolveAvatarPath(chat),
                                capabilities = capabilities,
                            ),
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isPreparingDelete = false,
                            errorMessage = result.message.ifBlank { "Не удалось получить данные о чате" },
                        )
                    }
                }
            }
        }
    }

    fun confirmDeleteChat(deleteForAll: Boolean) {
        val dialog = _uiState.value.deleteDialog ?: return
        val previousPending = _uiState.value.pendingDeletion
        pendingDeleteTimerJob?.cancel()
        pendingDeleteTimerJob = null

        val newToken = ++activePendingDeletionId
        if (previousPending != null) {
            viewModelScope.launch {
                commitDeletion(previousPending, token = null)
            }
        }

        val pending = PendingChatDeletion(
            chat = dialog.chat,
            capabilities = dialog.capabilities,
            deleteForAll = deleteForAll,
            remainingSeconds = UNDO_TIMEOUT_SECONDS,
            totalSeconds = UNDO_TIMEOUT_SECONDS,
        )
        _uiState.update {
            it.copy(
                deleteDialog = null,
                pendingDeletion = pending,
            )
        }
        if (!dialog.capabilities.isSavedMessages) {
            hiddenPendingChatIdFlow.value = dialog.chat.id
        }

        pendingDeleteTimerJob = viewModelScope.launch {
            var remaining = UNDO_TIMEOUT_SECONDS
            while (remaining > 1) {
                delay(undoTickMs)
                if (activePendingDeletionId != newToken) return@launch
                remaining -= 1
                _uiState.update { current ->
                    val active = current.pendingDeletion
                    if (active != null && activePendingDeletionId == newToken) {
                        current.copy(pendingDeletion = active.copy(remainingSeconds = remaining))
                    } else {
                        current
                    }
                }
            }
            delay(undoTickMs)
            if (activePendingDeletionId != newToken) return@launch
            commitDeletion(pending, token = newToken)
        }
    }

    fun cancelPendingDeletion() {
        pendingDeleteTimerJob?.cancel()
        pendingDeleteTimerJob = null
        activePendingDeletionId += 1
        hiddenPendingChatIdFlow.value = null
        _uiState.update { it.copy(pendingDeletion = null) }
    }

    private suspend fun commitDeletion(pending: PendingChatDeletion, token: Long?) {
        val isStillCurrent = token != null && activePendingDeletionId == token
        if (isStillCurrent) {
            _uiState.update { it.copy(pendingDeletion = null) }
        }
        val result = if (pending.capabilities.isSavedMessages) {
            chatRepository.clearChatHistory(pending.chat.id, revoke = false)
        } else {
            chatRepository.deleteOrLeaveChat(pending.chat.id, deleteForAll = pending.deleteForAll)
        }
        when (result) {
            is AppResult.Success -> {
                if (!pending.capabilities.isSavedMessages &&
                    pending.chat.id in settingsRepository.appearance.value.lockedChatIds
                ) {
                    settingsRepository.setChatLocked(pending.chat.id, false)
                }
                if (isStillCurrent && hiddenPendingChatIdFlow.value == pending.chat.id) {
                    hiddenPendingChatIdFlow.value = null
                }
            }
            is AppResult.Error -> {
                if (isStillCurrent) {
                    if (hiddenPendingChatIdFlow.value == pending.chat.id) {
                        hiddenPendingChatIdFlow.value = null
                    }
                    _uiState.update {
                        it.copy(
                            pendingDeletion = null,
                            errorMessage = result.message.ifBlank { "Не удалось удалить чат" },
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            errorMessage = result.message.ifBlank { "Не удалось удалить чат" },
                        )
                    }
                }
            }
        }
    }

    fun requestPinForOpen(chat: ChatSummary, targetMessageId: Long? = null) {
        _uiState.update {
            it.copy(
                pendingPinAction = PinGateAction.OpenChat(chat, targetMessageId = targetMessageId),
                pinErrorMessage = null,
            )
        }
    }

    fun requestPinForOpenMessage(chatId: Long, messageId: Long) {
        val knownChat = chatRepository.chats.value.firstOrNull { it.id == chatId }
            ?: chatRepository.archivedChats.value.firstOrNull { it.id == chatId }
            ?: ChatSummary(
                id = chatId,
                title = "Заблокированный чат",
                kind = ChatKind.PRIVATE,
            )
        requestPinForOpen(knownChat, targetMessageId = messageId)
    }

    fun dismissPinDialog() {
        _uiState.update {
            it.copy(
                pendingPinAction = null,
                pinErrorMessage = null,
            )
        }
    }

    fun clearPinError() {
        if (_uiState.value.pinErrorMessage != null) {
            _uiState.update { it.copy(pinErrorMessage = null) }
        }
    }

    /**
     * Verifies the entered chat lock PIN against [NetzSettingsRepository.verifyChatLockPin].
     * Returns the chat ID to navigate to when the pending action was [PinGateAction.OpenChat],
     * or null if verification failed or the action was [PinGateAction.UnlockChat] /
     * [PinGateAction.DeleteChat].
     */
    fun submitChatLockPin(pin: String): Long? {
        val action = _uiState.value.pendingPinAction ?: return null
        if (pin.isEmpty()) {
            _uiState.update { it.copy(pinErrorMessage = "Введите код-пароль") }
            return null
        }
        val verified = settingsRepository.verifyChatLockPin(pin)
        if (!verified) {
            _uiState.update { it.copy(pinErrorMessage = "Неверный код-пароль. Попробуйте ещё раз.") }
            return null
        }
        _uiState.update {
            it.copy(
                pendingPinAction = null,
                pinErrorMessage = null,
            )
        }
        return when (action) {
            is PinGateAction.OpenChat -> action.chat.id
            is PinGateAction.UnlockChat -> {
                viewModelScope.launch {
                    settingsRepository.setChatLocked(action.chat.id, false)
                }
                null
            }
            is PinGateAction.DeleteChat -> {
                openDeleteDialog(action.chat)
                null
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun resolveAvatarPath(chat: ChatSummary): String? {
        return resolveAvatarPathFromMap(chat.avatar, avatarPathsFlow.value)
    }

    fun onChatVisible(chat: ChatSummary) {
        chat.avatar?.let { ensureAvatarLoaded(it, isCurrentUser = false) }
    }

    private fun ensureAvatarsLoaded(chats: List<ChatSummary>) {
        chats.forEach { chat ->
            chat.avatar?.let { ensureAvatarLoaded(it, isCurrentUser = false) }
        }
    }

    private fun ensureAvatarLoaded(avatar: MediaFile, isCurrentUser: Boolean) {
        val fileId = avatar.fileId
        if (fileId <= 0) return

        val localPath = avatar.localPath
        if (avatar.hasUsableLocalFile && !localPath.isNullOrBlank()) {
            updateAvatarPath(fileId, localPath, isCurrentUser)
        }

        if (!avatarObservationJobs.containsKey(fileId)) {
            avatarObservationJobs[fileId] = viewModelScope.launch {
                mediaRepository.observeFile(fileId).collect { updated ->
                    val updatedPath = updated.localPath
                    if (updated.hasUsableLocalFile && !updatedPath.isNullOrBlank()) {
                        updateAvatarPath(
                            fileId = fileId,
                            path = updatedPath,
                            isCurrentUser = isCurrentUser || _uiState.value.currentUser?.avatar?.fileId == fileId,
                        )
                    }
                }
            }
        }

        if (!avatar.hasUsableLocalFile && avatar.canBeDownloaded && requestedAvatarFileIds.add(fileId)) {
            viewModelScope.launch {
                avatarDownloadSemaphore.withPermit {
                    val result = mediaRepository.downloadFile(fileId = fileId, priority = AVATAR_DOWNLOAD_PRIORITY)
                    when (result) {
                        is AppResult.Success -> {
                            val path = result.data.localPath
                            if (result.data.hasUsableLocalFile && !path.isNullOrBlank()) {
                                updateAvatarPath(
                                    fileId = fileId,
                                    path = path,
                                    isCurrentUser = isCurrentUser || _uiState.value.currentUser?.avatar?.fileId == fileId,
                                )
                            }
                        }
                        is AppResult.Error -> {
                            requestedAvatarFileIds.remove(fileId)
                        }
                    }
                }
            }
        }
    }

    private fun updateAvatarPath(fileId: Int, path: String, isCurrentUser: Boolean) {
        val existing = avatarPathsFlow.value[fileId]
        if (existing != path) {
            avatarPathsFlow.update { current ->
                if (current[fileId] == path) current else current + (fileId to path)
            }
        }
        if (isCurrentUser) {
            _uiState.update { current ->
                if (current.currentUserAvatarPath == path) current else current.copy(currentUserAvatarPath = path)
            }
        }
    }

    private fun resolveAvatarPathFromMap(
        avatar: MediaFile?,
        avatarPaths: Map<Int, String>,
    ): String? {
        avatar ?: return null
        return avatarPaths[avatar.fileId]?.takeIf { it.isNotBlank() }
            ?: avatar.localPath?.takeIf { it.isNotBlank() }
    }

    private fun filterLocalChats(
        chats: List<ChatSummary>,
        query: String,
        lockedChatIds: Set<Long>,
    ): List<ChatSummary> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        return chats.filter { chat ->
            if (chat.title.lowercase().contains(normalized)) {
                true
            } else if (chat.id in lockedChatIds) {
                false
            } else {
                chat.lastMessagePreview.lowercase().contains(normalized)
            }
        }
    }

    private fun buildTabs(
        mainChats: List<ChatSummary>,
        allKnownChats: List<ChatSummary>,
        chatFolders: List<TelegramChatFolder>,
    ): List<ChatTabItem> {
        val result = ArrayList<ChatTabItem>(1 + chatFolders.size + BUILT_IN_SECONDARY_FILTERS.size)
        result.add(
            ChatTabItem(
                tab = ChatTab.BuiltIn(ChatFilter.ALL),
                unreadCount = mainChats.count { it.hasUnread },
            ),
        )
        chatFolders.forEach { folder ->
            result.add(
                ChatTabItem(
                    tab = ChatTab.TelegramFolder(folder),
                    unreadCount = allKnownChats.count { it.hasUnread && folder.id in it.folderIds },
                ),
            )
        }
        BUILT_IN_SECONDARY_FILTERS.forEach { filter ->
            result.add(
                ChatTabItem(
                    tab = ChatTab.BuiltIn(filter),
                    unreadCount = mainChats.count { it.hasUnread && matchesFilter(it, filter) },
                ),
            )
        }
        return result
    }

    private fun matchesFilter(chat: ChatSummary, filter: ChatFilter): Boolean = when (filter) {
        ChatFilter.ALL -> true
        ChatFilter.PRIVATE -> (chat.kind == ChatKind.PRIVATE && !chat.isBot) || chat.kind == ChatKind.SECRET
        ChatFilter.GROUPS -> chat.kind == ChatKind.BASIC_GROUP || chat.kind == ChatKind.SUPERGROUP
        ChatFilter.CHANNELS -> chat.kind == ChatKind.CHANNEL
        ChatFilter.BOTS -> chat.kind == ChatKind.PRIVATE && chat.isBot
        ChatFilter.UNREAD -> chat.hasUnread
    }

    override fun onCleared() {
        super.onCleared()
        remoteSearchJob?.cancel()
        folderLoadJob?.cancel()
        previewObserveJob?.cancel()
        previewLoadJob?.cancel()
        deleteCapabilitiesJob?.cancel()
        val pending = _uiState.value.pendingDeletion
        pendingDeleteTimerJob?.cancel()
        if (pending != null) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                withContext(NonCancellable) {
                    val result = if (pending.capabilities.isSavedMessages) {
                        chatRepository.clearChatHistory(pending.chat.id, revoke = false)
                    } else {
                        chatRepository.deleteOrLeaveChat(pending.chat.id, deleteForAll = pending.deleteForAll)
                    }
                    if (result is AppResult.Success &&
                        !pending.capabilities.isSavedMessages &&
                        pending.chat.id in settingsRepository.appearance.value.lockedChatIds
                    ) {
                        settingsRepository.setChatLocked(pending.chat.id, false)
                    }
                }
            }
        }
        avatarObservationJobs.values.forEach { it.cancel() }
        avatarObservationJobs.clear()
    }

    companion object {
        const val UNDO_TIMEOUT_SECONDS = 5
        private const val DEFAULT_UNDO_TICK_MS = 1_000L
        private const val INITIAL_PAGE_SIZE = 40
        private const val ARCHIVE_INITIAL_PAGE_SIZE = 30
        private const val PAGE_SIZE = 30
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val GLOBAL_SEARCH_LIMIT = 25
        private const val MAX_RECENT_SEARCHES = 8
        private const val AVATAR_DOWNLOAD_PRIORITY = 8
        private const val MAX_CONCURRENT_AVATAR_DOWNLOADS = 4
        private const val PREVIEW_HISTORY_LIMIT = 10
        private const val PREVIEW_MESSAGE_LIMIT = 6

        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val TIME_WITH_SECONDS_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.getDefault())

        private val BUILT_IN_SECONDARY_FILTERS: List<ChatFilter> = listOf(
            ChatFilter.PRIVATE,
            ChatFilter.GROUPS,
            ChatFilter.CHANNELS,
            ChatFilter.BOTS,
        )

        val DEFAULT_TABS: List<ChatTabItem> = listOf(
            ChatTabItem(ChatTab.BuiltIn(ChatFilter.ALL), 0),
            ChatTabItem(ChatTab.BuiltIn(ChatFilter.PRIVATE), 0),
            ChatTabItem(ChatTab.BuiltIn(ChatFilter.GROUPS), 0),
            ChatTabItem(ChatTab.BuiltIn(ChatFilter.CHANNELS), 0),
            ChatTabItem(ChatTab.BuiltIn(ChatFilter.BOTS), 0),
        )

        private fun formatChatTimestamp(
            epochSec: Int,
            today: LocalDate,
            zoneId: ZoneId,
            showTimeWithSeconds: Boolean,
        ): String = NetzRussianFormat.formatChatListTimestamp(
            epochSec = epochSec,
            today = today,
            zoneId = zoneId,
            showTimeWithSeconds = showTimeWithSeconds,
        )

        private fun formatPreviewMessageTime(
            epochSec: Int,
            zoneId: ZoneId,
            showTimeWithSeconds: Boolean,
        ): String {
            if (epochSec <= 0) return ""
            val zoned = Instant.ofEpochSecond(epochSec.toLong()).atZone(zoneId)
            val formatter = if (showTimeWithSeconds) TIME_WITH_SECONDS_FORMATTER else TIME_FORMATTER
            return zoned.format(formatter)
        }

        fun factory(
            chatRepository: ChatRepository,
            messageRepository: MessageRepository,
            authRepository: AuthRepository,
            userRepository: UserRepository,
            mediaRepository: MediaRepository,
            settingsRepository: NetzSettingsRepository,
            netzCoreRegistry: NetzCoreRegistry? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ChatsViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return ChatsViewModel(
                    chatRepository = chatRepository,
                    messageRepository = messageRepository,
                    authRepository = authRepository,
                    userRepository = userRepository,
                    mediaRepository = mediaRepository,
                    settingsRepository = settingsRepository,
                    netzCoreRegistry = netzCoreRegistry,
                ) as T
            }
        }
    }
}
