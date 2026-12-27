package com.netzgram.feature.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.netzgram.core.designsystem.NetzAvatar
import com.netzgram.core.designsystem.NetzDeleteChatDialog
import com.netzgram.core.designsystem.NetzErrorBanner
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzSectionCard
import com.netzgram.core.designsystem.NetzShimmerBox
import com.netzgram.core.designsystem.NetzSquircleIcon
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.chatDeleteMenuLabel
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.designsystem.netzTranslucentBarColor
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.ChatDeleteCapabilities
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatProfileInfo
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.NetzSettingsRepository
import com.netzgram.core.model.UserPresence
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatProfileUiState(
    val chatId: Long,
    val profile: ChatProfileInfo? = null,
    val avatarLocalPath: String? = null,
    val isChatLocked: Boolean = false,
    val hidePhoneNumber: Boolean = false,
    val hasChatLockPin: Boolean = false,
    val isLoading: Boolean = true,
    val isActionInProgress: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val deleteCapabilities: ChatDeleteCapabilities? = null,
    val isDeletingChat: Boolean = false,
    val chatDeleted: Boolean = false,
)

class ChatProfileViewModel(
    private val chatId: Long,
    private val chatRepository: ChatRepository,
    private val mediaRepository: MediaRepository,
    private val settingsRepository: NetzSettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ChatProfileUiState(
            chatId = chatId,
            isChatLocked = chatId in settingsRepository.appearance.value.lockedChatIds,
            hidePhoneNumber = settingsRepository.appearance.value.hidePhoneNumber,
            hasChatLockPin = settingsRepository.appearance.value.hasChatLockPin,
        ),
    )
    val uiState: StateFlow<ChatProfileUiState> = _uiState.asStateFlow()

    private var observedAvatarFileId: Int? = null
    private var avatarObserverJob: Job? = null
    private var deleteCapabilitiesJob: Job? = null

    init {
        observeAppearance()
        observeChatSummary()
        loadProfile()
    }

    private fun observeAppearance() {
        viewModelScope.launch {
            settingsRepository.appearance.collect { appearance ->
                _uiState.update { state ->
                    state.copy(
                        isChatLocked = chatId in appearance.lockedChatIds,
                        hidePhoneNumber = appearance.hidePhoneNumber,
                        hasChatLockPin = appearance.hasChatLockPin,
                    )
                }
            }
        }
    }

    private fun observeChatSummary() {
        viewModelScope.launch {
            chatRepository.observeChat(chatId).collect { summary ->
                if (summary != null) {
                    _uiState.update { state ->
                        val current = state.profile
                        val updatedProfile = current?.copy(
                            title = summary.title.ifBlank { current.title },
                            isMuted = summary.isMuted,
                            isPinned = summary.isPinned,
                            isBot = summary.isBot || current.isBot,
                            canSendMessages = summary.canSendMessages,
                            avatar = summary.avatar ?: current.avatar,
                        )
                        val readyPath = summary.avatar?.localPath?.takeIf {
                            summary.avatar?.hasUsableLocalFile == true
                        }
                        state.copy(
                            profile = updatedProfile,
                            avatarLocalPath = readyPath ?: state.avatarLocalPath,
                        )
                    }
                    trackAvatar(summary.avatar ?: _uiState.value.profile?.avatar)
                }
            }
        }
    }

    private fun loadProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.profile == null, errorMessage = null) }
            when (val result = chatRepository.getChatProfile(chatId)) {
                is AppResult.Success -> {
                    val info = result.data
                    val readyPath = info.avatar?.localPath?.takeIf {
                        info.avatar?.hasUsableLocalFile == true
                    }
                    _uiState.update { state ->
                        state.copy(
                            profile = info,
                            avatarLocalPath = readyPath ?: state.avatarLocalPath,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                    trackAvatar(info.avatar)
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = result.message.ifBlank { "Не удалось загрузить профиль" },
                        )
                    }
                }
            }
        }
    }

    private fun trackAvatar(avatar: MediaFile?) {
        if (avatar == null || avatar.fileId <= 0) return
        if (avatar.hasUsableLocalFile && !avatar.localPath.isNullOrBlank()) {
            _uiState.update { it.copy(avatarLocalPath = avatar.localPath) }
            return
        }
        if (observedAvatarFileId == avatar.fileId && avatarObserverJob?.isActive == true) {
            return
        }
        observedAvatarFileId = avatar.fileId
        avatarObserverJob?.cancel()
        avatarObserverJob = viewModelScope.launch {
            mediaRepository.observeFile(avatar.fileId).collect { file ->
                if (file.hasUsableLocalFile && !file.localPath.isNullOrBlank()) {
                    _uiState.update { it.copy(avatarLocalPath = file.localPath) }
                }
            }
        }
        if (avatar.canBeDownloaded && !avatar.isDownloading) {
            viewModelScope.launch {
                mediaRepository.downloadFile(avatar.fileId)
            }
        }
    }

    fun refresh() {
        loadProfile()
    }

    fun toggleMute() {
        val current = _uiState.value.profile ?: return
        if (_uiState.value.isActionInProgress) return
        val targetMute = !current.isMuted
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true) }
            when (val result = chatRepository.toggleMuteChat(chatId, targetMute)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            profile = state.profile?.copy(isMuted = targetMute),
                            isActionInProgress = false,
                            snackbarMessage = if (targetMute) "Уведомления отключены" else "Уведомления включены",
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            isActionInProgress = false,
                            snackbarMessage = result.message.ifBlank { "Не удалось изменить настройки уведомлений" },
                        )
                    }
                }
            }
        }
    }

    fun togglePin() {
        val current = _uiState.value.profile ?: return
        if (_uiState.value.isActionInProgress) return
        val targetPin = !current.isPinned
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true) }
            when (val result = chatRepository.togglePinChat(chatId, targetPin)) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            profile = state.profile?.copy(isPinned = targetPin),
                            isActionInProgress = false,
                            snackbarMessage = if (targetPin) "Чат закреплён" else "Чат откреплён",
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            isActionInProgress = false,
                            snackbarMessage = result.message.ifBlank { "Не удалось изменить закрепление чата" },
                        )
                    }
                }
            }
        }
    }

    fun toggleChatLock() {
        if (_uiState.value.isActionInProgress) return
        val targetLocked = !_uiState.value.isChatLocked
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true) }
            settingsRepository.setChatLocked(chatId, targetLocked)
            _uiState.update { state ->
                val message = when {
                    !targetLocked -> "Защита код-паролем отключена"
                    state.hasChatLockPin -> "Чат защищён код-паролем"
                    else -> "Чат заблокирован (задайте код-пароль в настройках)"
                }
                state.copy(
                    isChatLocked = targetLocked,
                    isActionInProgress = false,
                    snackbarMessage = message,
                )
            }
        }
    }

    fun requestDeleteOrLeaveChat() {
        if (deleteCapabilitiesJob?.isActive == true || _uiState.value.isDeletingChat) return
        deleteCapabilitiesJob = viewModelScope.launch {
            when (val result = chatRepository.getChatDeleteCapabilities(chatId)) {
                is AppResult.Success -> {
                    val isSaved = _uiState.value.profile?.isSavedMessages == true
                    val normalized = if (isSaved) {
                        result.data.copy(isSavedMessages = true)
                    } else {
                        result.data
                    }
                    _uiState.update { state ->
                        state.copy(deleteCapabilities = normalized)
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            snackbarMessage = result.message.ifBlank { "Не удалось получить данные о чате" },
                        )
                    }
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
            if (capabilities.isSavedMessages) {
                when (val result = chatRepository.clearChatHistory(chatId, revoke = false)) {
                    is AppResult.Success -> {
                        _uiState.update { state ->
                            state.copy(
                                deleteCapabilities = null,
                                isDeletingChat = false,
                                snackbarMessage = "История «Избранного» очищена",
                            )
                        }
                    }
                    is AppResult.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                deleteCapabilities = null,
                                isDeletingChat = false,
                                snackbarMessage = result.message.ifBlank { "Не удалось удалить чат" },
                            )
                        }
                    }
                }
            } else {
                when (val result = chatRepository.deleteOrLeaveChat(chatId, deleteForAll = deleteForAll)) {
                    is AppResult.Success -> {
                        if (chatId in settingsRepository.appearance.value.lockedChatIds) {
                            settingsRepository.setChatLocked(chatId, false)
                        }
                        _uiState.update { state ->
                            state.copy(
                                deleteCapabilities = null,
                                isDeletingChat = false,
                                chatDeleted = true,
                            )
                        }
                    }
                    is AppResult.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                deleteCapabilities = null,
                                isDeletingChat = false,
                                snackbarMessage = result.message.ifBlank { "Не удалось удалить чат" },
                            )
                        }
                    }
                }
            }
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        deleteCapabilitiesJob?.cancel()
        super.onCleared()
    }

    companion object {
        fun factory(
            chatId: Long,
            chatRepository: ChatRepository,
            mediaRepository: MediaRepository,
            settingsRepository: NetzSettingsRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ChatProfileViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return ChatProfileViewModel(
                    chatId = chatId,
                    chatRepository = chatRepository,
                    mediaRepository = mediaRepository,
                    settingsRepository = settingsRepository,
                ) as T
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatProfileScreen(
    viewModel: ChatProfileViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    chatRepository: ChatRepository? = null,
    messageRepository: MessageRepository? = null,
    onOpenMessage: ((Long) -> Unit)? = null,
    onChatDeleted: () -> Unit = {},
    onStopPlaybackForChat: (Long) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.chatDeleted) {
        if (uiState.chatDeleted) {
            onChatDeleted()
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val copyToClipboard: (label: String, text: String, feedback: String) -> Unit = { label, text, feedback ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        viewModel.showMessage(feedback)
    }

    val profile = uiState.profile
    val topBarTitle = when {
        profile == null -> "Профиль"
        profile.isBot -> "О боте"
        profile.kind == ChatKind.CHANNEL -> "О канале"
        profile.kind == ChatKind.BASIC_GROUP || profile.kind == ChatKind.SUPERGROUP -> "О группе"
        else -> "Профиль"
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.obsidianBg,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = colors.surfaceElevated,
                    contentColor = colors.textPrimary,
                    actionColor = colors.neonMint,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = topBarTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.netzPressScale(scale = 0.9f),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад",
                            tint = colors.textPrimary,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refresh() },
                        modifier = Modifier.netzPressScale(scale = 0.9f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Обновить",
                            tint = colors.textSecondary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = netzTranslucentBarColor(),
                    scrolledContainerColor = netzTranslucentBarColor(alpha = 0.96f),
                    titleContentColor = colors.textPrimary,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(colors.obsidianBg),
        ) {
            when {
                uiState.isLoading && profile == null -> {
                    ProfileLoadingState()
                }
                profile == null && !uiState.errorMessage.isNullOrBlank() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        NetzErrorBanner(
                            message = uiState.errorMessage ?: "Не удалось загрузить профиль",
                            onRetry = { viewModel.refresh() },
                        )
                    }
                }
                profile != null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (!uiState.errorMessage.isNullOrBlank()) {
                            item(key = "error_banner") {
                                NetzErrorBanner(
                                    message = uiState.errorMessage ?: "",
                                    onRetry = { viewModel.refresh() },
                                )
                            }
                        }

                        item(key = "hero") {
                            ProfileHeroCard(
                                profile = profile,
                                avatarLocalPath = uiState.avatarLocalPath,
                                onCopyUsername = { username ->
                                    copyToClipboard(
                                        "Имя пользователя",
                                        "@$username",
                                        "Скопировано: @$username",
                                    )
                                },
                                onCopyId = { id ->
                                    copyToClipboard(
                                        "ID чата",
                                        id.toString(),
                                        "ID скопирован: $id",
                                    )
                                },
                                onCopyDc = { dcId ->
                                    copyToClipboard(
                                        "Дата-центр",
                                        "DC $dcId",
                                        "Скопировано: DC $dcId",
                                    )
                                },
                            )
                        }

                        item(key = "quick_actions") {
                            QuickActionsRow(
                                profile = profile,
                                isChatLocked = uiState.isChatLocked,
                                isBusy = uiState.isActionInProgress,
                                onToggleMute = { viewModel.toggleMute() },
                                onTogglePin = { viewModel.togglePin() },
                                onToggleLock = { viewModel.toggleChatLock() },
                                onCopyUsernameOrLink = { username ->
                                    val link = "https://t.me/$username"
                                    copyToClipboard(
                                        "Ссылка",
                                        link,
                                        "Ссылка скопирована",
                                    )
                                },
                            )
                        }

                        if (!profile.description.isNullOrBlank()) {
                            item(key = "about") {
                                val aboutText = profile.description.orEmpty().trim()
                                val sectionTitle = when {
                                    profile.isBot -> "О боте"
                                    profile.kind == ChatKind.PRIVATE || profile.kind == ChatKind.SECRET -> "О себе"
                                    else -> "Описание"
                                }
                                val copyFeedback = when {
                                    profile.isBot -> "Описание бота скопировано"
                                    profile.kind == ChatKind.PRIVATE || profile.kind == ChatKind.SECRET -> "Текст «О себе» скопирован"
                                    else -> "Описание скопировано"
                                }
                                NetzSectionCard(title = sectionTitle) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .netzPressScale(scale = 0.985f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .combinedClickable(
                                                onClick = {},
                                                onLongClick = {
                                                    copyToClipboard(
                                                        sectionTitle,
                                                        aboutText,
                                                        copyFeedback,
                                                    )
                                                },
                                            ),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = aboutText,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(
                                            onClick = {
                                                copyToClipboard(
                                                    sectionTitle,
                                                    aboutText,
                                                    copyFeedback,
                                                )
                                            },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .netzPressScale(scale = 0.88f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "Копировать",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "details") {
                            ProfileDetailsCard(
                                profile = profile,
                                hidePhoneNumber = uiState.hidePhoneNumber,
                                isChatLocked = uiState.isChatLocked,
                                onCopyPhone = { phone ->
                                    copyToClipboard("Телефон", phone, "Номер телефона скопирован")
                                },
                                onCopyUsername = { username ->
                                    copyToClipboard("Имя пользователя", "@$username", "Скопировано: @$username")
                                },
                            )
                        }

                        if (chatRepository != null && messageRepository != null) {
                            item(key = "shared_media") {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    color = colors.surface,
                                    border = BorderStroke(1.dp, colors.border),
                                ) {
                                    ChatProfileSharedMediaSection(
                                        chatId = uiState.chatId,
                                        chatKind = profile.kind,
                                        chatRepository = chatRepository,
                                        messageRepository = messageRepository,
                                        onMessageClick = { messageId ->
                                            onOpenMessage?.invoke(messageId)
                                        },
                                        onMemberClick = { member ->
                                            val target = member.username
                                                ?.takeIf { it.isNotBlank() }
                                                ?.let { "@$it" }
                                                ?: member.displayName
                                            copyToClipboard("Участник", target, "Скопировано: $target")
                                        },
                                        modifier = Modifier.clip(RoundedCornerShape(18.dp)),
                                    )
                                }
                            }
                        }

                        item(key = "danger_action") {
                            DeleteOrLeaveChatCard(
                                profile = profile,
                                enabled = !uiState.isDeletingChat && !uiState.isActionInProgress,
                                onClick = { viewModel.requestDeleteOrLeaveChat() },
                            )
                        }

                        item(key = "bottom_spacer") {
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }

    val deleteCapabilities = uiState.deleteCapabilities
    if (deleteCapabilities != null) {
        NetzDeleteChatDialog(
            capabilities = deleteCapabilities,
            avatarPath = uiState.avatarLocalPath,
            initials = profile?.initials ?: "N",
            isSubmitting = uiState.isDeletingChat,
            onDismiss = viewModel::dismissDeleteDialog,
            onConfirm = { deleteForAll ->
                onStopPlaybackForChat(uiState.chatId)
                viewModel.confirmDeleteOrLeaveChat(deleteForAll)
            },
        )
    }
}

@Composable
private fun DeleteOrLeaveChatCard(
    profile: ChatProfileInfo,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    val haptic = LocalHapticFeedback.current
    val label = chatDeleteMenuLabel(profile.kind, profile.isSavedMessages)
    val subtitle = when {
        profile.isSavedMessages -> "Удалить все сообщения из «Избранного»"
        profile.kind == ChatKind.CHANNEL -> "Отписаться от канала и убрать его из списка"
        profile.kind == ChatKind.BASIC_GROUP || profile.kind == ChatKind.SUPERGROUP -> "Выйти из группы и убрать её из списка"
        profile.kind == ChatKind.SECRET -> "Закрыть секретный чат и удалить переписку"
        else -> "Удалить чат и историю сообщений"
    }
    val icon = when {
        profile.isSavedMessages -> Icons.Rounded.DeleteSweep
        profile.kind == ChatKind.CHANNEL || profile.kind == ChatKind.BASIC_GROUP || profile.kind == ChatKind.SUPERGROUP ->
            Icons.AutoMirrored.Rounded.ExitToApp
        else -> Icons.Rounded.DeleteOutline
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.97f, haptic = false, enabled = enabled)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(0.5.dp, colors.danger.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NetzSquircleIcon(
                icon = icon,
                tint = colors.danger,
                size = 38.dp,
                iconSize = 20.dp,
                cornerRadius = 11.dp,
                contentDescription = label,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = colors.danger,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProfileHeroCard(
    profile: ChatProfileInfo,
    avatarLocalPath: String?,
    onCopyUsername: (String) -> Unit,
    onCopyId: (Long) -> Unit,
    onCopyDc: (Int) -> Unit,
) {
    val colors = NetzTheme.colors
    val isOnline = profile.presence == UserPresence.ONLINE && !profile.isBot
    val subtitleText = formatProfileSubtitle(profile)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.emeraldSubtle.copy(alpha = 0.65f),
                            colors.surface,
                        ),
                    ),
                )
                .padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NetzAvatar(
                    title = profile.title,
                    initials = profile.initials,
                    avatarPath = avatarLocalPath,
                    size = 96.dp,
                    isOnline = isOnline,
                    showEmeraldRing = true,
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = profile.title.ifBlank { "Чат" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (profile.isVerified) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Подтверждено",
                            tint = colors.neonMint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                if (!profile.username.isNullOrBlank()) {
                    val cleanUsername = profile.username.orEmpty().removePrefix("@")
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .netzPressScale(scale = 0.94f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onCopyUsername(cleanUsername) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "@$cleanUsername",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                color = colors.emerald,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isOnline) colors.neonMint else colors.textSecondary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    Surface(
                        modifier = Modifier
                            .netzPressScale(scale = 0.94f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onCopyId(profile.chatId) },
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ID: ${profile.chatId}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = NetzMonoFontFamily,
                                    color = colors.neonMint,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Копировать ID",
                                tint = colors.emerald,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    val dcId = profile.dcId
                    if (dcId != null && dcId > 0) {
                        Surface(
                            modifier = Modifier
                                .netzPressScale(scale = 0.94f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onCopyDc(dcId) },
                            shape = RoundedCornerShape(10.dp),
                            color = colors.emeraldSubtle,
                            border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = "Дата-центр",
                                    tint = colors.emerald,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "DC $dcId",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = NetzMonoFontFamily,
                                        color = colors.neonMint,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionsRow(
    profile: ChatProfileInfo,
    isChatLocked: Boolean,
    isBusy: Boolean,
    onToggleMute: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onCopyUsernameOrLink: (String) -> Unit,
) {
    val colors = NetzTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QuickActionCard(
            icon = if (profile.isMuted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
            label = if (profile.isMuted) "Вкл. звук" else "Выкл. звук",
            tint = if (profile.isMuted) colors.neonMint else Color(0xFF5C9DFF),
            isActive = profile.isMuted,
            enabled = !isBusy,
            onClick = onToggleMute,
            modifier = Modifier.weight(1f),
        )
        QuickActionCard(
            icon = Icons.Rounded.PushPin,
            label = if (profile.isPinned) "Открепить" else "Закрепить",
            tint = if (profile.isPinned) colors.neonMint else Color(0xFFFFB020),
            isActive = profile.isPinned,
            enabled = !isBusy,
            onClick = onTogglePin,
            modifier = Modifier.weight(1f),
        )
        QuickActionCard(
            icon = if (isChatLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            label = "Код-пароль",
            tint = if (isChatLocked) colors.neonMint else Color(0xFFAB7CFF),
            isActive = isChatLocked,
            enabled = !isBusy,
            onClick = onToggleLock,
            modifier = Modifier.weight(1f),
        )
        val username = profile.username?.removePrefix("@")?.takeIf { it.isNotBlank() }
        if (username != null) {
            QuickActionCard(
                icon = Icons.Rounded.Link,
                label = "Ссылка",
                tint = colors.emerald,
                isActive = false,
                enabled = true,
                onClick = { onCopyUsernameOrLink(username) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    icon: ImageVector,
    label: String,
    tint: Color,
    isActive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val containerColor = if (isActive) colors.emeraldSubtle else colors.surface
    val borderColor = if (isActive) colors.emerald.copy(alpha = 0.6f) else colors.border
    val contentColor = if (isActive) colors.neonMint else colors.textPrimary

    Surface(
        modifier = modifier
            .netzPressScale(scale = 0.94f, enabled = enabled)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            NetzSquircleIcon(
                icon = icon,
                tint = if (enabled) tint else colors.textMuted,
                size = 34.dp,
                iconSize = 18.dp,
                cornerRadius = 10.dp,
                contentDescription = label,
            )
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) contentColor else colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProfileDetailsCard(
    profile: ChatProfileInfo,
    hidePhoneNumber: Boolean,
    isChatLocked: Boolean,
    onCopyPhone: (String) -> Unit,
    onCopyUsername: (String) -> Unit,
) {
    val colors = NetzTheme.colors
    val typeLabel = when {
        profile.isBot -> "Бот"
        profile.kind == ChatKind.CHANNEL -> "Канал"
        profile.kind == ChatKind.SUPERGROUP -> "Супергруппа"
        profile.kind == ChatKind.BASIC_GROUP -> "Группа"
        profile.kind == ChatKind.SECRET -> "Секретный чат"
        else -> "Личный чат"
    }
    val typeIcon = when {
        profile.isBot -> Icons.Rounded.SmartToy
        profile.kind == ChatKind.CHANNEL -> Icons.Rounded.Campaign
        profile.kind == ChatKind.SUPERGROUP || profile.kind == ChatKind.BASIC_GROUP -> Icons.Rounded.Group
        profile.kind == ChatKind.SECRET -> Icons.Rounded.Lock
        else -> Icons.Rounded.Person
    }
    val permissionLabel = if (profile.canSendMessages) {
        "Отправка сообщений разрешена"
    } else {
        "Только чтение"
    }

    NetzSectionCard(title = "Подробности") {
        DetailRow(
            icon = typeIcon,
            iconTint = Color(0xFF5C9DFF),
            label = "Тип",
            value = typeLabel,
        )

        val cleanUsername = profile.username?.removePrefix("@")?.takeIf { it.isNotBlank() }
        if (cleanUsername != null) {
            NetzHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
            DetailRow(
                icon = Icons.Rounded.AlternateEmail,
                iconTint = colors.emerald,
                label = "Имя пользователя",
                value = "@$cleanUsername",
                valueColor = colors.emerald,
                onClick = { onCopyUsername(cleanUsername) },
            )
        }

        if (!profile.phoneNumber.isNullOrBlank() && !hidePhoneNumber) {
            val phone = profile.phoneNumber.orEmpty()
            NetzHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
            DetailRow(
                icon = Icons.Rounded.Phone,
                iconTint = Color(0xFF34C759),
                label = "Телефон",
                value = phone,
                onClick = { onCopyPhone(phone) },
            )
        }

        NetzHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
        DetailRow(
            icon = Icons.Rounded.ChatBubbleOutline,
            iconTint = Color(0xFFFF9F0A),
            label = "Права",
            value = permissionLabel,
        )

        NetzHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
        DetailRow(
            icon = if (isChatLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            iconTint = Color(0xFFAB7CFF),
            label = "Код-пароль",
            value = if (isChatLocked) "Включён" else "Выключен",
            valueColor = if (isChatLocked) colors.neonMint else colors.textPrimary,
        )

        val dcId = profile.dcId
        if (dcId != null && dcId > 0) {
            NetzHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
            DetailRow(
                icon = Icons.Rounded.Dns,
                iconTint = Color(0xFF2CC295),
                label = "Дата-центр",
                value = "DC $dcId",
                valueColor = colors.neonMint,
                isMonospace = true,
            )
        }

        NetzHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
        DetailRow(
            icon = Icons.Rounded.Info,
            iconTint = Color(0xFF64D2FF),
            label = "ID чата",
            value = profile.chatId.toString(),
            isMonospace = true,
        )
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color? = null,
    isMonospace: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = NetzTheme.colors
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.98f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetzSquircleIcon(
            icon = icon,
            tint = iconTint,
            size = 36.dp,
            iconSize = 18.dp,
            cornerRadius = 11.dp,
            contentDescription = label,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = value,
                style = if (isMonospace) {
                    MaterialTheme.typography.bodyMedium.copy(fontFamily = NetzMonoFontFamily)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                color = valueColor ?: colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProfileLoadingState() {
    val colors = NetzTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NetzShimmerBox(
                    modifier = Modifier.size(96.dp),
                    shape = CircleShape,
                )
                Spacer(modifier = Modifier.height(16.dp))
                NetzShimmerBox(
                    modifier = Modifier
                        .width(168.dp)
                        .height(20.dp),
                    shape = RoundedCornerShape(8.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                NetzShimmerBox(
                    modifier = Modifier
                        .width(116.dp)
                        .height(14.dp),
                    shape = RoundedCornerShape(6.dp),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NetzShimmerBox(
                        modifier = Modifier
                            .width(108.dp)
                            .height(28.dp),
                        shape = RoundedCornerShape(10.dp),
                    )
                    NetzShimmerBox(
                        modifier = Modifier
                            .width(68.dp)
                            .height(28.dp),
                        shape = RoundedCornerShape(10.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(3) {
                NetzShimmerBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp),
                    shape = RoundedCornerShape(16.dp),
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NetzShimmerBox(
                    modifier = Modifier
                        .width(110.dp)
                        .height(14.dp),
                    shape = RoundedCornerShape(6.dp),
                )
                repeat(4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NetzShimmerBox(
                            modifier = Modifier.size(36.dp),
                            shape = RoundedCornerShape(11.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            NetzShimmerBox(
                                modifier = Modifier
                                    .width(92.dp)
                                    .height(10.dp),
                                shape = RoundedCornerShape(5.dp),
                            )
                            NetzShimmerBox(
                                modifier = Modifier
                                    .width(156.dp)
                                    .height(13.dp),
                                shape = RoundedCornerShape(6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatProfileSubtitle(profile: ChatProfileInfo): String {
    return when {
        profile.isBot -> "бот"
        profile.kind == ChatKind.CHANNEL -> {
            val count = profile.memberCount ?: 0
            if (count > 0) {
                NetzRussianFormat.formatSubscribers(count)
            } else {
                "канал"
            }
        }
        profile.kind == ChatKind.BASIC_GROUP || profile.kind == ChatKind.SUPERGROUP -> {
            val count = profile.memberCount ?: 0
            if (count > 0) {
                NetzRussianFormat.formatMembers(count)
            } else {
                "группа"
            }
        }
        else -> NetzRussianFormat.formatPresence(
            presence = profile.presence,
            lastSeenEpochSec = profile.lastSeenEpochSec,
            isBot = profile.isBot,
        )
    }
}
