package com.netzgram.feature.media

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageBody
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch

private const val AUDIO_DOWNLOAD_PRIORITY = 28

@Composable
fun AudioMessageContent(
    audio: MessageBody.Audio,
    messageId: Long,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier,
    chatId: Long? = null,
) {
    val colors = NetzTheme.colors
    val scope = rememberCoroutineScope()

    val fileState by mediaRepository.observeFile(audio.file.fileId)
        .collectAsState(initial = audio.file)
    val playbackState by VoicePlayerManager.state.collectAsState()

    var pendingAutoPlay by remember(messageId, audio.file.fileId) { mutableStateOf(false) }
    var seekBarWidthPx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val localFile = remember(fileState.localPath, fileState.isDownloaded) {
        fileState.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val derivedFileName = remember(localFile?.name) {
        localFile?.name?.takeIf { it.isNotBlank() }
    }
    val displayTitle = remember(audio.title, derivedFileName) {
        audio.title.trim().ifBlank {
            derivedFileName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: "Audio Track"
        }
    }
    val displaySubtitle = remember(audio.performer, derivedFileName) {
        audio.performer.trim().ifBlank {
            derivedFileName ?: "Audio file"
        }
    }

    val isActive = playbackState.activeMessageId == messageId
    val isPlaying = isActive && playbackState.isPlaying
    val isDownloading = fileState.isDownloading && localFile == null

    fun startOrTogglePlayback(file: File) {
        AudioPlaybackMetadataStore.updateWithSource(
            meta = AudioTrackMeta(
                messageId = messageId,
                title = displayTitle,
                subtitle = displaySubtitle,
                isMusic = true,
                chatId = chatId,
            ),
            fileId = audio.file.fileId,
            localPath = file.absolutePath,
            fallbackDurationSec = audio.durationSec,
        )
        VoicePlayerManager.togglePlayPause(
            messageId = messageId,
            fileId = audio.file.fileId,
            localPath = file.absolutePath,
            fallbackDurationSec = audio.durationSec,
        )
    }

    // Automatically start playback once the user-initiated download finishes.
    LaunchedEffect(localFile, pendingAutoPlay) {
        val readyFile = localFile
        if (pendingAutoPlay && readyFile != null) {
            pendingAutoPlay = false
            startOrTogglePlayback(readyFile)
        }
    }

    // Clear pending autoplay if download stopped without producing a file.
    LaunchedEffect(fileState.isDownloading, localFile) {
        if (!fileState.isDownloading && localFile == null && pendingAutoPlay) {
            pendingAutoPlay = false
        }
    }

    val totalDurationMs = if (isActive && playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        audio.durationSec.coerceAtLeast(0) * 1000L
    }
    val displayedProgress = when {
        isDragging && isActive -> dragProgress
        isActive -> playbackState.progress
        else -> 0f
    }
    val currentPositionMs = when {
        isDragging && isActive && totalDurationMs > 0L -> (dragProgress * totalDurationMs).toLong()
        isActive -> playbackState.positionMs
        else -> 0L
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(
            width = if (isActive) 1.dp else 0.75.dp,
            color = if (isActive) colors.emerald.copy(alpha = 0.55f) else colors.border,
        ),
        modifier = modifier.widthIn(min = 232.dp, max = 304.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Circular Play / Pause / Download button with progress ring
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (localFile != null) colors.emerald else colors.emeraldSubtle,
                    )
                    .clickable {
                        when {
                            localFile != null -> startOrTogglePlayback(localFile)
                            isDownloading -> {
                                pendingAutoPlay = false
                                scope.launch {
                                    mediaRepository.cancelDownload(audio.file.fileId)
                                }
                            }
                            fileState.canBeDownloaded -> {
                                pendingAutoPlay = true
                                scope.launch {
                                    mediaRepository.downloadFile(
                                        fileId = audio.file.fileId,
                                        priority = AUDIO_DOWNLOAD_PRIORITY,
                                    )
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isDownloading) {
                    if (fileState.totalSize > 0L) {
                        CircularProgressIndicator(
                            progress = { fileState.progress.coerceIn(0f, 1f) },
                            color = colors.neonMint,
                            trackColor = colors.surfaceHighlight,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(40.dp),
                        )
                    } else {
                        CircularProgressIndicator(
                            color = colors.neonMint,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }

                Icon(
                    imageVector = when {
                        isPlaying -> Icons.Rounded.Pause
                        localFile != null -> Icons.Rounded.PlayArrow
                        isDownloading -> Icons.Rounded.Close
                        else -> Icons.Rounded.Download
                    },
                    contentDescription = when {
                        isPlaying -> "Pause audio"
                        localFile != null -> "Play audio"
                        isDownloading -> "Cancel download"
                        else -> "Download audio"
                    },
                    tint = if (localFile != null) colors.obsidianBg else colors.neonMint,
                    modifier = Modifier.size(if (isDownloading) 18.dp else 22.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Seekable progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .onSizeChanged { seekBarWidthPx = it.width }
                        .pointerInput(isActive, localFile, totalDurationMs, seekBarWidthPx) {
                            if (!isActive || localFile == null || totalDurationMs <= 0L || seekBarWidthPx <= 0) {
                                return@pointerInput
                            }
                            detectTapGestures { offset ->
                                val fraction = (offset.x / seekBarWidthPx.toFloat()).coerceIn(0f, 1f)
                                VoicePlayerManager.seekTo(messageId, fraction)
                            }
                        }
                        .pointerInput(isActive, localFile, totalDurationMs, seekBarWidthPx) {
                            if (!isActive || localFile == null || totalDurationMs <= 0L || seekBarWidthPx <= 0) {
                                return@pointerInput
                            }
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    dragProgress = (offset.x / seekBarWidthPx.toFloat()).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragProgress = (change.position.x / seekBarWidthPx.toFloat()).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    VoicePlayerManager.seekTo(messageId, dragProgress)
                                    isDragging = false
                                },
                                onDragCancel = {
                                    isDragging = false
                                },
                            )
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val timeLabel = when {
                        isActive && totalDurationMs > 0L ->
                            "${formatDurationMs(currentPositionMs)} / ${formatDurationMs(totalDurationMs)}"
                        totalDurationMs > 0L -> formatDurationMs(totalDurationMs)
                        else -> "--:--"
                    }
                    Text(
                        text = timeLabel,
                        fontFamily = NetzMonoFontFamily,
                        fontSize = 10.sp,
                        color = if (isActive) colors.neonMint else colors.textMuted,
                        maxLines = 1,
                    )

                    val statusOrSize = when {
                        isActive && !playbackState.errorMessage.isNullOrBlank() -> playbackState.errorMessage
                        isDownloading && fileState.totalSize > 0L -> {
                            "${(fileState.progress.coerceIn(0f, 1f) * 100f).toInt()}%"
                        }
                        localFile == null && fileState.totalSize > 0L -> formatAudioFileSize(fileState.totalSize)
                        else -> null
                    }
                    if (!statusOrSize.isNullOrBlank()) {
                        Text(
                            text = statusOrSize,
                            fontFamily = NetzMonoFontFamily,
                            fontSize = 10.sp,
                            color = if (isActive && !playbackState.errorMessage.isNullOrBlank()) {
                                colors.danger
                            } else {
                                colors.textMuted
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatAudioFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}
