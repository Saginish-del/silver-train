package com.netzgram.core.tdlib

import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.LocalCacheStore
import com.netzgram.core.model.MediaFile
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.UserRepository
import com.netzgram.core.model.getOrNull
import com.netzgram.core.model.map
import com.netzgram.core.tdlib.TdMappers.toDomain
import com.netzgram.core.tdlib.TdMappers.toPresence
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class TdMediaRepository(
    private val clientManager: TdClientManager,
    private val externalScope: CoroutineScope,
) : MediaRepository {

    private val fileCache = ConcurrentHashMap<Int, MediaFile>()
    private val inFlightDownloads = ConcurrentHashMap<Int, CompletableDeferred<AppResult<MediaFile>>>()

    private val fileUpdates = MutableSharedFlow<MediaFile>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    init {
        externalScope.launch {
            clientManager.updates.collect { update ->
                if (update is TdApi.UpdateFile) {
                    val mapped = update.file.toDomain()
                    fileCache[mapped.fileId] = mapped
                    fileUpdates.tryEmit(mapped)
                    if (mapped.hasUsableLocalFile && mapped.localPath?.let { File(it).exists() } == true) {
                        inFlightDownloads.remove(mapped.fileId)?.complete(AppResult.Success(mapped))
                    }
                }
            }
        }
    }

    override fun observeFile(fileId: Int): Flow<MediaFile> {
        return fileUpdates
            .filter { it.fileId == fileId }
            .onStart {
                fileCache[fileId]?.let { emit(it) }
            }
    }

    override suspend fun downloadFile(fileId: Int, priority: Int): AppResult<MediaFile> {
        if (fileId <= 0) {
            return AppResult.Error(code = -1, message = "Invalid file id")
        }

        val cached = fileCache[fileId]
        if (cached != null && cached.hasUsableLocalFile && cached.localPath?.let { File(it).exists() } == true) {
            return AppResult.Success(cached)
        }

        val newDeferred = CompletableDeferred<AppResult<MediaFile>>()
        val existing = inFlightDownloads.putIfAbsent(fileId, newDeferred)
        if (existing != null) {
            return existing.await()
        }

        val result = clientManager.send(TdApi.DownloadFile(fileId, priority, 0L, 0L, false))
        when (result) {
            is AppResult.Error -> {
                inFlightDownloads.remove(fileId)?.complete(result)
                return result
            }
            is AppResult.Success -> {
                val mapped = result.data.toDomain()
                fileCache[fileId] = mapped
                fileUpdates.tryEmit(mapped)
                if (mapped.hasUsableLocalFile && mapped.localPath?.let { File(it).exists() } == true) {
                    val success = AppResult.Success(mapped)
                    inFlightDownloads.remove(fileId)?.complete(success)
                    return success
                }
            }
        }

        val awaited = withTimeoutOrNull(120_000L) {
            newDeferred.await()
        }
        return if (awaited != null) {
            awaited
        } else {
            inFlightDownloads.remove(fileId)
            val latest = fileCache[fileId]
            if (latest != null && latest.hasUsableLocalFile && latest.localPath?.let { File(it).exists() } == true) {
                AppResult.Success(latest)
            } else {
                AppResult.Error(code = -4, message = "File download timed out")
            }
        }
    }

    override suspend fun cancelDownload(fileId: Int): AppResult<Unit> {
        inFlightDownloads.remove(fileId)?.cancel()
        return clientManager
            .send(TdApi.CancelDownloadFile(fileId, false))
            .map { Unit }
    }

    override suspend fun getLocalPathIfReady(fileId: Int): String? {
        val cached = fileCache[fileId] ?: return null
        val path = cached.localPath ?: return null
        return if (cached.hasUsableLocalFile && File(path).exists()) path else null
    }
}

class TdUserRepository(
    private val clientManager: TdClientManager,
    private val localCacheStore: LocalCacheStore,
    private val mediaRepository: MediaRepository,
    private val externalScope: CoroutineScope,
) : UserRepository {

    private val userCache = ConcurrentHashMap<Long, UserProfile>()
    private val activeAvatarDownloads = ConcurrentHashMap.newKeySet<Int>()

    private val _currentUser = MutableStateFlow<UserProfile?>(null)
    override val currentUser: StateFlow<UserProfile?> = _currentUser.asStateFlow()

    init {
        externalScope.launch {
            clientManager.authState.collect { state ->
                if (state is AuthState.Ready) {
                    refreshCurrentUser()
                }
            }
        }

        externalScope.launch {
            clientManager.updates.collect { update ->
                when (update) {
                    is TdApi.UpdateUser -> {
                        val existing = userCache[update.user.id]
                        val mapped = update.user.toDomain().copy(bio = existing?.bio)
                        cacheAndPersistUser(mapped)
                        maybeDownloadAvatar(mapped)
                    }
                    is TdApi.UpdateUserStatus -> {
                        val existing = userCache[update.userId] ?: localCacheStore.getUserSnapshot(update.userId)
                        if (existing != null) {
                            val (presence, lastSeen) = update.status.toPresence()
                            val updated = existing.copy(
                                presence = presence,
                                lastSeenEpochSec = lastSeen,
                            )
                            cacheAndPersistUser(updated)
                        }
                    }
                    is TdApi.UpdateFile -> {
                        handleFileUpdate(update.file)
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun handleFileUpdate(tdFile: TdApi.File) {
        val localPath = tdFile.local?.path?.takeIf { it.isNotBlank() } ?: return
        if (tdFile.local?.isDownloadingCompleted != true) return

        val fileId = tdFile.id
        val downloadedSize = tdFile.local?.downloadedSize ?: 0L
        localCacheStore.updateUserAvatarLocalPath(fileId, localPath)

        userCache.entries.forEach { (userId, profile) ->
            val avatar = profile.avatar
            if (avatar != null && avatar.fileId == fileId) {
                val updated = profile.copy(
                    avatar = avatar.copy(
                        localPath = localPath,
                        downloadedSize = if (downloadedSize > 0L) downloadedSize else avatar.downloadedSize,
                        isDownloading = false,
                        isDownloaded = true,
                    ),
                )
                userCache[userId] = updated
                if (_currentUser.value?.id == userId) {
                    _currentUser.value = updated
                }
            }
        }

        val current = _currentUser.value
        if (current != null && current.avatar?.fileId == fileId) {
            val avatar = current.avatar
            if (avatar != null) {
                _currentUser.value = current.copy(
                    avatar = avatar.copy(
                        localPath = localPath,
                        downloadedSize = if (downloadedSize > 0L) downloadedSize else avatar.downloadedSize,
                        isDownloading = false,
                        isDownloaded = true,
                    ),
                )
            }
        }
    }

    private fun maybeDownloadAvatar(user: UserProfile) {
        val avatar = user.avatar ?: return
        if (avatar.fileId <= 0 || avatar.hasUsableLocalFile) return
        val fileId = avatar.fileId
        if (!activeAvatarDownloads.add(fileId)) return

        externalScope.launch {
            try {
                val result = mediaRepository.downloadFile(fileId, priority = 8)
                val downloaded = result.getOrNull()
                val path = downloaded?.localPath?.takeIf { it.isNotBlank() }
                if (downloaded != null && downloaded.hasUsableLocalFile && path != null) {
                    localCacheStore.updateUserAvatarLocalPath(fileId, path)
                    userCache.entries.forEach { (userId, profile) ->
                        val existingAvatar = profile.avatar
                        if (existingAvatar != null && existingAvatar.fileId == fileId) {
                            val updated = profile.copy(
                                avatar = existingAvatar.copy(
                                    localPath = path,
                                    downloadedSize = downloaded.downloadedSize,
                                    isDownloading = false,
                                    isDownloaded = true,
                                ),
                            )
                            userCache[userId] = updated
                            if (_currentUser.value?.id == userId) {
                                _currentUser.value = updated
                            }
                        }
                    }
                }
            } finally {
                activeAvatarDownloads.remove(fileId)
            }
        }
    }

    private suspend fun cacheAndPersistUser(user: UserProfile) {
        userCache[user.id] = user
        localCacheStore.upsertUser(user)
        if (_currentUser.value?.id == user.id) {
            _currentUser.value = user
        }
    }

    override suspend fun refreshCurrentUser(): AppResult<UserProfile> {
        val me = when (val result = clientManager.send(TdApi.GetMe())) {
            is AppResult.Error -> return result
            is AppResult.Success -> result.data
        }
        val fullInfo = clientManager.send(TdApi.GetUserFullInfo(me.id)).getOrNull()
        val mapped = me.toDomain(fullInfo)
        userCache[mapped.id] = mapped
        _currentUser.value = mapped
        localCacheStore.upsertUser(mapped)
        maybeDownloadAvatar(mapped)
        return AppResult.Success(mapped)
    }

    override fun observeUser(userId: Long): Flow<UserProfile?> {
        return localCacheStore.observeUser(userId)
    }

    override suspend fun getUser(userId: Long): AppResult<UserProfile> {
        userCache[userId]?.let { cached ->
            maybeDownloadAvatar(cached)
            return AppResult.Success(cached)
        }
        localCacheStore.getUserSnapshot(userId)?.let { cached ->
            userCache[userId] = cached
            maybeDownloadAvatar(cached)
            return AppResult.Success(cached)
        }

        val tdUser = when (val result = clientManager.send(TdApi.GetUser(userId))) {
            is AppResult.Error -> return result
            is AppResult.Success -> result.data
        }
        val fullInfo = clientManager.send(TdApi.GetUserFullInfo(userId)).getOrNull()
        val mapped = tdUser.toDomain(fullInfo)
        cacheAndPersistUser(mapped)
        maybeDownloadAvatar(mapped)
        return AppResult.Success(mapped)
    }

    override suspend fun updateProfileName(firstName: String, lastName: String): AppResult<Unit> {
        return clientManager
            .send(TdApi.SetName(firstName.trim(), lastName.trim()))
            .map {
                refreshCurrentUser()
            }
    }

    override suspend fun updateBio(bio: String): AppResult<Unit> {
        return clientManager
            .send(TdApi.SetBio(bio.trim()))
            .map {
                refreshCurrentUser()
            }
    }
}
