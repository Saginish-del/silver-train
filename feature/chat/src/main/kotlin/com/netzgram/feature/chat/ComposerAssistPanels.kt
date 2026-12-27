package com.netzgram.feature.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzSquircleIcon
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.BotCommandInfo
import com.netzgram.core.model.ChatMemberInfo
import com.netzgram.core.model.InlineBotResult
import java.text.SimpleDateFormat
import java.util.Calendar

@Composable
fun MentionAutocompletePanel(
    members: List<ChatMemberInfo>,
    query: String,
    onSelectMention: (String) -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val locale = NetzRussianFormat.LOCALE_RU
    val normalizedQuery = remember(query) { query.trim().removePrefix("@").lowercase(locale) }
    val showAllOption = remember(normalizedQuery) {
        normalizedQuery.isEmpty() ||
            "all".startsWith(normalizedQuery) ||
            "все".startsWith(normalizedQuery) ||
            "всех".startsWith(normalizedQuery)
    }
    val filteredMembers = remember(members, normalizedQuery) {
        val uniqueMembers = members.distinctBy { it.userId }
        if (normalizedQuery.isEmpty()) {
            uniqueMembers
        } else {
            uniqueMembers.filter { member ->
                member.displayName.lowercase(locale).contains(normalizedQuery) ||
                    (member.username?.lowercase(locale)?.contains(normalizedQuery) == true)
            }
        }
    }

    if (!showAllOption && filteredMembers.isEmpty()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp)
            .animateContentSize(animationSpec = NetzMotion.SmoothIntSizeSpec),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
        shadowElevation = 6.dp,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 6.dp),
        ) {
            if (showAllOption) {
                item(key = "mention_all") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .netzPressScale(scale = 0.985f)
                            .clickable(onClick = onSelectAll)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.emeraldSubtle)
                                .border(
                                    BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.45f)),
                                    RoundedCornerShape(11.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "@",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.neonMint,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Упомянуть всех (@all)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Отправить уведомление всем участникам чата",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.emeraldSubtle,
                            border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = "Все",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.neonMint,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (filteredMembers.isNotEmpty()) {
                        NetzHairlineDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }
                }
            }

            itemsIndexed(
                items = filteredMembers,
                key = { _, member -> member.userId },
            ) { index, member ->
                val roleBadge = remember(member.isOwner, member.isAdmin, member.roleLabel) {
                    when {
                        member.roleLabel.isNotBlank() -> member.roleLabel
                        member.isOwner -> "Владелец"
                        member.isAdmin -> "Админ"
                        else -> null
                    }
                }
                val mentionToken = remember(member.username, member.displayName) {
                    member.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: member.displayName
                }
                val initials = remember(member.displayName) {
                    val parts = member.displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                    when {
                        parts.isEmpty() -> "?"
                        parts.size == 1 -> parts[0].take(2).uppercase(locale)
                        else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .netzPressScale(scale = 0.985f)
                            .clickable { onSelectMention(mentionToken) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceHighlight)
                                .border(BorderStroke(0.5.dp, colors.border.copy(alpha = 0.8f)), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.emerald,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val username = member.username?.takeIf { it.isNotBlank() }
                            if (username != null) {
                                Text(
                                    text = "@$username",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (roleBadge != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (member.isOwner) colors.emeraldSubtle else colors.surfaceHighlight,
                                border = BorderStroke(
                                    0.5.dp,
                                    if (member.isOwner) colors.emerald.copy(alpha = 0.4f) else colors.border.copy(alpha = 0.7f),
                                ),
                            ) {
                                Text(
                                    text = roleBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (member.isOwner) colors.neonMint else colors.textSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    if (index < filteredMembers.lastIndex) {
                        NetzHairlineDivider(
                            modifier = Modifier.padding(start = 62.dp, end = 14.dp),
                            color = colors.border.copy(alpha = 0.35f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BotCommandsPanel(
    commands: List<BotCommandInfo>,
    query: String,
    onSelectCommand: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val locale = NetzRussianFormat.LOCALE_RU
    val normalizedQuery = remember(query) { query.trim().removePrefix("/").lowercase(locale) }
    val filteredCommands = remember(commands, normalizedQuery) {
        val uniqueCommands = commands.distinctBy { it.command.removePrefix("/").lowercase(locale) }
        if (normalizedQuery.isEmpty()) {
            uniqueCommands
        } else {
            uniqueCommands.filter { cmd ->
                cmd.command.removePrefix("/").lowercase(locale).contains(normalizedQuery) ||
                    cmd.description.lowercase(locale).contains(normalizedQuery)
            }
        }
    }

    if (filteredCommands.isEmpty()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp)
            .animateContentSize(animationSpec = NetzMotion.SmoothIntSizeSpec),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.emeraldSubtle)
                        .border(
                            BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.35f)),
                            RoundedCornerShape(7.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "/",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.neonMint,
                    )
                }
                Text(
                    text = "Команды бота",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                )
            }
            NetzHairlineDivider()
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                itemsIndexed(
                    items = filteredCommands,
                    key = { _, cmd -> cmd.command.removePrefix("/").lowercase(locale) },
                ) { index, item ->
                    val formattedCommand = remember(item.command) {
                        if (item.command.startsWith("/")) item.command else "/${item.command}"
                    }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .netzPressScale(scale = 0.985f)
                                .clickable { onSelectCommand(formattedCommand) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.surfaceHighlight,
                                border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.7f)),
                            ) {
                                Text(
                                    text = formattedCommand,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = colors.neonMint,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (index < filteredCommands.lastIndex) {
                            NetzHairlineDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = colors.border.copy(alpha = 0.35f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InlineBotResultsStrip(
    results: List<InlineBotResult>,
    isLoading: Boolean,
    onSelectResult: (InlineBotResult) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = NetzMotion.SmoothIntSizeSpec),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Результаты бота",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 2.dp),
                        strokeWidth = 2.dp,
                        color = colors.neonMint,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(30.dp)
                        .netzPressScale(scale = 0.9f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть результаты бота",
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            NetzHairlineDivider()

            when {
                isLoading && results.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.emerald,
                        )
                    }
                }
                results.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Ничего не найдено",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }
                else -> {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(
                            items = results,
                            key = { "${it.queryId}:${it.resultId}" },
                        ) { result ->
                            InlineBotResultCard(
                                result = result,
                                onClick = { onSelectResult(result) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineBotResultCard(
    result: InlineBotResult,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    val typeLabel = remember(result.type) {
        when (result.type.lowercase(NetzRussianFormat.LOCALE_RU)) {
            "video" -> "ВИДЕО"
            "gif", "mpeg4_gif" -> "GIF"
            "photo" -> "ФОТО"
            "audio" -> "АУДИО"
            "voice" -> "ГОЛОС"
            "sticker" -> "СТИКЕР"
            "document", "file" -> "ФАЙЛ"
            "article" -> "СТАТЬЯ"
            else -> "МЕДИА"
        }
    }
    val displayTitle = result.title.ifBlank { result.description.ifBlank { typeLabel } }
    val isVideoLike = result.type.equals("video", ignoreCase = true) ||
        result.type.equals("gif", ignoreCase = true) ||
        result.type.equals("mpeg4_gif", ignoreCase = true)

    Surface(
        modifier = Modifier
            .width(126.dp)
            .netzPressScale(scale = 0.95f)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceHighlight,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .background(colors.obsidianBg),
                contentAlignment = Alignment.Center,
            ) {
                if (!result.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = result.thumbnailUrl,
                        contentDescription = displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = colors.textMuted,
                    )
                }

                if (isVideoLike) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colors.obsidianBg.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Воспроизвести",
                            tint = colors.neonMint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Text(
                text = displayTitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
fun SendOptionsMenuAndScheduleDialog(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onSendSilent: () -> Unit,
    onScheduleClick: () -> Unit,
) {
    val colors = NetzTheme.colors

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    text = "Отправить без звука",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            },
            leadingIcon = {
                NetzSquircleIcon(
                    icon = Icons.Rounded.Notifications,
                    tint = colors.textSecondary,
                    size = 30.dp,
                    iconSize = 16.dp,
                    cornerRadius = 9.dp,
                )
            },
            modifier = Modifier.netzPressScale(scale = 0.97f),
            onClick = {
                onDismiss()
                onSendSilent()
            },
        )
        NetzHairlineDivider(modifier = Modifier.padding(horizontal = 12.dp))
        DropdownMenuItem(
            text = {
                Text(
                    text = "Отложить отправку",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            },
            leadingIcon = {
                NetzSquircleIcon(
                    icon = Icons.Rounded.DateRange,
                    tint = colors.neonMint,
                    size = 30.dp,
                    iconSize = 16.dp,
                    cornerRadius = 9.dp,
                )
            },
            modifier = Modifier.netzPressScale(scale = 0.97f),
            onClick = {
                onDismiss()
                onScheduleClick()
            },
        )
    }
}

@Composable
fun ScheduleSendDialog(
    onDismiss: () -> Unit,
    onConfirmEpochSec: (Int) -> Unit,
) {
    val colors = NetzTheme.colors
    val locale = NetzRussianFormat.LOCALE_RU
    val baseDayCalendar = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val initialCalendar = remember {
        Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val initialDayOffset = remember(baseDayCalendar, initialCalendar) {
        val rolledOverDay = initialCalendar.get(Calendar.YEAR) != baseDayCalendar.get(Calendar.YEAR) ||
            initialCalendar.get(Calendar.DAY_OF_YEAR) != baseDayCalendar.get(Calendar.DAY_OF_YEAR)
        if (rolledOverDay) 1 else 0
    }
    var selectedDayOffset by remember { mutableIntStateOf(initialDayOffset) }
    var selectedHour by remember { mutableIntStateOf(initialCalendar.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember { mutableIntStateOf(initialCalendar.get(Calendar.MINUTE)) }

    val dateFormatter = remember { SimpleDateFormat("EEE, d MMM", locale) }
    val targetCalendar = remember(baseDayCalendar, selectedDayOffset, selectedHour, selectedMinute) {
        (baseDayCalendar.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, selectedDayOffset)
            set(Calendar.HOUR_OF_DAY, selectedHour)
            set(Calendar.MINUTE, selectedMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
    val dateLabel = remember(targetCalendar) { dateFormatter.format(targetCalendar.time) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NetzSquircleIcon(
                        icon = Icons.Rounded.DateRange,
                        tint = colors.neonMint,
                        size = 36.dp,
                        iconSize = 19.dp,
                        cornerRadius = 11.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Отложить отправку",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Выберите удобное время доставки",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }

                NetzHairlineDivider()

                Text(
                    text = "Быстрый выбор",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SchedulePresetChip(
                            label = "+15 мин",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val epoch = Calendar.getInstance().apply {
                                    add(Calendar.MINUTE, 15)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis / 1000L
                                onConfirmEpochSec(epoch.toInt())
                            },
                        )
                        SchedulePresetChip(
                            label = "+1 час",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val epoch = Calendar.getInstance().apply {
                                    add(Calendar.HOUR_OF_DAY, 1)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis / 1000L
                                onConfirmEpochSec(epoch.toInt())
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SchedulePresetChip(
                            label = "+3 часа",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val epoch = Calendar.getInstance().apply {
                                    add(Calendar.HOUR_OF_DAY, 3)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis / 1000L
                                onConfirmEpochSec(epoch.toInt())
                            },
                        )
                        SchedulePresetChip(
                            label = "Завтра в 9:00",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val epoch = Calendar.getInstance().apply {
                                    add(Calendar.DAY_OF_YEAR, 1)
                                    set(Calendar.HOUR_OF_DAY, 9)
                                    set(Calendar.MINUTE, 0)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis / 1000L
                                onConfirmEpochSec(epoch.toInt())
                            },
                        )
                    }
                }

                NetzHairlineDivider()

                Text(
                    text = "Своя дата и время",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactStepper(
                        label = "Дата",
                        value = dateLabel,
                        modifier = Modifier.weight(1.45f),
                        increaseContentDescription = "Следующий день",
                        decreaseContentDescription = "Предыдущий день",
                        onIncrement = { selectedDayOffset = (selectedDayOffset + 1).coerceAtMost(365) },
                        onDecrement = { selectedDayOffset = (selectedDayOffset - 1).coerceAtLeast(0) },
                    )
                    CompactStepper(
                        label = "Часы",
                        value = String.format(locale, "%02d", selectedHour),
                        modifier = Modifier.weight(0.8f),
                        increaseContentDescription = "Увеличить часы",
                        decreaseContentDescription = "Уменьшить часы",
                        onIncrement = { selectedHour = (selectedHour + 1) % 24 },
                        onDecrement = { selectedHour = (selectedHour + 23) % 24 },
                    )
                    CompactStepper(
                        label = "Мин",
                        value = String.format(locale, "%02d", selectedMinute),
                        modifier = Modifier.weight(0.8f),
                        increaseContentDescription = "Увеличить минуты",
                        decreaseContentDescription = "Уменьшить минуты",
                        onIncrement = { selectedMinute = (selectedMinute + 5) % 60 },
                        onDecrement = { selectedMinute = (selectedMinute + 55) % 60 },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.netzPressScale(scale = 0.96f),
                    ) {
                        Text(
                            text = "Отмена",
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val minFutureMillis = System.currentTimeMillis() + 60_000L
                            val chosenMillis = targetCalendar.timeInMillis.coerceAtLeast(minFutureMillis)
                            onConfirmEpochSec((chosenMillis / 1000L).toInt())
                        },
                        modifier = Modifier.netzPressScale(scale = 0.96f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.emerald,
                            contentColor = colors.obsidianBg,
                        ),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = "Отложить",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SchedulePresetChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Surface(
        modifier = modifier
            .netzPressScale(scale = 0.95f)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceHighlight,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactStepper(
    label: String,
    value: String,
    increaseContentDescription: String,
    decreaseContentDescription: String,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = colors.textMuted,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.surfaceHighlight,
            border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 2.dp, horizontal = 4.dp),
            ) {
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier
                        .size(28.dp)
                        .netzPressScale(scale = 0.88f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = increaseContentDescription,
                        tint = colors.neonMint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                AnimatedContent(
                    targetState = value,
                    transitionSpec = {
                        ContentTransform(
                            targetContentEnter = slideInVertically(
                                animationSpec = NetzMotion.SnappyIntOffsetSpec,
                                initialOffsetY = { it / 2 },
                            ) + fadeIn(animationSpec = tween(140)),
                            initialContentExit = slideOutVertically(
                                animationSpec = NetzMotion.SnappyIntOffsetSpec,
                                targetOffsetY = { -it / 2 },
                            ) + fadeOut(animationSpec = tween(100)),
                            sizeTransform = SizeTransform(clip = false),
                        )
                    },
                    label = "stepper_value_anim",
                ) { targetValue ->
                    Text(
                        text = targetValue,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier
                        .size(28.dp)
                        .netzPressScale(scale = 0.88f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = decreaseContentDescription,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
