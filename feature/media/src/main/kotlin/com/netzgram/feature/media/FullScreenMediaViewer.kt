package com.netzgram.feature.media

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzShimmerBox
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun FullScreenMediaViewer(
    localPath: String?,
    fileId: Int,
    caption: String,
    mediaRepository: MediaRepository,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val initialMedia = remember(fileId, localPath) {
        MediaFile(
            fileId = fileId,
            localPath = localPath,
            isDownloaded = !localPath.isNullOrBlank(),
        )
    }
    val fileState by if (fileId > 0) {
        mediaRepository.observeFile(fileId).collectAsState(initial = initialMedia)
    } else {
        remember(initialMedia) { mutableStateOf(initialMedia) }
    }

    val effectivePath = remember(fileState.localPath, localPath) {
        val candidate = fileState.localPath?.takeIf { it.isNotBlank() } ?: localPath
        candidate?.takeIf {
            val f = File(it)
            f.exists() && f.length() > 0L
        }
    }

    LaunchedEffect(fileId, effectivePath, fileState.canBeDownloaded, fileState.isDownloading) {
        if (fileId > 0 && effectivePath == null && fileState.canBeDownloaded && !fileState.isDownloading) {
            mediaRepository.downloadFile(fileId, priority = 32)
        }
    }

    val scale = remember { Animatable(1f) }
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var showBars by remember { mutableStateOf(true) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val animatedProgress by animateFloatAsState(
        targetValue = fileState.progress.coerceIn(0f, 1f),
        animationSpec = NetzMotion.SmoothFloatSpec,
        label = "media_download_progress",
    )

    val downloadPercent = (fileState.progress.coerceIn(0f, 1f) * 100).toInt()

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
                .background(Color.Black)
                .onSizeChanged { containerSize = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { showBars = !showBars },
                        onDoubleTap = { tapOffset ->
                            coroutineScope.launch {
                                if (scale.value > 1.05f) {
                                    launch {
                                        scale.animateTo(1f, NetzMotion.SmoothFloatSpec)
                                    }
                                    launch {
                                        offset.animateTo(Offset.Zero, NetzMotion.smoothSpring<Offset>())
                                    }
                                } else {
                                    val targetScale = 2.5f
                                    val centerX = containerSize.width / 2f
                                    val centerY = containerSize.height / 2f
                                    val rawOffset = Offset(
                                        x = (centerX - tapOffset.x) * (targetScale - 1f),
                                        y = (centerY - tapOffset.y) * (targetScale - 1f),
                                    )
                                    val clamped = clampOffset(rawOffset, containerSize, targetScale)
                                    launch {
                                        scale.animateTo(targetScale, NetzMotion.SmoothFloatSpec)
                                    }
                                    launch {
                                        offset.animateTo(clamped, NetzMotion.smoothSpring<Offset>())
                                    }
                                }
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        coroutineScope.launch {
                            val newScale = (scale.value * zoom).coerceIn(1f, 4f)
                            val newOffset = if (newScale > 1f) {
                                clampOffset(offset.value + pan, containerSize, newScale)
                            } else {
                                Offset.Zero
                            }
                            scale.snapTo(newScale)
                            offset.snapTo(newOffset)
                        }
                    }
                },
        ) {
            if (effectivePath != null) {
                AsyncImage(
                    model = File(effectivePath),
                    contentDescription = caption.ifBlank { "Изображение на весь экран" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale.value
                            scaleY = scale.value
                            translationX = offset.value.x
                            translationY = offset.value.y
                        },
                )
            } else {
                val isLoading = fileState.isDownloading || (fileId > 0 && fileState.canBeDownloaded)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isLoading) {
                        NetzShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f),
                            shape = RoundedCornerShape(16.dp),
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (fileState.totalSize > 0L) {
                                CircularProgressIndicator(
                                    progress = { animatedProgress },
                                    color = colors.emerald,
                                    trackColor = colors.surfaceHighlight,
                                    modifier = Modifier.size(48.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Загрузка $downloadPercent%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = NetzRussianFormat.formatBytes(fileState.totalSize),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                )
                            } else {
                                CircularProgressIndicator(
                                    color = colors.emerald,
                                    modifier = Modifier.size(48.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Загрузка медиафайла…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BrokenImage,
                                contentDescription = "Медиафайл недоступен",
                                tint = colors.textMuted,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Медиафайл недоступен",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showBars,
                enter = slideInVertically(
                    animationSpec = NetzMotion.SmoothIntOffsetSpec,
                    initialOffsetY = { -it },
                ) + fadeIn(animationSpec = NetzMotion.SmoothFloatSpec),
                exit = slideOutVertically(
                    animationSpec = NetzMotion.SnappyIntOffsetSpec,
                    targetOffsetY = { -it },
                ) + fadeOut(animationSpec = NetzMotion.SnappyFloatSpec),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.78f),
                                    Color.Black.copy(alpha = 0.35f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .statusBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.netzPressScale(scale = 0.9f),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Назад",
                                tint = Color.White,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Медиафайл",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            if (fileState.isDownloading && fileState.totalSize > 0L) {
                                Text(
                                    text = "Загрузка $downloadPercent%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.neonMint,
                                )
                            }
                        }
                        IconButton(
                            enabled = effectivePath != null,
                            modifier = Modifier.netzPressScale(
                                scale = 0.9f,
                                enabled = effectivePath != null,
                            ),
                            onClick = {
                                effectivePath?.let { path ->
                                    val result = MediaFileHelper.shareFile(context, path, "image/*")
                                    if (result is AppResult.Error) {
                                        Toast.makeText(
                                            context,
                                            result.message.ifBlank { "Не удалось поделиться файлом" },
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Поделиться",
                                tint = if (effectivePath != null) Color.White else Color.White.copy(alpha = 0.35f),
                            )
                        }
                    }

                    if (fileState.isDownloading) {
                        if (fileState.totalSize > 0L) {
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = colors.emerald,
                                trackColor = Color.White.copy(alpha = 0.15f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp),
                            )
                        } else {
                            LinearProgressIndicator(
                                color = colors.emerald,
                                trackColor = Color.White.copy(alpha = 0.15f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp),
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showBars && caption.isNotBlank(),
                enter = slideInVertically(
                    animationSpec = NetzMotion.SmoothIntOffsetSpec,
                    initialOffsetY = { it },
                ) + fadeIn(animationSpec = NetzMotion.SmoothFloatSpec),
                exit = slideOutVertically(
                    animationSpec = NetzMotion.SnappyIntOffsetSpec,
                    targetOffsetY = { it },
                ) + fadeOut(animationSpec = NetzMotion.SnappyFloatSpec),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.65f),
                                    Color.Black.copy(alpha = 0.85f),
                                ),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }
        }
    }
}

private fun clampOffset(offset: Offset, containerSize: IntSize, scale: Float): Offset {
    if (containerSize.width <= 0 || containerSize.height <= 0 || scale <= 1f) return Offset.Zero
    val maxX = (containerSize.width * (scale - 1f)) / 2f
    val maxY = (containerSize.height * (scale - 1f)) / 2f
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}
