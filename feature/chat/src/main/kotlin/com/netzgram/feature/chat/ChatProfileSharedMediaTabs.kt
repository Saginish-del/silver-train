package com.netzgram.feature.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.netzgram.core.designsystem.NetzAudioEqualizer
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzShimmerBox
import com.netzgram.core.designsystem.NetzShimmerListPlaceholder
import com.netzgram.core.designsystem.NetzSquircleIcon
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMemberInfo
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.SharedMediaFilter
import com.netzgram.core.model.toPreviewText
import java.net.URI
import kotlinx.coroutines.CancellationException

enum class ProfileTab(val label: String) {
    MEDIA("Медиа"),
    FILES("Файлы"),
    LINKS("Ссылки"),
    VOICE("Голосовые"),
    MUSIC("Аудио"),
    MEMBERS("Участники"),
}

@Immutable
private data class ProfileMediaTileUi(
    val messageId: Long,
    val kindLabel: String,
    val isVideo: Boolean,
    val isAnimation: Boolean,
    val durationLabel: String?,
    val caption: String,
)

@Immutable
private data class ProfileFileRowUi(
    val messageId: Long,
    val fileName: String,
    val extension: String,
    val metaLabel: String,
    val sizeLabel: String,
)

@Immutable
private data class ProfileLinkRowUi(
    val messageId: Long,
    val title: String,
    val url: String,
    val snippet: String,
    val host: String,
)

@Immutable
private data class ProfileAudioRowUi(
    val messageId: Long,
    val title: String,
    val subtitle: String,
    val durationLabel: String,
    val isVoice: Boolean,
)

@Immutable
private data class ProfileMemberRowUi(
    val userId: Long,
    val displayName: String,
    val initials: String,
    val username: String?,
    val badgeLabel: String?,
    val isOwner: Boolean,
    val isAdmin: Boolean,
)

@Immutable
private sealed interface TabLoadState<out T> {
    data object Idle : TabLoadState<Nothing>
    data object Loading : TabLoadState<Nothing>
    data class Error(val message: String) : TabLoadState<Nothing>
    data class Content<T>(val items: List<T>) : TabLoadState<T>
}

@Composable
fun ChatProfileSharedMediaSection(
    chatId: Long,
    chatKind: ChatKind,
    chatRepository: ChatRepository,
    messageRepository: MessageRepository,
    onMessageClick: (Long) -> Unit,
    onMemberClick: ((ChatMemberInfo) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val availableTabs = remember(chatKind) {
        val showMembers = chatKind == ChatKind.BASIC_GROUP || chatKind == ChatKind.SUPERGROUP
        if (showMembers) {
            ProfileTab.entries
        } else {
            ProfileTab.entries.filter { it != ProfileTab.MEMBERS }
        }
    }

    var selectedTab by remember(chatId, availableTabs) {
        mutableStateOf(availableTabs.firstOrNull() ?: ProfileTab.MEDIA)
    }
    var retryNonce by remember(chatId) { mutableIntStateOf(0) }

    val mediaTabCache = remember(chatId) {
        mutableStateMapOf<ProfileTab, TabLoadState<ChatMessage>>()
    }
    var membersState by remember(chatId) {
        mutableStateOf<TabLoadState<ChatMemberInfo>>(TabLoadState.Idle)
    }

    LaunchedEffect(chatId, selectedTab, retryNonce) {
        if (selectedTab == ProfileTab.MEMBERS) {
            if (membersState is TabLoadState.Idle) {
                membersState = TabLoadState.Loading
                membersState = try {
                    when (val result = chatRepository.getChatMembers(chatId)) {
                        is AppResult.Success -> TabLoadState.Content(result.data.distinctBy { it.userId })
                        is AppResult.Error -> TabLoadState.Error(result.message)
                    }
                } catch (e: CancellationException) {
                    if (membersState is TabLoadState.Loading) {
                        membersState = TabLoadState.Idle
                    }
                    throw e
                }
            }
        } else {
            val tab = selectedTab
            val filter = tab.toSharedMediaFilter() ?: return@LaunchedEffect
            val current = mediaTabCache[tab] ?: TabLoadState.Idle
            if (current is TabLoadState.Idle) {
                mediaTabCache[tab] = TabLoadState.Loading
                mediaTabCache[tab] = try {
                    when (
                        val result = messageRepository.searchSharedMedia(chatId = chatId, filter = filter)
                    ) {
                        is AppResult.Success -> TabLoadState.Content(result.data.distinctBy { it.id })
                        is AppResult.Error -> TabLoadState.Error(result.message)
                    }
                } catch (e: CancellationException) {
                    if (mediaTabCache[tab] is TabLoadState.Loading) {
                        mediaTabCache[tab] = TabLoadState.Idle
                    }
                    throw e
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface),
    ) {
        Text(
            text = "Медиафайлы",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
        )
        ProfileTabStrip(
            tabs = availableTabs,
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
        )
        NetzHairlineDivider()

        val contentModifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp, max = 520.dp)

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val forward = availableTabs.indexOf(targetState) >= availableTabs.indexOf(initialState)
                ContentTransform(
                    targetContentEnter = slideInHorizontally(
                        animationSpec = NetzMotion.SmoothIntOffsetSpec,
                        initialOffsetX = { width -> if (forward) width / 8 else -width / 8 },
                    ) + fadeIn(animationSpec = tween(180)),
                    initialContentExit = slideOutHorizontally(
                        animationSpec = NetzMotion.SnappyIntOffsetSpec,
                        targetOffsetX = { width -> if (forward) -width / 10 else width / 10 },
                    ) + fadeOut(animationSpec = tween(120)),
                )
            },
            label = "shared_media_tab_content",
        ) { tab ->
            when (tab) {
                ProfileTab.MEMBERS -> {
                    when (val state = membersState) {
                        is TabLoadState.Idle,
                        is TabLoadState.Loading,
                        -> TabLoadingState(
                            selectedTab = tab,
                            modifier = contentModifier,
                        )

                        is TabLoadState.Error -> TabErrorState(
                            message = state.message,
                            onRetry = {
                                membersState = TabLoadState.Idle
                                retryNonce++
                            },
                            modifier = contentModifier,
                        )

                        is TabLoadState.Content -> {
                            if (state.items.isEmpty()) {
                                TabEmptyState(
                                    icon = tab.emptyIcon(),
                                    title = tab.emptyTitle(),
                                    subtitle = tab.emptySubtitle(),
                                    modifier = contentModifier,
                                )
                            } else {
                                MembersList(
                                    members = state.items,
                                    onMemberClick = onMemberClick,
                                    modifier = contentModifier,
                                )
                            }
                        }
                    }
                }

                else -> {
                    when (val state = mediaTabCache[tab] ?: TabLoadState.Idle) {
                        is TabLoadState.Idle,
                        is TabLoadState.Loading,
                        -> TabLoadingState(
                            selectedTab = tab,
                            modifier = contentModifier,
                        )

                        is TabLoadState.Error -> TabErrorState(
                            message = state.message,
                            onRetry = {
                                mediaTabCache[tab] = TabLoadState.Idle
                                retryNonce++
                            },
                            modifier = contentModifier,
                        )

                        is TabLoadState.Content -> {
                            val messages = state.items
                            if (messages.isEmpty()) {
                                TabEmptyState(
                                    icon = tab.emptyIcon(),
                                    title = tab.emptyTitle(),
                                    subtitle = tab.emptySubtitle(),
                                    modifier = contentModifier,
                                )
                            } else {
                                Column(modifier = contentModifier) {
                                    TabSummaryHeader(
                                        text = tab.countLabel(messages.size),
                                    )
                                    when (tab) {
                                        ProfileTab.MEDIA -> MediaGrid(
                                            messages = messages,
                                            onMessageClick = onMessageClick,
                                            modifier = Modifier.fillMaxSize(),
                                        )

                                        ProfileTab.FILES -> FilesList(
                                            messages = messages,
                                            onMessageClick = onMessageClick,
                                            modifier = Modifier.fillMaxSize(),
                                        )

                                        ProfileTab.LINKS -> LinksList(
                                            messages = messages,
                                            onMessageClick = onMessageClick,
                                            modifier = Modifier.fillMaxSize(),
                                        )

                                        ProfileTab.VOICE -> AudioList(
                                            messages = messages,
                                            isVoice = true,
                                            onMessageClick = onMessageClick,
                                            modifier = Modifier.fillMaxSize(),
                                        )

                                        ProfileTab.MUSIC -> AudioList(
                                            messages = messages,
                                            isVoice = false,
                                            onMessageClick = onMessageClick,
                                            modifier = Modifier.fillMaxSize(),
                                        )

                                        ProfileTab.MEMBERS -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabSummaryHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = colors.textMuted,
        maxLines = 1,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun ProfileTabStrip(
    tabs: List<ProfileTab>,
    selectedTab: ProfileTab,
    onTabSelected: (ProfileTab) -> Unit,
) {
    val colors = NetzTheme.colors
    val scrollState = rememberScrollState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selectedTab
            val containerColor by animateColorAsState(
                targetValue = if (isSelected) colors.emeraldSubtle else colors.surfaceElevated,
                animationSpec = NetzMotion.smoothSpring(),
                label = "tab_container_color",
            )
            val borderColor by animateColorAsState(
                targetValue = if (isSelected) colors.emerald.copy(alpha = 0.65f) else colors.border,
                animationSpec = NetzMotion.smoothSpring(),
                label = "tab_border_color",
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) colors.neonMint else colors.textSecondary,
                animationSpec = NetzMotion.smoothSpring(),
                label = "tab_content_color",
            )

            Surface(
                color = containerColor,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .netzPressScale(scale = 0.94f)
                    .clip(RoundedCornerShape(12.dp))
                    .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(12.dp))
                    .clickable { onTabSelected(tab) },
            ) {
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun MediaGrid(
    messages: List<ChatMessage>,
    onMessageClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tiles = remember(messages) { messages.map { it.toMediaTileUi() } }
    val colors = NetzTheme.colors

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(
            items = tiles,
            key = { "media_${it.messageId}" },
            contentType = { "media_tile" },
        ) { tile ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .netzPressScale(scale = 0.96f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(
                            colors = if (tile.isVideo || tile.isAnimation) {
                                listOf(colors.surfaceHighlight, colors.outgoingBubble)
                            } else {
                                listOf(colors.surfaceElevated, colors.emeraldSubtle)
                            },
                        ),
                    )
                    .border(0.5.dp, colors.border, RoundedCornerShape(10.dp))
                    .clickable { onMessageClick(tile.messageId) },
            ) {
                Icon(
                    imageVector = when {
                        tile.isAnimation -> Icons.Rounded.GifBox
                        tile.isVideo -> Icons.Rounded.Videocam
                        else -> Icons.Rounded.Image
                    },
                    contentDescription = tile.kindLabel,
                    tint = colors.neonMint.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp),
                )

                if (tile.caption.isNotBlank()) {
                    Text(
                        text = tile.caption,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    )
                }

                val badgeText = tile.durationLabel ?: tile.kindLabel
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (tile.isVideo) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilesList(
    messages: List<ChatMessage>,
    onMessageClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(messages) { messages.map { it.toFileRowUi() } }
    val colors = NetzTheme.colors

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        items(
            items = rows,
            key = { "file_${it.messageId}" },
            contentType = { "file_row" },
        ) { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .netzPressScale(scale = 0.985f)
                    .clickable { onMessageClick(row.messageId) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.emeraldSubtle)
                        .border(0.5.dp, colors.outgoingBubbleBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = "Файл",
                            tint = colors.neonMint,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = row.extension,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = listOf(row.sizeLabel, row.metaLabel)
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            NetzHairlineDivider(modifier = Modifier.padding(start = 72.dp))
        }
    }
}

@Composable
private fun LinksList(
    messages: List<ChatMessage>,
    onMessageClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(messages) { messages.map { it.toLinkRowUi() } }
    val colors = NetzTheme.colors

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        items(
            items = rows,
            key = { "link_${it.messageId}" },
            contentType = { "link_row" },
        ) { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .netzPressScale(scale = 0.985f)
                    .clickable { onMessageClick(row.messageId) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                NetzSquircleIcon(
                    icon = Icons.Rounded.Link,
                    tint = colors.neonMint,
                    containerColor = colors.surfaceElevated,
                    borderColor = colors.border,
                    size = 44.dp,
                    iconSize = 22.dp,
                    cornerRadius = 12.dp,
                    contentDescription = "Ссылка",
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (row.snippet.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = row.snippet,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = row.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.emerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            NetzHairlineDivider(modifier = Modifier.padding(start = 72.dp))
        }
    }
}

@Composable
private fun AudioList(
    messages: List<ChatMessage>,
    isVoice: Boolean,
    onMessageClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(messages, isVoice) { messages.map { it.toAudioRowUi(isVoice = isVoice) } }
    val colors = NetzTheme.colors

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 2.dp),
    ) {
        items(
            items = rows,
            key = { "${if (isVoice) "voice" else "music"}_${it.messageId}" },
            contentType = { if (isVoice) "voice_row" else "music_row" },
        ) { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .netzPressScale(scale = 0.985f)
                    .clickable { onMessageClick(row.messageId) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NetzSquircleIcon(
                    icon = if (row.isVoice) Icons.Rounded.Mic else Icons.Rounded.MusicNote,
                    tint = colors.neonMint,
                    containerColor = colors.emeraldSubtle,
                    borderColor = colors.outgoingBubbleBorder,
                    size = 44.dp,
                    iconSize = 20.dp,
                    cornerRadius = 22.dp,
                    contentDescription = if (row.isVoice) "Голосовое сообщение" else "Аудиозапись",
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = row.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    NetzAudioEqualizer(
                        isPlaying = false,
                        color = colors.emerald.copy(alpha = 0.7f),
                        barWidth = 2.dp,
                        maxHeight = 12.dp,
                    )
                    Text(
                        text = row.durationLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted,
                        maxLines = 1,
                    )
                }
            }
            NetzHairlineDivider(modifier = Modifier.padding(start = 72.dp))
        }
    }
}

@Composable
private fun MembersList(
    members: List<ChatMemberInfo>,
    onMemberClick: ((ChatMemberInfo) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val pairs = remember(members) { members.map { it to it.toMemberRowUi() } }
    val colors = NetzTheme.colors

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        item(key = "members_header", contentType = "section_header") {
            TabSummaryHeader(text = NetzRussianFormat.formatMembers(members.size))
        }
        items(
            items = pairs,
            key = { "member_${it.second.userId}" },
            contentType = { "member_row" },
        ) { (member, row) ->
            val rowModifier = Modifier
                .fillMaxWidth()
                .netzPressScale(scale = 0.985f, enabled = onMemberClick != null)
                .let { base ->
                    if (onMemberClick != null) base.clickable { onMemberClick(member) } else base
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)

            Row(
                modifier = rowModifier,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.emeraldSubtle)
                        .border(0.5.dp, colors.outgoingBubbleBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = row.initials,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.neonMint,
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!row.username.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "@${row.username}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!row.badgeLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val badgeBg = if (row.isOwner) {
                        colors.emerald.copy(alpha = 0.22f)
                    } else {
                        colors.surfaceHighlight
                    }
                    val badgeBorder = if (row.isOwner) {
                        colors.emerald.copy(alpha = 0.6f)
                    } else {
                        colors.border
                    }
                    val badgeText = if (row.isOwner) colors.neonMint else colors.textSecondary

                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(0.5.dp, badgeBorder, RoundedCornerShape(8.dp)),
                    ) {
                        Text(
                            text = row.badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            NetzHairlineDivider(modifier = Modifier.padding(start = 72.dp))
        }
    }
}

@Composable
private fun TabLoadingState(
    selectedTab: ProfileTab,
    modifier: Modifier = Modifier,
) {
    if (selectedTab == ProfileTab.MEDIA) {
        Column(
            modifier = modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(3) {
                        NetzShimmerBox(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f),
                            shape = RoundedCornerShape(10.dp),
                        )
                    }
                }
            }
        }
    } else {
        NetzShimmerListPlaceholder(
            itemCount = 5,
            showAvatar = true,
            avatarSize = 44.dp,
            modifier = modifier,
        )
    }
}

@Composable
private fun TabErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = message.ifBlank { "Не удалось загрузить данные." },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.danger,
                textAlign = TextAlign.Center,
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier.netzPressScale(scale = 0.94f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Повторить загрузку",
                    tint = colors.neonMint,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Повторить",
                    color = colors.neonMint,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun TabEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NetzSquircleIcon(
                icon = icon,
                tint = colors.textMuted,
                containerColor = colors.surfaceElevated,
                borderColor = colors.border,
                size = 54.dp,
                iconSize = 26.dp,
                cornerRadius = 16.dp,
                contentDescription = null,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun ProfileTab.toSharedMediaFilter(): SharedMediaFilter? = when (this) {
    ProfileTab.MEDIA -> SharedMediaFilter.MEDIA
    ProfileTab.FILES -> SharedMediaFilter.FILES
    ProfileTab.LINKS -> SharedMediaFilter.LINKS
    ProfileTab.VOICE -> SharedMediaFilter.VOICE
    ProfileTab.MUSIC -> SharedMediaFilter.MUSIC
    ProfileTab.MEMBERS -> null
}

private fun ProfileTab.emptyIcon(): ImageVector = when (this) {
    ProfileTab.MEDIA -> Icons.Rounded.Image
    ProfileTab.FILES -> Icons.Rounded.Description
    ProfileTab.LINKS -> Icons.Rounded.Link
    ProfileTab.VOICE -> Icons.Rounded.Mic
    ProfileTab.MUSIC -> Icons.Rounded.MusicNote
    ProfileTab.MEMBERS -> Icons.Rounded.Group
}

private fun ProfileTab.emptyTitle(): String = when (this) {
    ProfileTab.MEDIA -> "Пока нет медиа"
    ProfileTab.FILES -> "Пока нет файлов"
    ProfileTab.LINKS -> "Пока нет ссылок"
    ProfileTab.VOICE -> "Пока нет голосовых"
    ProfileTab.MUSIC -> "Пока нет аудио"
    ProfileTab.MEMBERS -> "Участники не найдены"
}

private fun ProfileTab.emptySubtitle(): String = when (this) {
    ProfileTab.MEDIA -> "Фотографии, видео и анимации из этого чата появятся здесь."
    ProfileTab.FILES -> "Документы и вложения, отправленные в чат, отобразятся в этом разделе."
    ProfileTab.LINKS -> "Все веб-ссылки из сообщений чата будут собраны здесь."
    ProfileTab.VOICE -> "Голосовые сообщения из этого чата появятся здесь."
    ProfileTab.MUSIC -> "Аудиофайлы и музыкальные треки из чата отобразятся здесь."
    ProfileTab.MEMBERS -> "Список участников появится после загрузки."
}

private fun ProfileTab.countLabel(count: Int): String = when (this) {
    ProfileTab.MEDIA -> NetzRussianFormat.formatCount(count, "медиафайл", "медиафайла", "медиафайлов")
    ProfileTab.FILES -> NetzRussianFormat.formatFiles(count)
    ProfileTab.LINKS -> NetzRussianFormat.formatCount(count, "ссылка", "ссылки", "ссылок")
    ProfileTab.VOICE -> NetzRussianFormat.formatCount(count, "голосовое", "голосовых", "голосовых")
    ProfileTab.MUSIC -> NetzRussianFormat.formatCount(count, "аудиофайл", "аудиофайла", "аудиофайлов")
    ProfileTab.MEMBERS -> NetzRussianFormat.formatMembers(count)
}

private fun ChatMessage.toMediaTileUi(): ProfileMediaTileUi = when (val content = body) {
    is MessageBody.Photo -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Фото",
        isVideo = false,
        isAnimation = false,
        durationLabel = null,
        caption = content.photo.caption,
    )

    is MessageBody.Video -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Видео",
        isVideo = true,
        isAnimation = false,
        durationLabel = if (content.durationSec > 0) {
            NetzRussianFormat.formatDurationSeconds(content.durationSec)
        } else {
            null
        },
        caption = content.caption,
    )

    is MessageBody.VideoNote -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Кружок",
        isVideo = true,
        isAnimation = false,
        durationLabel = if (content.durationSec > 0) {
            NetzRussianFormat.formatDurationSeconds(content.durationSec)
        } else {
            null
        },
        caption = "",
    )

    is MessageBody.Animation -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Анимация",
        isVideo = false,
        isAnimation = true,
        durationLabel = if (content.durationSec > 0) {
            NetzRussianFormat.formatDurationSeconds(content.durationSec)
        } else {
            "Анимация"
        },
        caption = content.caption,
    )

    else -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Медиа",
        isVideo = false,
        isAnimation = false,
        durationLabel = null,
        caption = content.toPreviewText(),
    )
}

private fun ChatMessage.toFileRowUi(): ProfileFileRowUi {
    val fileName = when (val content = body) {
        is MessageBody.Document -> content.document.fileName.ifBlank { "Документ" }
        else -> content.toPreviewText().ifBlank { "Документ" }
    }
    val extension = fileName.substringAfterLast('.', "")
        .uppercase(NetzRussianFormat.LOCALE_RU)
        .take(4)
        .ifBlank { "ФАЙЛ" }
    val dateText = NetzRussianFormat.formatShortDate(dateEpochSec)
    val metaLabel = listOf(senderName, dateText).filter { it.isNotBlank() }.joinToString(" · ")
    val sizeLabel = when (val content = body) {
        is MessageBody.Document -> content.document.caption.ifBlank { "Файл $extension" }
        else -> "Файл $extension"
    }
    return ProfileFileRowUi(
        messageId = id,
        fileName = fileName,
        extension = extension,
        metaLabel = metaLabel,
        sizeLabel = sizeLabel,
    )
}

private fun ChatMessage.toLinkRowUi(): ProfileLinkRowUi {
    val textContent = body as? MessageBody.Text
    val preview = textContent?.linkPreview
    val rawText = textContent?.text.orEmpty()
    val extractedUrl = preview?.url?.takeIf { it.isNotBlank() } ?: extractFirstUrl(rawText).orEmpty()
    val host = extractHost(extractedUrl)
    val title = preview?.title?.takeIf { it.isNotBlank() }
        ?: preview?.siteName?.takeIf { it.isNotBlank() }
        ?: host.ifBlank { "Ссылка" }
    val snippet = preview?.description?.takeIf { it.isNotBlank() }
        ?: rawText.takeIf { it.isNotBlank() && it != extractedUrl }
        ?: body.toPreviewText()
    return ProfileLinkRowUi(
        messageId = id,
        title = title,
        url = preview?.displayUrl?.takeIf { it.isNotBlank() } ?: extractedUrl.ifBlank { title },
        snippet = snippet,
        host = host,
    )
}

private fun ChatMessage.toAudioRowUi(isVoice: Boolean): ProfileAudioRowUi = when (val content = body) {
    is MessageBody.Voice -> ProfileAudioRowUi(
        messageId = id,
        title = senderName.ifBlank { "Голосовое сообщение" },
        subtitle = content.caption.ifBlank { NetzRussianFormat.formatShortDate(dateEpochSec) },
        durationLabel = NetzRussianFormat.formatDurationSeconds(content.durationSec),
        isVoice = true,
    )

    is MessageBody.Audio -> ProfileAudioRowUi(
        messageId = id,
        title = content.title.ifBlank { "Аудиозапись" },
        subtitle = content.performer.ifBlank {
            senderName.ifBlank { NetzRussianFormat.formatShortDate(dateEpochSec) }
        },
        durationLabel = NetzRussianFormat.formatDurationSeconds(content.durationSec),
        isVoice = false,
    )

    else -> ProfileAudioRowUi(
        messageId = id,
        title = content.toPreviewText().ifBlank {
            if (isVoice) "Голосовое сообщение" else "Аудиозапись"
        },
        subtitle = listOf(senderName, NetzRussianFormat.formatShortDate(dateEpochSec))
            .filter { it.isNotBlank() }
            .joinToString(" · "),
        durationLabel = NetzRussianFormat.formatDurationSeconds(0),
        isVoice = isVoice,
    )
}

private fun ChatMemberInfo.toMemberRowUi(): ProfileMemberRowUi {
    val badge = when {
        isOwner -> roleLabel.ifBlank { "Владелец" }
        isAdmin -> roleLabel.ifBlank { "Администратор" }
        else -> null
    }
    return ProfileMemberRowUi(
        userId = userId,
        displayName = displayName.ifBlank { "Неизвестный участник" },
        initials = computeInitials(displayName),
        username = username?.trimStart('@')?.takeIf { it.isNotBlank() },
        badgeLabel = badge,
        isOwner = isOwner,
        isAdmin = isAdmin,
    )
}

private fun extractFirstUrl(text: String): String? {
    val match = Regex("https?://\\S+").find(text)
    return match?.value?.trimEnd('.', ',', ';', ')')
}

private fun extractHost(url: String): String {
    if (url.isBlank()) return ""
    return runCatching { URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault("")
}

private fun computeInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "#"
        parts.size == 1 -> parts[0].take(2).uppercase(NetzRussianFormat.LOCALE_RU)
        else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    }
}
