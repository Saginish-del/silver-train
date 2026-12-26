package com.netzgram.feature.chats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netzgram.core.designsystem.NetzAvatar
import com.netzgram.core.designsystem.NetzChatListShimmer
import com.netzgram.core.designsystem.NetzConnectionBanner
import com.netzgram.core.designsystem.NetzEmptyState
import com.netzgram.core.designsystem.NetzErrorBanner
import com.netzgram.core.designsystem.NetzLogoMark
import com.netzgram.core.designsystem.NetzPrimaryButton
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.NetzUnreadBadge
import com.netzgram.core.model.ChatDensity
import com.netzgram.core.model.ChatFilter
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.UserProfile
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private enum class ChatsTopBarMode {
    MAIN,
    ARCHIVE,
    SEARCH,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    viewModel: ChatsViewModel,
    onOpenChat: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NetzTheme.colors
    val pullToRefreshState = rememberPullToRefreshState()

    val latestOnOpenChat by rememberUpdatedState(onOpenChat)
    val latestLockedChatIds by rememberUpdatedState(uiState.lockedChatIds)
    val latestHasChatLockPin by rememberUpdatedState(uiState.hasChatLockPin)

    val handleChatClick = remember(viewModel) {
        { chat: ChatSummary ->
            val isLocked = chat.id in latestLockedChatIds
            if (isLocked && latestHasChatLockPin) {
                viewModel.requestPinForOpen(chat)
            } else {
                latestOnOpenChat(chat.id)
            }
        }
    }

    val showArchivedBanner = !uiState.isViewingArchive &&
        uiState.archivedChatsCount > 0 &&
        uiState.selectedTab == ChatTab.BuiltIn(ChatFilter.ALL)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidianBg)
            .statusBarsPadding(),
    ) {
        ChatsTopBar(
            isSearchActive = uiState.isSearchActive,
            isViewingArchive = uiState.isViewingArchive,
            archivedChatsCount = uiState.archivedChatsCount,
            searchQuery = uiState.searchQuery,
            currentUser = uiState.currentUser,
            currentUserAvatarPath = uiState.currentUserAvatarPath,
            showGhostButton = uiState.ghostModeFeatures.isNotEmpty(),
            activeGhostShieldsCount = uiState.activeGhostShieldsCount,
            onExitArchive = { viewModel.setArchiveView(false) },
            onGhostClick = viewModel::openGhostModeSheet,
            onSearchClick = { viewModel.onSearchActiveChange(true) },
            onSearchCancel = { viewModel.onSearchActiveChange(false) },
            onSearchQueryChange = viewModel::onSearchQueryChange,
            onSettingsClick = onOpenSettings,
        )

        NetzConnectionBanner(status = uiState.connectionStatus)

        if (!uiState.isSearchActive && !uiState.isViewingArchive) {
            ChatFolderTabs(
                tabs = uiState.tabs,
                selectedTab = uiState.selectedTab,
                onTabSelected = viewModel::onTabSelected,
            )
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            NetzErrorBanner(
                message = uiState.errorMessage.orEmpty(),
                onRetry = if (uiState.displayedChats.isEmpty()) viewModel::retryInitialLoad else viewModel::refreshChats,
                onDismiss = viewModel::dismissError,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (uiState.isSearchActive) {
            SearchResultsContent(
                query = uiState.searchQuery,
                localResults = uiState.localSearchResults,
                globalResults = uiState.globalSearchResults,
                isSearching = uiState.isSearching,
                searchError = uiState.searchError,
                onRetrySearch = viewModel::retrySearch,
                onChatClick = handleChatClick,
                onChatLongClick = viewModel::openChatPreview,
                onTogglePin = viewModel::togglePinChat,
                onToggleMute = viewModel::toggleMuteChat,
                onChatVisible = viewModel::onChatVisible,
            )
        } else {
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = viewModel::refreshChats,
                state = pullToRefreshState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = uiState.isRefreshing,
                        containerColor = colors.surfaceElevated,
                        color = colors.emerald,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when {
                    (uiState.isInitialLoading || uiState.isFolderLoading) &&
                        uiState.displayedChats.isEmpty() &&
                        !showArchivedBanner -> {
                        NetzChatListShimmer(itemCount = 9)
                    }

                    uiState.displayedChats.isEmpty() -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (showArchivedBanner) {
                                ArchivedChatsBannerRow(
                                    archivedCount = uiState.archivedChatsCount,
                                    archivedUnreadCount = uiState.archivedUnreadCount,
                                    previewTitles = uiState.archivedPreviewTitles,
                                    onClick = { viewModel.setArchiveView(true) },
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center,
                            ) {
                                val emptySpec = remember(uiState.isViewingArchive, uiState.selectedTab) {
                                    resolveEmptyStateSpec(
                                        isViewingArchive = uiState.isViewingArchive,
                                        selectedTab = uiState.selectedTab,
                                    )
                                }
                                NetzEmptyState(
                                    icon = if (uiState.isViewingArchive) Icons.Rounded.Archive else Icons.Rounded.Forum,
                                    title = emptySpec.title,
                                    subtitle = emptySpec.subtitle,
                                    actionLabel = emptySpec.actionLabel,
                                    onAction = {
                                        when {
                                            uiState.isViewingArchive -> viewModel.setArchiveView(false)
                                            uiState.selectedTab == ChatTab.BuiltIn(ChatFilter.ALL) -> viewModel.refreshChats()
                                            else -> viewModel.onTabSelected(ChatTab.BuiltIn(ChatFilter.ALL))
                                        }
                                    },
                                )
                            }
                        }
                    }

                    else -> {
                        ChatsListContent(
                            chats = uiState.displayedChats,
                            showArchivedBanner = showArchivedBanner,
                            archivedChatsCount = uiState.archivedChatsCount,
                            archivedUnreadCount = uiState.archivedUnreadCount,
                            archivedPreviewTitles = uiState.archivedPreviewTitles,
                            isLoadingMore = uiState.isLoadingMore,
                            onOpenArchive = { viewModel.setArchiveView(true) },
                            onChatClick = handleChatClick,
                            onChatLongClick = viewModel::openChatPreview,
                            onTogglePin = viewModel::togglePinChat,
                            onToggleMute = viewModel::toggleMuteChat,
                            onChatVisible = viewModel::onChatVisible,
                            onLoadMore = viewModel::loadMoreChats,
                        )
                    }
                }
            }
        }
    }

    uiState.chatPreview?.let { preview ->
        QuickChatPreviewSheet(
            preview = preview,
            onDismiss = viewModel::dismissChatPreview,
            onOpenChat = {
                viewModel.dismissChatPreview()
                handleChatClick(preview.chat)
            },
            onTogglePin = { viewModel.togglePinChat(preview.chat) },
            onToggleMute = { viewModel.toggleMuteChat(preview.chat) },
            onToggleLock = { viewModel.toggleLockChat(preview.chat) },
            onRetryLoad = viewModel::retryChatPreviewLoad,
        )
    }

    uiState.pendingPinAction?.let { pendingAction ->
        ChatLockPinDialog(
            action = pendingAction,
            errorMessage = uiState.pinErrorMessage,
            onClearError = viewModel::clearPinError,
            onDismiss = viewModel::dismissPinDialog,
            onSubmitPin = { enteredPin ->
                val unlockedChatId = viewModel.submitChatLockPin(enteredPin)
                if (unlockedChatId != null) {
                    latestOnOpenChat(unlockedChatId)
                }
            },
        )
    }

    if (uiState.isGhostModeSheetVisible && uiState.ghostModeFeatures.isNotEmpty()) {
        GhostModeBottomSheet(
            features = uiState.ghostModeFeatures,
            onToggleFeature = viewModel::toggleGhostFeature,
            onDismiss = viewModel::dismissGhostModeSheet,
        )
    }
}

private data class EmptyStateSpec(
    val title: String,
    val subtitle: String,
    val actionLabel: String,
)

private fun resolveEmptyStateSpec(
    isViewingArchive: Boolean,
    selectedTab: ChatTab,
): EmptyStateSpec {
    if (isViewingArchive) {
        return EmptyStateSpec(
            title = "No archived chats",
            subtitle = "Chats you archive in Telegram will appear here.",
            actionLabel = "Back to chats",
        )
    }
    return when (selectedTab) {
        is ChatTab.TelegramFolder -> EmptyStateSpec(
            title = "No chats in ${selectedTab.label}",
            subtitle = "Pull down to sync this folder or switch back to All chats.",
            actionLabel = "Show all",
        )
        is ChatTab.BuiltIn -> when (selectedTab.filter) {
            ChatFilter.ALL -> EmptyStateSpec(
                title = "No chats yet",
                subtitle = "Start a conversation or pull down to sync your Telegram chats.",
                actionLabel = "Refresh",
            )
            ChatFilter.PRIVATE -> EmptyStateSpec(
                title = "No private chats",
                subtitle = "Direct messages will appear here.",
                actionLabel = "Show all",
            )
            ChatFilter.GROUPS -> EmptyStateSpec(
                title = "No groups yet",
                subtitle = "Group chats and supergroups will appear here.",
                actionLabel = "Show all",
            )
            ChatFilter.CHANNELS -> EmptyStateSpec(
                title = "No channels yet",
                subtitle = "Broadcast channels you follow will appear here.",
                actionLabel = "Show all",
            )
            ChatFilter.BOTS -> EmptyStateSpec(
                title = "No bot chats",
                subtitle = "Conversations with bots will appear here.",
                actionLabel = "Show all",
            )
            ChatFilter.UNREAD -> EmptyStateSpec(
                title = "All caught up",
                subtitle = "You have no unread messages right now.",
                actionLabel = "Show all",
            )
        }
    }
}

@Composable
private fun ChatsTopBar(
    isSearchActive: Boolean,
    isViewingArchive: Boolean,
    archivedChatsCount: Int,
    searchQuery: String,
    currentUser: UserProfile?,
    currentUserAvatarPath: String?,
    showGhostButton: Boolean,
    activeGhostShieldsCount: Int,
    onExitArchive: () -> Unit,
    onGhostClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSearchCancel: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSettingsClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    val focusRequester = remember { FocusRequester() }
    val mode = when {
        isSearchActive -> ChatsTopBarMode.SEARCH
        isViewingArchive -> ChatsTopBarMode.ARCHIVE
        else -> ChatsTopBarMode.MAIN
    }

    Surface(
        color = colors.obsidianBg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        AnimatedContent(
            targetState = mode,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
            label = "chats_top_bar",
        ) { currentMode ->
            when (currentMode) {
                ChatsTopBarMode.SEARCH -> {
                    LaunchedEffect(Unit) {
                        focusRequester.requestFocus()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onSearchCancel) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Close search",
                                tint = colors.textPrimary,
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colors.emerald,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search chats & global…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = onSearchQueryChange,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = colors.textPrimary,
                                        ),
                                        cursorBrush = SolidColor(colors.neonMint),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = {}),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester),
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onSearchQueryChange("") },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))
                    }
                }

                ChatsTopBarMode.ARCHIVE -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onExitArchive) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to main chats",
                                    tint = colors.textPrimary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.emeraldSubtle)
                                    .border(1.dp, colors.emerald.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Archive,
                                    contentDescription = null,
                                    tint = colors.neonMint,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Archived Chats",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "$archivedChatsCount archived ${if (archivedChatsCount == 1) "chat" else "chats"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.emerald,
                                    maxLines = 1,
                                )
                            }
                            IconButton(
                                onClick = onSearchClick,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceElevated),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search chats",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = colors.border,
                        )
                    }
                }

                ChatsTopBarMode.MAIN -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NetzLogoMark(size = 34.dp, glowing = true)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Netzgram",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        if (showGhostButton) {
                            val isGhostActive = activeGhostShieldsCount > 0
                            Box {
                                IconButton(
                                    onClick = onGhostClick,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isGhostActive) colors.emeraldSubtle else colors.surfaceElevated,
                                        )
                                        .then(
                                            if (isGhostActive) {
                                                Modifier.border(
                                                    width = 1.dp,
                                                    color = colors.emerald.copy(alpha = 0.55f),
                                                    shape = CircleShape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = if (isGhostActive) {
                                            "Ghost Mode ($activeGhostShieldsCount active)"
                                        } else {
                                            "Ghost Mode"
                                        },
                                        tint = if (isGhostActive) colors.neonMint else colors.textSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                if (isGhostActive) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 6.dp, end = 6.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.neonMint)
                                            .border(1.dp, colors.obsidianBg, CircleShape),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        IconButton(
                            onClick = onSearchClick,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceElevated),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search chats",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onSettingsClick),
                        ) {
                            NetzAvatar(
                                title = currentUser?.fullName ?: "Netzgram",
                                initials = currentUser?.initials ?: "NG",
                                avatarPath = currentUserAvatarPath,
                                size = 38.dp,
                                showEmeraldRing = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ChatFolderTabs(
    tabs: List<ChatTabItem>,
    selectedTab: ChatTab,
    onTabSelected: (ChatTab) -> Unit,
) {
    if (tabs.isEmpty()) return
    val colors = NetzTheme.colors
    val selectedIndex = tabs
        .indexOfFirst { it.tab.stableKey == selectedTab.stableKey }
        .coerceIn(0, tabs.lastIndex)

    PrimaryScrollableTabRow(
        selectedTabIndex = selectedIndex,
        containerColor = colors.obsidianBg,
        contentColor = colors.emerald,
        edgePadding = 8.dp,
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier
                    .tabIndicatorOffset(selectedIndex, matchContentSize = true)
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                width = Dp.Unspecified,
                height = 3.dp,
                color = colors.emerald,
            )
        },
        divider = {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colors.border,
            )
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        tabs.forEach { tabItem ->
            val isSelected = tabItem.tab.stableKey == selectedTab.stableKey
            val unreadCount = tabItem.unreadCount
            val isTelegramFolder = tabItem.tab is ChatTab.TelegramFolder

            Tab(
                selected = isSelected,
                onClick = { onTabSelected(tabItem.tab) },
                selectedContentColor = colors.textPrimary,
                unselectedContentColor = colors.textSecondary,
                modifier = Modifier.height(44.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isTelegramFolder) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = if (isSelected) colors.neonMint else colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = tabItem.tab.label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                    )
                    if (unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) colors.emerald else colors.surfaceHighlight)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color(0xFF031A12) else colors.emerald,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedChatsBannerRow(
    archivedCount: Int,
    archivedUnreadCount: Int,
    previewTitles: String,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.emeraldSubtle)
                    .border(1.dp, colors.emerald.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Archive,
                    contentDescription = "Archived Chats",
                    tint = colors.neonMint,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Archived Chats ($archivedCount)",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (previewTitles.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = previewTitles,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (archivedUnreadCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                NetzUnreadBadge(
                    count = archivedUnreadCount,
                    isMuted = false,
                )
            }

            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.emerald,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ChatsListContent(
    chats: List<ChatRowUiModel>,
    showArchivedBanner: Boolean,
    archivedChatsCount: Int,
    archivedUnreadCount: Int,
    archivedPreviewTitles: String,
    isLoadingMore: Boolean,
    onOpenArchive: () -> Unit,
    onChatClick: (ChatSummary) -> Unit,
    onChatLongClick: (ChatSummary) -> Unit,
    onTogglePin: (ChatSummary) -> Unit,
    onToggleMute: (ChatSummary) -> Unit,
    onChatVisible: (ChatSummary) -> Unit,
    onLoadMore: () -> Unit,
) {
    val colors = NetzTheme.colors
    val listState = rememberLazyListState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisibleIndex >= totalItems - 6
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { shouldLoadMore }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (showArchivedBanner) {
            item(
                key = "archived_chats_banner",
                contentType = "archived_banner",
            ) {
                ArchivedChatsBannerRow(
                    archivedCount = archivedChatsCount,
                    archivedUnreadCount = archivedUnreadCount,
                    previewTitles = archivedPreviewTitles,
                    onClick = onOpenArchive,
                )
            }
        }

        items(
            items = chats,
            key = { it.chat.id },
            contentType = { "chat_row" },
        ) { row ->
            LaunchedEffect(row.chat.id, row.chat.avatar?.fileId) {
                onChatVisible(row.chat)
            }
            SwipeableChatRowItem(
                item = row,
                onClick = onChatClick,
                onLongClick = onChatLongClick,
                onTogglePin = onTogglePin,
                onToggleMute = onToggleMute,
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 78.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = colors.border.copy(alpha = 0.55f),
            )
        }

        if (isLoadingMore) {
            item(
                key = "loading_more_footer",
                contentType = "loading_more",
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = colors.emerald,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultsContent(
    query: String,
    localResults: List<ChatRowUiModel>,
    globalResults: List<ChatRowUiModel>,
    isSearching: Boolean,
    searchError: String?,
    onRetrySearch: () -> Unit,
    onChatClick: (ChatSummary) -> Unit,
    onChatLongClick: (ChatSummary) -> Unit,
    onTogglePin: (ChatSummary) -> Unit,
    onToggleMute: (ChatSummary) -> Unit,
    onChatVisible: (ChatSummary) -> Unit,
) {
    val colors = NetzTheme.colors
    val trimmedQuery = query.trim()

    Column(modifier = Modifier.fillMaxSize()) {
        if (isSearching) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = colors.emerald,
                trackColor = colors.surfaceElevated,
            )
        }

        if (!searchError.isNullOrBlank()) {
            NetzErrorBanner(
                message = searchError,
                onRetry = onRetrySearch,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        when {
            trimmedQuery.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    NetzEmptyState(
                        icon = Icons.Rounded.Search,
                        title = "Search Netzgram",
                        subtitle = "Find chats, groups, channels, and public usernames instantly.",
                    )
                }
            }

            localResults.isEmpty() && globalResults.isEmpty() && !isSearching -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    NetzEmptyState(
                        icon = Icons.Rounded.SearchOff,
                        title = "No results for \"$trimmedQuery\"",
                        subtitle = "Check the spelling or try searching by username.",
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (localResults.isNotEmpty()) {
                        item(
                            key = "header_local",
                            contentType = "section_header",
                        ) {
                            SearchSectionHeader(title = "Local chats")
                        }
                        items(
                            items = localResults,
                            key = { "local_${it.chat.id}" },
                            contentType = { "chat_row" },
                        ) { row ->
                            LaunchedEffect(row.chat.id, row.chat.avatar?.fileId) {
                                onChatVisible(row.chat)
                            }
                            SwipeableChatRowItem(
                                item = row,
                                onClick = onChatClick,
                                onLongClick = onChatLongClick,
                                onTogglePin = onTogglePin,
                                onToggleMute = onToggleMute,
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 78.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = colors.border.copy(alpha = 0.55f),
                            )
                        }
                    }

                    if (globalResults.isNotEmpty()) {
                        item(
                            key = "header_global",
                            contentType = "section_header",
                        ) {
                            SearchSectionHeader(title = "Global search")
                        }
                        items(
                            items = globalResults,
                            key = { "global_${it.chat.id}" },
                            contentType = { "chat_row_global" },
                        ) { row ->
                            LaunchedEffect(row.chat.id, row.chat.avatar?.fileId) {
                                onChatVisible(row.chat)
                            }
                            ChatRowItem(
                                item = row,
                                onClick = onChatClick,
                                onLongClick = onChatLongClick,
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 78.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = colors.border.copy(alpha = 0.55f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(title: String) {
    val colors = NetzTheme.colors
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            color = colors.emerald,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableChatRowItem(
    item: ChatRowUiModel,
    onClick: (ChatSummary) -> Unit,
    onLongClick: (ChatSummary) -> Unit,
    onTogglePin: (ChatSummary) -> Unit,
    onToggleMute: (ChatSummary) -> Unit,
) {
    val colors = NetzTheme.colors
    val latestChat by rememberUpdatedState(item.chat)
    val latestOnTogglePin by rememberUpdatedState(onTogglePin)
    val latestOnToggleMute by rememberUpdatedState(onToggleMute)

    @Suppress("DEPRECATION")
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            when (targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    latestOnTogglePin(latestChat)
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    latestOnToggleMute(latestChat)
                    false
                }
                SwipeToDismissBoxValue.Settled -> true
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.28f },
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            when (dismissState.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    val revealBg = lerp(colors.surfaceElevated, colors.emerald, 0.24f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(revealBg)
                            .padding(horizontal = 22.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = if (item.chat.isPinned) "Unpin" else "Pin",
                                tint = colors.neonMint,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = if (item.chat.isPinned) "Unpin" else "Pin",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.neonMint,
                            )
                        }
                    }
                }

                SwipeToDismissBoxValue.EndToStart -> {
                    val revealBg = lerp(colors.surfaceElevated, colors.warning, 0.20f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(revealBg)
                            .padding(horizontal = 22.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (item.chat.isMuted) "Unmute" else "Mute",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.warning,
                            )
                            Icon(
                                imageVector = if (item.chat.isMuted) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                },
                                contentDescription = if (item.chat.isMuted) "Unmute" else "Mute",
                                tint = colors.warning,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                SwipeToDismissBoxValue.Settled -> {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        },
        content = {
            ChatRowItem(
                item = item,
                onClick = onClick,
                onLongClick = onLongClick,
            )
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRowItem(
    item: ChatRowUiModel,
    onClick: (ChatSummary) -> Unit,
    onLongClick: (ChatSummary) -> Unit,
) {
    val chat = item.chat
    val isLocked = item.isLocked
    val colors = NetzTheme.colors
    val density = NetzTheme.appearance.density
    val verticalPadding = when (density) {
        ChatDensity.COMPACT -> 8.dp
        ChatDensity.COMFORTABLE -> 11.dp
        ChatDensity.SPACIOUS -> 14.dp
    }
    val avatarSize = when (density) {
        ChatDensity.COMPACT -> 44.dp
        ChatDensity.COMFORTABLE -> 50.dp
        ChatDensity.SPACIOUS -> 54.dp
    }

    val handleClick = remember(chat, onClick) { { onClick(chat) } }
    val handleLongClick = remember(chat, onLongClick) { { onLongClick(chat) } }
    val kindIcon = remember(chat.id, chat.kind) { chatKindIcon(chat.kind) }
    val previewText = remember(
        chat.id,
        chat.lastMessageSenderName,
        chat.lastMessagePreview,
        chat.draftText,
        chat.kind,
        isLocked,
        colors.neonMint,
        colors.emerald,
        colors.textSecondary,
        colors.textMuted,
    ) {
        when {
            isLocked -> buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = colors.textMuted,
                        fontStyle = FontStyle.Italic,
                    ),
                ) {
                    append("Locked chat")
                }
            }
            !chat.draftText.isNullOrBlank() -> buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = colors.neonMint,
                        fontWeight = FontWeight.SemiBold,
                    ),
                ) {
                    append("Draft: ")
                }
                withStyle(SpanStyle(color = colors.textSecondary)) {
                    append(chat.draftText.orEmpty())
                }
            }
            else -> buildAnnotatedString {
                val senderPrefix = chat.lastMessageSenderName?.takeIf { it.isNotBlank() }
                if (senderPrefix != null && chat.kind != ChatKind.PRIVATE && chat.kind != ChatKind.SECRET) {
                    withStyle(
                        SpanStyle(
                            color = colors.emerald,
                            fontWeight = FontWeight.Medium,
                        ),
                    ) {
                        append("$senderPrefix: ")
                    }
                }
                withStyle(SpanStyle(color = colors.textSecondary)) {
                    append(chat.lastMessagePreview.ifBlank { "No messages yet" })
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (chat.isPinned) colors.surface else colors.obsidianBg)
            .combinedClickable(
                onClick = handleClick,
                onLongClick = handleLongClick,
            )
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetzAvatar(
            title = chat.title,
            initials = chat.initials,
            avatarPath = item.avatarPath,
            size = avatarSize,
            showEmeraldRing = chat.isPinned,
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (kindIcon != null) {
                    Icon(
                        imageVector = kindIcon,
                        contentDescription = null,
                        tint = if (chat.kind == ChatKind.SECRET) colors.neonMint else colors.textSecondary,
                        modifier = Modifier
                            .size(15.dp)
                            .padding(end = 1.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Text(
                    text = chat.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (chat.hasUnread) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (isLocked) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked chat",
                        tint = colors.neonMint,
                        modifier = Modifier.size(14.dp),
                    )
                }

                if (chat.isMuted) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "Muted",
                        tint = colors.textMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }

                if (chat.isPinned) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = colors.emerald,
                        modifier = Modifier.size(14.dp),
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (!isLocked && chat.lastMessageIsOutgoing && chat.lastMessageId != 0L) {
                    Icon(
                        imageVector = if (chat.lastMessageIsRead) {
                            Icons.Rounded.DoneAll
                        } else {
                            Icons.Rounded.Done
                        },
                        contentDescription = if (chat.lastMessageIsRead) "Read" else "Sent",
                        tint = if (chat.lastMessageIsRead) colors.neonMint else colors.textMuted,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                }

                Text(
                    text = item.formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (chat.hasUnread && !chat.isMuted) colors.emerald else colors.textMuted,
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (!isLocked && !chat.typingText.isNullOrBlank()) {
                        TypingStatusText(text = chat.typingText.orEmpty())
                    } else {
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (chat.hasUnread) {
                    Spacer(modifier = Modifier.width(8.dp))
                    NetzUnreadBadge(
                        count = chat.unreadCount,
                        isMuted = chat.isMuted,
                        isMarkedUnread = chat.isMarkedAsUnread,
                    )
                }
            }
        }
    }
}

@Composable
private fun TypingStatusText(text: String) {
    val colors = NetzTheme.colors
    val transition = rememberInfiniteTransition(label = "typing_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "typing_alpha",
    )
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.Medium,
        ),
        color = colors.neonMint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.alpha(alpha),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickChatPreviewSheet(
    preview: ChatPreviewState,
    onDismiss: () -> Unit,
    onOpenChat: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleLock: () -> Unit,
    onRetryLoad: () -> Unit,
) {
    val chat = preview.chat
    val colors = NetzTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val showSenderName = chat.kind != ChatKind.PRIVATE && chat.kind != ChatKind.SECRET

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceElevated,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NetzAvatar(
                    title = chat.title,
                    initials = chat.initials,
                    avatarPath = preview.avatarPath,
                    size = 46.dp,
                    showEmeraldRing = chat.isPinned || preview.isLocked,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = chat.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (preview.isLocked) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Locked chat",
                                tint = colors.neonMint,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    val subtitleParts = buildList {
                        add(chatKindLabel(chat.kind))
                        if (chat.isArchived) add("Archived")
                        if (chat.isMuted) add("Muted")
                        if (chat.unreadCount > 0) add("${chat.unreadCount} unread")
                    }
                    Text(
                        text = subtitleParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Obsidian glass message preview card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = colors.obsidianBg.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.24f)),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (preview.isLoading && preview.messages.isNotEmpty() && !preview.isLocked) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                            color = colors.emerald,
                            trackColor = colors.surfaceElevated,
                        )
                    }

                    when {
                        preview.isLocked -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(colors.emeraldSubtle)
                                        .border(1.dp, colors.emerald.copy(alpha = 0.4f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = colors.neonMint,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Locked chat",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = colors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Unlock this chat to preview recent messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        preview.isLoading && preview.messages.isEmpty() -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.emerald,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Loading recent messages…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }

                        !preview.errorMessage.isNullOrBlank() && preview.messages.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = preview.errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.danger,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(onClick = onRetryLoad) {
                                    Text(text = "Retry", color = colors.emerald)
                                }
                            }
                        }

                        preview.messages.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 26.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No recent messages yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted,
                                )
                            }
                        }

                        else -> {
                            val previewScrollState = rememberScrollState()
                            LaunchedEffect(preview.messages.size) {
                                previewScrollState.scrollTo(previewScrollState.maxValue)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(previewScrollState)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                preview.messages.forEach { message ->
                                    PreviewMessageBubble(
                                        message = message,
                                        showSenderName = showSenderName && !message.isOutgoing,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            NetzPrimaryButton(
                text = "Open Chat",
                onClick = onOpenChat,
                leadingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickPreviewActionTile(
                    icon = Icons.Rounded.PushPin,
                    label = if (chat.isPinned) "Unpin" else "Pin",
                    accentColor = colors.emerald,
                    isActive = chat.isPinned,
                    onClick = onTogglePin,
                    modifier = Modifier.weight(1f),
                )
                QuickPreviewActionTile(
                    icon = if (chat.isMuted) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    label = if (chat.isMuted) "Unmute" else "Mute",
                    accentColor = colors.warning,
                    isActive = chat.isMuted,
                    onClick = onToggleMute,
                    modifier = Modifier.weight(1f),
                )
                QuickPreviewActionTile(
                    icon = if (preview.isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    label = if (preview.isLocked) "Unlock" else "Lock",
                    accentColor = colors.neonMint,
                    isActive = preview.isLocked,
                    onClick = onToggleLock,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PreviewMessageBubble(
    message: PreviewMessageUiModel,
    showSenderName: Boolean,
) {
    val colors = NetzTheme.colors
    val containerColor = when {
        message.isDeletedRemotely -> colors.deletedVaultTint
        message.isOutgoing -> colors.outgoingBubble
        else -> colors.incomingBubble
    }
    val borderColor = when {
        message.isDeletedRemotely -> colors.warning.copy(alpha = 0.35f)
        message.isOutgoing -> colors.outgoingBubbleBorder
        else -> colors.incomingBubbleBorder
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (message.isOutgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(0.5.dp, borderColor),
            modifier = Modifier.widthIn(max = 280.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                if (showSenderName && message.senderName.isNotBlank()) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.emerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = message.previewText.ifBlank { "Message" },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (message.isDeletedRemotely) {
                        Text(
                            text = "deleted",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.warning,
                        )
                    }
                    if (message.isEdited) {
                        Text(
                            text = "edited",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                        )
                    }
                    if (message.formattedTime.isNotBlank()) {
                        Text(
                            text = message.formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPreviewActionTile(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val containerColor = if (isActive) lerp(colors.surfaceHighlight, accentColor, 0.16f) else colors.surface
    val borderColor = if (isActive) accentColor.copy(alpha = 0.55f) else colors.border
    val iconTint = if (isActive) accentColor else colors.textPrimary

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (isActive) accentColor else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ChatLockPinDialog(
    action: PinGateAction,
    errorMessage: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSubmitPin: (String) -> Unit,
) {
    val colors = NetzTheme.colors
    var pin by remember(action) { mutableStateOf("") }
    var showPin by remember(action) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(action) {
        focusRequester.requestFocus()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.4f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.emeraldSubtle)
                        .border(1.dp, colors.emerald.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.neonMint,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when (action) {
                        is PinGateAction.OpenChat -> "Locked Chat"
                        is PinGateAction.UnlockChat -> "Unlock Chat"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = when (action) {
                        is PinGateAction.OpenChat -> "Enter your PIN to open ${action.chat.title}."
                        is PinGateAction.UnlockChat -> "Enter your PIN to unlock ${action.chat.title}."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = pin,
                    onValueChange = { updated ->
                        pin = updated
                        if (!errorMessage.isNullOrBlank()) {
                            onClearError()
                        }
                    },
                    label = { Text(text = "Chat Lock PIN") },
                    placeholder = { Text(text = "Enter PIN", color = colors.textMuted) },
                    singleLine = true,
                    isError = !errorMessage.isNullOrBlank(),
                    visualTransformation = if (showPin) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(
                                imageVector = if (showPin) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = if (showPin) "Hide PIN" else "Show PIN",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onSubmitPin(pin) },
                    ),
                    shape = RoundedCornerShape(14.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.emerald,
                        unfocusedBorderColor = colors.border,
                        errorBorderColor = colors.danger,
                        focusedContainerColor = colors.obsidianBg,
                        unfocusedContainerColor = colors.surface,
                        errorContainerColor = colors.surface,
                        focusedLabelColor = colors.emerald,
                        unfocusedLabelColor = colors.textSecondary,
                        errorLabelColor = colors.danger,
                        cursorColor = colors.neonMint,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Cancel",
                            color = colors.textSecondary,
                        )
                    }
                    NetzPrimaryButton(
                        text = when (action) {
                            is PinGateAction.OpenChat -> "Open"
                            is PinGateAction.UnlockChat -> "Unlock"
                        },
                        enabled = pin.isNotEmpty(),
                        onClick = { onSubmitPin(pin) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private fun chatKindIcon(kind: ChatKind): ImageVector? = when (kind) {
    ChatKind.CHANNEL -> Icons.Rounded.Campaign
    ChatKind.BASIC_GROUP, ChatKind.SUPERGROUP -> Icons.Rounded.Group
    ChatKind.SECRET -> Icons.Rounded.Lock
    ChatKind.PRIVATE -> null
}

private fun chatKindLabel(kind: ChatKind): String = when (kind) {
    ChatKind.PRIVATE -> "Private chat"
    ChatKind.BASIC_GROUP -> "Group"
    ChatKind.SUPERGROUP -> "Supergroup"
    ChatKind.CHANNEL -> "Channel"
    ChatKind.SECRET -> "Secret chat"
}
