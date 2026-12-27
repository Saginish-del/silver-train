package com.netzgram.feature.chats

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netzgram.core.designsystem.NetzAnimatedCounter
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzSquircleIcon
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.GlobalSearchResult
import com.netzgram.core.model.NetzCoreFeatureIds
import com.netzgram.core.model.NetzCoreFeatureState
import com.netzgram.core.model.toPreviewText

private val CanonicalStealthOrder = listOf(
    NetzCoreFeatureIds.GHOST_READ_MODE,
    NetzCoreFeatureIds.SILENT_TYPING,
    NetzCoreFeatureIds.GHOST_ONLINE,
    NetzCoreFeatureIds.HIDE_VIEW_COUNTS,
    NetzCoreFeatureIds.ANTI_DELETE_VAULT,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GhostModeBottomSheet(
    features: List<NetzCoreFeatureState>,
    onToggleFeature: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val orderedFeatures = remember(features) {
        features.sortedBy { state ->
            val index = CanonicalStealthOrder.indexOf(state.descriptor.id)
            if (index >= 0) index else CanonicalStealthOrder.size
        }
    }
    val enabledCount = orderedFeatures.count { it.enabled && it.descriptor.isAvailable }
    val totalAvailable = orderedFeatures.count { it.descriptor.isAvailable }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colors.border,
                width = 40.dp,
                height = 4.dp,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NetzSquircleIcon(
                        icon = Icons.Rounded.Shield,
                        tint = colors.neonMint,
                        containerColor = colors.emeraldSubtle,
                        borderColor = colors.emerald.copy(alpha = 0.4f),
                        size = 40.dp,
                        iconSize = 21.dp,
                        cornerRadius = 12.dp,
                        contentDescription = null,
                    )
                    Column {
                        Text(
                            text = "Режим призрака",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Щиты скрытности и приватности Netz Core",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .netzPressScale(scale = 0.90f)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            StealthSummaryBanner(
                enabledCount = enabledCount,
                totalCount = totalAvailable,
            )

            orderedFeatures.forEach { state ->
                GhostFeatureRow(
                    state = state,
                    onToggle = { enabled ->
                        onToggleFeature(state.descriptor.id, enabled)
                    },
                )
            }
        }
    }
}

@Composable
private fun StealthSummaryBanner(
    enabledCount: Int,
    totalCount: Int,
) {
    val colors = NetzTheme.colors
    val isAnyActive = enabledCount > 0
    val bgColor by animateColorAsState(
        targetValue = if (isAnyActive) colors.emeraldSubtle else colors.surfaceElevated,
        animationSpec = NetzMotion.smoothSpring(),
        label = "stealth_banner_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isAnyActive) colors.emerald.copy(alpha = 0.45f) else colors.border,
        animationSpec = NetzMotion.smoothSpring(),
        label = "stealth_banner_border",
    )
    val dotScale by animateFloatAsState(
        targetValue = if (isAnyActive) 1.15f else 0.85f,
        animationSpec = NetzMotion.BouncyFloatSpec,
        label = "stealth_dot_scale",
    )
    val dotAlpha by animateFloatAsState(
        targetValue = if (isAnyActive) 1f else 0.55f,
        animationSpec = NetzMotion.SnappyFloatSpec,
        label = "stealth_dot_alpha",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                            alpha = dotAlpha
                        }
                        .clip(CircleShape)
                        .background(if (isAnyActive) colors.neonMint else colors.textMuted),
                )
                Text(
                    text = when {
                        totalCount == 0 -> "Нет доступных модулей скрытности"
                        enabledCount == 0 -> "Все щиты скрытности выключены"
                        enabledCount == totalCount -> "Максимальная скрытность: ${NetzRussianFormat.formatShields(enabledCount)}"
                        else -> "Активно: ${NetzRussianFormat.formatShields(enabledCount)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isAnyActive) colors.textPrimary else colors.textSecondary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (totalCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isAnyActive) colors.emerald.copy(alpha = 0.22f) else colors.surfaceHighlight,
                ) {
                    NetzAnimatedCounter(
                        count = enabledCount,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isAnyActive) colors.neonMint else colors.textMuted,
                        formatter = { value -> "$value/$totalCount ВКЛ" },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GhostFeatureRow(
    state: NetzCoreFeatureState,
    onToggle: (Boolean) -> Unit,
) {
    val colors = NetzTheme.colors
    val hapticFeedback = LocalHapticFeedback.current
    val descriptor = state.descriptor
    val isEnabled = state.enabled && descriptor.isAvailable

    val icon = remember(descriptor.id) {
        when (descriptor.id) {
            NetzCoreFeatureIds.GHOST_READ_MODE -> Icons.Rounded.VisibilityOff
            NetzCoreFeatureIds.SILENT_TYPING -> Icons.Rounded.KeyboardHide
            NetzCoreFeatureIds.GHOST_ONLINE -> Icons.Rounded.WifiOff
            NetzCoreFeatureIds.HIDE_VIEW_COUNTS -> Icons.Rounded.VisibilityOff
            NetzCoreFeatureIds.ANTI_DELETE_VAULT -> Icons.Rounded.RestoreFromTrash
            else -> Icons.Rounded.Shield
        }
    }
    val displayTitle = remember(descriptor.id, descriptor.title) {
        when (descriptor.id) {
            NetzCoreFeatureIds.GHOST_READ_MODE -> "Невидимка при чтении"
            NetzCoreFeatureIds.SILENT_TYPING -> "Скрытый набор"
            NetzCoreFeatureIds.GHOST_ONLINE -> "Заморозить «в сети»"
            NetzCoreFeatureIds.HIDE_VIEW_COUNTS -> "Скрыть просмотры"
            NetzCoreFeatureIds.ANTI_DELETE_VAULT -> "Сейф анти-удаления"
            else -> descriptor.title
        }
    }

    val rowBackground by animateColorAsState(
        targetValue = if (isEnabled) colors.surfaceHighlight else colors.surfaceElevated,
        animationSpec = NetzMotion.smoothSpring(),
        label = "ghost_row_bg",
    )
    val rowBorder by animateColorAsState(
        targetValue = if (isEnabled) colors.emerald.copy(alpha = 0.35f) else colors.border.copy(alpha = 0.7f),
        animationSpec = NetzMotion.smoothSpring(),
        label = "ghost_row_border",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isEnabled) 1.04f else 0.96f,
        animationSpec = NetzMotion.BouncyFloatSpec,
        label = "ghost_icon_scale",
    )
    val iconAlpha by animateFloatAsState(
        targetValue = when {
            !descriptor.isAvailable -> 0.45f
            isEnabled -> 1f
            else -> 0.85f
        },
        animationSpec = NetzMotion.SnappyFloatSpec,
        label = "ghost_icon_alpha",
    )

    val handleToggle: (Boolean) -> Unit = { enabled ->
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onToggle(enabled)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.985f, haptic = false, enabled = descriptor.isAvailable)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = descriptor.isAvailable) { handleToggle(!state.enabled) },
        shape = RoundedCornerShape(14.dp),
        color = rowBackground,
        border = BorderStroke(width = 1.dp, color = rowBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NetzSquircleIcon(
                icon = icon,
                tint = when {
                    !descriptor.isAvailable -> colors.textMuted
                    isEnabled -> colors.neonMint
                    else -> colors.textSecondary
                },
                containerColor = if (isEnabled) colors.emeraldSubtle else colors.surface,
                borderColor = if (isEnabled) colors.emerald.copy(alpha = 0.32f) else colors.border.copy(alpha = 0.6f),
                size = 36.dp,
                iconSize = 19.dp,
                cornerRadius = 10.dp,
                contentDescription = null,
                modifier = Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                    alpha = iconAlpha
                },
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (descriptor.isAvailable) colors.textPrimary else colors.textMuted,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    descriptor.badge?.takeIf { it.isNotBlank() }?.let { badge ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.emerald.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = colors.neonMint,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = descriptor.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Switch(
                checked = state.enabled,
                onCheckedChange = handleToggle,
                enabled = descriptor.isAvailable,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF031A12),
                    checkedTrackColor = colors.emerald,
                    checkedBorderColor = colors.neonMint.copy(alpha = 0.5f),
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.surface,
                    uncheckedBorderColor = colors.border,
                    disabledCheckedTrackColor = colors.emerald.copy(alpha = 0.3f),
                    disabledUncheckedTrackColor = colors.surface.copy(alpha = 0.5f),
                ),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalSearchResultsSection(
    result: GlobalSearchResult,
    recentQueries: List<String>,
    onRecentQueryClick: (String) -> Unit,
    onClearRecent: () -> Unit,
    onChatClick: (ChatSummary) -> Unit,
    onMessageClick: (ChatMessage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val totalChatsCount = result.localChats.size + result.publicChats.size
    val hasAnyResults = totalChatsCount > 0 || result.messages.isNotEmpty()

    LazyColumn(
        modifier = modifier
            .background(colors.obsidianBg)
            .imePadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        if (recentQueries.isNotEmpty()) {
            item(key = "header_recent", contentType = "section_header") {
                SearchSectionHeader(
                    title = "Недавние запросы",
                    icon = Icons.Rounded.History,
                    trailingAction = {
                        TextButton(
                            onClick = onClearRecent,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.netzPressScale(scale = 0.94f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Очистить",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                            )
                        }
                    },
                )
            }

            item(key = "recent_chips_flow", contentType = "recent_chips") {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    recentQueries.forEach { query ->
                        Surface(
                            modifier = Modifier
                                .netzPressScale(scale = 0.95f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onRecentQueryClick(query) },
                            shape = RoundedCornerShape(10.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colors.emerald,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = query,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (result.localChats.isNotEmpty()) {
            item(key = "header_local_chats", contentType = "section_header") {
                SearchSectionHeader(
                    title = "Мои чаты",
                    count = result.localChats.size,
                    icon = Icons.Rounded.ChatBubbleOutline,
                )
            }

            items(
                items = result.localChats,
                key = { chat -> "local_chat_${chat.id}" },
                contentType = { "local_chat" },
            ) { chat ->
                SearchChatRow(
                    chat = chat,
                    isPublicResult = false,
                    onClick = { onChatClick(chat) },
                )
                NetzHairlineDivider(
                    modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                    color = colors.border.copy(alpha = 0.5f),
                )
            }
        }

        if (result.publicChats.isNotEmpty()) {
            item(key = "header_public_chats", contentType = "section_header") {
                SearchSectionHeader(
                    title = "Глобальный поиск (каналы и @имена)",
                    count = result.publicChats.size,
                    icon = Icons.Rounded.Public,
                )
            }

            items(
                items = result.publicChats,
                key = { chat -> "public_chat_${chat.id}" },
                contentType = { "public_chat" },
            ) { chat ->
                SearchChatRow(
                    chat = chat,
                    isPublicResult = true,
                    onClick = { onChatClick(chat) },
                )
                NetzHairlineDivider(
                    modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                    color = colors.border.copy(alpha = 0.5f),
                )
            }
        }

        if (result.messages.isNotEmpty()) {
            item(key = "header_messages", contentType = "section_header") {
                SearchSectionHeader(
                    title = "Сообщения",
                    count = result.messages.size,
                    icon = Icons.Rounded.ChatBubbleOutline,
                )
            }

            items(
                items = result.messages,
                key = { message -> "search_msg_${message.chatId}_${message.id}" },
                contentType = { "search_message" },
            ) { message ->
                SearchMessageRow(
                    message = message,
                    onClick = { onMessageClick(message) },
                )
                NetzHairlineDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = colors.border.copy(alpha = 0.5f),
                )
            }
        }

        if (hasAnyResults) {
            item(key = "search_summary_footer", contentType = "search_summary") {
                val summaryParts = buildList {
                    if (totalChatsCount > 0) {
                        add(NetzRussianFormat.formatChats(totalChatsCount))
                    }
                    if (result.messages.isNotEmpty()) {
                        add(NetzRussianFormat.formatMessages(result.messages.size))
                    }
                }
                Text(
                    text = "Найдено: ${summaryParts.joinToString(" · ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }

        if (!hasAnyResults && recentQueries.isEmpty()) {
            item(key = "empty_state", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = "Ничего не найдено",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Попробуйте поиск по имени, @имени или тексту сообщений во всех чатах.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(
    title: String,
    icon: ImageVector,
    count: Int? = null,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val colors = NetzTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.emerald,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = title.uppercase(NetzRussianFormat.LOCALE_RU),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (count != null && count > 0) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.surfaceHighlight,
                ) {
                    NetzAnimatedCounter(
                        count = count,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.neonMint,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        trailingAction?.invoke()
    }
}

@Composable
private fun SearchChatRow(
    chat: ChatSummary,
    isPublicResult: Boolean,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    val kindIcon = remember(chat.kind, chat.isBot) {
        when {
            chat.isBot -> Icons.Rounded.SmartToy
            chat.kind == ChatKind.CHANNEL -> Icons.Rounded.Campaign
            chat.kind == ChatKind.BASIC_GROUP || chat.kind == ChatKind.SUPERGROUP -> Icons.Rounded.Group
            chat.kind == ChatKind.SECRET -> Icons.Rounded.Lock
            else -> Icons.Rounded.Person
        }
    }
    val subtitle = when {
        chat.lastMessagePreview.isNotBlank() -> chat.lastMessagePreview
        isPublicResult -> when (chat.kind) {
            ChatKind.CHANNEL -> "Публичный канал"
            ChatKind.SUPERGROUP, ChatKind.BASIC_GROUP -> "Публичная группа"
            else -> if (chat.isBot) "Бот" else "Пользователь Telegram"
        }
        else -> when (chat.kind) {
            ChatKind.CHANNEL -> "Канал"
            ChatKind.SUPERGROUP, ChatKind.BASIC_GROUP -> "Группа"
            ChatKind.SECRET -> "Секретный чат"
            else -> if (chat.isBot) "Бот" else "Личный чат"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.985f)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (isPublicResult) colors.emeraldSubtle else colors.surfaceElevated,
                )
                .border(
                    width = 1.dp,
                    color = if (isPublicResult) colors.emerald.copy(alpha = 0.4f) else colors.border,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = chat.initials,
                style = MaterialTheme.typography.labelLarge,
                color = if (isPublicResult) colors.neonMint else colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = kindIcon,
                    contentDescription = null,
                    tint = if (isPublicResult) colors.emerald else colors.textMuted,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = chat.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (chat.isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Закреплён",
                        tint = colors.emerald,
                        modifier = Modifier.size(13.dp),
                    )
                }
                if (chat.isMuted) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeOff,
                        contentDescription = "Без звука",
                        tint = colors.textMuted,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (chat.lastMessageDateEpochSec > 0) {
                Text(
                    text = NetzRussianFormat.formatChatListTimestamp(chat.lastMessageDateEpochSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
            }
            if (chat.hasUnread) {
                Surface(
                    shape = CircleShape,
                    color = if (chat.isMuted) colors.surfaceHighlight else colors.emerald,
                ) {
                    if (chat.unreadCount > 0) {
                        NetzAnimatedCounter(
                            count = chat.unreadCount,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (chat.isMuted) colors.textPrimary else Color(0xFF031A12),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    } else {
                        Text(
                            text = " ",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (chat.isMuted) colors.textPrimary else Color(0xFF031A12),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchMessageRow(
    message: ChatMessage,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    val sender = message.senderName.orEmpty().ifBlank { "Сообщение" }
    val previewText = message.body.toPreviewText().ifBlank { "Медиасообщение" }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.985f)
            .clickable(onClick = onClick),
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = sender,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.emerald,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (message.dateEpochSec > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = NetzRussianFormat.formatShortDate(message.dateEpochSec),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                    )
                }
            }
            Text(
                text = previewText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
