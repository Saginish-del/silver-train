package com.netzgram.feature.chat

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.netzgram.core.designsystem.NetzDeleteChatDialog
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.chatDeleteMenuLabel
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.ChatDeleteCapabilities
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.NetzSettingsRepository

internal sealed interface ChatDeleteOutcome {
    data class HistoryCleared(val message: String) : ChatDeleteOutcome
    data object ChatRemoved : ChatDeleteOutcome
    data class Failed(val message: String) : ChatDeleteOutcome
}

internal class ChatDeleteHelper(
    private val chatId: Long,
    private val chatRepository: ChatRepository,
    private val settingsRepository: NetzSettingsRepository,
) {
    suspend fun loadCapabilities(isSavedMessagesHint: Boolean): AppResult<ChatDeleteCapabilities> {
        return when (val result = chatRepository.getChatDeleteCapabilities(chatId)) {
            is AppResult.Success -> {
                val resolved = if (isSavedMessagesHint) {
                    result.data.copy(isSavedMessages = true)
                } else {
                    result.data
                }
                AppResult.Success(resolved)
            }
            is AppResult.Error -> result
        }
    }

    suspend fun executeDeleteOrLeave(
        capabilities: ChatDeleteCapabilities,
        deleteForAll: Boolean,
    ): ChatDeleteOutcome {
        return if (capabilities.isSavedMessages) {
            when (val result = chatRepository.clearChatHistory(chatId, revoke = false)) {
                is AppResult.Success -> {
                    ChatDeleteOutcome.HistoryCleared("История «Избранного» очищена")
                }
                is AppResult.Error -> {
                    ChatDeleteOutcome.Failed(result.message.ifBlank { "Не удалось очистить историю" })
                }
            }
        } else {
            when (val result = chatRepository.deleteOrLeaveChat(chatId, deleteForAll = deleteForAll)) {
                is AppResult.Success -> {
                    if (chatId in settingsRepository.appearance.value.lockedChatIds) {
                        settingsRepository.setChatLocked(chatId, false)
                    }
                    ChatDeleteOutcome.ChatRemoved
                }
                is AppResult.Error -> {
                    ChatDeleteOutcome.Failed(result.message.ifBlank { "Не удалось удалить чат" })
                }
            }
        }
    }
}

@Composable
internal fun ChatDeleteOverflowMenuItem(
    chat: ChatSummary,
    isSavedMessages: Boolean,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    val haptic = LocalHapticFeedback.current
    val icon = when {
        isSavedMessages -> Icons.Rounded.DeleteSweep
        chat.kind == ChatKind.BASIC_GROUP ||
            chat.kind == ChatKind.SUPERGROUP ||
            chat.kind == ChatKind.CHANNEL -> Icons.AutoMirrored.Rounded.ExitToApp
        else -> Icons.Rounded.DeleteOutline
    }

    NetzHairlineDivider()
    DropdownMenuItem(
        text = {
            Text(
                text = chatDeleteMenuLabel(chat.kind, isSavedMessages),
                color = colors.danger,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.danger,
            )
        },
        colors = MenuDefaults.itemColors(
            textColor = colors.danger,
            leadingIconColor = colors.danger,
        ),
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
    )
}

@Composable
internal fun ChatDeleteDialogHost(
    capabilities: ChatDeleteCapabilities?,
    avatarPath: String?,
    initials: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (chatId: Long, deleteForAll: Boolean) -> Unit,
) {
    if (capabilities != null) {
        NetzDeleteChatDialog(
            capabilities = capabilities,
            avatarPath = avatarPath,
            initials = initials,
            isSubmitting = isSubmitting,
            onDismiss = onDismiss,
            onConfirm = { deleteForAll -> onConfirm(capabilities.chatId, deleteForAll) },
        )
    }
}
