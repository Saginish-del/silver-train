package com.netzgram.feature.chat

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
import androidx.compose.material3.HorizontalDivider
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
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.model.BotCommandInfo
import com.netzgram.core.model.ChatMemberInfo
import com.netzgram.core.model.InlineBotResult
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun MentionAutocompletePanel(
    members: List<ChatMemberInfo>,
    query: String,
    onSelectMention: (String) -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val normalizedQuery = remember(query) { query.trim().removePrefix("@").lowercase(Locale.getDefault()) }
    val showAllOption = remember(normalizedQuery) {
        normalizedQuery.isEmpty() || "all".startsWith(normalizedQuery)
    }
    val filteredMembers = remember(members, normalizedQuery) {
        val uniqueMembers = members.distinctBy { it.userId }
        if (normalizedQuery.isEmpty()) {
            uniqueMembers
        } else {
            uniqueMembers.filter { member ->
                member.displayName.lowercase(Locale.getDefault()).contains(normalizedQuery) ||
                    (member.username?.lowercase(Locale.getDefault())?.contains(normalizedQuery) == true)
            }
        }
    }

    if (!showAllOption && filteredMembers.isEmpty()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.border),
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
                            .clickable(onClick = onSelectAll)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.emeraldSubtle)
                                .border(1.dp, colors.emerald.copy(alpha = 0.45f), CircleShape),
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
                                text = "@all",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Notify everyone in this chat",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.emeraldSubtle,
                        ) {
                            Text(
                                text = "All",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.neonMint,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (filteredMembers.isNotEmpty()) {
                        HorizontalDivider(
                            color = colors.border.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }
                }
            }

            items(
                items = filteredMembers,
                key = { it.userId },
            ) { member ->
                val roleBadge = remember(member.isOwner, member.isAdmin, member.roleLabel) {
                    when {
                        member.roleLabel.isNotBlank() -> member.roleLabel
                        member.isOwner -> "Owner"
                        member.isAdmin -> "Admin"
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
                        parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
                        else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMention(mentionToken) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceHighlight)
                            .border(1.dp, colors.border, CircleShape),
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
                                1.dp,
                                if (member.isOwner) colors.emerald.copy(alpha = 0.4f) else colors.border,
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
    val normalizedQuery = remember(query) { query.trim().removePrefix("/").lowercase(Locale.getDefault()) }
    val filteredCommands = remember(commands, normalizedQuery) {
        val uniqueCommands = commands.distinctBy { it.command.removePrefix("/").lowercase(Locale.getDefault()) }
        if (normalizedQuery.isEmpty()) {
            uniqueCommands
        } else {
            uniqueCommands.filter { cmd ->
                cmd.command.removePrefix("/").lowercase(Locale.getDefault()).contains(normalizedQuery) ||
                    cmd.description.lowercase(Locale.getDefault()).contains(normalizedQuery)
            }
        }
    }

    if (filteredCommands.isEmpty()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 6.dp,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 6.dp),
        ) {
            items(
                items = filteredCommands,
                key = { it.command.removePrefix("/").lowercase(Locale.getDefault()) },
            ) { item ->
                val formattedCommand = remember(item.command) {
                    if (item.command.startsWith("/")) item.command else "/${item.command}"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectCommand(formattedCommand) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surfaceHighlight,
                        border = BorderStroke(1.dp, colors.border),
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
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Inline results",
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
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss inline results",
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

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
                            text = "No inline results found",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }
                else -> {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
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
    val displayTitle = result.title.ifBlank { result.description.ifBlank { result.type.uppercase(Locale.getDefault()) } }
    val isVideoLike = result.type.equals("video", ignoreCase = true) ||
        result.type.equals("gif", ignoreCase = true) ||
        result.type.equals("mpeg4_gif", ignoreCase = true)

    Surface(
        modifier = Modifier
            .width(126.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceHighlight,
        border = BorderStroke(1.dp, colors.border),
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
                        text = result.type.uppercase(Locale.getDefault()).take(4),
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
                            contentDescription = null,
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
        border = BorderStroke(1.dp, colors.border),
    ) {
        DropdownMenuItem(
            text = {
                Text(
                    text = "Send without sound",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            },
            onClick = {
                onDismiss()
                onSendSilent()
            },
        )
        HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
        DropdownMenuItem(
            text = {
                Text(
                    text = "Schedule message",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.DateRange,
                    contentDescription = null,
                    tint = colors.neonMint,
                    modifier = Modifier.size(20.dp),
                )
            },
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

    val dateFormatter = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }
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
            border = BorderStroke(1.dp, colors.border),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Schedule message",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )

                Text(
                    text = "Quick presets",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SchedulePresetChip(
                            label = "+15 min",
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
                            label = "+1 hour",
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
                            label = "+3 hours",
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
                            label = "Tomorrow 9:00",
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

                HorizontalDivider(color = colors.border.copy(alpha = 0.6f))

                Text(
                    text = "Custom date & time",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompactStepper(
                        label = "Date",
                        value = dateLabel,
                        modifier = Modifier.weight(1.45f),
                        onIncrement = { selectedDayOffset = (selectedDayOffset + 1).coerceAtMost(365) },
                        onDecrement = { selectedDayOffset = (selectedDayOffset - 1).coerceAtLeast(0) },
                    )
                    CompactStepper(
                        label = "Hour",
                        value = String.format(Locale.getDefault(), "%02d", selectedHour),
                        modifier = Modifier.weight(0.8f),
                        onIncrement = { selectedHour = (selectedHour + 1) % 24 },
                        onDecrement = { selectedHour = (selectedHour + 23) % 24 },
                    )
                    CompactStepper(
                        label = "Min",
                        value = String.format(Locale.getDefault(), "%02d", selectedMinute),
                        modifier = Modifier.weight(0.8f),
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
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Cancel",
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.emerald,
                            contentColor = colors.obsidianBg,
                        ),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = "Schedule",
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
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceHighlight,
        border = BorderStroke(1.dp, colors.border),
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
            border = BorderStroke(1.dp, colors.border),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 2.dp, horizontal = 4.dp),
            ) {
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Increase $label",
                        tint = colors.neonMint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Decrease $label",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
