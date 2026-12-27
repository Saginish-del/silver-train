package com.netzgram.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.netzgram.core.model.LinkPreviewInfo
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.PollOptionInfo
import java.io.File
import java.util.Locale

@Composable
fun NetzLinkPreviewCard(
    preview: LinkPreviewInfo,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val thumbFile = remember(preview.thumbnail?.localPath, preview.thumbnail?.isDownloaded) {
        preview.thumbnail?.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.98f)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick(preview.url) },
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceElevated.copy(alpha = 0.78f),
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .background(
                        color = colors.emerald,
                        shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
                    ),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (preview.siteName.isNotBlank()) {
                    Text(
                        text = preview.siteName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.neonMint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (preview.title.isNotBlank()) {
                    Text(
                        text = preview.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (preview.description.isNotBlank()) {
                    Text(
                        text = preview.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val urlLabel = preview.displayUrl.ifBlank { preview.url }
                if (urlLabel.isNotBlank()) {
                    Text(
                        text = urlLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (thumbFile != null) {
                Spacer(modifier = Modifier.width(6.dp))
                AsyncImage(
                    model = thumbFile,
                    contentDescription = preview.title.ifBlank { preview.siteName },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceHighlight),
                )
            }
        }
    }
}

@Composable
fun NetzPollCard(
    poll: MessageBody.Poll,
    isOutgoing: Boolean,
    onVote: (List<Int>) -> Unit,
    onRetractVote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val hasVoted = poll.options.any { it.isChosen }
    val showResults = hasVoted || poll.isClosed
    val selectedIndices = remember(poll.pollId, poll.options.size, hasVoted, poll.isClosed) {
        mutableStateListOf<Int>()
    }

    val subtitleParts = buildList {
        val baseType = when {
            poll.isQuiz && poll.isAnonymous -> "Анонимная викторина"
            poll.isQuiz -> "Викторина"
            poll.isAnonymous -> "Анонимный опрос"
            else -> "Публичный опрос"
        }
        add(baseType)
        if (poll.isMultipleChoice && !poll.isQuiz) add("Несколько ответов")
        if (poll.isClosed) add("Закрытый опрос")
    }
    val containerBg = if (isOutgoing) {
        colors.surface.copy(alpha = 0.45f)
    } else {
        colors.surfaceElevated.copy(alpha = 0.65f)
    }

    Column(
        modifier = modifier
            .widthIn(min = 220.dp, max = 310.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerBg)
            .border(0.5.dp, colors.border.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = poll.question,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.textPrimary,
            )
            Text(
                text = subtitleParts.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            poll.options.forEachIndexed { index, option ->
                PollOptionRow(
                    index = index,
                    option = option,
                    showResults = showResults,
                    isQuiz = poll.isQuiz,
                    correctOptionId = poll.correctOptionId,
                    isMultipleChoice = poll.isMultipleChoice && !poll.isClosed && !showResults,
                    isSelected = selectedIndices.contains(index),
                    enabled = !poll.isClosed && !hasVoted,
                    onClick = {
                        if (poll.isClosed || hasVoted) return@PollOptionRow
                        if (poll.isMultipleChoice && !poll.isQuiz) {
                            if (selectedIndices.contains(index)) {
                                selectedIndices.remove(index)
                            } else {
                                selectedIndices.add(index)
                            }
                        } else {
                            onVote(listOf(index))
                        }
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = poll.isMultipleChoice && !poll.isQuiz && !poll.isClosed && !hasVoted,
            enter = NetzMotion.panelEnter(),
            exit = NetzMotion.panelExit(),
        ) {
            Button(
                onClick = { onVote(selectedIndices.sorted()) },
                enabled = selectedIndices.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .netzPressScale(scale = 0.97f, enabled = selectedIndices.isNotEmpty()),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.emerald,
                    contentColor = Color(0xFF031A12),
                    disabledContainerColor = colors.surfaceHighlight,
                    disabledContentColor = colors.textMuted,
                ),
            ) {
                Text(
                    text = if (selectedIndices.isEmpty()) "Выберите варианты" else "Голосовать (${selectedIndices.size})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }

        AnimatedVisibility(
            visible = poll.isQuiz && showResults && poll.explanation.isNotBlank(),
            enter = NetzMotion.panelEnter(),
            exit = NetzMotion.panelExit(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.emeraldSubtle)
                    .border(0.5.dp, colors.emerald.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Пояснение",
                    tint = colors.neonMint,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp),
                )
                Text(
                    text = poll.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                )
            }
        }

        NetzHairlineDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NetzAnimatedCounter(
                count = poll.totalVoterCount,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                formatter = { count -> NetzRussianFormat.formatVotes(count) },
            )
            if (hasVoted && !poll.isClosed && !poll.isQuiz) {
                TextButton(
                    onClick = onRetractVote,
                    modifier = Modifier.netzPressScale(scale = 0.95f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "Отменить голос",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.neonMint,
                    )
                }
            }
        }
    }
}

@Composable
private fun PollOptionRow(
    index: Int,
    option: PollOptionInfo,
    showResults: Boolean,
    isQuiz: Boolean,
    correctOptionId: Int,
    isMultipleChoice: Boolean,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    val isCorrectOption = isQuiz && showResults && correctOptionId >= 0 && index == correctOptionId
    val isWrongChosen = isQuiz && showResults && option.isChosen && correctOptionId >= 0 && index != correctOptionId

    val targetProgress = if (showResults) {
        (option.votePercentage.coerceIn(0, 100) / 100f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = NetzMotion.SmoothFloatSpec,
        label = "pollOptionProgress",
    )

    val barColor by animateColorAsState(
        targetValue = when {
            isCorrectOption -> colors.emerald.copy(alpha = 0.34f)
            isWrongChosen -> colors.danger.copy(alpha = 0.32f)
            option.isChosen -> colors.emerald.copy(alpha = 0.25f)
            else -> colors.surfaceHighlight
        },
        animationSpec = tween(durationMillis = 260),
        label = "pollBarColor",
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            isCorrectOption -> colors.emerald.copy(alpha = 0.7f)
            isWrongChosen -> colors.danger.copy(alpha = 0.7f)
            isSelected || option.isChosen -> colors.emerald.copy(alpha = 0.55f)
            else -> colors.border.copy(alpha = 0.65f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "pollBorderColor",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.98f, enabled = enabled)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface.copy(alpha = 0.55f))
            .border(0.5.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        if (showResults) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(1.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        scaleX = animatedProgress.coerceIn(0f, 1f)
                        alpha = if (animatedProgress > 0.005f) 1f else 0f
                    }
                    .clip(RoundedCornerShape(9.dp))
                    .background(barColor),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                isMultipleChoice -> {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = null,
                        modifier = Modifier.size(18.dp),
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.emerald,
                            uncheckedColor = colors.textMuted,
                            checkmarkColor = Color(0xFF031A12),
                        ),
                    )
                }
                showResults && isCorrectOption -> {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(colors.emerald),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Верно",
                            tint = Color(0xFF031A12),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                showResults && isWrongChosen -> {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(colors.danger),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Неверно",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                option.isChosen -> {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(colors.emerald),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Выбрано",
                            tint = Color(0xFF031A12),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            Text(
                text = option.text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (option.isChosen || isCorrectOption) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )

            if (showResults) {
                NetzAnimatedCounter(
                    count = option.votePercentage,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = when {
                        isCorrectOption -> colors.neonMint
                        isWrongChosen -> colors.danger
                        option.isChosen -> colors.emerald
                        else -> colors.textSecondary
                    },
                    formatter = { "$it%" },
                )
            }
        }
    }
}

@Composable
fun NetzContactCard(
    contact: MessageBody.Contact,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val initials = remember(contact.firstName, contact.lastName, contact.phoneNumber) {
        val parts = listOf(contact.firstName, contact.lastName)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.getDefault())
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> contact.phoneNumber.filter { it.isDigit() }.takeLast(2).ifEmpty { "?" }
        }
    }

    Surface(
        modifier = modifier
            .widthIn(min = 210.dp, max = 290.dp)
            .netzPressScale(scale = 0.97f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated.copy(alpha = 0.8f),
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.emeraldSubtle)
                    .border(0.5.dp, colors.emerald.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.neonMint,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Контакт",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.neonMint,
                    maxLines = 1,
                )
                Text(
                    text = contact.fullName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = contact.phoneNumber,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun NetzLocationCard(
    location: MessageBody.Location,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val title = location.title.ifBlank { "Геопозиция" }
    val subtitle = location.address.ifBlank {
        String.format(NetzRussianFormat.LOCALE_RU, "%.5f, %.5f", location.latitude, location.longitude)
    }

    Surface(
        modifier = modifier
            .widthIn(min = 210.dp, max = 290.dp)
            .netzPressScale(scale = 0.97f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated.copy(alpha = 0.85f),
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.8f)),
    ) {
        Column {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NetzSquircleIcon(
                    icon = Icons.Rounded.LocationOn,
                    tint = colors.neonMint,
                    containerColor = colors.emeraldSubtle,
                    borderColor = colors.emerald.copy(alpha = 0.45f),
                    size = 44.dp,
                    iconSize = 24.dp,
                    cornerRadius = 12.dp,
                    contentDescription = "Геопозиция",
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (location.livePeriodSec > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.emerald.copy(alpha = 0.2f))
                                    .border(0.5.dp, colors.emerald.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(colors.neonMint),
                                )
                                Text(
                                    text = "ОНЛАЙН",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = colors.neonMint,
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            NetzHairlineDivider()
            Text(
                text = "Открыть на карте",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.neonMint,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 7.dp),
            )
        }
    }
}

@Composable
fun NetzDiceCard(
    dice: MessageBody.Dice,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceElevated.copy(alpha = 0.6f))
            .border(0.5.dp, colors.border.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = dice.emoji,
            fontSize = 54.sp,
            textAlign = TextAlign.Center,
        )
        if (dice.value > 0) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.emeraldSubtle,
                border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.45f)),
            ) {
                NetzAnimatedCounter(
                    count = dice.value,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.neonMint,
                    formatter = { "Выпало: $it" },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
fun NetzCallCard(
    call: MessageBody.Call,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val isProblem = call.isMissed || call.isDeclined
    val iconTint = if (isProblem) colors.danger else colors.neonMint
    val iconBg = if (isProblem) colors.danger.copy(alpha = 0.16f) else colors.emeraldSubtle
    val iconBorder = if (isProblem) colors.danger.copy(alpha = 0.45f) else colors.emerald.copy(alpha = 0.45f)

    val callKind = if (call.isVideo) "Видеозвонок" else "Звонок"
    val statusPrefix = when {
        call.isMissed -> "Пропущенный"
        call.isDeclined -> "Отклонённый"
        call.isIncoming -> "Входящий"
        else -> "Исходящий"
    }
    val statusLabel = "$statusPrefix ${callKind.lowercase(NetzRussianFormat.LOCALE_RU)}"
    val callIcon = when {
        call.isVideo -> Icons.Rounded.Videocam
        isProblem -> Icons.Rounded.CallMissed
        call.isIncoming -> Icons.Rounded.CallReceived
        else -> Icons.Rounded.CallMade
    }

    Surface(
        modifier = modifier
            .widthIn(min = 200.dp, max = 280.dp)
            .netzPressScale(scale = 0.97f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated.copy(alpha = 0.8f),
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NetzSquircleIcon(
                icon = callIcon,
                tint = iconTint,
                containerColor = iconBg,
                borderColor = iconBorder,
                size = 40.dp,
                iconSize = 20.dp,
                cornerRadius = 12.dp,
                contentDescription = statusLabel,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (isProblem) colors.danger else colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val detailText = when {
                    call.durationSec > 0 -> NetzRussianFormat.formatCallDuration(call.durationSec)
                    call.isMissed -> "Нажмите, чтобы перезвонить"
                    call.isDeclined -> "Отклонён"
                    else -> "Нажмите, чтобы позвонить"
                }
                Text(
                    text = detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = if (call.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                contentDescription = callKind,
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun NetzServicePill(
    service: MessageBody.Service,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = if (onClick != null) {
                Modifier
                    .netzPressScale(scale = 0.96f)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onClick)
            } else {
                Modifier
            },
            shape = RoundedCornerShape(999.dp),
            color = colors.surfaceElevated.copy(alpha = 0.72f),
            border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.55f)),
        ) {
            Text(
                text = service.text,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}
