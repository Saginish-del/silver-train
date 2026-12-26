package com.netzgram.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forward
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.netzgram.core.model.DeliveryStatus
import com.netzgram.core.model.MessageReactionInfo
import com.netzgram.core.model.ReplyPreview
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun NetzMessageBubble(
    isOutgoing: Boolean,
    senderName: String?,
    timestampText: String,
    isEdited: Boolean,
    isDeletedRemotely: Boolean,
    deliveryStatus: DeliveryStatus,
    replyPreview: ReplyPreview?,
    onReplyClick: ((Long) -> Unit)? = null,
    onLongPress: () -> Unit = {},
    reactions: List<MessageReactionInfo> = emptyList(),
    onReactionClick: ((MessageReactionInfo) -> Unit)? = null,
    onEditedClick: (() -> Unit)? = null,
    onSwipeToReply: (() -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
    forwardSenderName: String? = null,
    viewCount: Int = 0,
    commentsCount: Int = 0,
    canOpenComments: Boolean = false,
    onCommentsClick: (() -> Unit)? = null,
    isFrameless: Boolean = false,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NetzTheme.colors
    val cornerDp = NetzTheme.appearance.bubbleCornerRadiusDp.coerceIn(8, 28).dp
    val tailDp = 4.dp

    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(
            topStart = cornerDp,
            topEnd = cornerDp,
            bottomStart = cornerDp,
            bottomEnd = tailDp,
        )
    } else {
        RoundedCornerShape(
            topStart = cornerDp,
            topEnd = cornerDp,
            bottomStart = tailDp,
            bottomEnd = cornerDp,
        )
    }

    val containerColor = when {
        isFrameless -> Color.Transparent
        isOutgoing -> colors.outgoingBubble
        else -> colors.incomingBubble
    }
    val borderStroke = if (isFrameless) {
        null
    } else {
        val borderColor = when {
            isSelected -> colors.emerald.copy(alpha = 0.7f)
            isDeletedRemotely -> colors.emerald.copy(alpha = 0.55f)
            isOutgoing -> colors.outgoingBubbleBorder
            else -> colors.incomingBubbleBorder
        }
        BorderStroke(1.dp, borderColor)
    }

    val density = LocalDensity.current
    val maxDragPx = remember(density) { with(density) { 72.dp.toPx() } }
    val triggerThresholdPx = remember(density) { with(density) { 44.dp.toPx() } }
    val swipeOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var hasTriggeredHaptic by remember { mutableStateOf(false) }

    val swipeModifier = if (onSwipeToReply != null) {
        Modifier.pointerInput(onSwipeToReply, maxDragPx, triggerThresholdPx) {
            detectHorizontalDragGestures(
                onDragStart = {
                    hasTriggeredHaptic = false
                },
                onDragEnd = {
                    val shouldTrigger = swipeOffset.value >= triggerThresholdPx
                    scope.launch {
                        swipeOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        )
                    }
                    if (shouldTrigger) {
                        onSwipeToReply()
                    }
                    hasTriggeredHaptic = false
                },
                onDragCancel = {
                    scope.launch {
                        swipeOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        )
                    }
                    hasTriggeredHaptic = false
                },
                onHorizontalDrag = { change, dragAmount ->
                    val current = swipeOffset.value
                    val nextRaw = current + dragAmount
                    if (nextRaw > 0f || current > 0f) {
                        val resistedDelta = if (dragAmount > 0f) {
                            val progress = (current / maxDragPx).coerceIn(0f, 1f)
                            dragAmount * (1f - progress * 0.55f)
                        } else {
                            dragAmount
                        }
                        val target = (current + resistedDelta).coerceIn(0f, maxDragPx)
                        change.consume()
                        scope.launch {
                            swipeOffset.snapTo(target)
                        }
                        if (target >= triggerThresholdPx && !hasTriggeredHaptic) {
                            hasTriggeredHaptic = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (target < triggerThresholdPx) {
                            hasTriggeredHaptic = false
                        }
                    }
                },
            )
        }
    } else {
        Modifier
    }

    val swipeProgress = (swipeOffset.value / triggerThresholdPx).coerceIn(0f, 1f)
    val reachedThreshold = swipeOffset.value >= triggerThresholdPx

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isSelected) colors.emerald.copy(alpha = 0.16f) else Color.Transparent)
            .then(swipeModifier),
    ) {
        if (onSwipeToReply != null && swipeOffset.value > 2f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .size(32.dp)
                    .scale(0.65f + 0.35f * swipeProgress)
                    .alpha(swipeProgress)
                    .clip(CircleShape)
                    .background(
                        if (reachedThreshold) colors.emerald else colors.emerald.copy(alpha = 0.22f),
                    )
                    .border(
                        width = 1.dp,
                        color = if (reachedThreshold) colors.neonMint else colors.emerald.copy(alpha = 0.6f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Reply,
                    contentDescription = "Reply",
                    tint = if (reachedThreshold) Color(0xFF031A12) else colors.emerald,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffset.value.roundToInt(), 0) }
                .padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
        ) {
            Surface(
                shape = bubbleShape,
                color = containerColor,
                border = borderStroke,
                modifier = Modifier
                    .widthIn(min = if (isFrameless) 0.dp else 84.dp, max = 312.dp)
                    .clip(bubbleShape)
                    .combinedClickable(
                        onClick = {},
                        onDoubleClick = onDoubleTap,
                        onLongClick = onLongPress,
                    ),
            ) {
                Column(
                    modifier = if (isFrameless) {
                        Modifier
                    } else {
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    },
                ) {
                    if (isDeletedRemotely) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(bottom = 5.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.emerald.copy(alpha = 0.14f))
                                .border(
                                    width = 0.75.dp,
                                    color = colors.emerald.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.neonMint,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "deleted",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = NetzMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.neonMint,
                                ),
                            )
                        }
                    }

                    if (!forwardSenderName.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward,
                                contentDescription = null,
                                tint = colors.emerald,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Forwarded from $forwardSenderName",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = NetzSansFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.emerald,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (!isOutgoing && !senderName.isNullOrBlank()) {
                        Text(
                            text = senderName,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = colors.emerald,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }

                    if (replyPreview != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceHighlight.copy(alpha = 0.65f))
                                .clickable(enabled = onReplyClick != null) {
                                    onReplyClick?.invoke(replyPreview.messageId)
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors.emerald),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = replyPreview.senderName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.emerald,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = replyPreview.previewText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    content()

                    if (reactions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            reactions.forEach { reaction ->
                                val pillBg = if (reaction.isChosen) {
                                    colors.emerald.copy(alpha = 0.22f)
                                } else {
                                    colors.surfaceHighlight
                                }
                                val pillBorder = if (reaction.isChosen) {
                                    colors.emerald
                                } else {
                                    colors.border
                                }
                                val countColor = if (reaction.isChosen) {
                                    colors.neonMint
                                } else {
                                    colors.textSecondary
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(pillBg)
                                        .border(
                                            width = 1.dp,
                                            color = pillBorder,
                                            shape = RoundedCornerShape(999.dp),
                                        )
                                        .clickable(enabled = onReactionClick != null) {
                                            onReactionClick?.invoke(reaction)
                                        }
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = reaction.emoji,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = reaction.count.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (reaction.isChosen) FontWeight.Bold else FontWeight.Medium,
                                            color = countColor,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val metaModifier = if (isFrameless) {
                        Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    } else {
                        Modifier.align(Alignment.End)
                    }

                    Row(
                        modifier = metaModifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isEdited) {
                            if (onEditedClick != null) {
                                Text(
                                    text = "edited",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = colors.emerald,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.emerald.copy(alpha = 0.12f))
                                        .clickable(onClick = onEditedClick)
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            } else {
                                Text(
                                    text = "edited",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isFrameless) Color.White.copy(alpha = 0.8f) else colors.textMuted,
                                )
                            }
                        }
                        if (viewCount > 0) {
                            val viewTint = if (isFrameless) Color.White.copy(alpha = 0.85f) else colors.textMuted
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = "Views",
                                tint = viewTint,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = formatViewCount(viewCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = viewTint,
                            )
                        }
                        Text(
                            text = timestampText,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isFrameless -> Color.White.copy(alpha = 0.9f)
                                isOutgoing -> colors.textSecondary
                                else -> colors.textMuted
                            },
                        )
                        if (isOutgoing) {
                            val (statusIcon, statusTint) = when (deliveryStatus) {
                                DeliveryStatus.SENDING -> Icons.Rounded.Schedule to if (isFrameless) Color.White.copy(alpha = 0.75f) else colors.textMuted
                                DeliveryStatus.SENT -> Icons.Rounded.Done to if (isFrameless) Color.White.copy(alpha = 0.9f) else colors.textSecondary
                                DeliveryStatus.READ -> Icons.Rounded.DoneAll to colors.neonMint
                                DeliveryStatus.FAILED -> Icons.Rounded.ErrorOutline to colors.danger
                            }
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = deliveryStatus.name,
                                tint = statusTint,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    if (canOpenComments || commentsCount > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = colors.border.copy(alpha = 0.85f),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = onCommentsClick != null) {
                                    onCommentsClick?.invoke()
                                }
                                .padding(top = 6.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = colors.emerald,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (commentsCount > 0) {
                                        "Comments ($commentsCount)"
                                    } else {
                                        "Leave a comment"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.emerald,
                                    ),
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = colors.emerald,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatViewCount(count: Int): String = when {
    count >= 1_000_000 -> {
        val value = count / 1_000_000.0
        if (value >= 10) {
            "${value.toInt()}M"
        } else {
            String.format(Locale.US, "%.1fM", value).replace(".0M", "M")
        }
    }

    count >= 1_000 -> {
        val value = count / 1_000.0
        if (value >= 10) {
            "${value.toInt()}K"
        } else {
            String.format(Locale.US, "%.1fK", value).replace(".0K", "K")
        }
    }

    else -> count.toString()
}
