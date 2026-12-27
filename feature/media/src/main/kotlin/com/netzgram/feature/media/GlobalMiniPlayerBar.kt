package com.netzgram.feature.media

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netzgram.core.designsystem.NetzAudioEqualizer
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.designsystem.netzTranslucentBarColor
import kotlinx.coroutines.flow.MutableStateFlow

data class AudioTrackMeta(
    val messageId: Long,
    val title: String,
    val subtitle: String,
    val isMusic: Boolean = false,
    val chatId: Long? = null,
)

internal data class AudioPlaybackSource(
    val messageId: Long,
    val fileId: Int,
    val localPath: String,
    val fallbackDurationSec: Int,
)

object AudioPlaybackMetadataStore {
    val metadata: MutableStateFlow<AudioTrackMeta?> = MutableStateFlow(null)

    internal val activeSource: MutableStateFlow<AudioPlaybackSource?> = MutableStateFlow(null)

    fun update(meta: AudioTrackMeta) {
        metadata.value = meta
    }

    fun updateWithSource(
        meta: AudioTrackMeta,
        fileId: Int,
        localPath: String,
        fallbackDurationSec: Int,
    ) {
        metadata.value = meta
        activeSource.value = AudioPlaybackSource(
            messageId = meta.messageId,
            fileId = fileId,
            localPath = localPath,
            fallbackDurationSec = fallbackDurationSec,
        )
    }

    fun clear() {
        metadata.value = null
        activeSource.value = null
    }

    fun clearIfMessage(messageId: Long) {
        if (metadata.value?.messageId == messageId) {
            metadata.value = null
        }
        if (activeSource.value?.messageId == messageId) {
            activeSource.value = null
        }
    }

    fun updateChatId(messageId: Long, chatId: Long) {
        val current = metadata.value
        if (current != null && current.messageId == messageId && current.chatId != chatId) {
            metadata.value = current.copy(chatId = chatId)
        }
    }
}

private class LastActiveAudioSnapshot(
    var state: VoicePlaybackState,
    var meta: AudioTrackMeta?,
)

@Composable
fun GlobalMiniPlayerBar(
    modifier: Modifier = Modifier,
    applyStatusBarsPadding: Boolean = false,
    onOpenChat: (() -> Unit)? = null,
    onTogglePlayPause: (() -> Unit)? = null,
) {
    val colors = NetzTheme.colors
    val haptic = LocalHapticFeedback.current
    val playbackState by VoicePlayerManager.state.collectAsState()
    val currentMeta by AudioPlaybackMetadataStore.metadata.collectAsState()
    val activeSource by AudioPlaybackMetadataStore.activeSource.collectAsState()

    val isVisible = playbackState.activeMessageId != null

    // Keep last active snapshot in a plain holder so exit animation renders smoothly without
    // triggering redundant SnapshotState recompositions on every 80ms progress tick.
    val snapshotHolder = remember { LastActiveAudioSnapshot(playbackState, null) }
    if (playbackState.activeMessageId != null) {
        snapshotHolder.state = playbackState
        snapshotHolder.meta = currentMeta?.takeIf { it.messageId == playbackState.activeMessageId }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = NetzMotion.SmoothIntSizeSpec,
        ) + slideInVertically(
            initialOffsetY = { -it },
            animationSpec = NetzMotion.SmoothIntOffsetSpec,
        ) + fadeIn(animationSpec = tween(180)),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = NetzMotion.SmoothIntSizeSpec,
        ) + slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = NetzMotion.SmoothIntOffsetSpec,
        ) + fadeOut(animationSpec = tween(140)),
        modifier = modifier,
    ) {
        val state = if (playbackState.activeMessageId != null) playbackState else snapshotHolder.state
        val meta = if (playbackState.activeMessageId != null) {
            currentMeta?.takeIf { it.messageId == state.activeMessageId }
        } else {
            snapshotHolder.meta
        }
        val activeMessageId = state.activeMessageId
        val matchingSource = activeSource?.takeIf { it.messageId == activeMessageId }
        val canTogglePlayPause = onTogglePlayPause != null || matchingSource != null

        val isMusic = meta?.isMusic == true
        val title = meta?.title?.takeIf { it.isNotBlank() }
            ?: if (isMusic) "Аудиозапись" else "Голосовое сообщение"
        val subtitle = state.errorMessage?.takeIf { it.isNotBlank() }
            ?: meta?.subtitle?.takeIf { it.isNotBlank() }
            ?: if (state.durationMs > 0L) {
                "${formatDurationMs(state.positionMs)} / ${formatDurationMs(state.durationMs)}"
            } else {
                "Воспроизведение"
            }

        var trackWidthPx by remember { mutableIntStateOf(0) }
        var isDragging by remember { mutableStateOf(false) }
        var dragProgress by remember { mutableFloatStateOf(0f) }
        val smoothProgress by animateFloatAsState(
            targetValue = state.progress.coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 80, easing = LinearEasing),
            label = "mini_player_progress",
        )
        val displayedProgress = if (isDragging) dragProgress else smoothProgress

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(netzTranslucentBarColor(alpha = 0.94f))
                .then(if (applyStatusBarsPadding) Modifier.statusBarsPadding() else Modifier),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.85f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 6.dp, top = 7.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Круглая кнопка Play/Pause с пружинным откликом
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .netzPressScale(scale = 0.90f, haptic = true, enabled = canTogglePlayPause)
                            .clip(CircleShape)
                            .background(
                                if (canTogglePlayPause) {
                                    colors.emerald
                                } else {
                                    colors.emeraldSubtle
                                },
                            )
                            .clickable(enabled = canTogglePlayPause) {
                                when {
                                    onTogglePlayPause != null -> onTogglePlayPause()
                                    matchingSource != null -> VoicePlayerManager.togglePlayPause(
                                        messageId = matchingSource.messageId,
                                        fileId = matchingSource.fileId,
                                        localPath = matchingSource.localPath,
                                        fallbackDurationSec = matchingSource.fallbackDurationSec,
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = state.isPlaying,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.72f, animationSpec = NetzMotion.BouncyFloatSpec) + fadeIn(tween(120)))
                                    .togetherWith(
                                        scaleOut(targetScale = 0.72f, animationSpec = tween(100)) + fadeOut(tween(100)),
                                    )
                            },
                            label = "mini_player_play_pause",
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Пауза" else "Воспроизвести",
                                tint = if (canTogglePlayPause) colors.obsidianBg else colors.neonMint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Живой эквалайзер + название и прогресс (тап открывает чат)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .netzPressScale(scale = 0.98f, haptic = true, enabled = onOpenChat != null)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = onOpenChat != null) {
                                onOpenChat?.invoke()
                            }
                            .padding(vertical = 2.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NetzAudioEqualizer(
                            isPlaying = state.isPlaying,
                            color = colors.neonMint,
                            barWidth = 2.5.dp,
                            maxHeight = 14.dp,
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.errorMessage != null) {
                                        colors.danger
                                    } else {
                                        colors.textSecondary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (state.durationMs > 0L && state.errorMessage == null && meta?.subtitle?.isNotBlank() == true) {
                                    Text(
                                        text = "${formatDurationMs(if (isDragging) (dragProgress * state.durationMs).toLong() else state.positionMs)} / ${formatDurationMs(state.durationMs)}",
                                        fontFamily = NetzMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Переключатель скорости (1x → 1.5x → 2x) с микро-подпрыгиванием и тактильным кликом
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (state.speed == PlaybackSpeed.NORMAL) {
                            colors.surfaceHighlight
                        } else {
                            colors.emeraldSubtle
                        },
                        border = BorderStroke(
                            0.5.dp,
                            if (state.speed == PlaybackSpeed.NORMAL) {
                                colors.border
                            } else {
                                colors.emerald.copy(alpha = 0.65f)
                            },
                        ),
                        modifier = Modifier
                            .netzPressScale(scale = 0.90f, haptic = false)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                VoicePlayerManager.cycleSpeed()
                            },
                    ) {
                        AnimatedContent(
                            targetState = state.speed,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.72f, animationSpec = NetzMotion.BouncyFloatSpec) + fadeIn(tween(120)))
                                    .togetherWith(
                                        scaleOut(targetScale = 0.85f, animationSpec = tween(90)) + fadeOut(tween(90)),
                                    )
                            },
                            label = "mini_player_speed",
                        ) { speed ->
                            Text(
                                text = speed.label,
                                fontFamily = NetzMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = if (speed == PlaybackSpeed.NORMAL) {
                                    colors.textSecondary
                                } else {
                                    colors.neonMint
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    // Кнопка остановки
                    IconButton(
                        onClick = {
                            VoicePlayerManager.stop()
                            AudioPlaybackMetadataStore.clear()
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .netzPressScale(scale = 0.88f, haptic = true),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Остановить воспроизведение",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Interactive thin progress bar along bottom edge
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .onSizeChanged { trackWidthPx = it.width }
                        .pointerInput(activeMessageId, state.durationMs, trackWidthPx) {
                            if (activeMessageId == null || state.durationMs <= 0L || trackWidthPx <= 0) {
                                return@pointerInput
                            }
                            detectTapGestures { offset ->
                                val fraction = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                                VoicePlayerManager.seekTo(activeMessageId, fraction)
                            }
                        }
                        .pointerInput(activeMessageId, state.durationMs, trackWidthPx) {
                            if (activeMessageId == null || state.durationMs <= 0L || trackWidthPx <= 0) {
                                return@pointerInput
                            }
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    dragProgress = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragProgress = (change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    VoicePlayerManager.seekTo(activeMessageId, dragProgress)
                                    isDragging = false
                                },
                                onDragCancel = {
                                    isDragging = false
                                },
                            )
                        },
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(colors.surfaceHighlight),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(displayedProgress.coerceIn(0f, 1f))
                                .background(colors.neonMint),
                        )
                    }
                }
            }
        }
        }
    }
}
