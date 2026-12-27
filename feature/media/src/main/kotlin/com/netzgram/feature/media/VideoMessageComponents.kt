package com.netzgram.feature.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzShimmerBox
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private val VideoCancelScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val VIDEO_NOTE_SIZE = 216.dp
private val VIDEO_THUMB_PRIORITY = 12
private val VIDEO_PLAY_PRIORITY = 32

@OptIn(UnstableApi::class)
@Composable
fun VideoNoteMessageContent(
    messageId: Long,
    videoNote: MessageBody.VideoNote,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val videoFileState by mediaRepository.observeFile(videoNote.file.fileId)
        .collectAsState(initial = videoNote.file)
    val thumbFileState = videoNote.thumbnail?.let { thumb ->
        mediaRepository.observeFile(thumb.fileId).collectAsState(initial = thumb).value
    }

    var pendingAutoPlay by remember(messageId, videoNote.file.fileId) { mutableStateOf(false) }
    var isPlayingInline by remember(messageId, videoNote.file.fileId) { mutableStateOf(false) }
    var isPaused by remember(messageId, videoNote.file.fileId) { mutableStateOf(false) }
    var isMuted by remember(messageId, videoNote.file.fileId) { mutableStateOf(false) }
    var playbackProgress by remember(messageId, videoNote.file.fileId) { mutableFloatStateOf(0f) }
    var displayedDurationSec by remember(messageId, videoNote.file.fileId) {
        mutableIntStateOf(videoNote.durationSec)
    }

    val videoLocalFile = remember(videoFileState.localPath, videoFileState.isDownloaded) {
        videoFileState.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val thumbLocalFile = remember(thumbFileState?.localPath, thumbFileState?.isDownloaded) {
        thumbFileState?.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val miniBitmap: ImageBitmap? = remember(videoNote.minithumbnailBytes) {
        decodeMiniThumbnail(videoNote.minithumbnailBytes)
    }

    val thumbFileId = videoNote.thumbnail?.fileId
    val latestThumbDownloaded by rememberUpdatedState(thumbFileState?.isDownloaded == true)

    LaunchedEffect(thumbFileId, thumbFileState?.canBeDownloaded, thumbFileState?.isDownloaded, thumbFileState?.isDownloading) {
        val state = thumbFileState ?: return@LaunchedEffect
        if (thumbFileId != null && state.canBeDownloaded && !state.isDownloaded && !state.isDownloading) {
            mediaRepository.downloadFile(thumbFileId, priority = VIDEO_THUMB_PRIORITY)
        }
    }

    DisposableEffect(thumbFileId, mediaRepository) {
        onDispose {
            if (thumbFileId != null && !latestThumbDownloaded) {
                VideoCancelScope.launch {
                    mediaRepository.cancelDownload(thumbFileId)
                }
            }
        }
    }

    LaunchedEffect(pendingAutoPlay, videoFileState.isDownloaded, videoLocalFile) {
        if (pendingAutoPlay && videoFileState.isDownloaded && videoLocalFile != null) {
            pendingAutoPlay = false
            isPaused = false
            playbackProgress = 0f
            displayedDurationSec = videoNote.durationSec
            isPlayingInline = true
        }
    }

    val thumbImageRequest = remember(context, thumbLocalFile) {
        thumbLocalFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .allowRgb565(true)
                .build()
        }
    }

    val progressRingAlpha by animateFloatAsState(
        targetValue = if (isPlayingInline && playbackProgress > 0f) 1f else 0f,
        animationSpec = NetzMotion.SmoothFloatSpec,
        label = "video_note_ring_alpha",
    )

    Box(
        modifier = modifier.size(VIDEO_NOTE_SIZE),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(colors.obsidianBg)
                .border(width = 1.5.dp, color = colors.emerald, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isPlayingInline && videoLocalFile != null) {
                val exoPlayer = remember(videoLocalFile.absolutePath) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(Uri.fromFile(videoLocalFile)))
                        volume = if (isMuted) 0f else 1f
                        repeatMode = Player.REPEAT_MODE_OFF
                        prepare()
                        playWhenReady = true
                    }
                }

                DisposableEffect(exoPlayer) {
                    val listener = object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_ENDED) {
                                isPlayingInline = false
                                isPaused = false
                                playbackProgress = 0f
                                displayedDurationSec = videoNote.durationSec
                            }
                        }
                    }
                    exoPlayer.addListener(listener)
                    onDispose {
                        exoPlayer.removeListener(listener)
                        exoPlayer.release()
                    }
                }

                LaunchedEffect(exoPlayer, isMuted) {
                    exoPlayer.volume = if (isMuted) 0f else 1f
                }

                LaunchedEffect(exoPlayer, isPlayingInline, isPaused) {
                    while (isActive && isPlayingInline) {
                        val duration = exoPlayer.duration
                        val position = exoPlayer.currentPosition
                        if (duration > 0L) {
                            playbackProgress = (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                            val remainingSec = ((duration - position).coerceAtLeast(0L) / 1000L).toInt()
                            displayedDurationSec = remainingSec
                        }
                        delay(60L)
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .clickable {
                            if (exoPlayer.isPlaying) {
                                exoPlayer.pause()
                                isPaused = true
                            } else {
                                exoPlayer.play()
                                isPaused = false
                            }
                        },
                )

                AnimatedVisibility(
                    visible = isPaused,
                    enter = NetzMotion.popEnter(),
                    exit = NetzMotion.popExit(),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .netzPressScale(scale = 0.92f)
                            .clip(CircleShape)
                            .background(colors.obsidianBg.copy(alpha = 0.72f))
                            .clickable {
                                exoPlayer.play()
                                isPaused = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Продолжить видеосообщение",
                            tint = colors.neonMint,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .clickable {
                            when {
                                videoFileState.isDownloaded && videoLocalFile != null -> {
                                    isPaused = false
                                    playbackProgress = 0f
                                    displayedDurationSec = videoNote.durationSec
                                    isPlayingInline = true
                                }
                                videoFileState.isDownloading -> {
                                    pendingAutoPlay = false
                                    scope.launch { mediaRepository.cancelDownload(videoNote.file.fileId) }
                                }
                                videoFileState.canBeDownloaded -> {
                                    pendingAutoPlay = true
                                    scope.launch {
                                        mediaRepository.downloadFile(
                                            videoNote.file.fileId,
                                            priority = VIDEO_PLAY_PRIORITY,
                                        )
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (miniBitmap != null) {
                        Image(
                            bitmap = miniBitmap,
                            contentDescription = "Превью видеосообщения",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        NetzShimmerBox(
                            modifier = Modifier.fillMaxSize(),
                            shape = CircleShape,
                        )
                    }

                    if (thumbImageRequest != null) {
                        AsyncImage(
                            model = thumbImageRequest,
                            contentDescription = "Видеосообщение",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.22f)),
                    )

                    AnimatedContent(
                        targetState = videoFileState.isDownloading,
                        transitionSpec = {
                            (NetzMotion.popEnter() togetherWith NetzMotion.popExit())
                                .using(SizeTransform(clip = false))
                        },
                        label = "video_note_action_state",
                    ) { isDownloading ->
                        if (isDownloading) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .netzPressScale(scale = 0.92f)
                                    .clip(CircleShape)
                                    .background(colors.obsidianBg.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (videoFileState.totalSize > 0L) {
                                    CircularProgressIndicator(
                                        progress = { videoFileState.progress },
                                        color = colors.emerald,
                                        trackColor = colors.surfaceHighlight,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(48.dp),
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        color = colors.emerald,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(48.dp),
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Отменить загрузку",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .netzPressScale(scale = 0.92f)
                                    .clip(CircleShape)
                                    .background(colors.emerald.copy(alpha = 0.92f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Воспроизвести видеосообщение",
                                    tint = Color(0xFF031A12),
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (progressRingAlpha > 0.01f) {
            val arcColor = colors.neonMint
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progressRingAlpha },
            ) {
                val strokeWidth = 3.dp.toPx()
                val inset = strokeWidth / 2f
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = 360f * playbackProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokeWidth, size.height - strokeWidth),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.obsidianBg.copy(alpha = 0.78f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
        ) {
            Text(
                text = NetzRussianFormat.formatDurationSeconds(displayedDurationSec),
                fontFamily = NetzMonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }

        AnimatedVisibility(
            visible = isPlayingInline,
            enter = NetzMotion.popEnter(),
            exit = NetzMotion.popExit(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 6.dp, bottom = 6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .netzPressScale(scale = 0.90f)
                    .clip(CircleShape)
                    .background(colors.obsidianBg.copy(alpha = 0.82f))
                    .border(1.dp, colors.emerald.copy(alpha = 0.5f), CircleShape)
                    .clickable { isMuted = !isMuted },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "Включить звук" else "Выключить звук",
                    tint = colors.neonMint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun VideoMessageContent(
    messageId: Long,
    video: MessageBody.Video,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val videoFileState by mediaRepository.observeFile(video.file.fileId)
        .collectAsState(initial = video.file)
    val thumbFileState = video.thumbnail?.let { thumb ->
        mediaRepository.observeFile(thumb.fileId).collectAsState(initial = thumb).value
    }

    var pendingOpenFullScreen by remember(messageId, video.file.fileId) { mutableStateOf(false) }
    var showFullScreenPlayer by remember(messageId, video.file.fileId) { mutableStateOf(false) }

    val videoLocalFile = remember(videoFileState.localPath, videoFileState.isDownloaded) {
        videoFileState.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val thumbLocalFile = remember(thumbFileState?.localPath, thumbFileState?.isDownloaded) {
        thumbFileState?.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val miniBitmap: ImageBitmap? = remember(video.minithumbnailBytes) {
        decodeMiniThumbnail(video.minithumbnailBytes)
    }

    val thumbFileId = video.thumbnail?.fileId
    val latestThumbDownloaded by rememberUpdatedState(thumbFileState?.isDownloaded == true)

    LaunchedEffect(thumbFileId, thumbFileState?.canBeDownloaded, thumbFileState?.isDownloaded, thumbFileState?.isDownloading) {
        val state = thumbFileState ?: return@LaunchedEffect
        if (thumbFileId != null && state.canBeDownloaded && !state.isDownloaded && !state.isDownloading) {
            mediaRepository.downloadFile(thumbFileId, priority = VIDEO_THUMB_PRIORITY)
        }
    }

    DisposableEffect(thumbFileId, mediaRepository) {
        onDispose {
            if (thumbFileId != null && !latestThumbDownloaded) {
                VideoCancelScope.launch {
                    mediaRepository.cancelDownload(thumbFileId)
                }
            }
        }
    }

    LaunchedEffect(pendingOpenFullScreen, videoFileState.isDownloaded, videoLocalFile) {
        if (pendingOpenFullScreen && videoFileState.isDownloaded && videoLocalFile != null) {
            pendingOpenFullScreen = false
            showFullScreenPlayer = true
        }
    }

    val aspectRatio = remember(video.width, video.height) {
        if (video.width > 0 && video.height > 0) {
            (video.width.toFloat() / video.height.toFloat()).coerceIn(0.65f, 1.75f)
        } else {
            16f / 9f
        }
    }

    val thumbImageRequest = remember(context, thumbLocalFile) {
        thumbLocalFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .allowRgb565(true)
                .build()
        }
    }

    val badgeText = remember(video.durationSec, videoFileState.totalSize) {
        val duration = NetzRussianFormat.formatDurationSeconds(video.durationSec)
        if (videoFileState.totalSize > 0L) {
            "$duration • ${NetzRussianFormat.formatBytes(videoFileState.totalSize)}"
        } else {
            duration
        }
    }

    Column(modifier = modifier.widthIn(max = 272.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(0.75.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .netzPressScale(scale = 0.98f)
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                    when {
                        videoFileState.isDownloaded && videoLocalFile != null -> {
                            showFullScreenPlayer = true
                        }
                        videoFileState.isDownloading -> {
                            pendingOpenFullScreen = false
                            scope.launch { mediaRepository.cancelDownload(video.file.fileId) }
                        }
                        videoFileState.canBeDownloaded -> {
                            pendingOpenFullScreen = true
                            scope.launch {
                                mediaRepository.downloadFile(
                                    video.file.fileId,
                                    priority = VIDEO_PLAY_PRIORITY,
                                )
                            }
                        }
                    }
                },
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (miniBitmap != null) {
                    Image(
                        bitmap = miniBitmap,
                        contentDescription = video.caption.ifBlank { "Превью видео" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    NetzShimmerBox(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(14.dp),
                    )
                }

                if (thumbImageRequest != null) {
                    AsyncImage(
                        model = thumbImageRequest,
                        contentDescription = video.caption.ifBlank { "Видеозапись" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f)),
                )

                Box(
                    modifier = Modifier.align(Alignment.Center),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = videoFileState.isDownloading,
                        transitionSpec = {
                            (NetzMotion.popEnter() togetherWith NetzMotion.popExit())
                                .using(SizeTransform(clip = false))
                        },
                        label = "video_message_action_state",
                    ) { isDownloading ->
                        if (isDownloading) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .netzPressScale(scale = 0.92f)
                                    .clip(CircleShape)
                                    .background(colors.obsidianBg.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (videoFileState.totalSize > 0L) {
                                    CircularProgressIndicator(
                                        progress = { videoFileState.progress },
                                        color = colors.emerald,
                                        trackColor = colors.surfaceHighlight,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(48.dp),
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        color = colors.emerald,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(48.dp),
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Отменить загрузку",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .netzPressScale(scale = 0.92f)
                                    .clip(CircleShape)
                                    .background(colors.obsidianBg.copy(alpha = 0.82f))
                                    .border(1.25.dp, colors.emerald.copy(alpha = 0.7f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Воспроизвести видео",
                                    tint = colors.neonMint,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.obsidianBg.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = badgeText,
                        fontFamily = NetzMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        if (video.caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = video.caption,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
    }

    if (showFullScreenPlayer && videoLocalFile != null) {
        FullScreenVideoPlayerDialog(
            localPath = videoLocalFile.absolutePath,
            caption = video.caption,
            onDismiss = { showFullScreenPlayer = false },
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
fun FullScreenVideoPlayerDialog(
    localPath: String,
    caption: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = NetzTheme.colors

    val exoPlayer = remember(localPath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(localPath))))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.netzPressScale(scale = 0.90f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть видео",
                        tint = Color.White,
                    )
                }

                IconButton(
                    onClick = {
                        val result = MediaFileHelper.shareFile(context, localPath, "video/mp4")
                        if (result is AppResult.Error) {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.netzPressScale(scale = 0.90f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Поделиться видео",
                        tint = colors.neonMint,
                    )
                }
            }

            if (caption.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun decodeMiniThumbnail(bytes: ByteArray?): ImageBitmap? {
    if (bytes == null || bytes.isEmpty()) return null
    return runCatching {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }.getOrNull()
}
