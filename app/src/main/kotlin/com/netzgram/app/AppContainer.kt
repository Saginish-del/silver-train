package com.netzgram.app

import android.content.Context
import android.os.Build
import com.netzgram.core.database.LocalCacheStoreImpl
import com.netzgram.core.database.NetzCoreRegistryImpl
import com.netzgram.core.database.NetzDatabase
import com.netzgram.core.database.NetzSettingsRepositoryImpl
import com.netzgram.core.model.AuthRepository
import com.netzgram.core.model.ChatRepository
import com.netzgram.core.model.LocalCacheStore
import com.netzgram.core.model.MediaRepository
import com.netzgram.core.model.MessageRepository
import com.netzgram.core.model.NetzCoreRegistry
import com.netzgram.core.model.NetzSettingsRepository
import com.netzgram.core.model.TdLibConfig
import com.netzgram.core.model.UserRepository
import com.netzgram.core.tdlib.TdAuthRepository
import com.netzgram.core.tdlib.TdChatRepository
import com.netzgram.core.tdlib.TdClientManager
import com.netzgram.core.tdlib.TdMediaRepository
import com.netzgram.core.tdlib.TdMessageRepository
import com.netzgram.core.tdlib.TdUserRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.util.Locale

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val tdDbDir: File = File(appContext.filesDir, "tdlib/db").apply { mkdirs() }
    val tdFilesDir: File = File(appContext.filesDir, "tdlib/files").apply { mkdirs() }
    val mediaCacheDir: File = File(appContext.cacheDir, "netzgram_media").apply { mkdirs() }

    val tdLibConfig: TdLibConfig = TdLibConfig(
        apiId = BuildConfig.TG_API_ID,
        apiHash = BuildConfig.TG_API_HASH,
        databaseDirectory = tdDbDir.absolutePath,
        filesDirectory = tdFilesDir.absolutePath,
        deviceModel = Build.MODEL.ifBlank { "Android" },
        systemVersion = Build.VERSION.RELEASE.ifBlank { "Unknown" },
        appVersion = BuildConfig.VERSION_NAME,
        systemLanguageCode = Locale.getDefault().language.ifBlank { "en" },
    )

    val database: NetzDatabase = NetzDatabase.create(appContext)

    val localCacheStore: LocalCacheStore = LocalCacheStoreImpl(
        database = database,
        mediaCacheDir = tdFilesDir,
    )

    val settingsRepository: NetzSettingsRepository = NetzSettingsRepositoryImpl(
        context = appContext,
        localCacheStore = localCacheStore,
        mediaCacheDir = tdFilesDir,
        externalScope = appScope,
    )

    val netzCoreRegistry: NetzCoreRegistry = NetzCoreRegistryImpl(
        settingsRepository = settingsRepository,
        externalScope = appScope,
    )

    val tdClientManager: TdClientManager = TdClientManager(
        config = tdLibConfig,
        externalScope = appScope,
    )

    val authRepository: AuthRepository = TdAuthRepository(
        clientManager = tdClientManager,
        localCacheStore = localCacheStore,
    )

    val mediaRepository: MediaRepository = TdMediaRepository(
        clientManager = tdClientManager,
        externalScope = appScope,
    )

    val userRepository: UserRepository = TdUserRepository(
        clientManager = tdClientManager,
        localCacheStore = localCacheStore,
        mediaRepository = mediaRepository,
        externalScope = appScope,
    )

    val chatRepository: ChatRepository = TdChatRepository(
        clientManager = tdClientManager,
        localCacheStore = localCacheStore,
        userRepository = userRepository,
        mediaRepository = mediaRepository,
        netzCoreRegistry = netzCoreRegistry,
        externalScope = appScope,
    )

    val messageRepository: MessageRepository = TdMessageRepository(
        clientManager = tdClientManager,
        localCacheStore = localCacheStore,
        userRepository = userRepository,
        netzCoreRegistry = netzCoreRegistry,
        externalScope = appScope,
    )

    fun startSession() {
        authRepository.start()
    }
}
