package com.netzgram.feature.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Forward
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.netzgram.core.designsystem.NetzAnimatedCounter
import com.netzgram.core.designsystem.NetzAvatar
import com.netzgram.core.designsystem.NetzCallCard
import com.netzgram.core.designsystem.NetzChatMessagesShimmer
import com.netzgram.core.designsystem.NetzContactCard
import com.netzgram.core.designsystem.NetzDiceCard
import com.netzgram.core.designsystem.NetzEmptyState
import com.netzgram.core.designsystem.NetzErrorBanner
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzLinkPreviewCard
import com.netzgram.core.designsystem.NetzLocationCard
import com.netzgram.core.designsystem.NetzMessageBubble
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzPollCard
import com.netzgram.core.designsystem.NetzRichText
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzServicePill
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.NetzTypingDots
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.designsystem.netzTranslucentBarColor
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.ChatKind
import com.netzgram.core.model.ChatMemberInfo
import com.netzgram.core.model.ChatMessage
import com.netzgram.core.model.ChatSummary
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.LinkPreviewInfo
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MediaType
import com.netzgram.core.model.MessageBody
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageReactionInfo
import com.netzgram.core.model.StickerFormat
import com.netzgram.core.model.TextSpan
import com.netzgram.core.model.UserPresence
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.toPlainText
import com.netzgram.core.model.toPreviewText
import com.netzgram.feature.media.AnimationMessageContent
import com.netzgram.feature.media.AudioMessageContent
import com.netzgram.feature.media.AudioPlaybackMetadataStore
import com.netzgram.feature.media.AudioTrackMeta
import com.netzgram.feature.media.DocumentMessageContent
import com.netzgram.feature.media.MediaFileHelper
import com.netzgram.feature.media.MediaGalleryViewer
import com.netzgram.feature.media.MediaPreviewBottomSheet
import com.netzgram.feature.media.PhotoMessageContent
import com.netzgram.feature.media.StickerGifEmojiDrawer
import com.netzgram.feature.media.StickerMessageContent
import com.netzgram.feature.media.StickerPackBottomSheet
import com.netzgram.feature.media.VideoMessageContent
import com.netzgram.feature.media.VideoNoteMessageContent
import com.netzgram.feature.media.VoiceMessageContent
import com.netzgram.feature.media.VoicePlayerManager
import com.netzgram.feature.media.VoiceRecordBar
import com.netzgram.feature.media.VoiceRecorderManager
import com.netzgram.feature.media.VoiceRecordingState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val QUICK_REACTION_EMOJIS = listOf("👍", "❤️", "🔥", "😂", "😮", "😢", "🎉", "⚡")
private val CHAT_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val CHAT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
private val CHAT_EXACT_TIMESTAMP_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss", Locale.getDefault())

private data class MessageActionEntry(
    val icon: ImageVector,
    val label: String,
    val tint: Color,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    mediaRepository: MediaRepository,
    onNavigateBack: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onChatDeleted: () -> Unit = {},
    onStopPlaybackForChat: (Long) -> Unit = {},
    initialTargetMessageId: Long? = null,
    onInitialTargetConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val availableChats by viewModel.availableChats.collectAsState()

    val listState = rememberLazyListState()
    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedActionGroupIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var deleteConfirmMessageIds by remember { mutableStateOf<List<Long>?>(null) }
    var revokeForAllChecked by remember { mutableStateOf(true) }
    var highlightedMessageId by remember { mutableStateOf<Long?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showStickerDrawer by remember { mutableStateOf(false) }
    var showSendOptionsMenu by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var activeStickerSetId by remember { mutableStateOf<Long?>(null) }
    var newMessagesWhileScrolledUp by remember { mutableIntStateOf(0) }

    val canSend = uiState.chat?.canSendMessages ?: (uiState.chat?.kind != ChatKind.CHANNEL)
    val isGroupChat = uiState.chat?.kind == ChatKind.BASIC_GROUP || uiState.chat?.kind == ChatKind.SUPERGROUP
    val timelineItems = uiState.timelineItems

    val voiceRecorder = remember(context) { VoiceRecorderManager(context) }
    val recordingState by voiceRecorder.state.collectAsState()

    DisposableEffect(voiceRecorder) {
        onDispose {
            voiceRecorder.cancelRecording()
        }
    }

    LaunchedEffect(canSend, recordingState.isRecording) {
        if (!canSend || recordingState.isRecording) {
            showStickerDrawer = false
            showSendOptionsMenu = false
        }
    }

    LaunchedEffect(canSend, uiState.editingMessage, uiState.composerText) {
        if (!canSend || uiState.editingMessage != null || uiState.composerText.isBlank()) {
            showSendOptionsMenu = false
            showScheduleDialog = false
        }
    }

    // Back gesture closes sticker drawer, selection mode, or search bar first
    BackHandler(enabled = showStickerDrawer || uiState.isSelectionMode || uiState.searchState.isActive) {
        when {
            showStickerDrawer -> showStickerDrawer = false
            uiState.isSelectionMode -> viewModel.clearSelection()
            uiState.searchState.isActive -> viewModel.closeSearch()
        }
    }

    // Navigate back to chat list once chat is deleted or left
    LaunchedEffect(uiState.chatDeleted) {
        if (uiState.chatDeleted) {
            onChatDeleted()
        }
    }

    // Toast feedback from ViewModel
    LaunchedEffect(uiState.toastMessage) {
        val msg = uiState.toastMessage
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    LaunchedEffect(initialTargetMessageId) {
        if (initialTargetMessageId != null && initialTargetMessageId != 0L) {
            viewModel.jumpToMessage(initialTargetMessageId, highlight = true)
            onInitialTargetConsumed()
        }
    }

    // Voice autoplay next message (honors appearance.disableNextVoiceAutoplay)
    val latestMessages by rememberUpdatedState(uiState.messages)
    val disableNextVoiceAutoplay by rememberUpdatedState(uiState.appearance.disableNextVoiceAutoplay)
    DisposableEffect(mediaRepository) {
        val completionHandler: (Long) -> Unit = { completedMsgId ->
            if (!disableNextVoiceAutoplay) {
                val msgs = latestMessages
                val completedIndex = msgs.indexOfFirst { it.id == completedMsgId }
                if (completedIndex >= 0) {
                    val nextVoiceMsg = msgs.drop(completedIndex + 1).firstOrNull { it.body is MessageBody.Voice }
                    val nextVoiceBody = nextVoiceMsg?.body as? MessageBody.Voice
                    if (nextVoiceMsg != null && nextVoiceBody != null) {
                        scope.launch {
                            val localPath = nextVoiceBody.file.localPath
                                ?.takeIf { nextVoiceBody.file.hasUsableLocalFile && File(it).exists() }
                                ?: mediaRepository.getLocalPathIfReady(nextVoiceBody.file.fileId)
                                    ?.takeIf { File(it).exists() }
                                ?: when (val dl = mediaRepository.downloadFile(nextVoiceBody.file.fileId, priority = 32)) {
                                    is AppResult.Success -> dl.data.localPath?.takeIf { File(it).exists() }
                                    is AppResult.Error -> null
                                }
                            if (!localPath.isNullOrBlank()) {
                                AudioPlaybackMetadataStore.updateWithSource(
                                    meta = AudioTrackMeta(
                                        messageId = nextVoiceMsg.id,
                                        title = "Голосовое сообщение",
                                        subtitle = "",
                                        isMusic = false,
                                        chatId = nextVoiceMsg.chatId,
                                    ),
                                    fileId = nextVoiceBody.file.fileId,
                                    localPath = localPath,
                                    fallbackDurationSec = nextVoiceBody.durationSec,
                                )
                                VoicePlayerManager.togglePlayPause(
                                    messageId = nextVoiceMsg.id,
                                    fileId = nextVoiceBody.file.fileId,
                                    localPath = localPath,
                                    fallbackDurationSec = nextVoiceBody.durationSec,
                                )
                            }
                        }
                    }
                }
            }
        }
        VoicePlayerManager.onTrackCompleted = completionHandler
        onDispose {
            if (VoicePlayerManager.onTrackCompleted === completionHandler) {
                VoicePlayerManager.onTrackCompleted = null
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            when (val result = voiceRecorder.startRecording()) {
                is AppResult.Success -> Unit
                is AppResult.Error -> {
                    Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            Toast.makeText(context, "Нужен доступ к микрофону для записи голосовых", Toast.LENGTH_SHORT).show()
        }
    }

    val startVoiceRecording: () -> Unit = remember(context, voiceRecorder, audioPermissionLauncher) {
        {
            showStickerDrawer = false
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                when (val result = voiceRecorder.startRecording()) {
                    is AppResult.Success -> Unit
                    is AppResult.Error -> {
                        Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val isScrolledUp by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 2
        }
    }

    val floatingDateLabel by remember(timelineItems) {
        derivedStateOf {
            val topVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
                ?: return@derivedStateOf ""
            timelineItems.getOrNull(topVisibleIndex)?.dateLabel.orEmpty()
        }
    }
    var showFloatingDate by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            showFloatingDate = true
        } else {
            delay(1500L)
            showFloatingDate = false
        }
    }

    LaunchedEffect(isScrolledUp) {
        if (!isScrolledUp) {
            newMessagesWhileScrolledUp = 0
        }
    }

    // Track incoming new messages for auto-scroll or FAB badge counter
    val newestMessageId = uiState.messages.lastOrNull()?.id
    var previousNewestId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(newestMessageId, uiState.messages.size) {
        val prevId = previousNewestId
        if (newestMessageId != null && prevId != null && newestMessageId != prevId) {
            val prevIndex = uiState.messages.indexOfLast { it.id == prevId }
            val addedCount = if (prevIndex >= 0) {
                (uiState.messages.lastIndex - prevIndex).coerceAtLeast(1)
            } else {
                1
            }
            if (listState.firstVisibleItemIndex <= 3) {
                newMessagesWhileScrolledUp = 0
                listState.animateScrollToItem(0)
            } else {
                newMessagesWhileScrolledUp += addedCount
            }
        }
        previousNewestId = newestMessageId
    }

    // Handle programmatic scroll requests (search match, pinned banner, reply tap, jump to first)
    LaunchedEffect(uiState.pendingScrollRequest, timelineItems) {
        val request = uiState.pendingScrollRequest ?: return@LaunchedEffect
        val targetIndex = timelineItems.indexOfFirst { item ->
            when (item) {
                is ChatTimelineItem.MessageRow -> item.message.id == request.targetMessageId
                is ChatTimelineItem.AlbumRow -> item.messages.any { it.id == request.targetMessageId }
                is ChatTimelineItem.DateDivider -> false
            }
        }
        if (targetIndex >= 0) {
            listState.animateScrollToItem(targetIndex)
            if (request.highlight) {
                highlightedMessageId = request.targetMessageId
            }
            viewModel.consumeScrollRequest(request.token)
        } else if (request.fallbackToOldest && timelineItems.isNotEmpty()) {
            listState.animateScrollToItem(timelineItems.lastIndex)
            viewModel.consumeScrollRequest(request.token)
        }
    }

    // Auto-pagination upward when approaching top of reversed list
    LaunchedEffect(listState, timelineItems.size) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = listState.layoutInfo.totalItemsCount
            lastVisible to total
        }
            .distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (total > 0 && lastVisible >= total - 5) {
                    viewModel.loadOlderMessages()
                }
            }
    }

    // Mark incoming visible messages as read (supports both MessageRow and AlbumRow)
    LaunchedEffect(listState, timelineItems) {
        snapshotFlow {
            buildList {
                listState.layoutInfo.visibleItemsInfo.forEach { info ->
                    when (val item = timelineItems.getOrNull(info.index)) {
                        is ChatTimelineItem.MessageRow -> {
                            val msg = item.message
                            if (!msg.isOutgoing && msg.id > 0L) add(msg.id)
                        }
                        is ChatTimelineItem.AlbumRow -> {
                            item.messages.forEach { msg ->
                                if (!msg.isOutgoing && msg.id > 0L) add(msg.id)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
            .distinctUntilChanged()
            .collect { visibleIncomingIds ->
                if (visibleIncomingIds.isNotEmpty()) {
                    viewModel.markMessagesRead(visibleIncomingIds)
                }
            }
    }

    // Clear highlight flash
    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            delay(1400L)
            highlightedMessageId = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = MediaFileHelper.copyUriToCache(context, uri, MediaType.PHOTO)) {
                    is AppResult.Success -> viewModel.setPendingAttachment(result.data)
                    is AppResult.Error -> viewModel.setError(result.message)
                }
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = MediaFileHelper.copyUriToCache(context, uri, MediaType.DOCUMENT)) {
                    is AppResult.Success -> viewModel.setPendingAttachment(result.data)
                    is AppResult.Error -> viewModel.setError(result.message)
                }
            }
        }
    }

    val onOpenGalleryStable: (Long) -> Unit = remember(viewModel) {
        { messageId -> viewModel.openMediaGallery(messageId) }
    }
    val onOpenStickerPackStable: (Long) -> Unit = remember {
        { setId ->
            if (setId != 0L) {
                activeStickerSetId = setId
            }
        }
    }
    val onOpenDocumentStable: (String, String) -> Unit = remember(context) {
        { localPath, mimeType ->
            val res = MediaFileHelper.openDocumentExternally(context, localPath, mimeType)
            if (res is AppResult.Error) {
                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val onReplyClickStable: (Long) -> Unit = remember(viewModel) {
        { targetId -> viewModel.jumpToMessage(targetId, highlight = true) }
    }
    val onMentionClickStable: (String) -> Unit = remember(context) {
        { mention ->
            copyTextToClipboard(context, "Упоминание", mention)
            Toast.makeText(context, "Скопировано: $mention", Toast.LENGTH_SHORT).show()
        }
    }
    val onHashtagClickStable: (String) -> Unit = remember(viewModel) {
        { hashtag -> viewModel.openSearch(initialQuery = hashtag) }
    }
    val onOpenUrlStable: (String) -> Unit = remember(context) {
        { rawUrl ->
            val trimmed = rawUrl.trim()
            if (trimmed.isNotEmpty()) {
                val lower = trimmed.lowercase(Locale.US)
                val isBlockedScheme = lower.startsWith("javascript:") ||
                    lower.startsWith("file:") ||
                    lower.startsWith("content:")
                if (!isBlockedScheme) {
                    val targetUrl = if (
                        lower.startsWith("http://") ||
                        lower.startsWith("https://") ||
                        lower.startsWith("tg:") ||
                        lower.startsWith("mailto:") ||
                        lower.startsWith("tel:")
                    ) {
                        trimmed
                    } else if ("://" in trimmed) {
                        null
                    } else {
                        "https://$trimmed"
                    }
                    if (targetUrl != null) {
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(targetUrl),
                        )
                        runCatching { context.startActivity(intent) }.onFailure {
                            Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "Неподдерживаемый формат ссылки", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
    val onVotePollStable: (Long, List<Int>) -> Unit = remember(viewModel) {
        { msgId, optionIds -> viewModel.votePoll(msgId, optionIds) }
    }
    val onRetractPollVoteStable: (Long) -> Unit = remember(viewModel) {
        { msgId -> viewModel.retractPollVote(msgId) }
    }

    val buildDoubleTapHandler: (ChatMessage) -> (() -> Unit)? = { msg ->
        if (uiState.isSelectionMode) {
            null
        } else {
            when (uiState.appearance.doubleTapAction) {
                DoubleTapAction.NONE -> null
                DoubleTapAction.REPLY -> if (canSend) {
                    { viewModel.startReply(msg) }
                } else {
                    null
                }
                DoubleTapAction.REACT -> {
                    {
                        val chosen = msg.reactions.any { it.emoji == "👍" && it.isChosen }
                        viewModel.toggleReaction(msg.id, "👍", chosen)
                    }
                }
                DoubleTapAction.TRANSLATE -> {
                    { viewModel.translateMessage(msg) }
                }
                DoubleTapAction.COPY -> {
                    val plain = msg.body.toPlainText().trim()
                    if (plain.isNotEmpty()) {
                        {
                            copyTextToClipboard(context, "Сообщение", plain)
                            Toast.makeText(context, "Скопировано в буфер обмена", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        null
                    }
                }
                DoubleTapAction.EDIT -> {
                    if (msg.canEdit && msg.body is MessageBody.Text) {
                        { viewModel.startEdit(msg) }
                    } else {
                        null
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidianBg),
    ) {
        when {
            uiState.isSelectionMode -> {
                SelectionTopBar(
                    selectedCount = uiState.selectedMessageIds.size,
                    onClose = viewModel::clearSelection,
                    onForward = {
                        viewModel.openForwardPicker(uiState.selectedMessageIds, hideSenderByDefault = false)
                    },
                    onForwardNoAuthor = {
                        viewModel.openForwardPicker(uiState.selectedMessageIds, hideSenderByDefault = true)
                    },
                    onCopyPlainText = {
                        val selectedIds = uiState.selectedMessageIds
                        val combined = uiState.messages
                            .filter { it.id in selectedIds }
                            .mapNotNull { it.body.toPlainText().trim().takeIf(String::isNotEmpty) }
                            .joinToString("\n\n")
                        if (combined.isNotBlank()) {
                            copyTextToClipboard(context, "Сообщения", combined)
                            Toast.makeText(
                                context,
                                "Скопировано: ${NetzRussianFormat.formatMessages(selectedIds.size)}",
                                Toast.LENGTH_SHORT,
                            ).show()
                            viewModel.clearSelection()
                        } else {
                            Toast.makeText(context, "Нет текста для копирования", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDelete = {
                        revokeForAllChecked = true
                        deleteConfirmMessageIds = uiState.selectedMessageIds.toList()
                    },
                )
            }
            uiState.searchState.isActive -> {
                InChatSearchBar(
                    searchState = uiState.searchState,
                    isGroupChat = isGroupChat,
                    onQueryChanged = viewModel::onSearchQueryChanged,
                    onClose = viewModel::closeSearch,
                    onPrevMatch = { viewModel.navigateSearchResult(+1) },
                    onNextMatch = { viewModel.navigateSearchResult(-1) },
                    onOpenMemberFilter = viewModel::openMemberFilterPicker,
                    onClearMemberFilter = viewModel::clearMemberFilter,
                )
            }
            else -> {
                ChatTopBar(
                    chat = uiState.chat,
                    peerUser = uiState.peerUser,
                    avatarPath = uiState.avatarPath,
                    isGroupChat = isGroupChat,
                    canSend = canSend,
                    isSavedMessages = uiState.isSavedMessages,
                    onNavigateBack = onNavigateBack,
                    onOpenProfile = onOpenProfile,
                    onOpenSearch = { viewModel.openSearch() },
                    onJumpToFirstMessage = viewModel::jumpToFirstMessage,
                    onMentionAll = viewModel::mentionAllGroupMembers,
                    onDeleteOrLeaveChat = viewModel::requestDeleteOrLeaveChat,
                )
            }
        }

        // Compact emerald Pinned Message banner
        val activePinned = uiState.activePinnedMessage
        AnimatedVisibility(
            visible = !uiState.isSelectionMode && !uiState.searchState.isActive && activePinned != null,
            enter = NetzMotion.panelEnter(),
            exit = NetzMotion.panelExit(),
        ) {
            if (activePinned != null) {
                PinnedMessageBanner(
                    message = activePinned,
                    currentIndex = uiState.currentPinnedIndex,
                    totalCount = uiState.pinnedMessages.size,
                    onClick = viewModel::onPinnedBannerClick,
                )
            }
        }

        // Instant Translation bar (controlled by Appearance -> Auto-Translate Chats)
        AnimatedVisibility(
            visible = uiState.appearance.autoTranslateChats &&
                !uiState.isTranslateBarDismissed &&
                !uiState.isSelectionMode &&
                !uiState.searchState.isActive &&
                uiState.hasTranslatableMessages,
            enter = NetzMotion.panelEnter(),
            exit = NetzMotion.panelExit(),
        ) {
            AutoTranslateChatBanner(
                isTranslating = uiState.isTranslatingChat,
                isTranslated = uiState.isChatTranslated,
                onTranslate = viewModel::translateChatMessages,
                onShowOriginal = viewModel::clearAllTranslations,
                onDismiss = viewModel::dismissTranslateBar,
            )
        }

        AnimatedVisibility(
            visible = !uiState.errorMessage.isNullOrBlank(),
            enter = NetzMotion.panelEnter(),
            exit = NetzMotion.panelExit(),
        ) {
            NetzErrorBanner(
                message = uiState.errorMessage.orEmpty(),
                onRetry = if (uiState.messages.isEmpty()) viewModel::retryInitialLoad else null,
                onDismiss = viewModel::clearError,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                uiState.isInitialLoading && timelineItems.isEmpty() -> {
                    NetzChatMessagesShimmer()
                }
                !uiState.isInitialLoading && timelineItems.isEmpty() -> {
                    NetzEmptyState(
                        icon = Icons.Rounded.Forum,
                        title = "Сообщений пока нет",
                        subtitle = "Начните общение в чате «${uiState.chat?.title ?: "этом чате"}».",
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        contentPadding = PaddingValues(vertical = 10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(
                            items = timelineItems,
                            key = { item -> item.key },
                            contentType = { item ->
                                when (item) {
                                    is ChatTimelineItem.DateDivider -> "date"
                                    is ChatTimelineItem.AlbumRow -> "album"
                                    is ChatTimelineItem.MessageRow -> item.message.body::class.simpleName ?: "msg"
                                }
                            },
                        ) { item ->
                            when (item) {
                                is ChatTimelineItem.DateDivider -> {
                                    DateHeaderPill(label = item.label)
                                }
                                is ChatTimelineItem.MessageRow -> {
                                    val message = item.message
                                    val isHighlighted = highlightedMessageId == message.id
                                    val isSelected = message.id in uiState.selectedMessageIds
                                    val isFrameless = (message.body as? MessageBody.Sticker)?.format == StickerFormat.WEBP
                                    val isMediaOverlayMeta = when (val b = message.body) {
                                        is MessageBody.Photo -> b.photo.caption.isBlank()
                                        is MessageBody.Video -> b.caption.isBlank()
                                        is MessageBody.Animation -> b.caption.isBlank()
                                        is MessageBody.VideoNote -> true
                                        else -> false
                                    }
                                    val isHighlightedForMenu = selectedMessageForActions?.id == message.id
                                    val highlightBg by animateColorAsState(
                                        targetValue = if (isHighlighted) {
                                            colors.emerald.copy(alpha = 0.2f)
                                        } else {
                                            Color.Transparent
                                        },
                                        label = "msg_highlight",
                                    )

                                    val onLongPress = remember(message, uiState.isSelectionMode) {
                                        {
                                            if (uiState.isSelectionMode) {
                                                viewModel.toggleSelection(listOf(message.id))
                                            } else {
                                                selectedActionGroupIds = listOf(message.id)
                                                selectedMessageForActions = message
                                            }
                                        }
                                    }
                                    val onDoubleTap = remember(
                                        message,
                                        uiState.appearance.doubleTapAction,
                                        uiState.isSelectionMode,
                                        canSend,
                                    ) {
                                        buildDoubleTapHandler(message)
                                    }
                                    val onReactionClick = remember(message.id, viewModel) {
                                        { reaction: MessageReactionInfo ->
                                            viewModel.toggleReaction(
                                                messageId = message.id,
                                                emoji = reaction.emoji,
                                                currentlyChosen = reaction.isChosen,
                                            )
                                        }
                                    }
                                    val onEditedClick: (() -> Unit)? = remember(message, viewModel) {
                                        if (message.isEdited) {
                                            { viewModel.openEditHistory(message) }
                                        } else {
                                            null
                                        }
                                    }
                                    val onSwipeToReply: (() -> Unit)? = remember(
                                        message,
                                        canSend,
                                        uiState.isSelectionMode,
                                        viewModel,
                                    ) {
                                        if (canSend && !uiState.isSelectionMode) {
                                            { viewModel.startReply(message) }
                                        } else {
                                            null
                                        }
                                    }
                                    val onCommentsClick: (() -> Unit)? = remember(message, viewModel) {
                                        if (message.canOpenComments || message.replyCount > 0) {
                                            { viewModel.openComments(message) }
                                        } else {
                                            null
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(highlightBg),
                                    ) {
                                        val bubble: @Composable (Modifier) -> Unit = { bubbleModifier ->
                                            NetzMessageBubble(
                                                isOutgoing = message.isOutgoing,
                                                senderName = if (item.showSenderHeader) message.senderName else null,
                                                timestampText = item.formattedTime,
                                                isEdited = message.isEdited,
                                                isDeletedRemotely = message.isDeletedRemotely,
                                                deliveryStatus = message.deliveryStatus,
                                                replyPreview = message.replyPreview,
                                                onReplyClick = onReplyClickStable,
                                                onLongPress = onLongPress,
                                                reactions = message.reactions,
                                                onReactionClick = onReactionClick,
                                                onEditedClick = onEditedClick,
                                                onSwipeToReply = onSwipeToReply,
                                                onDoubleTap = onDoubleTap,
                                                forwardSenderName = message.forwardSenderName,
                                                viewCount = message.viewCount,
                                                commentsCount = message.replyCount,
                                                canOpenComments = message.canOpenComments,
                                                onCommentsClick = onCommentsClick,
                                                isFrameless = isFrameless,
                                                isMediaOverlayMeta = isMediaOverlayMeta,
                                                groupPosition = item.groupPosition,
                                                isHighlightedForMenu = isHighlightedForMenu,
                                                isSelected = isSelected,
                                                modifier = bubbleModifier,
                                            ) {
                                                MessageBodyContent(
                                                    messageId = message.id,
                                                    chatId = message.chatId,
                                                    isOutgoing = message.isOutgoing,
                                                    body = message.body,
                                                    captionEntities = message.captionEntities,
                                                    mediaRepository = mediaRepository,
                                                    onOpenGallery = onOpenGalleryStable,
                                                    onOpenStickerPack = onOpenStickerPackStable,
                                                    onOpenDocument = onOpenDocumentStable,
                                                    onMentionClick = onMentionClickStable,
                                                    onHashtagClick = onHashtagClickStable,
                                                    onOpenUrl = onOpenUrlStable,
                                                    onVotePoll = onVotePollStable,
                                                    onRetractPollVote = onRetractPollVoteStable,
                                                    onLongPress = onLongPress,
                                                    onDoubleTap = onDoubleTap,
                                                )

                                                MessageTranslationSection(
                                                    isTranslating = message.id in uiState.translatingMessageIds,
                                                    translatedText = uiState.translations[message.id],
                                                    onDismiss = { viewModel.dismissTranslation(message.id) },
                                                )

                                                if (!message.sendErrorMessage.isNullOrBlank()) {
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = message.sendErrorMessage.orEmpty(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.danger,
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Bottom,
                                        ) {
                                            if (uiState.isSelectionMode) {
                                                SelectionCheckboxIndicator(
                                                    isSelected = isSelected,
                                                    modifier = Modifier
                                                        .padding(start = 10.dp, bottom = 10.dp),
                                                )
                                            }
                                            if (item.showSenderAvatar) {
                                                Spacer(modifier = Modifier.width(if (uiState.isSelectionMode) 6.dp else 10.dp))
                                                NetzAvatar(
                                                    title = message.senderName,
                                                    initials = remember(message.senderName) {
                                                        computeInitials(message.senderName)
                                                    },
                                                    avatarPath = uiState.senderAvatars[message.senderId],
                                                    size = 28.dp,
                                                    modifier = Modifier.padding(bottom = 4.dp),
                                                )
                                            } else if (isGroupChat && !message.isOutgoing && message.body !is MessageBody.Service) {
                                                Spacer(modifier = Modifier.width(if (uiState.isSelectionMode) 34.dp else 38.dp))
                                            }
                                            bubble(Modifier.weight(1f))
                                        }

                                        if (uiState.isSelectionMode) {
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .clickable {
                                                        viewModel.toggleSelection(listOf(message.id))
                                                    },
                                            )
                                        }
                                    }
                                }
                                is ChatTimelineItem.AlbumRow -> {
                                    val primary = item.primaryMessage
                                    val latest = item.latestMessage
                                    val albumIds = remember(item.messages) { item.messages.map { it.id } }
                                    val isHighlighted = item.messages.any { it.id == highlightedMessageId }
                                    val isSelected = item.messages.any { it.id in uiState.selectedMessageIds }
                                    val highlightBg by animateColorAsState(
                                        targetValue = if (isHighlighted) {
                                            colors.emerald.copy(alpha = 0.2f)
                                        } else {
                                            Color.Transparent
                                        },
                                        label = "album_highlight",
                                    )

                                    val captionSource = remember(item.messages) {
                                        item.messages.firstOrNull { extractMediaCaption(it.body).isNotBlank() }
                                    }
                                    val albumCaption = captionSource?.let { extractMediaCaption(it.body) }.orEmpty()
                                    val albumCaptionEntities = captionSource?.captionEntities ?: emptyList()
                                    val reactionsSource = remember(item.messages) {
                                        item.messages.firstOrNull { it.reactions.isNotEmpty() } ?: primary
                                    }
                                    val commentsSource = remember(item.messages) {
                                        item.messages.firstOrNull { it.canOpenComments || it.replyCount > 0 } ?: primary
                                    }
                                    val replyPreview = remember(item.messages) {
                                        item.messages.firstNotNullOfOrNull { it.replyPreview }
                                    }
                                    val forwardSenderName = remember(item.messages) {
                                        item.messages.firstNotNullOfOrNull { it.forwardSenderName }
                                    }
                                    val maxViews = remember(item.messages) {
                                        item.messages.maxOfOrNull { it.viewCount } ?: 0
                                    }
                                    val actionTarget = captionSource ?: primary

                                    val onLongPress = remember(actionTarget, albumIds, uiState.isSelectionMode) {
                                        {
                                            if (uiState.isSelectionMode) {
                                                viewModel.toggleSelection(albumIds)
                                            } else {
                                                selectedActionGroupIds = albumIds
                                                selectedMessageForActions = actionTarget
                                            }
                                        }
                                    }
                                    val onDoubleTap = remember(
                                        actionTarget,
                                        uiState.appearance.doubleTapAction,
                                        uiState.isSelectionMode,
                                        canSend,
                                    ) {
                                        buildDoubleTapHandler(actionTarget)
                                    }
                                    val onReactionClick = remember(reactionsSource.id, viewModel) {
                                        { reaction: MessageReactionInfo ->
                                            viewModel.toggleReaction(
                                                messageId = reactionsSource.id,
                                                emoji = reaction.emoji,
                                                currentlyChosen = reaction.isChosen,
                                            )
                                        }
                                    }
                                    val onSwipeToReply: (() -> Unit)? = remember(
                                        actionTarget,
                                        canSend,
                                        uiState.isSelectionMode,
                                        viewModel,
                                    ) {
                                        if (canSend && !uiState.isSelectionMode) {
                                            { viewModel.startReply(actionTarget) }
                                        } else {
                                            null
                                        }
                                    }
                                    val onCommentsClick: (() -> Unit)? = remember(commentsSource, viewModel) {
                                        if (commentsSource.canOpenComments || commentsSource.replyCount > 0) {
                                            { viewModel.openComments(commentsSource) }
                                        } else {
                                            null
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(highlightBg),
                                    ) {
                                        val bubble: @Composable (Modifier) -> Unit = { bubbleModifier ->
                                            NetzMessageBubble(
                                                isOutgoing = primary.isOutgoing,
                                                senderName = if (item.showSenderHeader) primary.senderName else null,
                                                timestampText = item.formattedTime,
                                                isEdited = item.messages.any { it.isEdited },
                                                isDeletedRemotely = item.messages.any { it.isDeletedRemotely },
                                                deliveryStatus = latest.deliveryStatus,
                                                replyPreview = replyPreview,
                                                onReplyClick = onReplyClickStable,
                                                onLongPress = onLongPress,
                                                reactions = reactionsSource.reactions,
                                                onReactionClick = onReactionClick,
                                                onEditedClick = if (actionTarget.isEdited) {
                                                    { viewModel.openEditHistory(actionTarget) }
                                                } else {
                                                    null
                                                },
                                                onSwipeToReply = onSwipeToReply,
                                                onDoubleTap = onDoubleTap,
                                                forwardSenderName = forwardSenderName,
                                                viewCount = maxViews,
                                                commentsCount = commentsSource.replyCount,
                                                canOpenComments = commentsSource.canOpenComments,
                                                onCommentsClick = onCommentsClick,
                                                isFrameless = false,
                                                isMediaOverlayMeta = albumCaption.isBlank(),
                                                groupPosition = item.groupPosition,
                                                isHighlightedForMenu = selectedMessageForActions?.id in albumIds,
                                                isSelected = isSelected,
                                                modifier = bubbleModifier,
                                            ) {
                                                AlbumGridContent(
                                                    messages = item.messages,
                                                    mediaRepository = mediaRepository,
                                                    onOpenGallery = onOpenGalleryStable,
                                                    onLongPress = onLongPress,
                                                    onDoubleTap = onDoubleTap,
                                                )

                                                if (albumCaption.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    NetzRichText(
                                                        text = albumCaption,
                                                        spans = albumCaptionEntities,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = colors.textPrimary,
                                                        onMentionClick = onMentionClickStable,
                                                        onHashtagClick = onHashtagClickStable,
                                                    )
                                                }

                                                MessageTranslationSection(
                                                    isTranslating = actionTarget.id in uiState.translatingMessageIds,
                                                    translatedText = uiState.translations[actionTarget.id],
                                                    onDismiss = { viewModel.dismissTranslation(actionTarget.id) },
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Bottom,
                                        ) {
                                            if (uiState.isSelectionMode) {
                                                SelectionCheckboxIndicator(
                                                    isSelected = isSelected,
                                                    modifier = Modifier
                                                        .padding(start = 10.dp, bottom = 10.dp),
                                                )
                                            }
                                            if (item.showSenderAvatar) {
                                                Spacer(modifier = Modifier.width(if (uiState.isSelectionMode) 6.dp else 10.dp))
                                                NetzAvatar(
                                                    title = primary.senderName,
                                                    initials = remember(primary.senderName) {
                                                        computeInitials(primary.senderName)
                                                    },
                                                    avatarPath = uiState.senderAvatars[primary.senderId],
                                                    size = 28.dp,
                                                    modifier = Modifier.padding(bottom = 4.dp),
                                                )
                                            } else if (isGroupChat && !primary.isOutgoing) {
                                                Spacer(modifier = Modifier.width(if (uiState.isSelectionMode) 34.dp else 38.dp))
                                            }
                                            bubble(Modifier.weight(1f))
                                        }

                                        if (uiState.isSelectionMode) {
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .clickable {
                                                        viewModel.toggleSelection(albumIds)
                                                    },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.isLoadingOlder) {
                            item(key = "loading_older_indicator", contentType = "loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                        color = colors.emerald,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating Date Header Pill (appears on scroll, fades after ~1.5s idle)
            androidx.compose.animation.AnimatedVisibility(
                visible = showFloatingDate && floatingDateLabel.isNotBlank() && timelineItems.isNotEmpty(),
                enter = fadeIn(tween(150)) + scaleIn(
                    initialScale = 0.92f,
                    animationSpec = NetzMotion.SmoothFloatSpec,
                ),
                exit = fadeOut(tween(260)) + scaleOut(
                    targetScale = 0.94f,
                    animationSpec = NetzMotion.SnappyFloatSpec,
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.obsidianBg.copy(alpha = 0.84f),
                    border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.75f)),
                    shadowElevation = 4.dp,
                ) {
                    Text(
                        text = floatingDateLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 5.dp),
                    )
                }
            }

            // Scroll to bottom FAB with New Messages Badge (↓ N)
            androidx.compose.animation.AnimatedVisibility(
                visible = isScrolledUp && timelineItems.isNotEmpty(),
                enter = NetzMotion.popEnter(),
                exit = NetzMotion.popExit(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 14.dp),
            ) {
                Box(contentAlignment = Alignment.TopCenter) {
                    Surface(
                        shape = CircleShape,
                        border = BorderStroke(0.75.dp, colors.emerald.copy(alpha = 0.7f)),
                        color = colors.surfaceElevated.copy(alpha = 0.96f),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .padding(top = if (newMessagesWhileScrolledUp > 0) 10.dp else 0.dp)
                            .netzPressScale(scale = 0.92f),
                    ) {
                        FloatingActionButton(
                            onClick = {
                                newMessagesWhileScrolledUp = 0
                                scope.launch { listState.animateScrollToItem(0) }
                            },
                            shape = CircleShape,
                            containerColor = Color.Transparent,
                            contentColor = colors.neonMint,
                            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Вниз",
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    if (newMessagesWhileScrolledUp > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.emerald,
                            border = BorderStroke(1.dp, colors.obsidianBg),
                            modifier = Modifier.offset(y = (-2).dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "↓",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = NetzMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                    ),
                                    color = Color(0xFF031A12),
                                )
                                NetzAnimatedCounter(
                                    count = newMessagesWhileScrolledUp,
                                    maxDisplay = 99,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = NetzMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                    ),
                                    color = Color(0xFF031A12),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (canSend) {
            val mentionQuery = uiState.activeMentionQuery
            AnimatedVisibility(
                visible = !recordingState.isRecording &&
                    uiState.editingMessage == null &&
                    isGroupChat &&
                    mentionQuery != null,
                enter = NetzMotion.panelEnter(),
                exit = NetzMotion.panelExit(),
            ) {
                if (mentionQuery != null) {
                    MentionAutocompletePanel(
                        members = uiState.mentionMembers,
                        query = mentionQuery,
                        onSelectMention = viewModel::selectMentionSuggestion,
                        onSelectAll = viewModel::selectMentionAll,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            val botCommandQuery = uiState.activeBotCommandQuery
            AnimatedVisibility(
                visible = !recordingState.isRecording &&
                    uiState.editingMessage == null &&
                    botCommandQuery != null &&
                    uiState.botCommands.isNotEmpty(),
                enter = NetzMotion.panelEnter(),
                exit = NetzMotion.panelExit(),
            ) {
                if (botCommandQuery != null && uiState.botCommands.isNotEmpty()) {
                    BotCommandsPanel(
                        commands = uiState.botCommands,
                        query = botCommandQuery,
                        onSelectCommand = viewModel::selectBotCommandSuggestion,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            ChatComposer(
                text = uiState.composerText,
                onTextChanged = viewModel::onComposerTextChanged,
                onSendClick = { viewModel.sendComposerMessage() },
                showSendOptionsMenu = showSendOptionsMenu,
                onOpenSendOptionsMenu = {
                    if (uiState.editingMessage == null && uiState.composerText.isNotBlank() && !uiState.isSending) {
                        showSendOptionsMenu = true
                    }
                },
                onDismissSendOptionsMenu = { showSendOptionsMenu = false },
                onSendSilent = {
                    viewModel.sendComposerMessage(disableNotification = true)
                },
                onOpenScheduleDialog = {
                    showScheduleDialog = true
                },
                replyTarget = uiState.replyTarget,
                onCancelReply = viewModel::clearReply,
                editingMessage = uiState.editingMessage,
                onCancelEdit = viewModel::clearEdit,
                isSending = uiState.isSending,
                recordingState = recordingState,
                onStartVoiceRecord = startVoiceRecording,
                onCancelVoiceRecord = { voiceRecorder.cancelRecording() },
                onSendVoiceRecord = {
                    when (val result = voiceRecorder.stopAndCollect()) {
                        is AppResult.Success -> {
                            viewModel.sendVoiceMessage(
                                localPath = result.data.localPath,
                                durationSec = result.data.durationSec,
                                waveform = result.data.waveform,
                            )
                        }
                        is AppResult.Error -> {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                showAttachMenu = showAttachMenu,
                onToggleAttachMenu = {
                    showStickerDrawer = false
                    showAttachMenu = !showAttachMenu
                },
                onDismissAttachMenu = { showAttachMenu = false },
                onPickPhoto = {
                    showAttachMenu = false
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onPickFile = {
                    showAttachMenu = false
                    documentPickerLauncher.launch(arrayOf("*/*"))
                },
                showStickerDrawer = showStickerDrawer,
                onToggleStickerDrawer = {
                    val nextOpen = !showStickerDrawer
                    if (nextOpen) {
                        keyboardController?.hide()
                    }
                    showStickerDrawer = nextOpen
                },
            )

            AnimatedVisibility(
                visible = showStickerDrawer && !recordingState.isRecording,
                enter = NetzMotion.panelEnter(),
                exit = NetzMotion.panelExit(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .navigationBarsPadding(),
                ) {
                    StickerGifEmojiDrawer(
                        messageRepository = viewModel.messageRepository,
                        mediaRepository = mediaRepository,
                        onSendSticker = { sticker ->
                            viewModel.sendSticker(sticker)
                            showStickerDrawer = false
                        },
                        onSendAnimation = { animation ->
                            viewModel.sendAnimation(animation)
                            showStickerDrawer = false
                        },
                        onInsertEmoji = { emoji ->
                            viewModel.insertEmoji(emoji)
                        },
                        onDismiss = { showStickerDrawer = false },
                    )
                }
            }
        } else {
            ReadOnlyChannelBar(
                isMuted = uiState.chat?.isMuted == true,
                onToggleMute = viewModel::toggleMute,
            )
        }
    }

    // Long-press message actions bottom sheet (supports compact 2-column grid + full list)
    selectedMessageForActions?.let { rawTarget ->
        val target = uiState.messages.find { it.id == rawTarget.id } ?: rawTarget
        val groupIds = selectedActionGroupIds.ifEmpty { listOf(target.id) }
        val isPinned = target.isPinned || target.id in uiState.pinnedMessageIds
        val plainText = target.body.toPlainText().trim()
        val copyableText = extractCopyableText(target.body)
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        val actionEntries = buildList {
            if (canSend) {
                add(
                    MessageActionEntry(
                        icon = Icons.AutoMirrored.Rounded.Reply,
                        label = "Ответить",
                        tint = colors.textPrimary,
                        onClick = {
                            viewModel.startReply(target)
                            selectedMessageForActions = null
                        },
                    ),
                )
            }
            if (copyableText.isNotBlank()) {
                add(
                    MessageActionEntry(
                        icon = Icons.Rounded.ContentCopy,
                        label = "Копировать",
                        tint = colors.textPrimary,
                        onClick = {
                            copyTextToClipboard(context, "Сообщение", copyableText)
                            Toast.makeText(context, "Скопировано в буфер обмена", Toast.LENGTH_SHORT).show()
                            selectedMessageForActions = null
                        },
                    ),
                )
            }
            if (plainText.isNotBlank()) {
                add(
                    MessageActionEntry(
                        icon = Icons.Rounded.Translate,
                        label = "Перевести",
                        tint = colors.emerald,
                        onClick = {
                            viewModel.translateMessage(target)
                            selectedMessageForActions = null
                        },
                    ),
                )
            }
            add(
                MessageActionEntry(
                    icon = Icons.Rounded.Forward,
                    label = "Переслать",
                    tint = colors.textPrimary,
                    onClick = {
                        viewModel.openForwardPicker(groupIds, hideSenderByDefault = false)
                        selectedMessageForActions = null
                    },
                ),
            )
            add(
                MessageActionEntry(
                    icon = Icons.Rounded.PushPin,
                    label = if (isPinned) "Открепить" else "Закрепить",
                    tint = colors.textPrimary,
                    onClick = {
                        if (isPinned) viewModel.unpinMessage(target.id) else viewModel.pinMessage(target.id)
                        selectedMessageForActions = null
                    },
                ),
            )
            add(
                MessageActionEntry(
                    icon = Icons.Rounded.SelectAll,
                    label = "Выбрать",
                    tint = colors.textPrimary,
                    onClick = {
                        viewModel.enterSelectionMode(groupIds)
                        selectedMessageForActions = null
                    },
                ),
            )
            if (target.canEdit && target.body is MessageBody.Text) {
                add(
                    MessageActionEntry(
                        icon = Icons.Rounded.Edit,
                        label = "Изменить",
                        tint = colors.textPrimary,
                        onClick = {
                            viewModel.startEdit(target)
                            selectedMessageForActions = null
                        },
                    ),
                )
            }
            if (target.isEdited) {
                add(
                    MessageActionEntry(
                        icon = Icons.Rounded.History,
                        label = "История изменений",
                        tint = colors.emerald,
                        onClick = {
                            viewModel.openEditHistory(target)
                            selectedMessageForActions = null
                        },
                    ),
                )
            }
            add(
                MessageActionEntry(
                    icon = Icons.Rounded.Info,
                    label = "Сведения",
                    tint = colors.textSecondary,
                    onClick = {
                        viewModel.openMessageDetails(target)
                        selectedMessageForActions = null
                    },
                ),
            )
            if (target.canDelete || target.isOutgoing) {
                add(
                    MessageActionEntry(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Удалить",
                        tint = colors.danger,
                        onClick = {
                            revokeForAllChecked = true
                            deleteConfirmMessageIds = groupIds
                            selectedMessageForActions = null
                        },
                    ),
                )
            }
        }

        ModalBottomSheet(
            onDismissRequest = { selectedMessageForActions = null },
            sheetState = sheetState,
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                // Quick reactions row with staggered spring cascade
                val reactionHaptic = LocalHapticFeedback.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QUICK_REACTION_EMOJIS.forEachIndexed { idx, emoji ->
                        val isChosen = target.reactions.any { it.emoji == emoji && it.isChosen }
                        var revealed by remember(target.id, emoji) { mutableStateOf(false) }
                        LaunchedEffect(target.id, emoji) {
                            delay(idx * 26L)
                            revealed = true
                        }
                        val popScale by animateFloatAsState(
                            targetValue = if (revealed) 1f else 0.45f,
                            animationSpec = NetzMotion.BouncyFloatSpec,
                            label = "reaction_cascade_scale_$idx",
                        )
                        val popAlpha by animateFloatAsState(
                            targetValue = if (revealed) 1f else 0f,
                            animationSpec = tween(140),
                            label = "reaction_cascade_alpha_$idx",
                        )
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .graphicsLayer {
                                    scaleX = popScale
                                    scaleY = popScale
                                    alpha = popAlpha
                                    translationY = (1f - popScale) * 14f
                                }
                                .netzPressScale(scale = 0.86f, haptic = false)
                                .clip(CircleShape)
                                .background(
                                    if (isChosen) colors.emerald.copy(alpha = 0.24f)
                                    else colors.surfaceElevated,
                                )
                                .border(
                                    width = if (isChosen) 1.5.dp else 0.75.dp,
                                    color = if (isChosen) colors.neonMint else colors.border,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    reactionHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleReaction(
                                        messageId = target.id,
                                        emoji = emoji,
                                        currentlyChosen = isChosen,
                                    )
                                    selectedMessageForActions = null
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = emoji,
                                fontSize = 20.sp,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = target.body.toPreviewText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (uiState.appearance.compactMessageMenu) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        actionEntries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEach { entry ->
                                    CompactActionGridTile(
                                        entry = entry,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    actionEntries.forEach { entry ->
                        MessageActionRow(
                            icon = entry.icon,
                            label = entry.label,
                            tint = entry.tint,
                            onClick = entry.onClick,
                        )
                    }
                }
            }
        }
    }

    // Forward Target Picker bottom sheet
    uiState.forwardSheet?.let { forwardSheet ->
        ForwardTargetPickerBottomSheet(
            forwardSheet = forwardSheet,
            chats = availableChats,
            onForwardTo = { targetChat, hideSender ->
                viewModel.forwardMessagesTo(targetChat, sendCopy = hideSender)
            },
            onDismiss = viewModel::dismissForwardPicker,
        )
    }

    // Channel Comments Thread bottom sheet
    uiState.commentsSheet?.let { commentsSheet ->
        CommentsThreadBottomSheet(
            state = commentsSheet,
            onSendComment = viewModel::sendComment,
            onRetry = viewModel::reloadComments,
            onMentionClick = onMentionClickStable,
            onHashtagClick = { tag ->
                viewModel.dismissComments()
                viewModel.openSearch(initialQuery = tag)
            },
            onDismiss = viewModel::dismissComments,
        )
    }

    // Group Member Filter Picker bottom sheet (in-chat search)
    if (uiState.searchState.isMemberPickerOpen) {
        MemberFilterPickerBottomSheet(
            query = uiState.searchState.memberQuery,
            members = uiState.searchState.members,
            isLoading = uiState.searchState.isLoadingMembers,
            onQueryChanged = viewModel::onMemberFilterQueryChanged,
            onSelectMember = viewModel::selectMemberFilter,
            onDismiss = viewModel::closeMemberFilterPicker,
        )
    }

    // Message Details bottom sheet
    uiState.messageDetails?.let { detailsState ->
        MessageDetailsBottomSheet(
            state = detailsState,
            onCopy = { label, value, feedback ->
                copyTextToClipboard(context, label, value)
                Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show()
            },
            onDismiss = viewModel::dismissMessageDetails,
        )
    }

    // Edit History bottom sheet
    uiState.editHistoryMessage?.let { historyTarget ->
        EditHistoryBottomSheet(
            message = historyTarget,
            revisions = uiState.editHistoryRevisions,
            onDismiss = viewModel::dismissEditHistory,
        )
    }

    // Delete confirmation dialog (single or multi-select)
    deleteConfirmMessageIds?.let { ids ->
        val count = ids.size
        AlertDialog(
            onDismissRequest = { deleteConfirmMessageIds = null },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(if (count == 1) "Удалить сообщение?" else "Удалить ${NetzRussianFormat.formatMessages(count)}?")
            },
            text = {
                Column {
                    Text(
                        text = "После подтверждения это действие нельзя будет отменить.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { revokeForAllChecked = !revokeForAllChecked }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = revokeForAllChecked,
                            onCheckedChange = { revokeForAllChecked = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = colors.emerald,
                                uncheckedColor = colors.border,
                                checkmarkColor = Color(0xFF031A12),
                            ),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Удалить для всех",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteConfirmMessageIds = null },
                    modifier = Modifier.netzPressScale(scale = 0.95f),
                ) {
                    Text("Отмена", color = colors.textSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteMessages(ids, revokeForAll = revokeForAllChecked)
                        deleteConfirmMessageIds = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.danger,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.netzPressScale(scale = 0.95f),
                ) {
                    Text("Удалить")
                }
            },
        )
    }

    ChatDeleteDialogHost(
        capabilities = uiState.deleteCapabilities,
        avatarPath = uiState.avatarPath,
        initials = uiState.chat?.initials ?: uiState.peerUser?.initials ?: "N",
        isSubmitting = uiState.isDeletingChat,
        onDismiss = viewModel::dismissDeleteDialog,
        onConfirm = { targetChatId, deleteForAll ->
            onStopPlaybackForChat(targetChatId)
            viewModel.confirmDeleteOrLeaveChat(deleteForAll)
        },
    )

    // Media attachment preview bottom sheet
    uiState.pendingAttachment?.let { attachment ->
        MediaPreviewBottomSheet(
            attachment = attachment,
            onSend = { pending, caption ->
                viewModel.sendAttachment(pending, caption)
            },
            onDismiss = { viewModel.setPendingAttachment(null) },
        )
    }

    // Swipeable Media Gallery Viewer (photos, videos, GIFs)
    val galleryIndex = uiState.activeGalleryIndex
    if (galleryIndex != null && uiState.galleryMediaItems.isNotEmpty()) {
        MediaGalleryViewer(
            items = uiState.galleryMediaItems,
            initialIndex = galleryIndex,
            mediaRepository = mediaRepository,
            onDismiss = viewModel::dismissMediaGallery,
        )
    }

    // Sticker Pack Preview Bottom Sheet
    activeStickerSetId?.let { setId ->
        StickerPackBottomSheet(
            setId = setId,
            messageRepository = viewModel.messageRepository,
            mediaRepository = mediaRepository,
            onDismiss = { activeStickerSetId = null },
            onStickerClick = if (canSend) {
                { sticker ->
                    viewModel.sendSticker(sticker)
                    activeStickerSetId = null
                }
            } else {
                null
            },
        )
    }

    // Schedule message dialog (from send button long-press menu)
    if (showScheduleDialog) {
        ScheduleSendDialog(
            onDismiss = { showScheduleDialog = false },
            onConfirmEpochSec = { epochSec ->
                showScheduleDialog = false
                viewModel.sendComposerMessage(scheduleDateEpochSec = epochSec)
            },
        )
    }
}

@Composable
private fun SelectionCheckboxIndicator(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (isSelected) colors.emerald else colors.surfaceElevated)
            .border(
                width = 1.5.dp,
                color = if (isSelected) colors.neonMint else colors.border,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Выбрано",
                tint = Color(0xFF031A12),
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun SelectionTopBar(
    selectedCount: Int,
    onClose: () -> Unit,
    onForward: () -> Unit,
    onForwardNoAuthor: () -> Unit,
    onCopyPlainText: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = NetzTheme.colors
    Surface(
        color = netzTranslucentBarColor(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.netzPressScale(scale = 0.92f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Отменить выбор",
                        tint = colors.textPrimary,
                    )
                }
                NetzAnimatedCounter(
                    count = selectedCount,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = NetzMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.neonMint,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(modifier = Modifier.weight(1f))

                IconButton(
                    onClick = onForward,
                    modifier = Modifier.netzPressScale(scale = 0.92f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward,
                        contentDescription = "Переслать",
                        tint = colors.emerald,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.emeraldSubtle,
                    border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .netzPressScale(scale = 0.94f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onForwardNoAuthor),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Переслать без автора",
                            tint = colors.neonMint,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Без автора",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.neonMint,
                        )
                    }
                }
                IconButton(
                    onClick = onCopyPlainText,
                    modifier = Modifier.netzPressScale(scale = 0.92f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Копировать",
                        tint = colors.textPrimary,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.netzPressScale(scale = 0.92f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Удалить выбранные",
                        tint = colors.danger,
                    )
                }
            }
            NetzHairlineDivider(color = colors.emerald.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun InChatSearchBar(
    searchState: ChatSearchState,
    isGroupChat: Boolean,
    onQueryChanged: (String) -> Unit,
    onClose: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onOpenMemberFilter: () -> Unit,
    onClearMemberFilter: () -> Unit,
) {
    val colors = NetzTheme.colors
    val hasResults = searchState.results.isNotEmpty()
    val canGoOlder = hasResults && searchState.currentResultIndex < searchState.results.lastIndex
    val canGoNewer = hasResults && searchState.currentResultIndex > 0

    Surface(
        color = netzTranslucentBarColor(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.netzPressScale(scale = 0.92f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Закрыть поиск",
                        tint = colors.textPrimary,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchState.query.isEmpty()) {
                        Text(
                            text = "Поиск сообщений…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = searchState.query,
                        onValueChange = onQueryChanged,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.neonMint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (searchState.isSearching) {
                    CircularProgressIndicator(
                        color = colors.emerald,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(18.dp),
                    )
                } else if (searchState.query.isNotBlank() || searchState.selectedMember != null) {
                    val countText = if (hasResults) {
                        "${searchState.currentResultIndex + 1} / ${searchState.results.size}"
                    } else {
                        "0 / 0"
                    }
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = NetzMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (hasResults) colors.neonMint else colors.textMuted,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                IconButton(
                    onClick = onPrevMatch,
                    enabled = canGoOlder,
                    modifier = Modifier
                        .size(36.dp)
                        .netzPressScale(scale = 0.92f, enabled = canGoOlder),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Предыдущее совпадение",
                        tint = if (canGoOlder) colors.textPrimary else colors.textMuted,
                    )
                }
                IconButton(
                    onClick = onNextMatch,
                    enabled = canGoNewer,
                    modifier = Modifier
                        .size(36.dp)
                        .netzPressScale(scale = 0.92f, enabled = canGoNewer),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Следующее совпадение",
                        tint = if (canGoNewer) colors.textPrimary else colors.textMuted,
                    )
                }
            }

            if (isGroupChat) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val member = searchState.selectedMember
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (member != null) colors.emeraldSubtle else colors.surfaceElevated,
                        border = BorderStroke(
                            width = 0.5.dp,
                            color = if (member != null) colors.emerald.copy(alpha = 0.6f) else colors.border,
                        ),
                        modifier = Modifier
                            .netzPressScale(scale = 0.95f)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenMemberFilter),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = if (member != null) colors.neonMint else colors.emerald,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = member?.displayName ?: "От участника",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (member != null) colors.neonMint else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (member != null) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Сбросить фильтр",
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable(onClick = onClearMemberFilter),
                                )
                            }
                        }
                    }
                }
            }

            NetzHairlineDivider()
        }
    }
}

@Composable
private fun PinnedMessageBanner(
    message: ChatMessage,
    currentIndex: Int,
    totalCount: Int,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    Surface(
        color = netzTranslucentBarColor(alpha = 0.92f),
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.99f)
            .clickable(onClick = onClick),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.emerald),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val headerText = if (totalCount > 1) {
                        "Закреплённое сообщение ${currentIndex.coerceIn(0, totalCount - 1) + 1}/$totalCount"
                    } else {
                        "Закреплённое сообщение"
                    }
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = colors.emerald,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = message.body.toPreviewText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Закреплено",
                    tint = colors.emerald,
                    modifier = Modifier.size(16.dp),
                )
            }
            NetzHairlineDivider()
        }
    }
}

@Composable
private fun MessageTranslationSection(
    isTranslating: Boolean,
    translatedText: String?,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    if (isTranslating) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.emeraldSubtle.copy(alpha = 0.7f))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                color = colors.neonMint,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Переводим…",
                style = MaterialTheme.typography.labelSmall,
                color = colors.neonMint,
            )
        }
    } else if (!translatedText.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.emeraldSubtle,
            border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = colors.neonMint,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Перевод",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = colors.neonMint,
                            ),
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Скрыть перевод",
                        tint = colors.textSecondary,
                        modifier = Modifier
                            .size(15.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = translatedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun CompactActionGridTile(
    entry: MessageActionEntry,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(0.5.dp, colors.border),
        modifier = modifier
            .netzPressScale(scale = 0.96f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = entry.onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = entry.tint,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = entry.label,
                style = MaterialTheme.typography.labelLarge,
                color = entry.tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumGridContent(
    messages: List<ChatMessage>,
    mediaRepository: MediaRepository,
    onOpenGallery: (Long) -> Unit,
    onLongPress: () -> Unit,
    onDoubleTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val hasOddLead = messages.size >= 3 && messages.size % 2 == 1
    val leadMessage = if (hasOddLead) messages.first() else null
    val pairedMessages = if (hasOddLead) messages.drop(1) else messages

    Column(
        modifier = modifier.widthIn(max = 276.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (leadMessage != null) {
            AlbumMediaTile(
                message = leadMessage,
                mediaRepository = mediaRepository,
                aspectRatio = 1.6f,
                onClick = { onOpenGallery(leadMessage.id) },
                onLongPress = onLongPress,
                onDoubleTap = onDoubleTap,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        pairedMessages.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                rowItems.forEach { msg ->
                    AlbumMediaTile(
                        message = msg,
                        mediaRepository = mediaRepository,
                        aspectRatio = if (rowItems.size == 1) 1.6f else 1f,
                        onClick = { onOpenGallery(msg.id) },
                        onLongPress = onLongPress,
                        onDoubleTap = onDoubleTap,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumMediaTile(
    message: ChatMessage,
    mediaRepository: MediaRepository,
    aspectRatio: Float,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onDoubleTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val context = LocalContext.current

    val isVideo = message.body is MessageBody.Video
    val primaryFile: MediaFile? = when (val body = message.body) {
        is MessageBody.Photo -> body.photo.file
        is MessageBody.Video -> body.thumbnail
        else -> null
    }
    val observedFileState = primaryFile?.let { file ->
        mediaRepository.observeFile(file.fileId).collectAsState(initial = file).value
    }

    LaunchedEffect(primaryFile?.fileId, observedFileState?.canBeDownloaded, observedFileState?.isDownloaded, observedFileState?.isDownloading) {
        val state = observedFileState ?: return@LaunchedEffect
        val fid = primaryFile?.fileId ?: return@LaunchedEffect
        if (fid > 0 && state.canBeDownloaded && !state.isDownloaded && !state.isDownloading) {
            mediaRepository.downloadFile(fid, priority = if (isVideo) 12 else 16)
        }
    }

    val localFile = remember(observedFileState?.localPath, observedFileState?.isDownloaded) {
        observedFileState?.localPath
            ?.takeIf { it.isNotBlank() && observedFileState.isDownloaded }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }
    val photoThumbFile = remember(message.body) {
        (message.body as? MessageBody.Photo)?.photo?.thumbnailPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
    }
    val miniBytes = when (val body = message.body) {
        is MessageBody.Photo -> body.photo.minithumbnailBytes
        is MessageBody.Video -> body.minithumbnailBytes
        else -> null
    }
    val miniBitmap: ImageBitmap? = remember(message.id, miniBytes) {
        decodeMiniPreview(miniBytes)
    }
    val imageFile = localFile ?: photoThumbFile
    val imageRequest = remember(context, imageFile) {
        imageFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .allowRgb565(true)
                .build()
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(0.5.dp, colors.border),
        modifier = modifier
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress,
                onDoubleClick = onDoubleTap,
            ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                imageRequest != null -> {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = if (isVideo) "Видео из альбома" else "Фото из альбома",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                miniBitmap != null -> {
                    Image(
                        bitmap = miniBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.obsidianBg),
                    )
                }
            }

            if (isVideo) {
                val videoBody = message.body as MessageBody.Video
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.24f)),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.obsidianBg.copy(alpha = 0.8f))
                        .border(1.dp, colors.emerald.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Воспроизвести видео",
                        tint = colors.neonMint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                val dur = formatDuration(videoBody.durationSec)
                if (dur.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.obsidianBg.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp),
                    ) {
                        Text(
                            text = dur,
                            fontFamily = NetzMonoFontFamily,
                            fontSize = 10.sp,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
            } else if (observedFileState?.isDownloading == true && localFile == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.obsidianBg.copy(alpha = 0.75f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = colors.emerald,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForwardTargetPickerBottomSheet(
    forwardSheet: ForwardSheetState,
    chats: List<ChatSummary>,
    onForwardTo: (ChatSummary, hideSender: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var hideSender by remember(forwardSheet.hideSenderDefault) {
        mutableStateOf(forwardSheet.hideSenderDefault)
    }
    var filterQuery by remember { mutableStateOf("") }

    val filteredChats = remember(chats, filterQuery) {
        val q = filterQuery.trim()
        if (q.isEmpty()) {
            chats
        } else {
            chats.filter { it.title.contains(q, ignoreCase = true) }
        }
    }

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
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (forwardSheet.messageIds.size == 1) {
                            "Переслать сообщение"
                        } else {
                            "Переслать ${NetzRussianFormat.formatMessages(forwardSheet.messageIds.size)}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Выберите чат получателя",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = colors.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Hide sender (Send as copy) switch card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (hideSender) colors.emeraldSubtle else colors.surfaceElevated,
                border = BorderStroke(
                    width = 0.5.dp,
                    color = if (hideSender) colors.emerald.copy(alpha = 0.55f) else colors.border,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .netzPressScale(scale = 0.98f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { hideSender = !hideSender },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = if (hideSender) colors.neonMint else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Скрыть автора (отправить копией)",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Убрать заголовок «Переслано от»",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                    Switch(
                        checked = hideSender,
                        onCheckedChange = { hideSender = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF031A12),
                            checkedTrackColor = colors.emerald,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surfaceHighlight,
                            uncheckedBorderColor = colors.border,
                        ),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Filter chats input
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(0.5.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (filterQuery.isEmpty()) {
                            Text(
                                text = "Поиск чатов…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                            )
                        }
                        BasicTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.neonMint),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (filterQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Очистить",
                            tint = colors.textMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { filterQuery = "" },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (forwardSheet.isForwarding) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = colors.emerald)
                }
            } else if (filteredChats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Подходящих чатов не найдено",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(
                        items = filteredChats,
                        key = { "fwd_chat_${it.id}" },
                    ) { targetChat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .netzPressScale(scale = 0.985f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onForwardTo(targetChat, hideSender) }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NetzAvatar(
                                title = targetChat.title,
                                initials = targetChat.initials,
                                avatarPath = targetChat.avatar?.localPath?.takeIf {
                                    targetChat.avatar?.hasUsableLocalFile == true
                                },
                                size = 40.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = targetChat.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val kindLabel = when (targetChat.kind) {
                                    ChatKind.CHANNEL -> "Канал"
                                    ChatKind.SUPERGROUP -> "Супергруппа"
                                    ChatKind.BASIC_GROUP -> "Группа"
                                    ChatKind.SECRET -> "Секретный чат"
                                    ChatKind.PRIVATE -> if (targetChat.isBot) "Бот" else "Личный чат"
                                }
                                Text(
                                    text = kindLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Отправить",
                                tint = colors.emerald,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsThreadBottomSheet(
    state: CommentsSheetState,
    onSendComment: (String) -> Unit,
    onRetry: () -> Unit,
    onMentionClick: (String) -> Unit,
    onHashtagClick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var commentText by remember(state.postMessage.id) { mutableStateOf("") }
    val commentListState = rememberLazyListState()

    LaunchedEffect(state.comments.size) {
        if (state.comments.isNotEmpty()) {
            commentListState.animateScrollToItem(state.comments.lastIndex)
        }
    }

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
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.emeraldSubtle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChatBubbleOutline,
                        contentDescription = null,
                        tint = colors.neonMint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val count = state.session?.replyCount ?: state.comments.size.coerceAtLeast(state.postMessage.replyCount)
                    Text(
                        text = if (count > 0) "Комментарии ($count)" else "Комментарии",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Обсуждение публикации",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = colors.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Root post summary card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.postMessage.body.toPreviewText(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }

            if (!state.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                NetzErrorBanner(
                    message = state.errorMessage,
                    onRetry = onRetry,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 340.dp),
            ) {
                when {
                    state.isLoading -> {
                        CircularProgressIndicator(
                            color = colors.emerald,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    state.comments.isEmpty() -> {
                        Text(
                            text = "Комментариев пока нет. Начните обсуждение!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    else -> {
                        LazyColumn(
                            state = commentListState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(
                                items = state.comments,
                                key = { "comment_${it.id}" },
                            ) { comment ->
                                val sender = comment.senderName
                                    .takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
                                    ?: if (comment.isOutgoing) "Вы" else "Участник"
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (comment.isOutgoing) colors.outgoingBubble else colors.surfaceElevated,
                                    border = BorderStroke(
                                        width = 0.75.dp,
                                        color = if (comment.isOutgoing) colors.outgoingBubbleBorder else colors.border,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = sender,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.emerald,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = formatRevisionTimestamp(comment.dateEpochSec),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textMuted,
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        when (val body = comment.body) {
                                            is MessageBody.Text -> {
                                                NetzRichText(
                                                    text = body.text,
                                                    spans = body.entities,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.textPrimary,
                                                    onMentionClick = onMentionClick,
                                                    onHashtagClick = onHashtagClick,
                                                )
                                            }
                                            else -> {
                                                Text(
                                                    text = body.toPreviewText(),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.textPrimary,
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

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.75.dp, color = colors.border)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp, max = 110.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (commentText.isEmpty()) {
                            Text(
                                text = "Написать комментарий…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                            )
                        }
                        BasicTextField(
                            value = commentText,
                            onValueChange = { commentText = it },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.neonMint),
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                val canSubmit = commentText.isNotBlank() && !state.isSending && state.session != null
                Surface(
                    shape = CircleShape,
                    color = if (canSubmit) colors.emerald else colors.surfaceHighlight,
                    modifier = Modifier
                        .size(42.dp)
                        .netzPressScale(scale = 0.9f, enabled = canSubmit)
                        .clip(CircleShape)
                        .clickable(enabled = canSubmit) {
                            val toSend = commentText
                            commentText = ""
                            onSendComment(toSend)
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.isSending) {
                            CircularProgressIndicator(
                                color = Color(0xFF031A12),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Отправить комментарий",
                                tint = if (canSubmit) Color(0xFF031A12) else colors.textMuted,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberFilterPickerBottomSheet(
    query: String,
    members: List<ChatMemberInfo>,
    isLoading: Boolean,
    onQueryChanged: (String) -> Unit,
    onSelectMember: (ChatMemberInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Фильтр по участнику",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = colors.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(0.5.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Поиск участников группы…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.neonMint),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Очистить",
                            tint = colors.textMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onQueryChanged("") },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = colors.emerald)
                    }
                }
                members.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Участники не найдены",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(
                            items = members,
                            key = { "member_${it.userId}" },
                        ) { member ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectMember(member) }
                                    .padding(horizontal = 8.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NetzAvatar(
                                    title = member.displayName,
                                    initials = computeInitials(member.displayName),
                                    avatarPath = null,
                                    size = 38.dp,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = member.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val uname = member.username?.removePrefix("@")?.takeIf { it.isNotBlank() }
                                    if (uname != null) {
                                        Text(
                                            text = "@$uname",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.emerald,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                if (member.isAdmin) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = colors.emeraldSubtle,
                                        border = BorderStroke(0.75.dp, colors.emerald.copy(alpha = 0.5f)),
                                    ) {
                                        Text(
                                            text = "Админ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.neonMint,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageDetailsBottomSheet(
    state: MessageDetailsState,
    onCopy: (label: String, value: String, feedback: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val msg = state.message
    val plainText = remember(msg) { msg.body.toPlainText().trim() }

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
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.emeraldSubtle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colors.neonMint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Сведения о сообщении",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = colors.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(0.5.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    MessageDetailItemRow(
                        label = "ID сообщения",
                        value = msg.id.toString(),
                        isMonospace = true,
                        onCopy = { onCopy("ID сообщения", msg.id.toString(), "ID сообщения скопирован") },
                    )
                    NetzHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                    MessageDetailItemRow(
                        label = "ID чата",
                        value = msg.chatId.toString(),
                        isMonospace = true,
                        onCopy = { onCopy("ID чата", msg.chatId.toString(), "ID чата скопирован") },
                    )
                    NetzHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                    val senderLabel = if (msg.senderName.isNotBlank() && !msg.senderName.equals("Unknown", ignoreCase = true)) {
                        "${msg.senderId} (${msg.senderName})"
                    } else {
                        msg.senderId.toString()
                    }
                    MessageDetailItemRow(
                        label = "ID отправителя",
                        value = senderLabel,
                        isMonospace = true,
                        onCopy = { onCopy("ID отправителя", msg.senderId.toString(), "ID отправителя скопирован") },
                    )
                    NetzHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                    MessageDetailItemRow(
                        label = "Отправлено",
                        value = formatExactTimestamp(msg.dateEpochSec),
                        isMonospace = true,
                    )
                    if (msg.editDateEpochSec > 0) {
                        NetzHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                        MessageDetailItemRow(
                            label = "Изменено",
                            value = formatExactTimestamp(msg.editDateEpochSec),
                            isMonospace = true,
                        )
                    }
                    if (msg.viewCount > 0) {
                        NetzHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                        MessageDetailItemRow(
                            label = "Просмотры",
                            value = msg.viewCount.toString(),
                            isMonospace = true,
                        )
                    }
                    NetzHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !state.link.isNullOrBlank()) {
                                val link = state.link.orEmpty()
                                onCopy("Ссылка на сообщение", link, "Ссылка скопирована")
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Прямая ссылка",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            when {
                                state.isLoadingLink -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            color = colors.emerald,
                                            strokeWidth = 1.8.dp,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Загрузка ссылки…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted,
                                        )
                                    }
                                }
                                !state.link.isNullOrBlank() -> {
                                    Text(
                                        text = state.link,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = NetzMonoFontFamily,
                                            color = colors.emerald,
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                else -> {
                                    Text(
                                        text = "Недоступно для личного чата",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted,
                                    )
                                }
                            }
                        }
                        if (!state.link.isNullOrBlank()) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = "Копировать ссылку",
                                tint = colors.emerald,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (plainText.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        onCopy("Текст сообщения", plainText, "Текст скопирован")
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.emerald,
                        contentColor = Color(0xFF031A12),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .netzPressScale(scale = 0.97f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Копировать текст",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageDetailItemRow(
    label: String,
    value: String,
    isMonospace: Boolean = false,
    onCopy: (() -> Unit)? = null,
) {
    val colors = NetzTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onCopy != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onCopy)
                } else {
                    Modifier
                },
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = if (isMonospace) {
                    MaterialTheme.typography.bodyMedium.copy(fontFamily = NetzMonoFontFamily)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onCopy != null) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Копировать: $label",
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ReadOnlyChannelBar(
    isMuted: Boolean,
    onToggleMute: () -> Unit,
) {
    val colors = NetzTheme.colors
    Surface(
        color = netzTranslucentBarColor(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            NetzHairlineDivider()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isMuted) colors.emeraldSubtle else colors.surfaceElevated,
                    border = BorderStroke(
                        width = 0.5.dp,
                        color = if (isMuted) colors.emerald.copy(alpha = 0.55f) else colors.border,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .netzPressScale(scale = 0.97f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onToggleMute),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = if (isMuted) colors.neonMint else colors.emerald,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isMuted) "Вкл. звук" else "Выкл. звук",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.3.sp,
                            ),
                            color = if (isMuted) colors.neonMint else colors.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditHistoryBottomSheet(
    message: ChatMessage,
    revisions: List<MessageEditRevision>,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currentText = when (val body = message.body) {
        is MessageBody.Text -> body.text
        else -> body.toPreviewText()
    }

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
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.emeraldSubtle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = colors.neonMint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "История изменений",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = if (revisions.isNotEmpty()) {
                            "Сохранено локально: ${NetzRussianFormat.formatRevisions(revisions.size)}"
                        } else {
                            "Локальный журнал изменений"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = colors.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.outgoingBubble,
                border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Текущая версия",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = NetzMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = colors.neonMint,
                            ),
                        )
                        val editedTimestamp = if (message.editDateEpochSec > 0) {
                            formatRevisionTimestamp(message.editDateEpochSec)
                        } else {
                            formatRevisionTimestamp(message.dateEpochSec)
                        }
                        Text(
                            text = editedTimestamp,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = currentText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (revisions.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(0.5.dp, colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Сообщение было изменено до начала локального сохранения. Все будущие правки будут записываться автоматически.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                Text(
                    text = "Предыдущие версии",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = revisions.sortedBy { it.editedAtEpochSec },
                        key = { "rev_${it.id}_${it.editedAtEpochSec}" },
                    ) { revision ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = formatRevisionTimestamp(revision.editedAtEpochSec),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = NetzMonoFontFamily,
                                        color = colors.textMuted,
                                    ),
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = revision.previousText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTopBar(
    chat: ChatSummary?,
    peerUser: UserProfile?,
    avatarPath: String?,
    isGroupChat: Boolean,
    canSend: Boolean,
    isSavedMessages: Boolean,
    onNavigateBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSearch: () -> Unit,
    onJumpToFirstMessage: () -> Unit,
    onMentionAll: () -> Unit,
    onDeleteOrLeaveChat: () -> Unit,
) {
    val colors = NetzTheme.colors
    var showOverflowMenu by remember { mutableStateOf(false) }
    val title = chat?.title?.takeIf { it.isNotBlank() } ?: peerUser?.fullName ?: "Чат"
    val initials = chat?.initials ?: peerUser?.initials ?: "N"
    val isOnline = peerUser?.presence == UserPresence.ONLINE

    val typingText = chat?.typingText?.takeIf { it.isNotBlank() }
    val subtitleText = when {
        typingText != null -> typingText
        peerUser != null -> formatUserPresence(peerUser)
        chat != null -> when (chat.kind) {
            ChatKind.CHANNEL -> "Канал"
            ChatKind.SUPERGROUP -> "Супергруппа"
            ChatKind.BASIC_GROUP -> "Группа"
            ChatKind.SECRET -> "Секретный чат"
            ChatKind.PRIVATE -> "Личный чат"
        }
        else -> ""
    }
    val subtitleColor = when {
        typingText != null -> colors.neonMint
        isOnline -> colors.emerald
        else -> colors.textSecondary
    }

    Surface(
        color = netzTranslucentBarColor(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.netzPressScale(scale = 0.92f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        tint = colors.textPrimary,
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .netzPressScale(scale = 0.985f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenProfile)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NetzAvatar(
                        title = title,
                        initials = initials,
                        avatarPath = avatarPath,
                        size = 40.dp,
                        isOnline = isOnline,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitleText.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (typingText != null) {
                                    NetzTypingDots(color = colors.neonMint, dotSize = 3.5.dp)
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = subtitleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.netzPressScale(scale = 0.92f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Поиск в чате",
                        tint = colors.textSecondary,
                    )
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.netzPressScale(scale = 0.92f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Ещё",
                            tint = colors.textSecondary,
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = colors.surfaceElevated,
                    ) {
                        DropdownMenuItem(
                            text = { Text("К первому сообщению", color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.VerticalAlignTop,
                                    contentDescription = null,
                                    tint = colors.emerald,
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onJumpToFirstMessage()
                            },
                        )
                        if (isGroupChat && canSend) {
                            DropdownMenuItem(
                                text = { Text("Упомянуть всех (@all)", color = colors.textPrimary) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.AlternateEmail,
                                        contentDescription = null,
                                        tint = colors.neonMint,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onMentionAll()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("О чате", color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenProfile()
                            },
                        )
                        if (chat != null) {
                            ChatDeleteOverflowMenuItem(
                                chat = chat,
                                isSavedMessages = isSavedMessages,
                                onClick = {
                                    showOverflowMenu = false
                                    onDeleteOrLeaveChat()
                                },
                            )
                        }
                    }
                }
            }
            NetzHairlineDivider()
        }
    }
}

@Composable
private fun DateHeaderPill(label: String) {
    val colors = NetzTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = colors.surfaceElevated.copy(alpha = 0.88f),
            border = BorderStroke(0.5.dp, colors.border),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun LinkPreviewCardWithMedia(
    preview: LinkPreviewInfo,
    mediaRepository: MediaRepository,
    onOpenUrl: (String) -> Unit,
) {
    val thumb = preview.thumbnail
    val observedThumb = thumb?.let { file ->
        mediaRepository.observeFile(file.fileId).collectAsState(initial = file).value
    }
    LaunchedEffect(thumb?.fileId, observedThumb?.canBeDownloaded, observedThumb?.isDownloaded, observedThumb?.isDownloading) {
        val state = observedThumb ?: return@LaunchedEffect
        if (state.fileId > 0 && state.canBeDownloaded && !state.isDownloaded && !state.isDownloading) {
            mediaRepository.downloadFile(state.fileId, priority = 10)
        }
    }
    val resolvedPreview = if (observedThumb != null && observedThumb != thumb) {
        preview.copy(thumbnail = observedThumb)
    } else {
        preview
    }
    NetzLinkPreviewCard(
        preview = resolvedPreview,
        onClick = onOpenUrl,
    )
}

@Composable
private fun AutoTranslateChatBanner(
    isTranslating: Boolean,
    isTranslated: Boolean,
    onTranslate: () -> Unit,
    onShowOriginal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NetzTheme.colors
    Surface(
        color = netzTranslucentBarColor(alpha = 0.92f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = null,
                    tint = colors.neonMint,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isTranslating) "Переводим сообщения…" else if (isTranslated) "Чат переведён" else "Автоперевод чата",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isTranslating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.neonMint,
                    )
                } else {
                    TextButton(
                        onClick = if (isTranslated) onShowOriginal else onTranslate,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.netzPressScale(scale = 0.94f),
                    ) {
                        Text(
                            text = if (isTranslated) "Показать оригинал" else "Перевести",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.neonMint,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(28.dp)
                        .netzPressScale(scale = 0.9f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Скрыть панель перевода",
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            NetzHairlineDivider()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBodyContent(
    messageId: Long,
    chatId: Long,
    isOutgoing: Boolean,
    body: MessageBody,
    captionEntities: List<TextSpan>,
    mediaRepository: MediaRepository,
    onOpenGallery: (Long) -> Unit,
    onOpenStickerPack: (Long) -> Unit,
    onOpenDocument: (localPath: String, mimeType: String) -> Unit,
    onMentionClick: (String) -> Unit,
    onHashtagClick: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onVotePoll: (Long, List<Int>) -> Unit,
    onRetractPollVote: (Long) -> Unit,
    onLongPress: () -> Unit,
    onDoubleTap: (() -> Unit)?,
) {
    val colors = NetzTheme.colors
    when (body) {
        is MessageBody.Text -> {
            val preview = body.linkPreview
            Column {
                NetzRichText(
                    text = body.text,
                    spans = body.entities,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary,
                    onMentionClick = onMentionClick,
                    onHashtagClick = onHashtagClick,
                )
                if (preview != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinkPreviewCardWithMedia(
                        preview = preview,
                        mediaRepository = mediaRepository,
                        onOpenUrl = onOpenUrl,
                    )
                }
            }
        }
        is MessageBody.Photo -> {
            val useRichCaption = captionEntities.isNotEmpty() && body.photo.caption.isNotBlank()
            Column {
                PhotoMessageContent(
                    photo = if (useRichCaption) body.photo.copy(caption = "") else body.photo,
                    mediaRepository = mediaRepository,
                    onOpenFullScreen = { _, _ -> onOpenGallery(messageId) },
                )
                if (useRichCaption) {
                    Spacer(modifier = Modifier.height(6.dp))
                    NetzRichText(
                        text = body.photo.caption,
                        spans = captionEntities,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        onMentionClick = onMentionClick,
                        onHashtagClick = onHashtagClick,
                    )
                }
            }
        }
        is MessageBody.Document -> {
            val useRichCaption = captionEntities.isNotEmpty() && body.document.caption.isNotBlank()
            Column {
                DocumentMessageContent(
                    document = if (useRichCaption) body.document.copy(caption = "") else body.document,
                    mediaRepository = mediaRepository,
                    onOpenDocument = onOpenDocument,
                )
                if (useRichCaption) {
                    Spacer(modifier = Modifier.height(6.dp))
                    NetzRichText(
                        text = body.document.caption,
                        spans = captionEntities,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        onMentionClick = onMentionClick,
                        onHashtagClick = onHashtagClick,
                    )
                }
            }
        }
        is MessageBody.Video -> {
            Column {
                Box {
                    VideoMessageContent(
                        messageId = messageId,
                        video = body.copy(caption = ""),
                        mediaRepository = mediaRepository,
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .combinedClickable(
                                onClick = { onOpenGallery(messageId) },
                                onLongClick = onLongPress,
                                onDoubleClick = onDoubleTap,
                            ),
                    )
                }
                if (body.caption.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    NetzRichText(
                        text = body.caption,
                        spans = captionEntities,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        onMentionClick = onMentionClick,
                        onHashtagClick = onHashtagClick,
                    )
                }
            }
        }
        is MessageBody.VideoNote -> {
            VideoNoteMessageContent(
                messageId = messageId,
                videoNote = body,
                mediaRepository = mediaRepository,
            )
        }
        is MessageBody.Voice -> {
            val useRichCaption = captionEntities.isNotEmpty() && body.caption.isNotBlank()
            Column {
                VoiceMessageContent(
                    messageId = messageId,
                    voice = if (useRichCaption) body.copy(caption = "") else body,
                    isOutgoing = isOutgoing,
                    mediaRepository = mediaRepository,
                    chatId = chatId,
                )
                if (useRichCaption) {
                    Spacer(modifier = Modifier.height(6.dp))
                    NetzRichText(
                        text = body.caption,
                        spans = captionEntities,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        onMentionClick = onMentionClick,
                        onHashtagClick = onHashtagClick,
                    )
                }
            }
        }
        is MessageBody.Audio -> {
            AudioMessageContent(
                audio = body,
                messageId = messageId,
                mediaRepository = mediaRepository,
                chatId = chatId,
            )
        }
        is MessageBody.Sticker -> {
            StickerMessageContent(
                sticker = body,
                mediaRepository = mediaRepository,
                onOpenStickerPack = onOpenStickerPack,
                onLongPress = onLongPress,
                onDoubleTap = onDoubleTap,
            )
        }
        is MessageBody.Animation -> {
            val useRichCaption = captionEntities.isNotEmpty() && body.caption.isNotBlank()
            Column {
                AnimationMessageContent(
                    messageId = messageId,
                    animation = if (useRichCaption) body.copy(caption = "") else body,
                    mediaRepository = mediaRepository,
                    onOpenGallery = { onOpenGallery(messageId) },
                )
                if (useRichCaption) {
                    Spacer(modifier = Modifier.height(6.dp))
                    NetzRichText(
                        text = body.caption,
                        spans = captionEntities,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        onMentionClick = onMentionClick,
                        onHashtagClick = onHashtagClick,
                    )
                }
            }
        }
        is MessageBody.Poll -> {
            NetzPollCard(
                poll = body,
                isOutgoing = isOutgoing,
                onVote = { optionIds -> onVotePoll(messageId, optionIds) },
                onRetractVote = { onRetractPollVote(messageId) },
            )
        }
        is MessageBody.Contact -> {
            val ctx = LocalContext.current
            NetzContactCard(
                contact = body,
                onClick = {
                    if (body.phoneNumber.isNotBlank()) {
                        copyTextToClipboard(ctx, "Телефон", body.phoneNumber)
                        Toast.makeText(ctx, "Скопировано: ${body.phoneNumber}", Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
        is MessageBody.Location -> {
            val ctx = LocalContext.current
            NetzLocationCard(
                location = body,
                onClick = {
                    val uri = android.net.Uri.parse("geo:${body.latitude},${body.longitude}?q=${body.latitude},${body.longitude}")
                    runCatching {
                        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                    }
                },
            )
        }
        is MessageBody.Dice -> {
            NetzDiceCard(dice = body)
        }
        is MessageBody.Call -> {
            NetzCallCard(
                call = body,
                onClick = {},
            )
        }
        is MessageBody.Service -> {
            NetzServicePill(service = body)
        }
        is MessageBody.Unsupported -> {
            Text(
                text = body.label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
            )
        }
    }
}

@Composable
private fun CompactMediaCard(
    file: MediaFile,
    mediaRepository: MediaRepository,
    icon: ImageVector,
    title: String,
    detail: String,
    caption: String,
) {
    val colors = NetzTheme.colors
    val scope = rememberCoroutineScope()
    val fileState by mediaRepository.observeFile(file.fileId).collectAsState(initial = file)

    Column {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(0.75.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    when {
                        fileState.isDownloading -> scope.launch { mediaRepository.cancelDownload(file.fileId) }
                        !fileState.isDownloaded && fileState.canBeDownloaded -> {
                            scope.launch { mediaRepository.downloadFile(file.fileId) }
                        }
                    }
                },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.emeraldSubtle),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        fileState.isDownloading -> {
                            if (fileState.totalSize > 0L) {
                                CircularProgressIndicator(
                                    progress = { fileState.progress },
                                    color = colors.emerald,
                                    trackColor = colors.surface,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(32.dp),
                                )
                            } else {
                                CircularProgressIndicator(
                                    color = colors.emerald,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Отмена",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        !fileState.isDownloaded && fileState.canBeDownloaded -> {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Скачать",
                                tint = colors.neonMint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = colors.neonMint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildString {
                        if (detail.isNotBlank()) append(detail)
                        if (fileState.totalSize > 0L) {
                            if (isNotEmpty()) append(" • ")
                            append(MediaFileHelper.formatFileSize(fileState.totalSize))
                        }
                        if (fileState.isDownloading && fileState.totalSize > 0L) {
                            append(" • ${(fileState.progress * 100).toInt()}%")
                        }
                    }
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = caption,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatComposer(
    text: String,
    onTextChanged: (String) -> Unit,
    onSendClick: () -> Unit,
    showSendOptionsMenu: Boolean,
    onOpenSendOptionsMenu: () -> Unit,
    onDismissSendOptionsMenu: () -> Unit,
    onSendSilent: () -> Unit,
    onOpenScheduleDialog: () -> Unit,
    replyTarget: ChatMessage?,
    onCancelReply: () -> Unit,
    editingMessage: ChatMessage?,
    onCancelEdit: () -> Unit,
    isSending: Boolean,
    recordingState: VoiceRecordingState,
    onStartVoiceRecord: () -> Unit,
    onCancelVoiceRecord: () -> Unit,
    onSendVoiceRecord: () -> Unit,
    showAttachMenu: Boolean,
    onToggleAttachMenu: () -> Unit,
    onDismissAttachMenu: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    showStickerDrawer: Boolean,
    onToggleStickerDrawer: () -> Unit,
) {
    val colors = NetzTheme.colors
    val isEditing = editingMessage != null
    val showMicButton = text.isBlank() && !isEditing && !isSending
    val canSend = text.isNotBlank() && !isSending

    val containerInsetsModifier = if (showStickerDrawer) {
        Modifier.fillMaxWidth()
    } else {
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    }

    Surface(
        color = netzTranslucentBarColor(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = containerInsetsModifier) {
            NetzHairlineDivider()

            AnimatedVisibility(
                visible = (replyTarget != null || editingMessage != null) && !recordingState.isRecording,
                enter = NetzMotion.panelEnter(),
                exit = NetzMotion.panelExit(),
            ) {
                val barTitle = if (editingMessage != null) {
                    "Редактирование"
                } else {
                    "Ответ: ${replyTarget?.senderName.orEmpty()}"
                }
                val barSubtitle = editingMessage?.body?.toPreviewText()
                    ?: replyTarget?.body?.toPreviewText()
                    ?: ""
                val barIcon = if (editingMessage != null) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = barIcon,
                        contentDescription = null,
                        tint = colors.emerald,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.emerald),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = barTitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = colors.emerald,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = barSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = if (isEditing) onCancelEdit else onCancelReply,
                        modifier = Modifier
                            .size(32.dp)
                            .netzPressScale(scale = 0.9f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Отмена",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (recordingState.isRecording) {
                VoiceRecordBar(
                    recordingState = recordingState,
                    onCancel = onCancelVoiceRecord,
                    onSend = onSendVoiceRecord,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    IconButton(
                        onClick = onToggleStickerDrawer,
                        modifier = Modifier
                            .size(42.dp)
                            .netzPressScale(scale = 0.9f),
                    ) {
                        Icon(
                            imageVector = if (showStickerDrawer) Icons.Rounded.Keyboard else Icons.Rounded.EmojiEmotions,
                            contentDescription = if (showStickerDrawer) "Скрыть панель стикеров" else "Стикеры, GIF и эмодзи",
                            tint = if (showStickerDrawer) colors.neonMint else colors.textSecondary,
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(0.5.dp, colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp, max = 140.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (text.isEmpty()) {
                                    Text(
                                        text = if (isEditing) "Изменить сообщение…" else "Сообщение…",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.textMuted,
                                    )
                                }
                                BasicTextField(
                                    value = text,
                                    onValueChange = onTextChanged,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                                    cursorBrush = SolidColor(colors.neonMint),
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = onToggleAttachMenu,
                                    enabled = !isEditing,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .netzPressScale(scale = 0.9f, enabled = !isEditing),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AttachFile,
                                        contentDescription = "Прикрепить",
                                        tint = if (isEditing) colors.textMuted else colors.textSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showAttachMenu,
                                    onDismissRequest = onDismissAttachMenu,
                                    containerColor = colors.surfaceElevated,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Фото", color = colors.textPrimary) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.PhotoLibrary,
                                                contentDescription = null,
                                                tint = colors.emerald,
                                            )
                                        },
                                        onClick = onPickPhoto,
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Файл", color = colors.textPrimary) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.InsertDriveFile,
                                                contentDescription = null,
                                                tint = colors.neonMint,
                                            )
                                        },
                                        onClick = onPickFile,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    val actionMode = when {
                        showMicButton -> 0
                        isEditing -> 2
                        else -> 1
                    }
                    val iconSpin = remember { Animatable(0f) }
                    LaunchedEffect(actionMode) {
                        iconSpin.snapTo(-32f)
                        iconSpin.animateTo(0f, animationSpec = NetzMotion.BouncyFloatSpec)
                    }

                    Box {
                        AnimatedContent(
                            targetState = actionMode,
                            transitionSpec = {
                                (
                                    scaleIn(
                                        initialScale = 0.65f,
                                        animationSpec = NetzMotion.BouncyFloatSpec,
                                    ) + fadeIn(tween(140))
                                ) togetherWith (
                                    scaleOut(
                                        targetScale = 0.65f,
                                        animationSpec = NetzMotion.SnappyFloatSpec,
                                    ) + fadeOut(tween(110))
                                )
                            },
                            label = "composer_mic_send_button",
                        ) { mode ->
                            if (mode == 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.emerald,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .netzPressScale(scale = 0.9f)
                                        .clip(CircleShape)
                                        .clickable(onClick = onStartVoiceRecord),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Mic,
                                            contentDescription = "Записать голосовое сообщение",
                                            tint = Color(0xFF031A12),
                                            modifier = Modifier
                                                .size(21.dp)
                                                .graphicsLayer { rotationZ = iconSpin.value },
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = if (canSend) colors.emerald else colors.surfaceHighlight,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .netzPressScale(scale = 0.9f, enabled = canSend)
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            enabled = canSend,
                                            onClick = onSendClick,
                                            onLongClick = if (!isEditing) onOpenSendOptionsMenu else null,
                                        ),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isSending) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = Color(0xFF031A12),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (mode == 2) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Send,
                                                contentDescription = if (mode == 2) "Сохранить" else "Отправить (удерживайте для опций)",
                                                tint = if (canSend) Color(0xFF031A12) else colors.textMuted,
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .graphicsLayer { rotationZ = iconSpin.value },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (!isEditing) {
                            SendOptionsMenuAndScheduleDialog(
                                expanded = showSendOptionsMenu,
                                onDismiss = onDismissSendOptionsMenu,
                                onSendSilent = onSendSilent,
                                onScheduleClick = onOpenScheduleDialog,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = NetzTheme.colors.textPrimary,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
        )
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun extractCopyableText(body: MessageBody): String = when (body) {
    is MessageBody.Text -> body.text
    is MessageBody.Photo -> body.photo.caption
    is MessageBody.Document -> body.document.caption
    is MessageBody.Video -> body.caption
    is MessageBody.Voice -> body.caption
    is MessageBody.Animation -> body.caption
    else -> ""
}

private fun extractMediaCaption(body: MessageBody): String = when (body) {
    is MessageBody.Photo -> body.photo.caption
    is MessageBody.Video -> body.caption
    else -> ""
}

private fun decodeMiniPreview(bytes: ByteArray?): ImageBitmap? {
    if (bytes == null || bytes.isEmpty()) return null
    return runCatching {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }.getOrNull()
}

private fun computeInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    }
}

private fun formatDateHeaderLabel(epochSec: Int): String {
    val zoneId = ZoneId.systemDefault()
    val date = Instant.ofEpochSecond(epochSec.toLong()).atZone(zoneId).toLocalDate()
    val today = LocalDate.now(zoneId)
    return NetzRussianFormat.formatDateDivider(date, today)
}

private fun formatRevisionTimestamp(epochSec: Int): String {
    if (epochSec <= 0) return ""
    val zoned = Instant.ofEpochSecond(epochSec.toLong()).atZone(ZoneId.systemDefault())
    val dateLabel = formatDateHeaderLabel(epochSec)
    val timeLabel = CHAT_TIME_FORMATTER.format(zoned)
    return "$dateLabel • $timeLabel"
}

private fun formatExactTimestamp(epochSec: Int): String =
    NetzRussianFormat.formatExactDateTime(epochSec)

private fun formatDuration(durationSec: Int): String {
    if (durationSec <= 0) return ""
    return NetzRussianFormat.formatDurationSeconds(durationSec)
}

private fun formatUserPresence(user: UserProfile): String =
    NetzRussianFormat.formatPresence(
        presence = user.presence,
        lastSeenEpochSec = user.lastSeenEpochSec,
        isBot = user.isBot,
    )
