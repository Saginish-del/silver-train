package com.netzgram.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AuthRepository
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.ChatDensity
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.NetzCoreFeatureState
import com.netzgram.core.model.NetzCoreRegistry
import com.netzgram.core.model.NetzSettingsRepository
import com.netzgram.core.model.StorageStats
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.UserRepository
import com.netzgram.core.model.VideoNoteQuality
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val currentUser: UserProfile? = null,
    val avatarPath: String? = null,
    val appearance: AppearanceSettings = AppearanceSettings(),
    val netzCoreFeatures: List<NetzCoreFeatureState> = emptyList(),
    val vaultDeletedCount: Int = 0,
    val vaultEditedCount: Int = 0,
    val cacheStats: CacheStats = CacheStats(),
    val storageStats: StorageStats = StorageStats(),
    val isLoadingStorageStats: Boolean = false,
    val isLoadingProfile: Boolean = false,
    val isSavingProfile: Boolean = false,
    val isClearingCache: Boolean = false,
    val isSigningOut: Boolean = false,
    val showEditProfileDialog: Boolean = false,
    val showChatLockPinDialog: Boolean = false,
    val showClearCacheDialog: Boolean = false,
    val showSignOutDialog: Boolean = false,
    val profileSaveError: String? = null,
    val chatLockPinError: String? = null,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
) {
    val vaultTotalCount: Int
        get() = vaultDeletedCount + vaultEditedCount
}

class SettingsViewModel(
    private val userRepository: UserRepository,
    private val settingsRepository: NetzSettingsRepository,
    private val netzCoreRegistry: NetzCoreRegistry,
    private val authRepository: AuthRepository,
    private val mediaRepository: MediaRepository,
    private val messageRepository: MessageRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            currentUser = userRepository.currentUser.value,
            avatarPath = userRepository.currentUser.value?.avatar?.localPath?.takeIf { isReadableLocalFile(it) },
            appearance = settingsRepository.appearance.value,
            netzCoreFeatures = netzCoreRegistry.features.value,
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var avatarObserveJob: Job? = null
    private var storageStatsJob: Job? = null
    private var observedAvatarFileId: Int? = null

    init {
        observeStateStreams()
        refreshProfile()
        refreshCacheStats()
    }

    private fun observeStateStreams() {
        viewModelScope.launch {
            userRepository.currentUser.collect { user ->
                _uiState.update { state ->
                    val inlinePath = user?.avatar
                        ?.takeIf { it.hasUsableLocalFile && isReadableLocalFile(it.localPath) }
                        ?.localPath
                    val keptPath = if (user?.avatar?.fileId == observedAvatarFileId) {
                        state.avatarPath?.takeIf { isReadableLocalFile(it) }
                    } else {
                        null
                    }
                    state.copy(
                        currentUser = user,
                        avatarPath = inlinePath ?: keptPath,
                    )
                }
                maybeLoadAvatar(user)
            }
        }

        viewModelScope.launch {
            settingsRepository.appearance.collect { appearance ->
                _uiState.update { it.copy(appearance = appearance) }
            }
        }

        viewModelScope.launch {
            netzCoreRegistry.features.collect { features ->
                _uiState.update { it.copy(netzCoreFeatures = features) }
            }
        }

        viewModelScope.launch {
            messageRepository.observeVaultDeletedMessages()
                .catch { /* Keep previous count on transient DB errors */ }
                .collect { items ->
                    _uiState.update { it.copy(vaultDeletedCount = items.size) }
                }
        }

        viewModelScope.launch {
            messageRepository.observeVaultEditedMessages()
                .catch { /* Keep previous count on transient DB errors */ }
                .collect { items ->
                    _uiState.update { it.copy(vaultEditedCount = items.size) }
                }
        }
    }

    private fun maybeLoadAvatar(user: UserProfile?) {
        val avatar = user?.avatar ?: run {
            avatarObserveJob?.cancel()
            observedAvatarFileId = null
            return
        }

        if (avatar.hasUsableLocalFile && isReadableLocalFile(avatar.localPath)) {
            observedAvatarFileId = avatar.fileId
            _uiState.update { it.copy(avatarPath = avatar.localPath) }
            return
        }

        if (avatar.fileId <= 0) return
        val alreadyObservingSameFile = observedAvatarFileId == avatar.fileId && avatarObserveJob?.isActive == true
        val currentPathValid = isReadableLocalFile(_uiState.value.avatarPath)
        if (alreadyObservingSameFile && currentPathValid) return

        avatarObserveJob?.cancel()
        observedAvatarFileId = avatar.fileId
        avatarObserveJob = viewModelScope.launch {
            val readyPath = mediaRepository.getLocalPathIfReady(avatar.fileId)
            if (!readyPath.isNullOrBlank() && isReadableLocalFile(readyPath)) {
                _uiState.update { it.copy(avatarPath = readyPath) }
                return@launch
            }

            if (avatar.canBeDownloaded) {
                launch {
                    val result = mediaRepository.downloadFile(avatar.fileId, priority = 8)
                    if (result is AppResult.Success && result.data.hasUsableLocalFile && isReadableLocalFile(result.data.localPath)) {
                        _uiState.update { it.copy(avatarPath = result.data.localPath) }
                    }
                }
            }

            mediaRepository.observeFile(avatar.fileId)
                .distinctUntilChanged()
                .catch { /* Ignore transient media stream errors */ }
                .collect { file ->
                    if (file.hasUsableLocalFile && isReadableLocalFile(file.localPath)) {
                        _uiState.update { it.copy(avatarPath = file.localPath) }
                    }
                }
        }
    }

    private fun isReadableLocalFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        if (!path.startsWith("/")) return true
        return runCatching {
            val file = File(path)
            file.exists() && file.length() > 0L
        }.getOrDefault(false)
    }

    fun refreshProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingProfile = true) }
            when (val result = userRepository.refreshCurrentUser()) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoadingProfile = false, currentUser = result.data) }
                    maybeLoadAvatar(result.data)
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingProfile = false,
                            errorMessage = result.message.ifBlank { "Не удалось загрузить профиль." },
                        )
                    }
                }
            }
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch {
            val stats = runCatching { settingsRepository.getCacheStats() }.getOrNull() ?: return@launch
            _uiState.update { it.copy(cacheStats = stats) }
        }
    }

    fun refreshStorageStats(coilCacheDir: File? = null) {
        storageStatsJob?.cancel()
        storageStatsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStorageStats = true) }
            val cacheStats = runCatching { settingsRepository.getCacheStats() }.getOrNull()
            val coilCacheBytes = if (coilCacheDir != null) {
                withContext(ioDispatcher) { calculateDirectorySizeBytes(coilCacheDir) }
            } else {
                _uiState.value.storageStats.coilCacheBytes
            }
            when (val result = messageRepository.getStorageStatistics()) {
                is AppResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            cacheStats = cacheStats ?: state.cacheStats,
                            storageStats = result.data.copy(coilCacheBytes = coilCacheBytes),
                            isLoadingStorageStats = false,
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            cacheStats = cacheStats ?: state.cacheStats,
                            storageStats = state.storageStats.copy(coilCacheBytes = coilCacheBytes),
                            isLoadingStorageStats = false,
                            errorMessage = result.message.ifBlank { "Не удалось загрузить статистику памяти." },
                        )
                    }
                }
            }
        }
    }

    private fun calculateDirectorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    stack.addLast(child)
                } else if (child.isFile) {
                    total += child.length()
                }
            }
        }
        return total
    }

    fun openEditProfileDialog() {
        _uiState.update { it.copy(showEditProfileDialog = true, profileSaveError = null) }
    }

    fun dismissEditProfileDialog() {
        if (_uiState.value.isSavingProfile) return
        _uiState.update { it.copy(showEditProfileDialog = false, profileSaveError = null) }
    }

    fun saveProfile(firstName: String, lastName: String, bio: String) {
        val trimmedFirst = firstName.trim()
        val trimmedLast = lastName.trim()
        val trimmedBio = bio.trim()

        if (trimmedFirst.isEmpty()) {
            _uiState.update { it.copy(profileSaveError = "Имя не может быть пустым.") }
            return
        }

        val current = _uiState.value.currentUser
        val nameChanged = current == null || current.firstName != trimmedFirst || current.lastName != trimmedLast
        val bioChanged = (current?.bio ?: "") != trimmedBio

        if (!nameChanged && !bioChanged) {
            _uiState.update { it.copy(showEditProfileDialog = false, profileSaveError = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingProfile = true, profileSaveError = null) }

            if (nameChanged) {
                when (val result = userRepository.updateProfileName(trimmedFirst, trimmedLast)) {
                    is AppResult.Success -> Unit
                    is AppResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isSavingProfile = false,
                                profileSaveError = result.message.ifBlank { "Не удалось обновить имя." },
                            )
                        }
                        return@launch
                    }
                }
            }

            if (bioChanged) {
                when (val result = userRepository.updateBio(trimmedBio)) {
                    is AppResult.Success -> Unit
                    is AppResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isSavingProfile = false,
                                profileSaveError = result.message.ifBlank { "Не удалось обновить описание." },
                            )
                        }
                        return@launch
                    }
                }
            }

            userRepository.refreshCurrentUser()
            _uiState.update {
                it.copy(
                    isSavingProfile = false,
                    showEditProfileDialog = false,
                    profileSaveError = null,
                    snackbarMessage = "Профиль обновлён",
                )
            }
        }
    }

    fun updateAccent(accent: EmeraldAccent) {
        viewModelScope.launch {
            settingsRepository.updateAccent(accent)
        }
    }

    fun updateDensity(density: ChatDensity) {
        viewModelScope.launch {
            settingsRepository.updateDensity(density)
        }
    }

    fun updateBubbleCornerRadius(radiusDp: Int) {
        val clamped = radiusDp.coerceIn(MIN_BUBBLE_RADIUS_DP, MAX_BUBBLE_RADIUS_DP)
        viewModelScope.launch {
            settingsRepository.updateBubbleCornerRadius(clamped)
        }
    }

    fun updateFontScale(scale: Float) {
        val clamped = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        viewModelScope.launch {
            settingsRepository.updateFontScale(clamped)
        }
    }

    fun updateTrueAmoled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateTrueAmoled(enabled)
        }
    }

    fun updateHidePhoneNumber(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateHidePhoneNumber(enabled)
        }
    }

    fun updateShowTimeWithSeconds(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateShowTimeWithSeconds(enabled)
        }
    }

    fun updateDoubleTapAction(action: DoubleTapAction) {
        viewModelScope.launch {
            settingsRepository.updateDoubleTapAction(action)
        }
    }

    fun updateStickerSize(sizeDp: Int) {
        val clamped = sizeDp.coerceIn(MIN_STICKER_SIZE_DP, MAX_STICKER_SIZE_DP)
        viewModelScope.launch {
            settingsRepository.updateStickerSize(clamped)
        }
    }

    fun updateDisableNextVoiceAutoplay(disabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateDisableNextVoiceAutoplay(disabled)
        }
    }

    fun updateCompactMessageMenu(compact: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateCompactMessageMenu(compact)
        }
    }

    fun updateAutoTranslateChats(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateAutoTranslateChats(enabled)
        }
    }

    fun updateVideoNoteQuality(quality: VideoNoteQuality) {
        viewModelScope.launch {
            settingsRepository.updateVideoNoteQuality(quality)
        }
    }

    fun updateAutoCacheClear(interval: AutoCacheClearInterval) {
        viewModelScope.launch {
            settingsRepository.updateAutoCacheClear(interval)
            if (interval.maxAgeHours > 0) {
                runCatching { messageRepository.optimizeStorage(maxAgeHours = interval.maxAgeHours) }
                val stats = runCatching { settingsRepository.getCacheStats() }.getOrNull()
                val storageResult = messageRepository.getStorageStatistics()
                _uiState.update { state ->
                    state.copy(
                        cacheStats = stats ?: state.cacheStats,
                        storageStats = if (storageResult is AppResult.Success) {
                            storageResult.data.copy(coilCacheBytes = state.storageStats.coilCacheBytes)
                        } else {
                            state.storageStats
                        },
                    )
                }
            }
        }
    }

    fun openChatLockPinDialog() {
        _uiState.update { it.copy(showChatLockPinDialog = true, chatLockPinError = null) }
    }

    fun dismissChatLockPinDialog() {
        _uiState.update { it.copy(showChatLockPinDialog = false, chatLockPinError = null) }
    }

    fun clearChatLockPinError() {
        _uiState.update { it.copy(chatLockPinError = null) }
    }

    fun saveChatLockPin(pin: String, confirmPin: String) {
        val normalizedPin = pin.trim()
        val normalizedConfirm = confirmPin.trim()

        if (normalizedPin.length != CHAT_LOCK_PIN_LENGTH || !normalizedPin.all { it.isDigit() }) {
            _uiState.update { it.copy(chatLockPinError = "Введите ровно 4 цифры.") }
            return
        }
        if (normalizedPin != normalizedConfirm) {
            _uiState.update { it.copy(chatLockPinError = "Коды не совпадают.") }
            return
        }

        val wasConfigured = _uiState.value.appearance.hasChatLockPin
        viewModelScope.launch {
            runCatching {
                settingsRepository.setChatLockPin(normalizedPin)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        showChatLockPinDialog = false,
                        chatLockPinError = null,
                        snackbarMessage = if (wasConfigured) "Код-пароль обновлён" else "Код-пароль установлен",
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(chatLockPinError = throwable.message ?: "Не удалось сохранить код-пароль.")
                }
            }
        }
    }

    fun clearChatLockPin() {
        viewModelScope.launch {
            runCatching {
                settingsRepository.setChatLockPin(null)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        showChatLockPinDialog = false,
                        chatLockPinError = null,
                        snackbarMessage = "Код-пароль удалён",
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(chatLockPinError = throwable.message ?: "Не удалось удалить код-пароль.")
                }
            }
        }
    }

    fun toggleCoreFeature(featureId: String, enabled: Boolean) {
        viewModelScope.launch {
            runCatching {
                netzCoreRegistry.setFeatureEnabled(featureId, enabled)
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(errorMessage = throwable.message ?: "Не удалось переключить модуль Netz Core.")
                }
            }
        }
    }

    fun requestClearCache() {
        _uiState.update { it.copy(showClearCacheDialog = true) }
    }

    fun dismissClearCacheDialog() {
        if (_uiState.value.isClearingCache) return
        _uiState.update { it.copy(showClearCacheDialog = false) }
    }

    fun confirmClearCache(coilCacheDir: File? = null) {
        if (_uiState.value.isClearingCache) return
        storageStatsJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(isClearingCache = true, showClearCacheDialog = false) }
            when (val result = settingsRepository.clearCache()) {
                is AppResult.Success -> {
                    if (coilCacheDir != null) {
                        withContext(ioDispatcher) {
                            clearDirectoryContentsSafely(coilCacheDir)
                        }
                    }
                    // Explicit manual cache clear prunes all non-active cached files (maxAgeHours = 0),
                    // rather than preserving recent files under the auto-clear TTL window.
                    runCatching { messageRepository.optimizeStorage(maxAgeHours = 0) }
                    val stats = runCatching { settingsRepository.getCacheStats() }.getOrDefault(CacheStats())
                    val updatedCoilBytes = if (coilCacheDir != null) {
                        withContext(ioDispatcher) { calculateDirectorySizeBytes(coilCacheDir) }
                    } else {
                        _uiState.value.storageStats.coilCacheBytes
                    }
                    val storageResult = messageRepository.getStorageStatistics()
                    _uiState.update { state ->
                        val nextStorageStats = when (storageResult) {
                            is AppResult.Success -> storageResult.data.copy(coilCacheBytes = updatedCoilBytes)
                            is AppResult.Error -> state.storageStats.copy(coilCacheBytes = updatedCoilBytes)
                        }
                        state.copy(
                            isClearingCache = false,
                            cacheStats = stats,
                            storageStats = nextStorageStats,
                            snackbarMessage = "Кэш очищен",
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isClearingCache = false,
                            errorMessage = result.message.ifBlank { "Не удалось очистить кэш." },
                        )
                    }
                }
            }
        }
    }

    private fun clearDirectoryContentsSafely(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }

    fun requestSignOut() {
        _uiState.update { it.copy(showSignOutDialog = true) }
    }

    fun dismissSignOutDialog() {
        if (_uiState.value.isSigningOut) return
        _uiState.update { it.copy(showSignOutDialog = false) }
    }

    fun confirmSignOut() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSigningOut = true, showSignOutDialog = false) }
            when (val result = authRepository.logOut()) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSigningOut = false,
                            snackbarMessage = "Выход выполнен",
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSigningOut = false,
                            errorMessage = result.message.ifBlank { "Не удалось выйти из аккаунта." },
                        )
                    }
                }
            }
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        avatarObserveJob?.cancel()
        storageStatsJob?.cancel()
        super.onCleared()
    }

    companion object {
        const val MIN_BUBBLE_RADIUS_DP = 10
        const val MAX_BUBBLE_RADIUS_DP = 26
        const val MIN_FONT_SCALE = 0.85f
        const val MAX_FONT_SCALE = 1.25f
        const val MIN_STICKER_SIZE_DP = 100
        const val MAX_STICKER_SIZE_DP = 220
        const val CHAT_LOCK_PIN_LENGTH = 4

        fun factory(
            userRepository: UserRepository,
            settingsRepository: NetzSettingsRepository,
            netzCoreRegistry: NetzCoreRegistry,
            authRepository: AuthRepository,
            mediaRepository: MediaRepository,
            messageRepository: MessageRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return SettingsViewModel(
                    userRepository = userRepository,
                    settingsRepository = settingsRepository,
                    netzCoreRegistry = netzCoreRegistry,
                    authRepository = authRepository,
                    mediaRepository = mediaRepository,
                    messageRepository = messageRepository,
                ) as T
            }
        }
    }
}
