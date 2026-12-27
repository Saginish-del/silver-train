package com.netzgram.feature.media

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.StickerFormat
import com.netzgram.core.model.StickerItem
import com.netzgram.core.model.StickerPackDetail
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val StickerPackCancelScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private const val STICKER_SHEET_PREVIEW_PRIORITY = 14

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerPackBottomSheet(
    setId: Long,
    messageRepository: MessageRepository,
    mediaRepository: MediaRepository,
    onDismiss: () -> Unit,
    onStickerClick: ((StickerItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var packDetail by remember(setId) { mutableStateOf<StickerPackDetail?>(null) }
    var isLoading by remember(setId) { mutableStateOf(true) }
    var loadError by remember(setId) { mutableStateOf<String?>(null) }
    var actionError by remember(setId) { mutableStateOf<String?>(null) }
    var isUpdatingInstall by remember(setId) { mutableStateOf(false) }
    var reloadTrigger by remember(setId) { mutableIntStateOf(0) }

    LaunchedEffect(setId, reloadTrigger) {
        isLoading = true
        loadError = null
        actionError = null
        when (val result = messageRepository.getStickerSetDetail(setId)) {
            is AppResult.Success -> packDetail = result.data
            is AppResult.Error -> loadError = result.message.ifBlank { "Unable to load sticker set" }
        }
        isLoading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        scrimColor = colors.obsidianBg.copy(alpha = 0.68f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = colors.emerald,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = "Loading sticker pack…",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }

                loadError != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = loadError ?: "Failed to load sticker pack",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        OutlinedButton(
                            onClick = { reloadTrigger++ },
                            border = BorderStroke(1.dp, colors.border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = colors.neonMint,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Retry")
                        }
                    }
                }

                packDetail != null -> {
                    val detail = packDetail!!
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detail.title.ifBlank { detail.name.ifBlank { "Sticker Pack" } },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (detail.name.isNotBlank()) {
                                Text(
                                    text = "@${detail.name}",
                                    fontFamily = NetzMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(0.75.dp, colors.border),
                        ) {
                            val count = detail.stickers.size
                            Text(
                                text = "$count ${if (count == 1) "sticker" else "stickers"}",
                                fontFamily = NetzMonoFontFamily,
                                fontSize = 11.sp,
                                color = colors.neonMint,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)

                    // 4-column sticker grid
                    if (detail.stickers.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "This sticker pack is empty",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 380.dp),
                        ) {
                            itemsIndexed(
                                items = detail.stickers,
                                key = { index, sticker -> "${detail.id}_${index}_${sticker.file.fileId}" },
                            ) { _, sticker ->
                                StickerPackGridItem(
                                    item = sticker,
                                    mediaRepository = mediaRepository,
                                    onClick = onStickerClick?.let { handler ->
                                        { handler(sticker) }
                                    },
                                )
                            }
                        }
                    }

                    if (!actionError.isNullOrBlank()) {
                        Text(
                            text = actionError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.danger,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }

                    HorizontalDivider(color = colors.border, thickness = 0.5.dp)

                    // Primary action button
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        val toggleInstalled: () -> Unit = {
                            if (!isUpdatingInstall) {
                                isUpdatingInstall = true
                                actionError = null
                                val targetInstalled = !detail.isInstalled
                                scope.launch {
                                    when (val result = messageRepository.changeStickerSetInstalled(detail.id, targetInstalled)) {
                                        is AppResult.Success -> {
                                            if (packDetail?.id == detail.id) {
                                                packDetail = packDetail?.copy(isInstalled = targetInstalled)
                                            }
                                        }
                                        is AppResult.Error -> {
                                            if (packDetail?.id == detail.id) {
                                                actionError = result.message.ifBlank {
                                                    if (targetInstalled) {
                                                        "Failed to add sticker set"
                                                    } else {
                                                        "Failed to remove sticker set"
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (packDetail?.id == detail.id) {
                                        isUpdatingInstall = false
                                    }
                                }
                            }
                        }

                        if (detail.isInstalled) {
                            OutlinedButton(
                                onClick = toggleInstalled,
                                enabled = !isUpdatingInstall,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.danger.copy(alpha = 0.1f),
                                    contentColor = colors.danger,
                                    disabledContentColor = colors.danger.copy(alpha = 0.5f),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                if (isUpdatingInstall) {
                                    CircularProgressIndicator(
                                        color = colors.danger,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Remove Sticker Set",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = toggleInstalled,
                                enabled = !isUpdatingInstall,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.emerald,
                                    contentColor = colors.obsidianBg,
                                    disabledContainerColor = colors.emeraldSubtle,
                                    disabledContentColor = colors.textMuted,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                if (isUpdatingInstall) {
                                    CircularProgressIndicator(
                                        color = colors.obsidianBg,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Add Sticker Set",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerPackGridItem(
    item: StickerItem,
    mediaRepository: MediaRepository,
    onClick: (() -> Unit)?,
) {
    val context = LocalContext.current
    val colors = NetzTheme.colors

    // For TGS/WEBM never feed raw animated binary to Coil; only fetch raster thumbnails or WEBP.
    val previewTarget = when (item.format) {
        StickerFormat.WEBP -> item.thumbnail ?: item.file
        StickerFormat.WEBM, StickerFormat.TGS, StickerFormat.UNKNOWN -> item.thumbnail
    }
    val fileState = previewTarget?.let { target ->
        mediaRepository.observeFile(target.fileId).collectAsState(initial = target).value
    }
    val latestDownloaded by rememberUpdatedState(fileState?.isDownloaded == true)

    LaunchedEffect(previewTarget?.fileId, fileState?.canBeDownloaded, fileState?.isDownloaded, fileState?.isDownloading) {
        val target = previewTarget ?: return@LaunchedEffect
        val state = fileState ?: return@LaunchedEffect
        if (state.canBeDownloaded && !state.isDownloaded && !state.isDownloading) {
            mediaRepository.downloadFile(target.fileId, priority = STICKER_SHEET_PREVIEW_PRIORITY)
        }
    }

    DisposableEffect(previewTarget?.fileId, mediaRepository) {
        onDispose {
            val targetId = previewTarget?.fileId
            if (targetId != null && !latestDownloaded) {
                StickerPackCancelScope.launch { mediaRepository.cancelDownload(targetId) }
            }
        }
    }

    val localFile = remember(fileState?.localPath, fileState?.isDownloaded) {
        fileState?.localPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }

    val imageRequest = remember(context, localFile) {
        localFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .build()
        }
    }

    val formatBadge = when (item.format) {
        StickerFormat.TGS -> "TGS"
        StickerFormat.WEBM -> "WEBM"
        StickerFormat.WEBP, StickerFormat.UNKNOWN -> null
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated.copy(alpha = 0.7f))
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = item.emoji.ifBlank { "Sticker" },
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = item.emoji.ifBlank { "✨" },
                fontSize = 30.sp,
                textAlign = TextAlign.Center,
            )
        }

        if (formatBadge != null) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = colors.obsidianBg.copy(alpha = 0.8f),
                border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.45f)),
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Text(
                    text = formatBadge,
                    fontFamily = NetzMonoFontFamily,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.neonMint,
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }
    }
}
