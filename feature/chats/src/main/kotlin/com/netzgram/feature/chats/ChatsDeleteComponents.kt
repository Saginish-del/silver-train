package com.netzgram.feature.chats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.netzgram.core.designsystem.NetzDeleteChatDialog
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.NetzUndoDeleteBanner
import com.netzgram.core.designsystem.chatDeleteMenuLabel
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.ChatKind

internal fun formatUndoDeleteMessage(pending: PendingChatDeletion): String {
    val title = pending.capabilities.title.ifBlank { pending.chat.title }
    return when {
        pending.capabilities.isSavedMessages -> "История «Избранного» будет очищена"
        pending.capabilities.kind == ChatKind.CHANNEL -> {
            if (pending.deleteForAll && pending.capabilities.isOwner) {
                "Канал «$title» будет удалён"
            } else {
                "Вы покинули канал «$title»"
            }
        }
        pending.capabilities.kind == ChatKind.BASIC_GROUP ||
            pending.capabilities.kind == ChatKind.SUPERGROUP -> {
            if (pending.deleteForAll && pending.capabilities.isOwner) {
                "Группа «$title» будет удалена"
            } else {
                "Вы покинули группу «$title»"
            }
        }
        else -> "Чат «$title» будет удалён"
    }
}

private fun resolveDeleteActionIcon(kind: ChatKind, isSavedMessages: Boolean): ImageVector = when {
    isSavedMessages -> Icons.Rounded.DeleteSweep
    kind == ChatKind.CHANNEL || kind == ChatKind.BASIC_GROUP || kind == ChatKind.SUPERGROUP ->
        Icons.AutoMirrored.Rounded.ExitToApp
    else -> Icons.Rounded.DeleteOutline
}

@Composable
internal fun QuickPreviewDeleteActionRow(
    kind: ChatKind,
    isSavedMessages: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val label = chatDeleteMenuLabel(kind = kind, isSavedMessages = isSavedMessages)
    val icon = resolveDeleteActionIcon(kind = kind, isSavedMessages = isSavedMessages)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = colors.danger.copy(alpha = 0.11f),
        border = BorderStroke(0.5.dp, colors.danger.copy(alpha = 0.38f)),
        modifier = modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.96f, haptic = true),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.danger,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.danger,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun BoxScope.ChatsDeleteOverlayHost(
    deleteDialog: DeleteChatDialogState?,
    pendingDeletion: PendingChatDeletion?,
    onDismissDeleteDialog: () -> Unit,
    onConfirmDelete: (chatId: Long, deleteForAll: Boolean) -> Unit,
    onCancelPendingDeletion: () -> Unit,
) {
    if (deleteDialog != null) {
        NetzDeleteChatDialog(
            capabilities = deleteDialog.capabilities,
            avatarPath = deleteDialog.avatarPath,
            initials = deleteDialog.chat.initials,
            onDismiss = onDismissDeleteDialog,
            onConfirm = { deleteForAll ->
                onConfirmDelete(deleteDialog.chat.id, deleteForAll)
            },
        )
    }

    var lastPendingDeletion by remember { mutableStateOf<PendingChatDeletion?>(null) }
    SideEffect {
        if (pendingDeletion != null) {
            lastPendingDeletion = pendingDeletion
        }
    }
    val bannerData = pendingDeletion ?: lastPendingDeletion
    if (bannerData != null) {
        NetzUndoDeleteBanner(
            visible = pendingDeletion != null,
            message = formatUndoDeleteMessage(bannerData),
            remainingSeconds = bannerData.remainingSeconds,
            totalSeconds = bannerData.totalSeconds,
            onUndo = onCancelPendingDeletion,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}
