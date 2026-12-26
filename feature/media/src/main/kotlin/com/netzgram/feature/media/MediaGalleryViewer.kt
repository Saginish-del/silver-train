package com.netzgram.feature.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.ChatMediaItem
import com.netzgram.core.model.GalleryMediaKind
import com.netzgram.core.model.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MediaGalleryViewer(
    items: List<ChatMediaItem>,
    initialIndex: Int,
    mediaRepository: MediaRepository,
    onDismiss: () -> Unit,
) {
    if (items.isEmpty()) return

    val colors = NetzTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { items.size },
    )
    var isSaving by remember { mutableStateOf(false) }

    val currentItem = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]
    val currentFileState by mediaRepository.observeFile(currentItem.file.fileId)
        .collectAsState(initial = currentItem.file)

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
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = items[page]
                val isActive = pagerState.currentPage == page
                GalleryPageContent(
                    item = item,
                    isActive = isActive,
                    mediaRepository = mediaRepository,
                )
            }

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${items.size}",
                        fontFamily = NetzMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                    )
                    val meta = buildString {
                        if (currentItem.senderName.isNotBlank()) {
                            append(currentItem.senderName)
                        }
                        if (currentItem.dateEpochSec > 0) {
                            if (isNotEmpty()) append(" • ")
                            append(formatGalleryDate(currentItem.dateEpochSec))
                        }
                    }
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(
                    enabled = !isSaving && currentFileState.hasUsableLocalFile,
                    onClick = {
                        val localPath = currentFileState.localPath ?: return@IconButton
                        isSaving = true
                        scope.launch {
                            val result = saveMediaToDevice(
                                context = context,
                                localPath = localPath,
                                kind = currentItem.kind,
                            )
                            isSaving = false
                            val message = when (result) {
                                is AppResult.Success -> "Saved to gallery"
                                is AppResult.Error -> result.message
                            }
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = colors.neonMint,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Save",
                            tint = if (currentFileState.hasUsableLocalFile) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.4f)
                            },
                        )
                    }
                }

                IconButton(
                    enabled = currentFileState.hasUsableLocalFile,
                    onClick = {
                        val localPath = currentFileState.localPath ?: return@IconButton
                        val mimeType = resolveGalleryMimeType(localPath, currentItem.kind)
                        val result = MediaFileHelper.shareFile(context, localPath, mimeType)
                        if (result is AppResult.Error) {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share",
                        tint = if (currentFileState.hasUsableLocalFile) {
                            colors.neonMint
                        } else {
                            Color.White.copy(alpha = 0.4f)
                        },
                    )
                }
            }

            // Bottom caption bar
            if (currentItem.caption.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = currentItem.caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryPageContent(
    item: ChatMediaItem,
    isActive: Boolean,
    mediaRepository: MediaRepository,
) {
    val colors = NetzTheme.colors
    val fileState by mediaRepository.observeFile(item.file.fileId)
        .collectAsState(initial = item.file)

    LaunchedEffect(isActive, item.file.fileId, fileState.canBeDownloaded, fileState.isDownloaded, fileState.isDownloading) {
        if (isActive && fileState.canBeDownloaded && !fileState.isDownloaded && !fileState.isDownloading) {
            mediaRepository.downloadFile(item.file.fileId, priority = 32)
        }
    }

    val localFile = remember(fileState.localPath, fileState.isDownloaded) {
        fileState.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (localFile == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (fileState.totalSize > 0L && fileState.isDownloading) {
                    CircularProgressIndicator(
                        progress = { fileState.progress },
                        color = colors.emerald,
                        trackColor = Color.White.copy(alpha = 0.2f),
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
                Text(
                    text = if (fileState.isDownloading) "Loading media…" else "Preparing media…",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                )
            }
        } else {
            when (item.kind) {
                GalleryMediaKind.PHOTO -> ZoomableGalleryPhoto(
                    file = localFile,
                    contentDescription = item.caption.ifBlank { "Photo" },
                )
                GalleryMediaKind.VIDEO -> GalleryVideoPlayer(
                    file = localFile,
                    isActive = isActive,
                    isGif = false,
                )
                GalleryMediaKind.ANIMATION -> GalleryVideoPlayer(
                    file = localFile,
                    isActive = isActive,
                    isGif = true,
                )
            }
        }
    }
}

@Composable
private fun ZoomableGalleryPhoto(
    file: File,
    contentDescription: String,
) {
    val context = LocalContext.current
    var scale by remember(file.absolutePath) { mutableFloatStateOf(1f) }
    var offset by remember(file.absolutePath) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val imageRequest = remember(context, file) {
        ImageRequest.Builder(context)
            .data(file)
            .crossfade(true)
            .build()
    }

    fun clampOffset(target: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = (containerSize.width * (targetScale - 1f)) / 2f
        val maxY = (containerSize.height * (targetScale - 1f)) / 2f
        return Offset(
            x = target.x.coerceIn(-maxX, maxX),
            y = target.y.coerceIn(-maxY, maxY),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(file.absolutePath) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            offset = Offset.Zero
                        }
                    },
                )
            }
            .pointerInput(file.absolutePath) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.size
                        if (pointerCount > 1 || scale > 1.01f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            val newOffset = clampOffset(offset + panChange, newScale)
                            if (newScale != scale || newOffset != offset) {
                                scale = newScale
                                offset = newOffset
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}

private fun androidx.compose.ui.input.pointer.PointerInputChange.positionChanged(): Boolean {
    return position != previousPosition
}

@OptIn(UnstableApi::class)
@Composable
private fun GalleryVideoPlayer(
    file: File,
    isActive: Boolean,
    isGif: Boolean,
) {
    val context = LocalContext.current
    if (!isActive) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        return
    }

    val exoPlayer = remember(file.absolutePath, isGif) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(file.toUri()))
            repeatMode = if (isGif) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
            volume = if (isGif) 0f else 1f
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = !isGif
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
}

private suspend fun saveMediaToDevice(
    context: Context,
    localPath: String,
    kind: GalleryMediaKind,
): AppResult<Unit> = withContext(Dispatchers.IO) {
    val sourceFile = File(localPath)
    if (!sourceFile.exists() || !sourceFile.canRead()) {
        return@withContext AppResult.Error(message = "File is missing or cannot be read")
    }

    val mimeType = resolveGalleryMimeType(localPath, kind)
    val extension = sourceFile.extension.lowercase(Locale.ROOT).ifBlank {
        when (kind) {
            GalleryMediaKind.PHOTO -> "jpg"
            GalleryMediaKind.VIDEO, GalleryMediaKind.ANIMATION -> "mp4"
        }
    }
    val fileName = "Netzgram_${System.currentTimeMillis()}.$extension"

    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val (collectionUri, relativePath) = when {
                kind == GalleryMediaKind.PHOTO -> {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_PICTURES}/Netzgram"
                }
                mimeType.startsWith("video/") -> {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_MOVIES}/Netzgram"
                }
                else -> {
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI to
                        "${Environment.DIRECTORY_DOWNLOADS}/Netzgram"
                }
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val targetUri = resolver.insert(collectionUri, values)
                ?: return@withContext AppResult.Error(message = "Unable to create gallery entry")

            try {
                val outStream = resolver.openOutputStream(targetUri)
                    ?: throw IllegalStateException("Failed to open output stream")
                outStream.use { output ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(output)
                    }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(targetUri, values, null, null)
                AppResult.Success(Unit)
            } catch (t: Throwable) {
                runCatching { resolver.delete(targetUri, null, null) }
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val baseDir = when (kind) {
                GalleryMediaKind.PHOTO -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                GalleryMediaKind.VIDEO -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                GalleryMediaKind.ANIMATION -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            }
            val targetDir = File(baseDir, "Netzgram").apply { if (!exists()) mkdirs() }
            val destFile = File(targetDir, fileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf(mimeType),
                null,
            )
            AppResult.Success(Unit)
        }
    } catch (t: Throwable) {
        AppResult.Error(
            message = t.message?.takeIf { it.isNotBlank() } ?: "Failed to save media",
            cause = t,
        )
    }
}

private fun resolveGalleryMimeType(localPath: String, kind: GalleryMediaKind): String {
    val ext = File(localPath).extension.lowercase(Locale.ROOT)
    val fromMap = ext.takeIf { it.isNotEmpty() }?.let {
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
    }
    return fromMap ?: when (kind) {
        GalleryMediaKind.PHOTO -> "image/jpeg"
        GalleryMediaKind.VIDEO, GalleryMediaKind.ANIMATION -> "video/mp4"
    }
}

private fun formatGalleryDate(epochSec: Int): String {
    val millis = epochSec.toLong() * 1000L
    val formatter = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
    return formatter.format(Date(millis))
}
