package com.netzgram.feature.media

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.netzgram.core.designsystem.NetzAudioEqualizer
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageBody
import kotlinx.coroutines.launch

@Composable
fun VoiceMessageContent(
    messageId: Long,
    voice: MessageBody.Voice,
    isOutgoing: Boolean,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier,
    chatId: Long? = null,
) {
    val colors = NetzTheme.colors
    val scope = rememberCoroutineScope()
    val fileState by mediaRepository.observeFile(voice.file.fileId).collectAsState(initial = voice.file)
    val playbackState by VoicePlayerManager.state.collectAsState()

    var pendingAutoPlay by remember(messageId, voice.file.fileId) { mutableStateOf(false) }
    var isStartingDownload by remember(messageId, voice.file.fileId) { mutableStateOf(false) }
    var localError by remember(messageId, voice.file.fileId) { mutableStateOf<String?>(null) }

    val waveformBars = remember(voice.waveform, voice.file.fileId) {
        decodeTdLibWaveform(
            waveform = voice.waveform,
            seed = voice.file.fileId,
            targetBars = 36,
        )
    }

    LaunchedEffect(fileState.isDownloaded, fileState.localPath, pendingAutoPlay) {
        val path = fileState.localPath
        if (pendingAutoPlay && fileState.hasUsableLocalFile && !path.isNullOrBlank()) {
            pendingAutoPlay = false
            isStartingDownload = false
            localError = null
            AudioPlaybackMetadataStore.updateWithSource(
                meta = AudioTrackMeta(
                    messageId = messageId,
                    title = "Голосовое сообщение",
                    subtitle = "",
                    isMusic = false,
                    chatId = chatId,
                ),
                fileId = voice.file.fileId,
                localPath = path,
                fallbackDurationSec = voice.durationSec,
            )
            VoicePlayerManager.togglePlayPause(
                messageId = messageId,
                fileId = voice.file.fileId,
                localPath = path,
                fallbackDurationSec = voice.durationSec,
            )
        }
    }

    val isThisActive = playbackState.activeMessageId == messageId
    val isThisPlaying = isThisActive && playbackState.isPlaying
    val isDownloading = fileState.isDownloading || isStartingDownload
    val activeDurationMs = if (isThisActive && playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        voice.durationSec.coerceAtLeast(0) * 1000L
    }
    val elapsedMs = if (isThisActive) playbackState.positionMs else 0L
    val targetProgress = if (isThisActive) playbackState.progress else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = NetzMotion.SnappyFloatSpec,
        label = "voice_progress",
    )
    val displayError = localError ?: if (isThisActive) playbackState.errorMessage else null

    val playButtonBg = if (isOutgoing) colors.emerald else colors.emeraldSubtle
    val playButtonIconTint = if (isOutgoing) Color(0xFF031A12) else colors.neonMint
    val playButtonBorder = if (isOutgoing) Color.Transparent else colors.emerald.copy(alpha = 0.45f)
    val activeBarColor = if (isOutgoing) colors.neonMint else colors.emerald
    val inactiveBarColor = if (isOutgoing) {
        colors.textPrimary.copy(alpha = 0.24f)
    } else {
        colors.textMuted.copy(alpha = 0.45f)
    }

    Column(
        modifier = modifier
            .widthIn(min = 216.dp, max = 280.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .netzPressScale(scale = 0.90f, haptic = true)
                    .clip(CircleShape)
                    .background(playButtonBg)
                    .then(
                        if (playButtonBorder != Color.Transparent) {
                            Modifier.border(1.dp, playButtonBorder, CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable {
                        when {
                            isDownloading -> {
                                pendingAutoPlay = false
                                isStartingDownload = false
                                scope.launch {
                                    mediaRepository.cancelDownload(voice.file.fileId)
                                }
                            }
                            fileState.hasUsableLocalFile -> {
                                localError = null
                                val readyPath = fileState.localPath.orEmpty()
                                AudioPlaybackMetadataStore.updateWithSource(
                                    meta = AudioTrackMeta(
                                        messageId = messageId,
                                        title = "Голосовое сообщение",
                                        subtitle = "",
                                        isMusic = false,
                                        chatId = chatId,
                                    ),
                                    fileId = voice.file.fileId,
                                    localPath = readyPath,
                                    fallbackDurationSec = voice.durationSec,
                                )
                                VoicePlayerManager.togglePlayPause(
                                    messageId = messageId,
                                    fileId = voice.file.fileId,
                                    localPath = readyPath,
                                    fallbackDurationSec = voice.durationSec,
                                )
                            }
                            else -> {
                                localError = null
                                pendingAutoPlay = true
                                isStartingDownload = true
                                scope.launch {
                                    when (val result = mediaRepository.downloadFile(voice.file.fileId, priority = 32)) {
                                        is AppResult.Success -> {
                                            val downloaded = result.data
                                            if (downloaded.hasUsableLocalFile && pendingAutoPlay) {
                                                pendingAutoPlay = false
                                                isStartingDownload = false
                                                val readyPath = downloaded.localPath.orEmpty()
                                                AudioPlaybackMetadataStore.updateWithSource(
                                                    meta = AudioTrackMeta(
                                                        messageId = messageId,
                                                        title = "Голосовое сообщение",
                                                        subtitle = "",
                                                        isMusic = false,
                                                        chatId = chatId,
                                                    ),
                                                    fileId = voice.file.fileId,
                                                    localPath = readyPath,
                                                    fallbackDurationSec = voice.durationSec,
                                                )
                                                VoicePlayerManager.togglePlayPause(
                                                    messageId = messageId,
                                                    fileId = voice.file.fileId,
                                                    localPath = readyPath,
                                                    fallbackDurationSec = voice.durationSec,
                                                )
                                            } else {
                                                isStartingDownload = false
                                            }
                                        }
                                        is AppResult.Error -> {
                                            pendingAutoPlay = false
                                            isStartingDownload = false
                                            localError = result.message
                                        }
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isDownloading) {
                    if (fileState.progress > 0f && fileState.progress < 1f) {
                        CircularProgressIndicator(
                            progress = { fileState.progress },
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = playButtonIconTint,
                            trackColor = playButtonIconTint.copy(alpha = 0.25f),
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = playButtonIconTint,
                        )
                    }
                } else {
                    AnimatedContent(
                        targetState = isThisPlaying,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.72f, animationSpec = NetzMotion.SnappyFloatSpec) +
                                fadeIn(animationSpec = tween(120))) togetherWith
                                (scaleOut(targetScale = 0.72f, animationSpec = NetzMotion.SnappyFloatSpec) +
                                    fadeOut(animationSpec = tween(100)))
                        },
                        label = "voice_play_pause_icon",
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) {
                                "Пауза голосового сообщения"
                            } else {
                                "Воспроизвести голосовое сообщение"
                            },
                            tint = playButtonIconTint,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                VoiceWaveformScrubber(
                    bars = waveformBars,
                    progress = animatedProgress,
                    activeColor = activeBarColor,
                    inactiveColor = inactiveBarColor,
                    enabled = isThisActive,
                    onSeek = { fraction ->
                        VoicePlayerManager.seekTo(messageId = messageId, fraction = fraction)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AnimatedVisibility(
                            visible = isThisActive,
                            enter = NetzMotion.popEnter(),
                            exit = NetzMotion.popExit(),
                        ) {
                            NetzAudioEqualizer(
                                isPlaying = isThisPlaying,
                                color = activeBarColor,
                                barWidth = 2.dp,
                                maxHeight = 11.dp,
                            )
                        }

                        val activeSeconds = (activeDurationMs.coerceAtLeast(0L) / 1000L).toInt()
                        val elapsedSeconds = (elapsedMs.coerceAtLeast(0L) / 1000L).toInt()
                        val timeLabel = if (isThisActive) {
                            "${NetzRussianFormat.formatDurationSeconds(elapsedSeconds)} / " +
                                NetzRussianFormat.formatDurationSeconds(activeSeconds)
                        } else {
                            NetzRussianFormat.formatDurationSeconds(activeSeconds)
                        }
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = NetzMonoFontFamily,
                                color = colors.textSecondary,
                            ),
                            maxLines = 1,
                        )
                    }

                    AnimatedVisibility(
                        visible = isThisActive,
                        enter = NetzMotion.popEnter(),
                        exit = NetzMotion.popExit(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.emeraldSubtle,
                            border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .netzPressScale(scale = 0.90f, haptic = true)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { VoicePlayerManager.cycleSpeed() },
                        ) {
                            AnimatedContent(
                                targetState = playbackState.speed.label,
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.85f, animationSpec = NetzMotion.SnappyFloatSpec) +
                                        fadeIn(animationSpec = tween(120))) togetherWith
                                        (scaleOut(targetScale = 0.85f, animationSpec = NetzMotion.SnappyFloatSpec) +
                                            fadeOut(animationSpec = tween(90))) using
                                        SizeTransform(clip = false)
                                },
                                label = "voice_speed_label",
                            ) { speedLabel ->
                                Text(
                                    text = speedLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = NetzMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.neonMint,
                                    ),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !displayError.isNullOrBlank(),
            enter = NetzMotion.panelEnter(),
            exit = NetzMotion.panelExit(),
        ) {
            Column {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = displayError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.danger,
                    maxLines = 2,
                )
            }
        }

        if (voice.caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = voice.caption,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
    }
}

@Composable
private fun VoiceWaveformScrubber(
    bars: List<Float>,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    enabled: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gestureModifier = if (enabled) {
        modifier
            .pointerInput(bars.size) {
                detectTapGestures { offset ->
                    val fraction = if (size.width > 0) {
                        (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    onSeek(fraction)
                }
            }
            .pointerInput(bars.size) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val fraction = if (size.width > 0) {
                        (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    onSeek(fraction)
                }
            }
    } else {
        modifier
    }

    Canvas(modifier = gestureModifier) {
        if (bars.isEmpty()) return@Canvas
        val count = bars.size
        val step = size.width / count.toFloat()
        val barWidth = (step * 0.58f).coerceAtLeast(2f)
        val cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val maxBarHeight = size.height
        val minBarHeight = (maxBarHeight * 0.16f).coerceAtLeast(3f)

        for (i in 0 until count) {
            val normalized = bars[i].coerceIn(0.1f, 1f)
            val barHeight = (minBarHeight + (maxBarHeight - minBarHeight) * normalized)
                .coerceAtMost(maxBarHeight)
            val x = i * step + (step - barWidth) / 2f
            val y = (size.height - barHeight) / 2f
            val barFraction = (i + 0.5f) / count.toFloat()
            val color = if (barFraction <= progress && progress > 0f) activeColor else inactiveColor

            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = cornerRadius,
            )
        }
    }
}

@Composable
fun VoiceRecordBar(
    recordingState: VoiceRecordingState,
    onCancel: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val infiniteTransition = rememberInfiniteTransition(label = "voice_record_pulse")
    val dotPulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "record_dot_pulse",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(40.dp)
                    .netzPressScale(scale = 0.90f, haptic = true),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Отменить запись",
                    tint = colors.danger,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(modifier = Modifier.width(2.dp))

            Box(
                modifier = Modifier
                    .size(10.dp)
                    .graphicsLayer {
                        alpha = dotPulse
                        val dotScale = 0.85f + 0.25f * dotPulse
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(colors.danger),
            )

            Spacer(modifier = Modifier.width(8.dp))

            val recordingSec = (recordingState.elapsedMs.coerceAtLeast(0L) / 1000L).toInt()
            Text(
                text = NetzRussianFormat.formatDurationSeconds(recordingSec),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = NetzMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                ),
                maxLines = 1,
            )

            Spacer(modifier = Modifier.width(12.dp))

            LiveAmplitudeWaveform(
                amplitudes = recordingState.amplitudes,
                activeColor = colors.neonMint,
                idleColor = colors.emerald.copy(alpha = 0.28f),
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp),
            )

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .netzPressScale(scale = 0.90f, haptic = true)
                    .clip(CircleShape)
                    .background(colors.emerald)
                    .clickable(onClick = onSend),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Send,
                    contentDescription = "Отправить голосовое сообщение",
                    tint = Color(0xFF031A12),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun LiveAmplitudeWaveform(
    amplitudes: List<Float>,
    activeColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val barCount = 28
        val step = size.width / barCount.toFloat()
        val barWidth = (step * 0.56f).coerceAtLeast(2f)
        val cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val maxBarHeight = size.height
        val minBarHeight = (maxBarHeight * 0.14f).coerceAtLeast(3f)

        val visibleSamples = amplitudes.takeLast(barCount)
        val leadingEmpty = (barCount - visibleSamples.size).coerceAtLeast(0)

        for (i in 0 until barCount) {
            val sampleIndex = i - leadingEmpty
            val hasSample = sampleIndex in visibleSamples.indices
            val amplitude = if (hasSample) visibleSamples[sampleIndex].coerceIn(0.08f, 1f) else 0.08f
            val barHeight = (minBarHeight + (maxBarHeight - minBarHeight) * amplitude)
                .coerceAtMost(maxBarHeight)
            val x = i * step + (step - barWidth) / 2f
            val y = (size.height - barHeight) / 2f

            drawRoundRect(
                color = if (hasSample) activeColor else idleColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = cornerRadius,
            )
        }
    }
}
