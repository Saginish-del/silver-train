package com.netzgram.feature.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.netzgram.core.designsystem.NetzAnimatedCounter
import com.netzgram.core.designsystem.NetzEmptyState
import com.netzgram.core.designsystem.NetzErrorBanner
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzShimmerListPlaceholder
import com.netzgram.core.designsystem.NetzSquircleIcon
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.designsystem.netzTranslucentBarColor
import com.netzgram.core.model.MessageEditRevision
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.VaultDeletedMessage
import com.netzgram.core.model.VaultEditedMessage
import com.netzgram.core.model.toPlainText
import com.netzgram.core.model.toPreviewText
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VaultTab {
    DELETED,
    EDITED,
}

data class VaultChatFilter(
    val chatId: Long,
    val chatTitle: String,
)

data class VaultUiState(
    val selectedTab: VaultTab = VaultTab.DELETED,
    val allDeletedMessages: List<VaultDeletedMessage> = emptyList(),
    val filteredDeletedMessages: List<VaultDeletedMessage> = emptyList(),
    val allEditedMessages: List<VaultEditedMessage> = emptyList(),
    val filteredEditedMessages: List<VaultEditedMessage> = emptyList(),
    val availableChats: List<VaultChatFilter> = emptyList(),
    val selectedChatId: Long? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
) {
    val totalVaultCount: Int
        get() = allDeletedMessages.size + allEditedMessages.size

    val hasExportableItems: Boolean
        get() = when (selectedTab) {
            VaultTab.DELETED -> filteredDeletedMessages.isNotEmpty()
            VaultTab.EDITED -> filteredEditedMessages.isNotEmpty()
        }
}

class VaultViewModel(
    private val messageRepository: MessageRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VaultUiState())
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    private var deletedLoaded = false
    private var editedLoaded = false

    init {
        observeVault()
    }

    private fun observeVault() {
        viewModelScope.launch {
            messageRepository.observeVaultDeletedMessages()
                .catch { throwable ->
                    deletedLoaded = true
                    _uiState.update { state ->
                        state.copy(
                            isLoading = !(deletedLoaded && editedLoaded),
                            errorMessage = throwable.message ?: "Не удалось загрузить удалённые сообщения из Сейфа.",
                        )
                    }
                }
                .collect { items ->
                    deletedLoaded = true
                    _uiState.update { state ->
                        recomputeState(
                            state = state,
                            deleted = items,
                            edited = state.allEditedMessages,
                            selectedChatId = state.selectedChatId,
                            searchQuery = state.searchQuery,
                            isLoading = !(deletedLoaded && editedLoaded),
                            errorMessage = null,
                        )
                    }
                }
        }

        viewModelScope.launch {
            messageRepository.observeVaultEditedMessages()
                .catch { throwable ->
                    editedLoaded = true
                    _uiState.update { state ->
                        state.copy(
                            isLoading = !(deletedLoaded && editedLoaded),
                            errorMessage = throwable.message ?: "Не удалось загрузить историю правок из Сейфа.",
                        )
                    }
                }
                .collect { items ->
                    editedLoaded = true
                    _uiState.update { state ->
                        recomputeState(
                            state = state,
                            deleted = state.allDeletedMessages,
                            edited = items,
                            selectedChatId = state.selectedChatId,
                            searchQuery = state.searchQuery,
                            isLoading = !(deletedLoaded && editedLoaded),
                            errorMessage = null,
                        )
                    }
                }
        }
    }

    fun selectTab(tab: VaultTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectChatFilter(chatId: Long?) {
        _uiState.update { state ->
            recomputeState(
                state = state,
                deleted = state.allDeletedMessages,
                edited = state.allEditedMessages,
                selectedChatId = chatId,
                searchQuery = state.searchQuery,
                isLoading = state.isLoading,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { state ->
            recomputeState(
                state = state,
                deleted = state.allDeletedMessages,
                edited = state.allEditedMessages,
                selectedChatId = state.selectedChatId,
                searchQuery = query,
                isLoading = state.isLoading,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun clearSearch() {
        updateSearchQuery("")
    }

    fun clearFilters() {
        _uiState.update { state ->
            recomputeState(
                state = state,
                deleted = state.allDeletedMessages,
                edited = state.allEditedMessages,
                selectedChatId = null,
                searchQuery = "",
                isLoading = state.isLoading,
                errorMessage = state.errorMessage,
            )
        }
    }

    fun exportSubject(): String = when (_uiState.value.selectedTab) {
        VaultTab.DELETED -> "Экспорт Сейфа Netzgram — удалённые сообщения"
        VaultTab.EDITED -> "Экспорт Сейфа Netzgram — изменённые сообщения"
    }

    fun buildCurrentTabExportText(): String? {
        val state = _uiState.value
        val activeChatLabel = state.selectedChatId?.let { id ->
            val chat = state.availableChats.firstOrNull { it.chatId == id }
            "${chat?.chatTitle ?: "Чат #$id"} (ID: $id)"
        } ?: "Все чаты"

        val sb = StringBuilder()
        when (state.selectedTab) {
            VaultTab.DELETED -> {
                val items = state.filteredDeletedMessages
                if (items.isEmpty()) return null
                sb.appendLine("Сейф Netzgram — удалённые сообщения")
                sb.appendLine("Фильтр чата: $activeChatLabel")
                if (state.searchQuery.isNotBlank()) {
                    sb.appendLine("Поисковый запрос: ${state.searchQuery.trim()}")
                }
                sb.appendLine("Всего: ${NetzRussianFormat.formatMessages(items.size)}")
                sb.appendLine("========================================")
                items.forEachIndexed { index, item ->
                    val plain = item.message.body.toPlainText().ifBlank { item.message.body.toPreviewText() }
                    val chatName = item.chatTitle.ifBlank { "Чат #${item.chatId}" }
                    val sender = item.message.senderName.ifBlank { "Пользователь #${item.message.senderId}" }
                    sb.appendLine()
                    sb.appendLine("[${index + 1}] $chatName (ID чата: ${item.chatId})")
                    sb.appendLine("Отправитель: $sender")
                    sb.appendLine("Дата: ${formatVaultExportTimestamp(item.message.dateEpochSec)}")
                    sb.appendLine("Статус: удалено")
                    sb.appendLine("Сообщение:")
                    sb.appendLine(plain.ifBlank { "(Пустое сообщение)" })
                    sb.appendLine("----------------------------------------")
                }
            }
            VaultTab.EDITED -> {
                val items = state.filteredEditedMessages
                if (items.isEmpty()) return null
                sb.appendLine("Сейф Netzgram — изменённые сообщения")
                sb.appendLine("Фильтр чата: $activeChatLabel")
                if (state.searchQuery.isNotBlank()) {
                    sb.appendLine("Поисковый запрос: ${state.searchQuery.trim()}")
                }
                sb.appendLine("Всего: ${NetzRussianFormat.formatMessages(items.size)}")
                sb.appendLine("========================================")
                items.forEachIndexed { index, item ->
                    val plain = item.message.body.toPlainText().ifBlank { item.message.body.toPreviewText() }
                    val chatName = item.chatTitle.ifBlank { "Чат #${item.chatId}" }
                    val sender = item.message.senderName.ifBlank { "Пользователь #${item.message.senderId}" }
                    val chronologicalRevisions = item.revisions.sortedWith(
                        compareBy<MessageEditRevision>({ it.editedAtEpochSec }, { it.id }),
                    )
                    sb.appendLine()
                    sb.appendLine("[${index + 1}] $chatName (ID чата: ${item.chatId})")
                    sb.appendLine("Отправитель: $sender")
                    sb.appendLine("Дата отправки: ${formatVaultExportTimestamp(item.message.dateEpochSec)}")
                    if (item.message.editDateEpochSec > 0) {
                        sb.appendLine("Последнее изменение: ${formatVaultExportTimestamp(item.message.editDateEpochSec)}")
                    }
                    sb.appendLine("Текущий текст:")
                    sb.appendLine(plain.ifBlank { "(Пустое сообщение)" })
                    if (chronologicalRevisions.isNotEmpty()) {
                        sb.appendLine("История правок (${NetzRussianFormat.formatRevisions(chronologicalRevisions.size)}):")
                        chronologicalRevisions.forEachIndexed { revIndex, rev ->
                            sb.appendLine(
                                "  #${revIndex + 1} [${formatVaultExportTimestamp(rev.editedAtEpochSec)}]: ${rev.previousText}",
                            )
                        }
                    }
                    sb.appendLine("----------------------------------------")
                }
            }
        }
        return sb.toString().trimEnd()
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun recomputeState(
        state: VaultUiState,
        deleted: List<VaultDeletedMessage>,
        edited: List<VaultEditedMessage>,
        selectedChatId: Long?,
        searchQuery: String,
        isLoading: Boolean,
        errorMessage: String?,
    ): VaultUiState {
        val availableChats = collectDistinctChats(deleted, edited)
        val resolvedChatId = selectedChatId?.takeIf { id -> availableChats.any { it.chatId == id } }
        return state.copy(
            allDeletedMessages = deleted,
            filteredDeletedMessages = filterDeletedMessages(deleted, resolvedChatId, searchQuery),
            allEditedMessages = edited,
            filteredEditedMessages = filterEditedMessages(edited, resolvedChatId, searchQuery),
            availableChats = availableChats,
            selectedChatId = resolvedChatId,
            searchQuery = searchQuery,
            isLoading = isLoading,
            errorMessage = errorMessage,
        )
    }

    private fun collectDistinctChats(
        deleted: List<VaultDeletedMessage>,
        edited: List<VaultEditedMessage>,
    ): List<VaultChatFilter> {
        val chatTitles = LinkedHashMap<Long, String>()
        deleted.forEach { item ->
            val title = item.chatTitle.ifBlank { "Чат #${item.chatId}" }
            if (!chatTitles.containsKey(item.chatId) || chatTitles[item.chatId].isNullOrBlank()) {
                chatTitles[item.chatId] = title
            }
        }
        edited.forEach { item ->
            val title = item.chatTitle.ifBlank { "Чат #${item.chatId}" }
            if (!chatTitles.containsKey(item.chatId) || chatTitles[item.chatId].isNullOrBlank()) {
                chatTitles[item.chatId] = title
            }
        }
        return chatTitles.entries.map { (chatId, title) ->
            VaultChatFilter(chatId = chatId, chatTitle = title)
        }
    }

    private fun filterDeletedMessages(
        items: List<VaultDeletedMessage>,
        selectedChatId: Long?,
        query: String,
    ): List<VaultDeletedMessage> {
        val trimmed = query.trim().lowercase(Locale.getDefault())
        return items.filter { item ->
            val matchesChat = selectedChatId == null || item.chatId == selectedChatId
            if (!matchesChat) return@filter false
            if (trimmed.isEmpty()) return@filter true
            item.chatTitle.lowercase(Locale.getDefault()).contains(trimmed) ||
                item.message.senderName.lowercase(Locale.getDefault()).contains(trimmed) ||
                item.message.body.toPreviewText().lowercase(Locale.getDefault()).contains(trimmed) ||
                item.message.body.toPlainText().lowercase(Locale.getDefault()).contains(trimmed) ||
                item.chatId.toString().contains(trimmed)
        }
    }

    private fun filterEditedMessages(
        items: List<VaultEditedMessage>,
        selectedChatId: Long?,
        query: String,
    ): List<VaultEditedMessage> {
        val trimmed = query.trim().lowercase(Locale.getDefault())
        return items.filter { item ->
            val matchesChat = selectedChatId == null || item.chatId == selectedChatId
            if (!matchesChat) return@filter false
            if (trimmed.isEmpty()) return@filter true
            item.chatTitle.lowercase(Locale.getDefault()).contains(trimmed) ||
                item.message.senderName.lowercase(Locale.getDefault()).contains(trimmed) ||
                item.message.body.toPreviewText().lowercase(Locale.getDefault()).contains(trimmed) ||
                item.message.body.toPlainText().lowercase(Locale.getDefault()).contains(trimmed) ||
                item.revisions.any { it.previousText.lowercase(Locale.getDefault()).contains(trimmed) } ||
                item.chatId.toString().contains(trimmed)
        }
    }

    companion object {
        fun factory(messageRepository: MessageRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(VaultViewModel::class.java)) {
                        "Неизвестный класс ViewModel: ${modelClass.name}"
                    }
                    return VaultViewModel(messageRepository = messageRepository) as T
                }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    viewModel: VaultViewModel,
    onNavigateBack: () -> Unit,
    onOpenChat: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.obsidianBg,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = colors.surfaceElevated,
                    contentColor = colors.textPrimary,
                    actionColor = colors.neonMint,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Сейф",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 24.dp, minHeight = 20.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.emerald)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                NetzAnimatedCounter(
                                    count = uiState.totalVaultCount,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = NetzMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = Color(0xFF031A12),
                                )
                            }
                        }
                        Text(
                            text = "удалённые и изменённые сообщения",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.netzPressScale(scale = 0.90f),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад",
                            tint = colors.textPrimary,
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            val exportText = viewModel.buildCurrentTabExportText()
                            if (exportText.isNullOrBlank()) {
                                viewModel.showMessage("На этой вкладке нечего экспортировать")
                            } else {
                                val shared = shareVaultExport(
                                    context = context,
                                    subject = viewModel.exportSubject(),
                                    body = exportText,
                                )
                                if (!shared) {
                                    viewModel.showMessage("Не найдено приложение для отправки экспорта")
                                }
                            }
                        },
                        enabled = uiState.hasExportableItems,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.netzPressScale(scale = 0.94f, enabled = uiState.hasExportableItems),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Экспортировать Сейф",
                            tint = if (uiState.hasExportableItems) colors.neonMint else colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Экспорт",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (uiState.hasExportableItems) colors.neonMint else colors.textMuted,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = netzTranslucentBarColor(alpha = 0.92f),
                    scrolledContainerColor = netzTranslucentBarColor(alpha = 0.96f),
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.neonMint,
                    trackColor = colors.surfaceElevated,
                )
            }

            val selectedTabIndex = if (uiState.selectedTab == VaultTab.DELETED) 0 else 1
            PrimaryTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = colors.obsidianBg,
                contentColor = colors.emerald,
                indicator = {
                    TabRowDefaults.PrimaryIndicator(
                        modifier = Modifier
                            .tabIndicatorOffset(selectedTabIndex, matchContentSize = true)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                        width = Dp.Unspecified,
                        height = 3.dp,
                        color = colors.emerald,
                    )
                },
                divider = {
                    NetzHairlineDivider(color = colors.border)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Tab(
                    selected = uiState.selectedTab == VaultTab.DELETED,
                    onClick = { viewModel.selectTab(VaultTab.DELETED) },
                    selectedContentColor = colors.textPrimary,
                    unselectedContentColor = colors.textSecondary,
                    modifier = Modifier
                        .height(46.dp)
                        .netzPressScale(scale = 0.96f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = if (uiState.selectedTab == VaultTab.DELETED) colors.neonMint else colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Удалённые",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (uiState.selectedTab == VaultTab.DELETED) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Medium
                                },
                            ),
                            color = if (uiState.selectedTab == VaultTab.DELETED) {
                                colors.textPrimary
                            } else {
                                colors.textSecondary
                            },
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 20.dp, minHeight = 18.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (uiState.selectedTab == VaultTab.DELETED) {
                                        colors.emerald.copy(alpha = 0.22f)
                                    } else {
                                        colors.surfaceElevated
                                    },
                                )
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            NetzAnimatedCounter(
                                count = uiState.allDeletedMessages.size,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = NetzMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (uiState.selectedTab == VaultTab.DELETED) {
                                    colors.neonMint
                                } else {
                                    colors.textSecondary
                                },
                            )
                        }
                    }
                }

                Tab(
                    selected = uiState.selectedTab == VaultTab.EDITED,
                    onClick = { viewModel.selectTab(VaultTab.EDITED) },
                    selectedContentColor = colors.textPrimary,
                    unselectedContentColor = colors.textSecondary,
                    modifier = Modifier
                        .height(46.dp)
                        .netzPressScale(scale = 0.96f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = if (uiState.selectedTab == VaultTab.EDITED) colors.warning else colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Изменённые",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (uiState.selectedTab == VaultTab.EDITED) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Medium
                                },
                            ),
                            color = if (uiState.selectedTab == VaultTab.EDITED) {
                                colors.textPrimary
                            } else {
                                colors.textSecondary
                            },
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 20.dp, minHeight = 18.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (uiState.selectedTab == VaultTab.EDITED) {
                                        colors.warning.copy(alpha = 0.20f)
                                    } else {
                                        colors.surfaceElevated
                                    },
                                )
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            NetzAnimatedCounter(
                                count = uiState.allEditedMessages.size,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = NetzMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (uiState.selectedTab == VaultTab.EDITED) {
                                    colors.warning
                                } else {
                                    colors.textSecondary
                                },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                placeholder = {
                    Text(
                        text = "Поиск по сообщениям, правкам, чатам, авторам и ID…",
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.emerald,
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = viewModel::clearSearch,
                            modifier = Modifier.netzPressScale(scale = 0.90f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Очистить поиск",
                                tint = colors.textSecondary,
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.emerald,
                    unfocusedBorderColor = colors.border,
                    focusedContainerColor = colors.surfaceElevated,
                    unfocusedContainerColor = colors.surface,
                    cursorColor = colors.neonMint,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )

            if (uiState.availableChats.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "filter_all_chats") {
                        val selected = uiState.selectedChatId == null
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectChatFilter(null) },
                            label = {
                                Text(
                                    text = "Все чаты",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surfaceElevated,
                                labelColor = colors.textSecondary,
                                selectedContainerColor = colors.emeraldSubtle,
                                selectedLabelColor = colors.neonMint,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = colors.border,
                                selectedBorderColor = colors.emerald,
                            ),
                            modifier = Modifier.netzPressScale(scale = 0.95f),
                        )
                    }

                    items(
                        items = uiState.availableChats,
                        key = { chat -> "filter_chat_${chat.chatId}" },
                    ) { chat ->
                        val selected = uiState.selectedChatId == chat.chatId
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectChatFilter(chat.chatId) },
                            label = {
                                Text(
                                    text = chat.chatTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surfaceElevated,
                                labelColor = colors.textSecondary,
                                selectedContainerColor = colors.emeraldSubtle,
                                selectedLabelColor = colors.neonMint,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = colors.border,
                                selectedBorderColor = colors.emerald,
                            ),
                            modifier = Modifier.netzPressScale(scale = 0.95f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                NetzErrorBanner(
                    message = uiState.errorMessage!!,
                    onDismiss = viewModel::dismissError,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            when (uiState.selectedTab) {
                VaultTab.DELETED -> {
                    when {
                        uiState.isLoading && uiState.allDeletedMessages.isEmpty() -> {
                            NetzShimmerListPlaceholder(
                                itemCount = 6,
                                showAvatar = true,
                                avatarSize = 36.dp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        !uiState.isLoading && uiState.allDeletedMessages.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                NetzEmptyState(
                                    icon = Icons.Rounded.Shield,
                                    title = "Нет удалённых сообщений",
                                    subtitle = "Здесь будут безопасно сохраняться сообщения, удалённые собеседниками. Включите модуль Сейфа в разделе Netz Core, чтобы архивировать удалённые сообщения.",
                                )
                            }
                        }
                        !uiState.isLoading && uiState.filteredDeletedMessages.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                NetzEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Удалённые сообщения не найдены",
                                    subtitle = buildNoMatchSubtitle(uiState.searchQuery, uiState.selectedChatId != null),
                                    actionLabel = "Сбросить фильтры",
                                    onAction = viewModel::clearFilters,
                                )
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = uiState.filteredDeletedMessages,
                                    key = { item -> "del_${item.chatId}_${item.message.id}" },
                                ) { item ->
                                    VaultDeletedCard(
                                        item = item,
                                        onOpenChat = { onOpenChat(item.chatId) },
                                        onCopyChatId = { chatId ->
                                            copyVaultText(context, "ID чата Netzgram", chatId.toString())
                                            viewModel.showMessage("ID чата скопирован: $chatId")
                                        },
                                        onCopyPlainText = { plainText ->
                                            copyVaultText(context, "Сообщение Netzgram", plainText)
                                            viewModel.showMessage("Текст скопирован")
                                        },
                                    )
                                }

                                item(key = "vault_deleted_footer_spacer") {
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            }
                        }
                    }
                }
                VaultTab.EDITED -> {
                    when {
                        uiState.isLoading && uiState.allEditedMessages.isEmpty() -> {
                            NetzShimmerListPlaceholder(
                                itemCount = 6,
                                showAvatar = true,
                                avatarSize = 36.dp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        !uiState.isLoading && uiState.allEditedMessages.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                NetzEmptyState(
                                    icon = Icons.Rounded.History,
                                    title = "Нет изменённых сообщений",
                                    subtitle = "Здесь будут автоматически появляться отредактированные сообщения и история их предыдущих версий.",
                                )
                            }
                        }
                        !uiState.isLoading && uiState.filteredEditedMessages.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                NetzEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Изменённые сообщения не найдены",
                                    subtitle = buildNoMatchSubtitle(uiState.searchQuery, uiState.selectedChatId != null),
                                    actionLabel = "Сбросить фильтры",
                                    onAction = viewModel::clearFilters,
                                )
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = uiState.filteredEditedMessages,
                                    key = { item -> "edit_${item.chatId}_${item.message.id}" },
                                ) { item ->
                                    VaultEditedCard(
                                        item = item,
                                        onOpenChat = { onOpenChat(item.chatId) },
                                        onCopyChatId = { chatId ->
                                            copyVaultText(context, "ID чата Netzgram", chatId.toString())
                                            viewModel.showMessage("ID чата скопирован: $chatId")
                                        },
                                        onCopyPlainText = { plainText ->
                                            copyVaultText(context, "Сообщение Netzgram", plainText)
                                            viewModel.showMessage("Текст скопирован")
                                        },
                                    )
                                }

                                item(key = "vault_edited_footer_spacer") {
                                    Spacer(modifier = Modifier.height(16.dp))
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
private fun VaultDeletedCard(
    item: VaultDeletedMessage,
    onOpenChat: () -> Unit,
    onCopyChatId: (Long) -> Unit,
    onCopyPlainText: (String) -> Unit,
) {
    val colors = NetzTheme.colors
    val previewText = remember(item.message.body) { item.message.body.toPreviewText() }
    val plainText = remember(item.message.body) {
        item.message.body.toPlainText().ifBlank { item.message.body.toPreviewText() }
    }
    val formattedDate = remember(item.message.dateEpochSec) { formatVaultTimestamp(item.message.dateEpochSec) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.985f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenChat),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(0.8.dp, colors.emerald.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NetzSquircleIcon(
                    icon = Icons.Rounded.DeleteOutline,
                    tint = colors.neonMint,
                    containerColor = colors.emeraldSubtle,
                    borderColor = colors.emerald.copy(alpha = 0.35f),
                    size = 36.dp,
                    iconSize = 18.dp,
                    cornerRadius = 11.dp,
                    contentDescription = "Удалённое сообщение",
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.chatTitle.ifBlank { "Чат #${item.chatId}" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .netzPressScale(scale = 0.94f)
                            .clickable { onCopyChatId(item.chatId) }
                            .padding(vertical = 1.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "ID: ${item.chatId}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = NetzMonoFontFamily),
                            color = colors.emerald,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Копировать ID чата",
                            tint = colors.emerald,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.emerald.copy(alpha = 0.14f),
                    border = BorderStroke(0.5.dp, colors.neonMint.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = "удалено",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = NetzMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.neonMint,
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(0.5.dp, colors.border),
            ) {
                Text(
                    text = previewText.ifBlank { "Пустое сообщение" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            NetzHairlineDivider(color = colors.border.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(8.dp))

            VaultCardFooter(
                senderName = item.message.senderName.ifBlank { "Пользователь #${item.message.senderId}" },
                timestamp = formattedDate,
                onCopyPlain = { onCopyPlainText(plainText) },
                onOpenChat = onOpenChat,
            )
        }
    }
}

@Composable
private fun VaultEditedCard(
    item: VaultEditedMessage,
    onOpenChat: () -> Unit,
    onCopyChatId: (Long) -> Unit,
    onCopyPlainText: (String) -> Unit,
) {
    val colors = NetzTheme.colors
    val currentPreviewText = remember(item.message.body) { item.message.body.toPreviewText() }
    val plainText = remember(item.message.body) {
        item.message.body.toPlainText().ifBlank { item.message.body.toPreviewText() }
    }
    val formattedDate = remember(item.message.dateEpochSec) { formatVaultTimestamp(item.message.dateEpochSec) }
    val formattedEditDate = remember(item.message.editDateEpochSec) {
        if (item.message.editDateEpochSec > 0) formatVaultTimestamp(item.message.editDateEpochSec) else null
    }
    val chronologicalRevisions = remember(item.revisions) {
        item.revisions.sortedWith(compareBy<MessageEditRevision>({ it.editedAtEpochSec }, { it.id }))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.985f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenChat),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(0.8.dp, colors.warning.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NetzSquircleIcon(
                    icon = Icons.Rounded.History,
                    tint = colors.warning,
                    containerColor = colors.warning.copy(alpha = 0.14f),
                    borderColor = colors.warning.copy(alpha = 0.4f),
                    size = 36.dp,
                    iconSize = 18.dp,
                    cornerRadius = 11.dp,
                    contentDescription = "Изменённое сообщение",
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.chatTitle.ifBlank { "Чат #${item.chatId}" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .netzPressScale(scale = 0.94f)
                            .clickable { onCopyChatId(item.chatId) }
                            .padding(vertical = 1.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "ID: ${item.chatId}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = NetzMonoFontFamily),
                            color = colors.emerald,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Копировать ID чата",
                            tint = colors.emerald,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.warning.copy(alpha = 0.14f),
                    border = BorderStroke(0.5.dp, colors.warning.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = if (chronologicalRevisions.isNotEmpty()) {
                            "изменено · ${chronologicalRevisions.size}"
                        } else {
                            "изменено"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = NetzMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.warning,
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "ТЕКУЩИЙ ТЕКСТ",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = NetzMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.neonMint,
                    ),
                )
                if (formattedEditDate != null) {
                    Text(
                        text = "Изменено $formattedEditDate",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = NetzMonoFontFamily),
                        color = colors.textMuted,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.35f)),
            ) {
                Text(
                    text = currentPreviewText.ifBlank { "Пустое сообщение" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "ПРЕДЫДУЩИЕ ВЕРСИИ (${NetzRussianFormat.formatRevisions(chronologicalRevisions.size)})",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = NetzMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                ),
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (chronologicalRevisions.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = colors.obsidianBg.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, colors.border),
                ) {
                    Text(
                        text = "Сообщение было изменено до начала локальной записи истории правок.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    chronologicalRevisions.forEachIndexed { idx, revision ->
                        key(revision.id, idx) {
                            val revTimestamp = remember(revision.editedAtEpochSec) {
                                formatVaultTimestamp(revision.editedAtEpochSec)
                            }
                            val nextText = if (idx < chronologicalRevisions.lastIndex) {
                                chronologicalRevisions[idx + 1].previousText
                            } else {
                                currentPreviewText
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = colors.obsidianBg.copy(alpha = 0.65f),
                                border = BorderStroke(0.5.dp, colors.border),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Версия #${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = NetzMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.warning,
                                            ),
                                        )
                                        Text(
                                            text = revTimestamp,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = NetzMonoFontFamily,
                                            ),
                                            color = colors.textMuted,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    VaultEditDiffView(
                                        oldText = revision.previousText,
                                        newText = nextText,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            NetzHairlineDivider(color = colors.border.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(8.dp))

            VaultCardFooter(
                senderName = item.message.senderName.ifBlank { "Пользователь #${item.message.senderId}" },
                timestamp = formattedDate,
                onCopyPlain = { onCopyPlainText(plainText) },
                onOpenChat = onOpenChat,
            )
        }
    }
}

@Composable
private fun VaultCardFooter(
    senderName: String,
    timestamp: String,
    onCopyPlain: () -> Unit,
    onOpenChat: () -> Unit,
) {
    val colors = NetzTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.PersonOutline,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = senderName,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = timestamp,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = NetzMonoFontFamily),
                color = colors.textMuted,
                maxLines = 1,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onCopyPlain,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(32.dp)
                    .netzPressScale(scale = 0.94f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = colors.emerald,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Копировать",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.emerald,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            TextButton(
                onClick = onOpenChat,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(32.dp)
                    .netzPressScale(scale = 0.94f),
            ) {
                Text(
                    text = "Открыть чат",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.neonMint,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = colors.neonMint,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

private fun buildNoMatchSubtitle(searchQuery: String, hasChatFilter: Boolean): String {
    val trimmed = searchQuery.trim()
    return when {
        trimmed.isNotEmpty() && hasChatFilter ->
            "По запросу «$trimmed» ничего не найдено в выбранном чате."
        trimmed.isNotEmpty() ->
            "На этой вкладке ничего не найдено по запросу «$trimmed»."
        hasChatFilter ->
            "В выбранном чате нет архивированных сообщений на этой вкладке."
        else ->
            "Нет сообщений, соответствующих выбранным фильтрам."
    }
}

private fun copyVaultText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareVaultExport(context: Context, subject: String, body: String): Boolean {
    return try {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(sendIntent, "Экспорт Сейфа Netzgram").apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: Throwable) {
        false
    }
}

private fun formatVaultTimestamp(epochSec: Int): String {
    if (epochSec <= 0) return "Дата неизвестна"
    return NetzRussianFormat.formatDateTime(epochSec)
}

private fun formatVaultExportTimestamp(epochSec: Int): String {
    if (epochSec <= 0) return "Дата неизвестна"
    return NetzRussianFormat.formatExactDateTime(epochSec)
}
