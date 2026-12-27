package com.netzgram.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.netzgram.core.model.DeliveryStatus
import com.netzgram.core.model.MessageReactionInfo
import com.netzgram.core.model.ReplyPreview
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class BubbleGroupPosition {
    SINGLE,
    FIRST,
    MIDDLE,
    LAST,
}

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
    isMediaOverlayMeta: Boolean = false,
    groupPosition: BubbleGroupPosition = BubbleGroupPosition.SINGLE,
    isHighlightedForMenu: Boolean = false,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NetzTheme.colors
    val cornerDp = NetzTheme.appearance.bubbleCornerRadiusDp.coerceIn(8, 28).dp
    val groupedCornerDp = 6.dp
    val tailDp = 4.dp

    val bubbleShape = if (isOutgoing) {
        when (groupPosition) {
            BubbleGroupPosition.SINGLE -> RoundedCornerShape(cornerDp, cornerDp, tailDp, cornerDp)
            BubbleGroupPosition.FIRST -> RoundedCornerShape(cornerDp, cornerDp, groupedCornerDp, cornerDp)
            BubbleGroupPosition.MIDDLE -> RoundedCornerShape(cornerDp, groupedCornerDp, groupedCornerDp, cornerDp)
            BubbleGroupPosition.LAST -> RoundedCornerShape(cornerDp, groupedCornerDp, tailDp, cornerDp)
        }
    } else {
        when (groupPosition) {
            BubbleGroupPosition.SINGLE -> RoundedCornerShape(cornerDp, cornerDp, cornerDp, tailDp)
            BubbleGroupPosition.FIRST -> RoundedCornerShape(cornerDp, cornerDp, cornerDp, groupedCornerDp)
            BubbleGroupPosition.MIDDLE -> RoundedCornerShape(groupedCornerDp, cornerDp, cornerDp, groupedCornerDp)
            BubbleGroupPosition.LAST -> RoundedCornerShape(groupedCornerDp, cornerDp, cornerDp, tailDp)
        }
    }

    val topPadding = when (groupPosition) {
        BubbleGroupPosition.MIDDLE, BubbleGroupPosition.LAST -> 1.5.dp
        else -> 3.5.dp
    }
    val bottomPadding = when (groupPosition) {
        BubbleGroupPosition.FIRST, BubbleGroupPosition.MIDDLE -> 1.5.dp
        else -> 3.5.dp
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
            isHighlightedForMenu -> colors.neonMint.copy(alpha = 0.75f)
            isSelected -> colors.emerald.copy(alpha = 0.7f)
            isDeletedRemotely -> colors.emerald.copy(alpha = 0.55f)
            isOutgoing -> colors.outgoingBubbleBorder
            else -> colors.incomingBubbleBorder
        }
        BorderStroke(if (isHighlightedForMenu) 1.dp else 0.5.dp, borderColor)
    }

    val menuFocusScale by animateFloatAsState(
        targetValue = if (isHighlightedForMenu) 1.025f else 1f,
        animationSpec = NetzMotion.SnappyFloatSpec,
        label = "bubble_menu_focus_scale",
    )

    val density = LocalDensity.current
    val maxDragPx = remember(density) { with(density) { 74.dp.toPx() } }
    val triggerThresholdPx = remember(density) { with(density) { 44.dp.toPx() } }
    val swipeOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var hasTriggeredHaptic by remember { mutableStateOf(false) }

    // Упругий свайп влево (Telegram-style): отрицательное смещение через graphicsLayer без relayout
    val swipeModifier = if (onSwipeToReply != null) {
        Modifier.pointerInput(onSwipeToReply, maxDragPx, triggerThresholdPx) {
            detectHorizontalDragGestures(
                onDragStart = {
                    hasTriggeredHaptic = false
                },
                onDragEnd = {
                    val shouldTrigger = abs(swipeOffset.value) >= triggerThresholdPx
                    scope.launch {
                        swipeOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = NetzMotion.BouncyFloatSpec,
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
                            animationSpec = NetzMotion.BouncyFloatSpec,
                        )
                    }
                    hasTriggeredHaptic = false
                },
                onHorizontalDrag = { change, dragAmount ->
                    val current = swipeOffset.value
                    val nextRaw = current + dragAmount
                    if (nextRaw < 0f || current < 0f) {
                        val resistedDelta = if (dragAmount < 0f) {
                            val progress = (abs(current) / maxDragPx).coerceIn(0f, 1f)
                            dragAmount * (1f - progress * 0.55f)
                        } else {
                            dragAmount
                        }
                        val target = (current + resistedDelta).coerceIn(-maxDragPx, 0f)
                        change.consume()
                        scope.launch {
                            swipeOffset.snapTo(target)
                        }
                        if (abs(target) >= triggerThresholdPx && !hasTriggeredHaptic) {
                            hasTriggeredHaptic = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (abs(target) < triggerThresholdPx) {
                            hasTriggeredHaptic = false
                        }
                    }
                },
            )
        }
    } else {
        Modifier
    }

    val swipeMagnitude = abs(swipeOffset.value)
    val swipeProgress = (swipeMagnitude / triggerThresholdPx).coerceIn(0f, 1f)
    val reachedThreshold = swipeMagnitude >= triggerThresholdPx
    val useDarkPillMeta = isFrameless || isMediaOverlayMeta

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isSelected) colors.emerald.copy(alpha = 0.16f) else Color.Transparent)
            .then(swipeModifier),
    ) {
        if (onSwipeToReply != null && swipeMagnitude > 2f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp)
                    .size(34.dp)
                    .graphicsLayer {
                        val s = 0.62f + 0.38f * swipeProgress + if (reachedThreshold) 0.08f else 0f
                        scaleX = s
                        scaleY = s
                        alpha = swipeProgress
                        translationX = (1f - swipeProgress) * 18f
                    }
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
                    imageVector = Icons.AutoMirrored.Rounded.Reply,
                    contentDescription = "Ответить",
                    tint = if (reachedThreshold) Color(0xFF031A12) else colors.emerald,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = swipeOffset.value
                    scaleX = menuFocusScale
                    scaleY = menuFocusScale
                }
                .padding(start = 12.dp, end = 12.dp, top = topPadding, bottom = bottomPadding),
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
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPress()
                        },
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
                                    width = 0.5.dp,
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
                                text = "удалено",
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
                                imageVector = Icons.AutoMirrored.Rounded.Forward,
                                contentDescription = null,
                                tint = colors.emerald,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Переслано от $forwardSenderName",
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
                                .netzPressScale(scale = 0.98f, haptic = true, enabled = onReplyClick != null)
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
                                        .netzPressScale(scale = 0.91f, haptic = true, enabled = onReactionClick != null)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(pillBg)
                                        .border(
                                            width = 0.75.dp,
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
                                    NetzAnimatedCounter(
                                        count = reaction.count,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (reaction.isChosen) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = countColor,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val metaModifier = if (useDarkPillMeta) {
                        Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.Black.copy(alpha = 0.56f))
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
                                    text = "изм.",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (useDarkPillMeta) colors.neonMint else colors.emerald,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(colors.emerald.copy(alpha = 0.14f))
                                        .clickable(onClick = onEditedClick)
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                )
                            } else {
                                Text(
                                    text = "изм.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (useDarkPillMeta) Color.White.copy(alpha = 0.82f) else colors.textMuted,
                                )
                            }
                        }
                        if (viewCount > 0) {
                            val viewTint = if (useDarkPillMeta) Color.White.copy(alpha = 0.85f) else colors.textMuted
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = "Просмотры",
                                tint = viewTint,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = NetzRussianFormat.formatViewCount(viewCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = viewTint,
                            )
                        }
                        Text(
                            text = timestampText,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                useDarkPillMeta -> Color.White.copy(alpha = 0.92f)
                                isOutgoing -> colors.textSecondary
                                else -> colors.textMuted
                            },
                        )
                        if (isOutgoing) {
                            AnimatedContent(
                                targetState = deliveryStatus,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.72f, animationSpec = NetzMotion.SnappyFloatSpec) + fadeIn(tween(140)))
                                        .togetherWith(
                                            scaleOut(targetScale = 0.72f, animationSpec = tween(110)) + fadeOut(tween(110)),
                                        )
                                },
                                label = "delivery_status_anim",
                            ) { status ->
                                val (statusIcon, statusTint, statusDesc) = when (status) {
                                    DeliveryStatus.SENDING -> Triple(
                                        Icons.Rounded.Schedule,
                                        if (useDarkPillMeta) Color.White.copy(alpha = 0.78f) else colors.textMuted,
                                        "Отправляется",
                                    )
                                    DeliveryStatus.SENT -> Triple(
                                        Icons.Rounded.Done,
                                        if (useDarkPillMeta) Color.White.copy(alpha = 0.92f) else colors.textSecondary,
                                        "Отправлено",
                                    )
                                    DeliveryStatus.READ -> Triple(
                                        Icons.Rounded.DoneAll,
                                        colors.neonMint,
                                        "Прочитано",
                                    )
                                    DeliveryStatus.FAILED -> Triple(
                                        Icons.Rounded.ErrorOutline,
                                        colors.danger,
                                        "Ошибка отправки",
                                    )
                                }
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = statusDesc,
                                    tint = statusTint,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }

                    if (canOpenComments || commentsCount > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = colors.border.copy(alpha = 0.75f),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .netzPressScale(scale = 0.98f, haptic = true, enabled = onCommentsClick != null)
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
                                    text = NetzRussianFormat.formatComments(commentsCount),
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
