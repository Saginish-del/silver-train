package com.netzgram.feature.chat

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import com.netzgram.core.designsystem.NetzTheme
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException

enum class ProfileTab(val label: String) {
    MEDIA("Media"),
    FILES("Files"),
    LINKS("Links"),
    VOICE("Voice"),
    MUSIC("Music"),
    MEMBERS("Members"),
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
        ProfileTabStrip(
            tabs = availableTabs,
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
        )
        HorizontalDivider(color = colors.border, thickness = 1.dp)

        val contentModifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp, max = 520.dp)

        when (selectedTab) {
            ProfileTab.MEMBERS -> {
                when (val state = membersState) {
                    is TabLoadState.Idle,
                    is TabLoadState.Loading,
                    -> TabLoadingState(modifier = contentModifier)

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
                                icon = Icons.Rounded.Group,
                                title = "No members found",
                                subtitle = "Members will appear here once loaded.",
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
                when (val state = mediaTabCache[selectedTab] ?: TabLoadState.Idle) {
                    is TabLoadState.Idle,
                    is TabLoadState.Loading,
                    -> TabLoadingState(modifier = contentModifier)

                    is TabLoadState.Error -> TabErrorState(
                        message = state.message,
                        onRetry = {
                            mediaTabCache[selectedTab] = TabLoadState.Idle
                            retryNonce++
                        },
                        modifier = contentModifier,
                    )

                    is TabLoadState.Content -> {
                        val messages = state.items
                        if (messages.isEmpty()) {
                            TabEmptyState(
                                icon = selectedTab.emptyIcon(),
                                title = "No ${selectedTab.label.lowercase(Locale.US)} yet",
                                subtitle = "Shared ${selectedTab.label.lowercase(Locale.US)} from this chat will appear here.",
                                modifier = contentModifier,
                            )
                        } else {
                            when (selectedTab) {
                                ProfileTab.MEDIA -> MediaGrid(
                                    messages = messages,
                                    onMessageClick = onMessageClick,
                                    modifier = contentModifier,
                                )

                                ProfileTab.FILES -> FilesList(
                                    messages = messages,
                                    onMessageClick = onMessageClick,
                                    modifier = contentModifier,
                                )

                                ProfileTab.LINKS -> LinksList(
                                    messages = messages,
                                    onMessageClick = onMessageClick,
                                    modifier = contentModifier,
                                )

                                ProfileTab.VOICE -> AudioList(
                                    messages = messages,
                                    isVoice = true,
                                    onMessageClick = onMessageClick,
                                    modifier = contentModifier,
                                )

                                ProfileTab.MUSIC -> AudioList(
                                    messages = messages,
                                    isVoice = false,
                                    onMessageClick = onMessageClick,
                                    modifier = contentModifier,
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
            val containerColor = if (isSelected) colors.emeraldSubtle else colors.surfaceElevated
            val borderColor = if (isSelected) colors.emerald.copy(alpha = 0.6f) else colors.border
            val contentColor = if (isSelected) colors.neonMint else colors.textSecondary

            Surface(
                color = containerColor,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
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
        contentPadding = PaddingValues(8.dp),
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
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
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
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(
            items = rows,
            key = { "file_${it.messageId}" },
            contentType = { "file_row" },
        ) { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onMessageClick(row.messageId) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.emeraldSubtle)
                        .border(1.dp, colors.outgoingBubbleBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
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
            HorizontalDivider(
                color = colors.border.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = 72.dp),
            )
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
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(
            items = rows,
            key = { "link_${it.messageId}" },
            contentType = { "link_row" },
        ) { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onMessageClick(row.messageId) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = colors.neonMint,
                        modifier = Modifier.size(22.dp),
                    )
                }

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
            HorizontalDivider(
                color = colors.border.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = 72.dp),
            )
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
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(
            items = rows,
            key = { "${if (isVoice) "voice" else "music"}_${it.messageId}" },
            contentType = { if (isVoice) "voice_row" else "music_row" },
        ) { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onMessageClick(row.messageId) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.emeraldSubtle)
                        .border(1.dp, colors.outgoingBubbleBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (row.isVoice) Icons.Rounded.Mic else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.neonMint,
                        modifier = Modifier.size(20.dp),
                    )
                }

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

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = row.durationLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    maxLines = 1,
                )
            }
            HorizontalDivider(
                color = colors.border.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = 72.dp),
            )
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
        items(
            items = pairs,
            key = { "member_${it.second.userId}" },
            contentType = { "member_row" },
        ) { (member, row) ->
            val rowModifier = Modifier
                .fillMaxWidth()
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
                        .border(1.dp, colors.outgoingBubbleBorder, CircleShape),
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
                        modifier = Modifier.border(1.dp, badgeBorder, RoundedCornerShape(8.dp)),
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
            HorizontalDivider(
                color = colors.border.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = 72.dp),
            )
        }
    }
}

@Composable
private fun TabLoadingState(modifier: Modifier = Modifier) {
    val colors = NetzTheme.colors
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                color = colors.emerald,
                trackColor = colors.surfaceHighlight,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = "Loading…",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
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
                text = message.ifBlank { "Unable to load items." },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.danger,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = onRetry) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = colors.neonMint,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Retry",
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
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

private fun ChatMessage.toMediaTileUi(): ProfileMediaTileUi = when (val content = body) {
    is MessageBody.Photo -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Photo",
        isVideo = false,
        isAnimation = false,
        durationLabel = null,
        caption = content.photo.caption,
    )

    is MessageBody.Video -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Video",
        isVideo = true,
        isAnimation = false,
        durationLabel = if (content.durationSec > 0) formatDuration(content.durationSec) else null,
        caption = content.caption,
    )

    is MessageBody.VideoNote -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Round",
        isVideo = true,
        isAnimation = false,
        durationLabel = if (content.durationSec > 0) formatDuration(content.durationSec) else null,
        caption = "",
    )

    is MessageBody.Animation -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "GIF",
        isVideo = false,
        isAnimation = true,
        durationLabel = if (content.durationSec > 0) formatDuration(content.durationSec) else "GIF",
        caption = content.caption,
    )

    else -> ProfileMediaTileUi(
        messageId = id,
        kindLabel = "Media",
        isVideo = false,
        isAnimation = false,
        durationLabel = null,
        caption = content.toPreviewText(),
    )
}

private fun ChatMessage.toFileRowUi(): ProfileFileRowUi {
    val fileName = when (val content = body) {
        is MessageBody.Document -> content.document.fileName.ifBlank { "Document" }
        else -> content.toPreviewText().ifBlank { "Document" }
    }
    val extension = fileName.substringAfterLast('.', "").uppercase(Locale.US).take(4).ifBlank { "FILE" }
    val dateText = formatShortDate(dateEpochSec)
    val metaLabel = listOf(senderName, dateText).filter { it.isNotBlank() }.joinToString(" · ")
    val sizeLabel = when (val content = body) {
        is MessageBody.Document -> content.document.caption.ifBlank { "$extension file" }
        else -> "$extension file"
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
        ?: host.ifBlank { "Shared link" }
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
        title = senderName.ifBlank { "Voice message" },
        subtitle = content.caption.ifBlank { formatShortDate(dateEpochSec) },
        durationLabel = formatDuration(content.durationSec),
        isVoice = true,
    )

    is MessageBody.Audio -> ProfileAudioRowUi(
        messageId = id,
        title = content.title.ifBlank { "Untitled audio" },
        subtitle = content.performer.ifBlank { senderName.ifBlank { formatShortDate(dateEpochSec) } },
        durationLabel = formatDuration(content.durationSec),
        isVoice = false,
    )

    else -> ProfileAudioRowUi(
        messageId = id,
        title = content.toPreviewText().ifBlank { if (isVoice) "Voice message" else "Audio" },
        subtitle = listOf(senderName, formatShortDate(dateEpochSec)).filter { it.isNotBlank() }.joinToString(" · "),
        durationLabel = "0:00",
        isVoice = isVoice,
    )
}

private fun ChatMemberInfo.toMemberRowUi(): ProfileMemberRowUi {
    val badge = when {
        isOwner -> roleLabel.ifBlank { "Owner" }
        isAdmin -> roleLabel.ifBlank { "Admin" }
        else -> null
    }
    return ProfileMemberRowUi(
        userId = userId,
        displayName = displayName.ifBlank { "Unknown member" },
        initials = computeInitials(displayName),
        username = username?.trimStart('@')?.takeIf { it.isNotBlank() },
        badgeLabel = badge,
        isOwner = isOwner,
        isAdmin = isAdmin,
    )
}

private fun formatDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val seconds = safe % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

private fun formatShortDate(epochSec: Int): String {
    if (epochSec <= 0) return ""
    val formatter = SimpleDateFormat("MMM d", Locale.US)
    return formatter.format(Date(epochSec.toLong() * 1000L))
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
        parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
        else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    }
}
