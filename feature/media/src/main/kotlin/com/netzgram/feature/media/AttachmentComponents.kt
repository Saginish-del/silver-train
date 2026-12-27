package com.netzgram.feature.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzShimmerBox
import com.netzgram.core.designsystem.NetzSquircleIcon
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.model.DocumentAttachment
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MediaType
import com.netzgram.core.model.PendingAttachment
import com.netzgram.core.model.PhotoAttachment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val AttachmentCancelScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@Composable
fun PhotoMessageContent(
    photo: PhotoAttachment,
    mediaRepository: MediaRepository,
    onOpenFullScreen: (PhotoAttachment, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fileState by mediaRepository.observeFile(photo.file.fileId).collectAsState(initial = photo.file)
    var userCancelled by remember(photo.file.fileId) { mutableStateOf(false) }

    val latestIsDownloaded by rememberUpdatedState(fileState.isDownloaded)
    val latestIsDownloading by rememberUpdatedState(fileState.isDownloading)

    LaunchedEffect(photo.file.fileId, fileState.canBeDownloaded, fileState.isDownloaded, fileState.isDownloading) {
        if (!userCancelled && fileState.canBeDownloaded && !fileState.isDownloaded && !fileState.isDownloading) {
            mediaRepository.downloadFile(photo.file.fileId)
        }
    }

    DisposableEffect(photo.file.fileId, mediaRepository) {
        onDispose {
            if (!latestIsDownloaded && latestIsDownloading) {
                AttachmentCancelScope.launch {
                    mediaRepository.cancelDownload(photo.file.fileId)
                }
            }
        }
    }

    val localFile = remember(fileState.localPath, fileState.isDownloaded) {
        fileState.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val thumbFile = remember(photo.thumbnailPath) {
        photo.thumbnailPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val needsMiniPreview = (localFile == null || !fileState.isDownloaded) && thumbFile == null
    val miniBitmap: ImageBitmap? = remember(photo.file.fileId, photo.minithumbnailBytes) {
        val bytes = photo.minithumbnailBytes ?: return@remember null
        if (bytes.isEmpty()) return@remember null
        runCatching {
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
        }.getOrNull()
    }

    val localImageRequest = remember(context, localFile) {
        localFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .allowRgb565(true)
                .build()
        }
    }

    val thumbImageRequest = remember(context, thumbFile) {
        thumbFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .allowRgb565(true)
                .build()
        }
    }

    val aspectRatio = remember(photo.width, photo.height) {
        if (photo.width > 0 && photo.height > 0) {
            (photo.width.toFloat() / photo.height.toFloat()).coerceIn(0.55f, 1.85f)
        } else {
            4f / 3f
        }
    }

    Column(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(0.75.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clip(RoundedCornerShape(14.dp))
                .netzPressScale()
                .clickable {
                    if (localFile != null && fileState.isDownloaded) {
                        onOpenFullScreen(photo, localFile.absolutePath)
                    } else if (!fileState.isDownloading && fileState.canBeDownloaded) {
                        userCancelled = false
                        scope.launch { mediaRepository.downloadFile(photo.file.fileId) }
                    } else {
                        onOpenFullScreen(photo, localFile?.absolutePath)
                    }
                },
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    localImageRequest != null && fileState.isDownloaded -> {
                        AsyncImage(
                            model = localImageRequest,
                            contentDescription = photo.caption.ifBlank { "Фотография" },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    thumbImageRequest != null -> {
                        AsyncImage(
                            model = thumbImageRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    needsMiniPreview && miniBitmap != null -> {
                        Image(
                            bitmap = miniBitmap,
                            contentDescription = null,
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

                if (localFile == null || !fileState.isDownloaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (fileState.isDownloading) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .netzPressScale(scale = 0.92f)
                                    .background(colors.obsidianBg.copy(alpha = 0.85f))
                                    .clickable {
                                        userCancelled = true
                                        scope.launch { mediaRepository.cancelDownload(photo.file.fileId) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (fileState.totalSize > 0L) {
                                    CircularProgressIndicator(
                                        progress = { fileState.progress },
                                        color = colors.emerald,
                                        trackColor = colors.surfaceHighlight,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(44.dp),
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        color = colors.emerald,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(44.dp),
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Отменить загрузку",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else if (fileState.canBeDownloaded) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .netzPressScale(scale = 0.92f)
                                    .background(colors.obsidianBg.copy(alpha = 0.85f))
                                    .clickable {
                                        userCancelled = false
                                        scope.launch { mediaRepository.downloadFile(photo.file.fileId) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Скачать фото",
                                    tint = colors.neonMint,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }

                    if (fileState.totalSize > 0L) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.obsidianBg.copy(alpha = 0.78f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp),
                        ) {
                            Text(
                                text = NetzRussianFormat.formatBytes(fileState.totalSize),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }

        if (photo.caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = photo.caption,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
    }
}

@Composable
fun DocumentMessageContent(
    document: DocumentAttachment,
    mediaRepository: MediaRepository,
    onOpenDocument: (localPath: String, mimeType: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val scope = rememberCoroutineScope()
    val fileState by mediaRepository.observeFile(document.file.fileId).collectAsState(initial = document.file)

    val localFile = remember(fileState.localPath, fileState.isDownloaded) {
        fileState.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }
    val isReady = fileState.isDownloaded && localFile != null

    Column(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, if (isReady) colors.emerald.copy(alpha = 0.35f) else colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .netzPressScale()
                .clickable {
                    when {
                        isReady && localFile != null -> {
                            onOpenDocument(localFile.absolutePath, document.mimeType)
                        }
                        fileState.isDownloading -> {
                            scope.launch { mediaRepository.cancelDownload(document.file.fileId) }
                        }
                        fileState.canBeDownloaded -> {
                            scope.launch { mediaRepository.downloadFile(document.file.fileId) }
                        }
                    }
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    fileState.isDownloading -> {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceHighlight),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (fileState.totalSize > 0L) {
                                CircularProgressIndicator(
                                    progress = { fileState.progress },
                                    color = colors.emerald,
                                    trackColor = colors.surface,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(36.dp),
                                )
                            } else {
                                CircularProgressIndicator(
                                    color = colors.emerald,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Отменить загрузку",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    isReady -> {
                        NetzSquircleIcon(
                            icon = iconForMimeType(document.mimeType, document.fileName),
                            tint = colors.neonMint,
                            containerColor = colors.emeraldSubtle,
                            borderColor = colors.emerald.copy(alpha = 0.28f),
                            size = 44.dp,
                            iconSize = 22.dp,
                            cornerRadius = 13.dp,
                        )
                    }
                    else -> {
                        NetzSquircleIcon(
                            icon = Icons.Rounded.Download,
                            tint = colors.emerald,
                            containerColor = colors.surfaceHighlight,
                            borderColor = colors.border,
                            size = 44.dp,
                            iconSize = 22.dp,
                            cornerRadius = 13.dp,
                            contentDescription = "Скачать документ",
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.fileName.ifBlank { "Документ" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val sizeText = NetzRussianFormat.formatBytes(fileState.totalSize)
                    val statusText = when {
                        fileState.isDownloading && fileState.totalSize > 0L -> {
                            val pct = (fileState.progress * 100).toInt()
                            "$sizeText • Загрузка $pct%"
                        }
                        fileState.isDownloading -> "$sizeText • Загрузка…"
                        isReady -> "$sizeText • Нажмите, чтобы открыть"
                        fileState.canBeDownloaded -> "$sizeText • Нажмите, чтобы скачать"
                        else -> sizeText
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isReady) colors.emerald else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isReady && localFile != null) {
                    IconButton(
                        onClick = { onOpenDocument(localFile.absolutePath, document.mimeType) },
                        modifier = Modifier
                            .size(32.dp)
                            .netzPressScale(scale = 0.9f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = "Открыть документ",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (document.caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = document.caption,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPreviewBottomSheet(
    attachment: PendingAttachment,
    initialCaption: String = "",
    onSend: (PendingAttachment, caption: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var caption by remember(attachment.localPath) { mutableStateOf(initialCaption) }

    val isImagePreview = attachment.type == MediaType.PHOTO ||
        attachment.type == MediaType.ANIMATION ||
        attachment.mimeType.startsWith("image/", ignoreCase = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = if (isImagePreview) "Отправить фото" else "Отправить документ",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            NetzHairlineDivider()
            Spacer(modifier = Modifier.height(12.dp))

            val localFile = remember(attachment.localPath) { File(attachment.localPath) }
            if (isImagePreview && localFile.exists()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.obsidianBg,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 280.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AsyncImage(
                            model = localFile,
                            contentDescription = attachment.fileName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.obsidianBg.copy(alpha = 0.78f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp),
                        ) {
                            val dims = if (attachment.width > 0 && attachment.height > 0) {
                                "${attachment.width}×${attachment.height} • "
                            } else {
                                ""
                            }
                            Text(
                                text = "$dims${NetzRussianFormat.formatBytes(attachment.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NetzSquircleIcon(
                            icon = iconForMimeType(attachment.mimeType, attachment.fileName),
                            tint = colors.neonMint,
                            containerColor = colors.emeraldSubtle,
                            borderColor = colors.emerald.copy(alpha = 0.28f),
                            size = 48.dp,
                            iconSize = 24.dp,
                            cornerRadius = 14.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = attachment.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${NetzRussianFormat.formatBytes(attachment.sizeBytes)} • ${attachment.mimeType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                placeholder = { Text(text = "Добавить подпись…", color = colors.textMuted) },
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.emerald,
                    unfocusedBorderColor = colors.border,
                    focusedContainerColor = colors.surfaceElevated,
                    unfocusedContainerColor = colors.surfaceElevated,
                    cursorColor = colors.neonMint,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .netzPressScale(),
                ) {
                    Text(text = "Отмена")
                }
                Button(
                    onClick = { onSend(attachment, caption.trim()) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.emerald,
                        contentColor = Color(0xFF031A12),
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .netzPressScale(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Отправить",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

private fun iconForMimeType(mimeType: String, fileName: String): ImageVector {
    val mime = mimeType.lowercase(Locale.ROOT)
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        mime == "application/pdf" || ext == "pdf" -> Icons.Rounded.PictureAsPdf
        mime.startsWith("image/") -> Icons.Rounded.Image
        mime.startsWith("video/") -> Icons.Rounded.VideoFile
        mime.startsWith("audio/") -> Icons.Rounded.AudioFile
        mime.contains("zip") || mime.contains("rar") || mime.contains("tar") ||
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Rounded.FolderZip
        mime.startsWith("text/") || ext in setOf("txt", "md", "json", "csv", "doc", "docx") ->
            Icons.Rounded.Description
        else -> Icons.Rounded.InsertDriveFile
    }
}
