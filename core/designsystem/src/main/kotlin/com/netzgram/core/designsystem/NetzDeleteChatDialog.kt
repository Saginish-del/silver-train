package com.netzgram.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.netzgram.core.model.ChatDeleteCapabilities
import com.netzgram.core.model.ChatKind

fun chatDeleteMenuLabel(kind: ChatKind, isSavedMessages: Boolean): String = when {
    isSavedMessages -> "Очистить историю"
    kind == ChatKind.CHANNEL -> "Покинуть канал"
    kind == ChatKind.BASIC_GROUP || kind == ChatKind.SUPERGROUP -> "Покинуть группу"
    else -> "Удалить чат"
}

private data class DeleteDialogCopy(
    val title: String,
    val description: String,
    val checkboxLabel: String?,
    val confirmLabel: String,
    val badgeIcon: ImageVector,
)

private fun resolveDeleteDialogCopy(
    capabilities: ChatDeleteCapabilities,
    deleteForAll: Boolean,
): DeleteDialogCopy = when {
    capabilities.isSavedMessages -> DeleteDialogCopy(
        title = "Очистить историю «Избранного»?",
        description = "Все сообщения в «Избранном» будут удалены. Сам чат останется в списке.",
        checkboxLabel = null,
        confirmLabel = "Очистить",
        badgeIcon = Icons.Rounded.DeleteSweep,
    )

    capabilities.kind == ChatKind.PRIVATE -> DeleteDialogCopy(
        title = "Удалить чат с ${capabilities.title}?",
        description = if (deleteForAll && capabilities.canDeleteForAllUsers) {
            "Переписка будет безвозвратно удалена у вас и у собеседника."
        } else {
            "Чат и история сообщений будут удалены только у вас."
        },
        checkboxLabel = if (capabilities.canDeleteForAllUsers) {
            "Также удалить для ${capabilities.title}"
        } else {
            null
        },
        confirmLabel = "Удалить",
        badgeIcon = Icons.Rounded.DeleteOutline,
    )

    capabilities.kind == ChatKind.SECRET -> DeleteDialogCopy(
        title = "Удалить секретный чат с ${capabilities.title}?",
        description = "Секретный чат будет закрыт, а вся зашифрованная история удалена.",
        checkboxLabel = null,
        confirmLabel = "Удалить",
        badgeIcon = Icons.Rounded.DeleteOutline,
    )

    capabilities.kind == ChatKind.BASIC_GROUP || capabilities.kind == ChatKind.SUPERGROUP -> DeleteDialogCopy(
        title = "Покинуть группу «${capabilities.title}»?",
        description = if (deleteForAll && capabilities.isOwner) {
            "Группа и вся её история будут безвозвратно удалены для всех участников."
        } else {
            "Вы покинете группу, и она исчезнет из вашего списка чатов."
        },
        checkboxLabel = if (capabilities.isOwner) {
            "Удалить для всех участников"
        } else {
            null
        },
        confirmLabel = if (deleteForAll && capabilities.isOwner) "Удалить" else "Покинуть",
        badgeIcon = if (deleteForAll && capabilities.isOwner) {
            Icons.Rounded.DeleteOutline
        } else {
            Icons.AutoMirrored.Rounded.ExitToApp
        },
    )

    else -> DeleteDialogCopy(
        title = "Покинуть канал «${capabilities.title}»?",
        description = if (deleteForAll && capabilities.isOwner) {
            "Канал и все публикации будут безвозвратно удалены для всех подписчиков."
        } else {
            "Вы отпишетесь от канала, и он исчезнет из вашего списка чатов."
        },
        checkboxLabel = if (capabilities.isOwner) {
            "Удалить канал для всех"
        } else {
            null
        },
        confirmLabel = if (deleteForAll && capabilities.isOwner) "Удалить" else "Покинуть",
        badgeIcon = if (deleteForAll && capabilities.isOwner) {
            Icons.Rounded.DeleteOutline
        } else {
            Icons.AutoMirrored.Rounded.ExitToApp
        },
    )
}

@Composable
fun NetzDeleteChatDialog(
    capabilities: ChatDeleteCapabilities,
    avatarPath: String?,
    initials: String,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (deleteForAll: Boolean) -> Unit,
) {
    val colors = NetzTheme.colors
    val haptic = LocalHapticFeedback.current
    var deleteForAll by remember(capabilities.chatId) { mutableStateOf(false) }
    val copy = resolveDeleteDialogCopy(capabilities = capabilities, deleteForAll = deleteForAll)

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(0.5.dp, colors.danger.copy(alpha = 0.42f)),
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(modifier = Modifier.size(64.dp)) {
                    NetzAvatar(
                        title = capabilities.title,
                        initials = initials,
                        avatarPath = avatarPath,
                        size = 58.dp,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(colors.danger)
                            .border(2.dp, colors.surfaceElevated, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = copy.badgeIcon,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(140)) togetherWith fadeOut(animationSpec = tween(100))
                            },
                            label = "delete_dialog_badge_icon",
                        ) { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = copy.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(8.dp))

                AnimatedContent(
                    targetState = copy.description,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(120))
                    },
                    label = "delete_dialog_description",
                ) { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }

                if (copy.checkboxLabel != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (deleteForAll) {
                            colors.danger.copy(alpha = 0.12f)
                        } else {
                            colors.surfaceHighlight.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            0.5.dp,
                            if (deleteForAll) colors.danger.copy(alpha = 0.45f) else colors.border.copy(alpha = 0.7f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .netzPressScale(scale = 0.98f, haptic = false, enabled = !isSubmitting)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                enabled = !isSubmitting,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    deleteForAll = !deleteForAll
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = deleteForAll,
                                onCheckedChange = null,
                                enabled = !isSubmitting,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.danger,
                                    uncheckedColor = colors.textMuted,
                                    checkmarkColor = Color.White,
                                    disabledCheckedColor = colors.danger.copy(alpha = 0.5f),
                                    disabledUncheckedColor = colors.textMuted.copy(alpha = 0.5f),
                                ),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = copy.checkboxLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (deleteForAll) FontWeight.Medium else FontWeight.Normal,
                                ),
                                color = if (deleteForAll) colors.textPrimary else colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .netzPressScale(scale = 0.94f, haptic = true, enabled = !isSubmitting),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = colors.textSecondary,
                            disabledContentColor = colors.textMuted,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Отмена",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }

                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val shouldDeleteForAll = copy.checkboxLabel != null && deleteForAll
                            onConfirm(shouldDeleteForAll)
                        },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .netzPressScale(scale = 0.95f, haptic = false, enabled = !isSubmitting),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.danger,
                            contentColor = Color.White,
                            disabledContainerColor = colors.danger.copy(alpha = 0.6f),
                            disabledContentColor = Color.White.copy(alpha = 0.85f),
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        AnimatedContent(
                            targetState = copy.confirmLabel,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(100))
                            },
                            label = "delete_dialog_confirm_label",
                        ) { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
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
fun NetzUndoDeleteBanner(
    visible: Boolean,
    message: String,
    remainingSeconds: Int,
    totalSeconds: Int = 5,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val haptic = LocalHapticFeedback.current
    val safeTotal = totalSeconds.coerceAtLeast(1)
    val safeRemaining = remainingSeconds.coerceIn(0, safeTotal)
    val targetProgress = safeRemaining.toFloat() / safeTotal.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 320),
        label = "undo_delete_progress",
    )

    AnimatedVisibility(
        visible = visible,
        enter = NetzMotion.popEnter(),
        exit = NetzMotion.popExit(),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.45f)),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 2.5.dp.toPx()
                        drawCircle(
                            color = colors.emerald.copy(alpha = 0.18f),
                            style = Stroke(width = strokeWidth),
                        )
                        drawArc(
                            color = colors.neonMint,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )
                    }
                    NetzAnimatedCounter(
                        count = safeRemaining,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxDisplay = 99,
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Spacer(modifier = Modifier.width(8.dp))

                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUndo()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.netzPressScale(scale = 0.92f, haptic = false),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Отменить",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.neonMint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
