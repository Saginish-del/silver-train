package com.netzgram.feature.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzShimmerBox
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.AnimationItem
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.StickerFormat
import com.netzgram.core.model.StickerItem
import com.netzgram.core.model.StickerPackInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private val MediaCancelScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private const val STICKER_DOWNLOAD_PRIORITY = 20
private const val STICKER_THUMB_PRIORITY = 12
private const val GIF_DOWNLOAD_PRIORITY = 22
private const val GIF_THUMB_PRIORITY = 14

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerMessageContent(
    sticker: MessageBody.Sticker,
    mediaRepository: MediaRepository,
    modifier: Modifier = Modifier,
    onOpenStickerPack: ((Long) -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    onDoubleTap: (() -> Unit)? = null,
) {
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val stickerSizeDp = NetzTheme.appearance.stickerSizeDp.coerceIn(100, 220).dp

    val stickerFileState by mediaRepository.observeFile(sticker.file.fileId)
        .collectAsState(initial = sticker.file)
    val thumbFileState = sticker.thumbnail?.let { thumb ->
        mediaRepository.observeFile(thumb.fileId).collectAsState(initial = thumb).value
    }

    val stickerLocalFile = remember(stickerFileState.localPath, stickerFileState.isDownloaded) {
        stickerFileState.localPath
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

    val shouldDownloadMain = sticker.format == StickerFormat.WEBP || sticker.format == StickerFormat.WEBM
    val mainFileId = sticker.file.fileId
    val thumbFileId = sticker.thumbnail?.fileId
    val latestMainDownloaded by rememberUpdatedState(stickerFileState.isDownloaded)
    val latestThumbDownloaded by rememberUpdatedState(thumbFileState?.isDownloaded == true)

    LaunchedEffect(shouldDownloadMain, mainFileId, stickerFileState.canBeDownloaded, stickerFileState.isDownloaded, stickerFileState.isDownloading) {
        if (shouldDownloadMain && stickerFileState.canBeDownloaded && !stickerFileState.isDownloaded && !stickerFileState.isDownloading) {
            mediaRepository.downloadFile(mainFileId, priority = STICKER_DOWNLOAD_PRIORITY)
        }
    }

    LaunchedEffect(thumbFileId, thumbFileState?.canBeDownloaded, thumbFileState?.isDownloaded, thumbFileState?.isDownloading) {
        val state = thumbFileState ?: return@LaunchedEffect
        if (thumbFileId != null && state.canBeDownloaded && !state.isDownloaded && !state.isDownloading) {
            mediaRepository.downloadFile(thumbFileId, priority = STICKER_THUMB_PRIORITY)
        }
    }

    DisposableEffect(mainFileId, thumbFileId, mediaRepository) {
        onDispose {
            if (shouldDownloadMain && !latestMainDownloaded) {
                MediaCancelScope.launch { mediaRepository.cancelDownload(mainFileId) }
            }
            if (thumbFileId != null && !latestThumbDownloaded) {
                MediaCancelScope.launch { mediaRepository.cancelDownload(thumbFileId) }
            }
        }
    }

    val thumbRequest = remember(context, thumbLocalFile) {
        thumbLocalFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .build()
        }
    }

    val clickModifier = if (onOpenStickerPack != null && sticker.setId != 0L) {
        Modifier
            .netzPressScale(scale = 0.95f)
            .combinedClickable(
                onClick = { onOpenStickerPack(sticker.setId) },
                onLongClick = onLongPress,
                onDoubleClick = onDoubleTap,
            )
    } else if (onLongPress != null || onDoubleTap != null) {
        Modifier
            .netzPressScale(scale = 0.95f)
            .combinedClickable(
                onClick = {},
                onLongClick = onLongPress,
                onDoubleClick = onDoubleTap,
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(stickerSizeDp)
            .background(Color.Transparent)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        when (sticker.format) {
            StickerFormat.WEBP -> {
                val mainRequest = remember(context, stickerLocalFile) {
                    stickerLocalFile?.let { file ->
                        ImageRequest.Builder(context)
                            .data(file)
                            .crossfade(true)
                            .build()
                    }
                }
                when {
                    mainRequest != null -> {
                        AsyncImage(
                            model = mainRequest,
                            contentDescription = sticker.emoji.ifBlank { "Стикер" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    thumbRequest != null -> {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = sticker.emoji.ifBlank { "Предпросмотр стикера" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    else -> {
                        StickerFallbackEmoji(
                            emoji = sticker.emoji,
                            isLoading = stickerFileState.isDownloading,
                            badge = null,
                        )
                    }
                }
            }

            StickerFormat.WEBM -> {
                var isFirstFrameReady by remember(stickerLocalFile?.absolutePath) { mutableStateOf(false) }
                if (stickerLocalFile != null) {
                    val exoPlayer = remember(stickerLocalFile.absolutePath) {
                        ExoPlayer.Builder(context).build().apply {
                            setMediaItem(MediaItem.fromUri(Uri.fromFile(stickerLocalFile)))
                            volume = 0f
                            repeatMode = Player.REPEAT_MODE_ALL
                            prepare()
                            playWhenReady = true
                        }
                    }

                    DisposableEffect(exoPlayer) {
                        val listener = object : Player.Listener {
                            override fun onRenderedFirstFrame() {
                                isFirstFrameReady = true
                            }
                        }
                        exoPlayer.addListener(listener)
                        onDispose {
                            exoPlayer.removeListener(listener)
                            exoPlayer.release()
                        }
                    }

                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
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
                }

                if (stickerLocalFile == null || !isFirstFrameReady) {
                    if (thumbRequest != null) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = sticker.emoji.ifBlank { "Видеостикер" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        StickerFallbackEmoji(
                            emoji = sticker.emoji,
                            isLoading = stickerFileState.isDownloading,
                            badge = "WEBM",
                        )
                    }
                }
            }

            StickerFormat.TGS, StickerFormat.UNKNOWN -> {
                val badgeLabel = if (sticker.format == StickerFormat.TGS) "TGS" else "СТИКЕР"
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (thumbRequest != null) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = sticker.emoji.ifBlank { "Анимированный стикер" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        StickerFallbackEmoji(
                            emoji = sticker.emoji,
                            isLoading = thumbFileState?.isDownloading == true,
                            badge = null,
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.obsidianBg.copy(alpha = 0.78f),
                        border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = badgeLabel,
                            fontFamily = NetzMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.neonMint,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerFallbackEmoji(
    emoji: String,
    isLoading: Boolean,
    badge: String?,
) {
    val colors = NetzTheme.colors
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isLoading) {
            NetzShimmerBox(
                modifier = Modifier
                    .fillMaxSize(0.84f)
                    .clip(RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
            )
        }
        Text(
            text = emoji.ifBlank { "✨" },
            fontSize = 68.sp,
            textAlign = TextAlign.Center,
        )
        if (isLoading) {
            CircularProgressIndicator(
                color = colors.emerald,
                strokeWidth = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .size(20.dp),
            )
        }
        if (!badge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = colors.obsidianBg.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp),
            ) {
                Text(
                    text = badge,
                    fontFamily = NetzMonoFontFamily,
                    fontSize = 9.sp,
                    color = colors.neonMint,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun AnimationMessageContent(
    messageId: Long,
    animation: MessageBody.Animation,
    mediaRepository: MediaRepository,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val context = LocalContext.current

    val animFileState by mediaRepository.observeFile(animation.file.fileId)
        .collectAsState(initial = animation.file)
    val thumbFileState = animation.thumbnail?.let { thumb ->
        mediaRepository.observeFile(thumb.fileId).collectAsState(initial = thumb).value
    }

    val animLocalFile = remember(animFileState.localPath, animFileState.isDownloaded) {
        animFileState.localPath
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

    val miniBitmap = remember(animation.minithumbnailBytes) {
        decodeStickerMiniThumb(animation.minithumbnailBytes)
    }

    val animFileId = animation.file.fileId
    val thumbFileId = animation.thumbnail?.fileId
    val latestAnimDownloaded by rememberUpdatedState(animFileState.isDownloaded)
    val latestThumbDownloaded by rememberUpdatedState(thumbFileState?.isDownloaded == true)

    LaunchedEffect(thumbFileId, thumbFileState?.canBeDownloaded, thumbFileState?.isDownloaded, thumbFileState?.isDownloading) {
        val state = thumbFileState ?: return@LaunchedEffect
        if (thumbFileId != null && state.canBeDownloaded && !state.isDownloaded && !state.isDownloading) {
            mediaRepository.downloadFile(thumbFileId, priority = GIF_THUMB_PRIORITY)
        }
    }

    LaunchedEffect(animFileId, animFileState.canBeDownloaded, animFileState.isDownloaded, animFileState.isDownloading) {
        if (animFileState.canBeDownloaded && !animFileState.isDownloaded && !animFileState.isDownloading) {
            mediaRepository.downloadFile(animFileId, priority = GIF_DOWNLOAD_PRIORITY)
        }
    }

    DisposableEffect(messageId, animFileId, thumbFileId, mediaRepository) {
        onDispose {
            if (!latestAnimDownloaded) {
                MediaCancelScope.launch { mediaRepository.cancelDownload(animFileId) }
            }
            if (thumbFileId != null && !latestThumbDownloaded) {
                MediaCancelScope.launch { mediaRepository.cancelDownload(thumbFileId) }
            }
        }
    }

    val aspectRatio = remember(animation.width, animation.height) {
        if (animation.width > 0 && animation.height > 0) {
            (animation.width.toFloat() / animation.height.toFloat()).coerceIn(0.65f, 1.8f)
        } else {
            4f / 3f
        }
    }

    val thumbRequest = remember(context, thumbLocalFile) {
        thumbLocalFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .allowRgb565(true)
                .build()
        }
    }

    Column(modifier = modifier.widthIn(max = 264.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(0.75.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .netzPressScale(scale = 0.96f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenGallery),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                var isFirstFrameReady by remember(animLocalFile?.absolutePath) { mutableStateOf(false) }

                if (animLocalFile != null) {
                    val exoPlayer = remember(animLocalFile.absolutePath) {
                        ExoPlayer.Builder(context).build().apply {
                            setMediaItem(MediaItem.fromUri(Uri.fromFile(animLocalFile)))
                            volume = 0f
                            repeatMode = Player.REPEAT_MODE_ALL
                            prepare()
                            playWhenReady = true
                        }
                    }

                    DisposableEffect(exoPlayer) {
                        val listener = object : Player.Listener {
                            override fun onRenderedFirstFrame() {
                                isFirstFrameReady = true
                            }
                        }
                        exoPlayer.addListener(listener)
                        onDispose {
                            exoPlayer.removeListener(listener)
                            exoPlayer.release()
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
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (animLocalFile == null || !isFirstFrameReady) {
                    when {
                        thumbRequest != null -> {
                            AsyncImage(
                                model = thumbRequest,
                                contentDescription = animation.caption.ifBlank { "GIF" },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        miniBitmap != null -> {
                            Image(
                                bitmap = miniBitmap,
                                contentDescription = animation.caption.ifBlank { "Предпросмотр GIF" },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        else -> {
                            NetzShimmerBox(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(14.dp),
                            )
                        }
                    }
                }

                if (animFileState.isDownloading && animLocalFile == null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.obsidianBg.copy(alpha = 0.78f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (animFileState.totalSize > 0L) {
                            CircularProgressIndicator(
                                progress = { animFileState.progress },
                                color = colors.emerald,
                                trackColor = colors.surfaceHighlight,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(30.dp),
                            )
                        } else {
                            CircularProgressIndicator(
                                color = colors.emerald,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.obsidianBg.copy(alpha = 0.78f),
                    border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = "GIF",
                        fontFamily = NetzMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = colors.neonMint,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        if (animation.caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = animation.caption,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
    }
}

private enum class DrawerTab(val label: String) {
    STICKERS("Стикеры"),
    GIFS("GIF"),
    EMOJI("Эмодзи"),
}

@Composable
fun StickerGifEmojiDrawer(
    messageRepository: MessageRepository,
    mediaRepository: MediaRepository,
    onSendSticker: (StickerItem) -> Unit,
    onSendAnimation: (AnimationItem) -> Unit,
    onInsertEmoji: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    var activeTab by remember { mutableStateOf(DrawerTab.STICKERS) }

    Surface(
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(360.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DrawerTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val icon = when (tab) {
                            DrawerTab.STICKERS -> Icons.Rounded.AutoAwesome
                            DrawerTab.GIFS -> Icons.Rounded.Gif
                            DrawerTab.EMOJI -> Icons.Rounded.EmojiEmotions
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) colors.emeraldSubtle else Color.Transparent,
                            border = if (selected) BorderStroke(1.dp, colors.emerald.copy(alpha = 0.5f)) else null,
                            modifier = Modifier
                                .netzPressScale(scale = 0.94f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { activeTab = tab },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) colors.neonMint else colors.textSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) colors.textPrimary else colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(32.dp)
                        .netzPressScale(scale = 0.90f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть панель",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            NetzHairlineDivider()

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    (scaleIn(initialScale = 0.96f, animationSpec = NetzMotion.SmoothFloatSpec) +
                        fadeIn(animationSpec = tween(160))) togetherWith
                        fadeOut(animationSpec = tween(120))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "drawer_tab_content",
            ) { tab ->
                when (tab) {
                    DrawerTab.STICKERS -> StickersTabContent(
                        messageRepository = messageRepository,
                        mediaRepository = mediaRepository,
                        onSendSticker = onSendSticker,
                    )
                    DrawerTab.GIFS -> GifsTabContent(
                        messageRepository = messageRepository,
                        mediaRepository = mediaRepository,
                        onSendAnimation = onSendAnimation,
                    )
                    DrawerTab.EMOJI -> EmojiTabContent(
                        onInsertEmoji = onInsertEmoji,
                    )
                }
            }
        }
    }
}

@Composable
private fun StickersTabContent(
    messageRepository: MessageRepository,
    mediaRepository: MediaRepository,
    onSendSticker: (StickerItem) -> Unit,
) {
    val colors = NetzTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var packs by remember { mutableStateOf<List<StickerPackInfo>>(emptyList()) }
    var selectedPackId by remember { mutableStateOf<Long?>(null) } // null = Недавние
    var stickers by remember { mutableStateOf<List<StickerItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        when (val result = messageRepository.getInstalledStickerPacks()) {
            is AppResult.Success -> packs = result.data
            is AppResult.Error -> packs = emptyList()
        }
    }

    LaunchedEffect(searchQuery, selectedPackId) {
        isLoading = true
        val trimmed = searchQuery.trim()
        if (trimmed.isNotEmpty()) {
            delay(250L)
            stickers = when (val result = messageRepository.searchStickers(trimmed)) {
                is AppResult.Success -> result.data
                is AppResult.Error -> emptyList()
            }
        } else {
            val packId = selectedPackId
            stickers = if (packId == null) {
                when (val result = messageRepository.getRecentStickers()) {
                    is AppResult.Success -> result.data
                    is AppResult.Error -> emptyList()
                }
            } else {
                when (val result = messageRepository.getStickerPack(packId)) {
                    is AppResult.Success -> result.data
                    is AppResult.Error -> emptyList()
                }
            }
        }
        isLoading = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(0.75.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Поиск стикеров по эмодзи или слову…",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.neonMint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Очистить поиск",
                        tint = colors.textMuted,
                        modifier = Modifier
                            .size(16.dp)
                            .netzPressScale(scale = 0.90f)
                            .clickable { searchQuery = "" },
                    )
                }
            }
        }

        if (searchQuery.isBlank()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                item(key = "recent") {
                    val selected = selectedPackId == null
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.emeraldSubtle else colors.surfaceElevated,
                        border = BorderStroke(
                            0.75.dp,
                            if (selected) colors.emerald else colors.border,
                        ),
                        modifier = Modifier
                            .netzPressScale(scale = 0.94f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedPackId = null },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = "Недавние стикеры",
                                tint = if (selected) colors.neonMint else colors.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Недавние",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) colors.textPrimary else colors.textSecondary,
                            )
                        }
                    }
                }

                items(packs, key = { it.id }) { pack ->
                    val selected = selectedPackId == pack.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.emeraldSubtle else colors.surfaceElevated,
                        border = BorderStroke(
                            0.75.dp,
                            if (selected) colors.emerald else colors.border,
                        ),
                        modifier = Modifier
                            .netzPressScale(scale = 0.94f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedPackId = pack.id },
                    ) {
                        Text(
                            text = pack.title.ifBlank { pack.name.ifBlank { "Набор стикеров" } },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 120.dp)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        when {
            isLoading -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    userScrollEnabled = false,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(12) {
                        NetzShimmerBox(
                            modifier = Modifier.aspectRatio(1f),
                            shape = RoundedCornerShape(10.dp),
                        )
                    }
                }
            }
            stickers.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "Стикеры не найдены" else "Нет доступных стикеров",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                }
            }
            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (searchQuery.isNotBlank() || selectedPackId != null) {
                        Text(
                            text = NetzRussianFormat.formatStickers(stickers.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                        )
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(stickers, key = { "${it.setId}_${it.file.fileId}" }) { item ->
                            StickerGridCell(
                                item = item,
                                mediaRepository = mediaRepository,
                                onClick = { onSendSticker(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerGridCell(
    item: StickerItem,
    mediaRepository: MediaRepository,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val colors = NetzTheme.colors
    val previewTarget = item.thumbnail ?: item.file
    val fileState by mediaRepository.observeFile(previewTarget.fileId)
        .collectAsState(initial = previewTarget)

    LaunchedEffect(previewTarget.fileId, fileState.canBeDownloaded, fileState.isDownloaded, fileState.isDownloading) {
        if (fileState.canBeDownloaded && !fileState.isDownloaded && !fileState.isDownloading) {
            mediaRepository.downloadFile(previewTarget.fileId, priority = STICKER_THUMB_PRIORITY)
        }
    }

    val localFile = remember(fileState.localPath, fileState.isDownloaded) {
        fileState.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val canRenderAsImage = item.format == StickerFormat.WEBP || item.thumbnail != null
    val request = remember(context, localFile, canRenderAsImage) {
        if (canRenderAsImage && localFile != null) {
            ImageRequest.Builder(context)
                .data(localFile)
                .crossfade(true)
                .build()
        } else {
            null
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .netzPressScale(scale = 0.90f)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceElevated.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            request != null -> {
                AsyncImage(
                    model = request,
                    contentDescription = item.emoji.ifBlank { "Стикер" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            fileState.isDownloading -> {
                NetzShimmerBox(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(8.dp),
                )
            }
            else -> {
                Text(
                    text = item.emoji.ifBlank { "✨" },
                    fontSize = 30.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun GifsTabContent(
    messageRepository: MessageRepository,
    mediaRepository: MediaRepository,
    onSendAnimation: (AnimationItem) -> Unit,
) {
    val colors = NetzTheme.colors
    var animations by remember { mutableStateOf<List<AnimationItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        isLoading = true
        animations = when (val result = messageRepository.getSavedAnimations()) {
            is AppResult.Success -> result.data
            is AppResult.Error -> emptyList()
        }
        isLoading = false
    }

    when {
        isLoading -> {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                userScrollEnabled = false,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(9) {
                    NetzShimmerBox(
                        modifier = Modifier.aspectRatio(1.25f),
                        shape = RoundedCornerShape(10.dp),
                    )
                }
            }
        }
        animations.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Нет сохранённых GIF",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            }
        }
        else -> {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(animations, key = { it.file.fileId }) { item ->
                    GifGridCell(
                        item = item,
                        mediaRepository = mediaRepository,
                        onClick = { onSendAnimation(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GifGridCell(
    item: AnimationItem,
    mediaRepository: MediaRepository,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val colors = NetzTheme.colors
    val previewTarget = item.thumbnail ?: item.file
    val fileState by mediaRepository.observeFile(previewTarget.fileId)
        .collectAsState(initial = previewTarget)

    LaunchedEffect(previewTarget.fileId, fileState.canBeDownloaded, fileState.isDownloaded, fileState.isDownloading) {
        if (fileState.canBeDownloaded && !fileState.isDownloaded && !fileState.isDownloading) {
            mediaRepository.downloadFile(previewTarget.fileId, priority = GIF_THUMB_PRIORITY)
        }
    }

    val localFile = remember(fileState.localPath, fileState.isDownloaded) {
        fileState.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val request = remember(context, localFile) {
        localFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .allowRgb565(true)
                .build()
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1.25f)
            .netzPressScale(scale = 0.94f)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            request != null -> {
                AsyncImage(
                    model = request,
                    contentDescription = "GIF",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            fileState.isDownloading -> {
                NetzShimmerBox(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(10.dp),
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.Gif,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(4.dp),
            color = colors.obsidianBg.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp),
        ) {
            Text(
                text = "GIF",
                fontFamily = NetzMonoFontFamily,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = colors.neonMint,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

private data class EmojiCategory(
    val title: String,
    val emojis: List<String>,
)

private val POPULAR_EMOJI_CATEGORIES = listOf(
    EmojiCategory(
        title = "Смайлы",
        emojis = listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "😉", "😊", "😇", "🥰", "😍",
            "🤩", "😘", "😗", "😚", "😙", "🥲", "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭",
            "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑", "😶", "😏", "😒", "🙄", "😬", "😌", "😔",
            "😪", "🤤", "😴", "😷", "🤒", "🤕", "🤢", "🤮", "🤧", "🥵", "🥶", "🥴", "😵", "🤯",
            "🤠", "🥳", "🥸", "😎", "🤓", "🧐", "😕", "😟", "🙁", "😮", "😯", "😲", "😳", "🥺",
        ),
    ),
    EmojiCategory(
        title = "Жесты и сердца",
        emojis = listOf(
            "👍", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🤟", "🤘", "🤙", "👈", "👉", "👆", "👇",
            "☝️", "👋", "🤚", "🖐️", "✋", "🖖", "👏", "🙌", "🫶", "👐", "🤲", "🤝", "🙏", "💪",
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔", "❤️‍🔥", "💕", "💞", "💓",
            "💗", "💖", "💘", "💝", "🔥", "✨", "⭐", "🌟", "💫", "💥", "💯", "🎉", "🎊", "⚡",
        ),
    ),
    EmojiCategory(
        title = "Предметы и природа",
        emojis = listOf(
            "🚀", "💎", "🎯", "🏆", "🎮", "🎧", "🎵", "🎸", "📷", "💻", "📱", "🔒", "🔑", "🛡️",
            "☕", "🍕", "🍔", "🍟", "🍣", "🍩", "🎂", "🍺", "🍷", "🌍", "🌙", "☀️", "🌈", "🍀",
            "🌿", "🌵", "🐱", "🐶", "🦊", "🐼", "🦁", "🐸", "🦋", "🐝", "✅", "❌", "⚠️", "❓",
        ),
    ),
)

@Composable
private fun EmojiTabContent(
    onInsertEmoji: (String) -> Unit,
) {
    val colors = NetzTheme.colors
    var selectedCategoryIndex by remember { mutableStateOf(0) }
    val category = POPULAR_EMOJI_CATEGORIES[selectedCategoryIndex.coerceIn(0, POPULAR_EMOJI_CATEGORIES.lastIndex)]

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(POPULAR_EMOJI_CATEGORIES.size) { index ->
                val selected = index == selectedCategoryIndex
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) colors.emeraldSubtle else colors.surfaceElevated,
                    border = BorderStroke(0.75.dp, if (selected) colors.emerald else colors.border),
                    modifier = Modifier
                        .netzPressScale(scale = 0.94f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedCategoryIndex = index },
                ) {
                    Text(
                        text = POPULAR_EMOJI_CATEGORIES[index].title,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(category.emojis) { emoji ->
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .netzPressScale(scale = 0.86f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onInsertEmoji(emoji) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = emoji,
                        fontSize = 24.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private fun decodeStickerMiniThumb(bytes: ByteArray?): ImageBitmap? {
    if (bytes == null || bytes.isEmpty()) return null
    return runCatching {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }.getOrNull()
}
