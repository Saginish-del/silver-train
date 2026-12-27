package com.netzgram.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzSplashOverlay
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.ConnectionStatus
import com.netzgram.feature.auth.AuthScreen
import com.netzgram.feature.auth.AuthViewModel
import com.netzgram.feature.chat.ChatProfileScreen
import com.netzgram.feature.chat.ChatProfileViewModel
import com.netzgram.feature.chat.ChatScreen
import com.netzgram.feature.chat.ChatViewModel
import com.netzgram.feature.chats.ChatsScreen
import com.netzgram.feature.chats.ChatsViewModel
import com.netzgram.feature.media.AudioPlaybackMetadataStore
import com.netzgram.feature.media.GlobalMiniPlayerBar
import com.netzgram.feature.media.VoicePlayerManager
import com.netzgram.feature.settings.AppearanceScreen
import com.netzgram.feature.settings.SettingsScreen
import com.netzgram.feature.settings.SettingsViewModel
import com.netzgram.feature.settings.StorageScreen
import com.netzgram.feature.settings.VaultScreen
import com.netzgram.feature.settings.VaultViewModel
import java.io.File

private object NetzRoutes {
    const val AUTH = "auth"
    const val CHATS = "chats"
    const val CHAT = "chat/{chatId}?targetMessageId={targetMessageId}"
    const val CHAT_PROFILE = "chat_profile/{chatId}"
    const val SETTINGS = "settings"
    const val APPEARANCE = "settings/appearance"
    const val STORAGE = "settings/storage"
    const val VAULT = "vault"
    const val ARG_CHAT_ID = "chatId"
    const val ARG_TARGET_MESSAGE_ID = "targetMessageId"

    fun chatRoute(chatId: Long, targetMessageId: Long = 0L): String =
        if (targetMessageId != 0L) "chat/$chatId?targetMessageId=$targetMessageId" else "chat/$chatId"
    fun chatProfileRoute(chatId: Long): String = "chat_profile/$chatId"
}

@Composable
fun NetzgramNavHost(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val authState by container.authRepository.authState.collectAsStateWithLifecycle()
    val connectionStatus by container.authRepository.connectionStatus.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val playbackState by VoicePlayerManager.state.collectAsStateWithLifecycle()
    val audioMeta by AudioPlaybackMetadataStore.metadata.collectAsStateWithLifecycle()
    val activeAudioChatId = audioMeta
        ?.takeIf { it.messageId == playbackState.activeMessageId }
        ?.chatId
    val showMiniPlayer = authState is AuthState.Ready && currentRoute != NetzRoutes.AUTH
    val isMiniPlayerVisible = showMiniPlayer && playbackState.activeMessageId != null

    LaunchedEffect(authState, currentRoute) {
        when (authState) {
            is AuthState.Ready -> {
                if (currentRoute == null || currentRoute == NetzRoutes.AUTH) {
                    navController.navigate(NetzRoutes.CHATS) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            is AuthState.WaitPhoneNumber,
            is AuthState.WaitCode,
            is AuthState.WaitPassword,
            is AuthState.WaitRegistration,
            is AuthState.MissingCredentials,
            is AuthState.Closed,
            -> {
                VoicePlayerManager.stop()
                AudioPlaybackMetadataStore.clear()
                if (currentRoute != NetzRoutes.AUTH) {
                    navController.navigate(NetzRoutes.AUTH) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            is AuthState.LoggingOut,
            is AuthState.Closing,
            -> {
                VoicePlayerManager.stop()
                AudioPlaybackMetadataStore.clear()
            }
            is AuthState.Initializing,
            -> Unit
        }
    }

    val splashStatusText = when (connectionStatus) {
        ConnectionStatus.WAITING_FOR_NETWORK -> "Ожидание сети…"
        ConnectionStatus.CONNECTING_TO_PROXY -> "Подключение к прокси…"
        ConnectionStatus.CONNECTING -> "Подключение к Netzgram…"
        ConnectionStatus.UPDATING -> "Синхронизация чатов…"
        ConnectionStatus.READY -> "Запуск Netzgram…"
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (showMiniPlayer) {
                GlobalMiniPlayerBar(
                    modifier = Modifier.fillMaxWidth(),
                    applyStatusBarsPadding = true,
                    onOpenChat = activeAudioChatId?.let { targetChatId ->
                        {
                            val currentChatId = if (currentRoute == NetzRoutes.CHAT) {
                                backStackEntry?.arguments?.getLong(NetzRoutes.ARG_CHAT_ID)
                            } else {
                                null
                            }
                            if (currentRoute != NetzRoutes.CHAT || currentChatId != targetChatId) {
                                navController.navigate(NetzRoutes.chatRoute(targetChatId)) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    },
                )
            }

            NavHost(
                navController = navController,
                startDestination = NetzRoutes.AUTH,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .consumeWindowInsets(
                        if (isMiniPlayerVisible) WindowInsets.statusBars else WindowInsets(0),
                    ),
            enterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = NetzMotion.SmoothIntOffsetSpec,
                    initialOffset = { it },
                ) + fadeIn(animationSpec = tween(180), initialAlpha = 0.88f)
            },
            exitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = NetzMotion.SmoothIntOffsetSpec,
                    targetOffset = { it / 4 },
                ) + fadeOut(animationSpec = tween(240), targetAlpha = 0.68f)
            },
            popEnterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = NetzMotion.SmoothIntOffsetSpec,
                    initialOffset = { it / 4 },
                ) + fadeIn(animationSpec = tween(220), initialAlpha = 0.68f)
            },
            popExitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = NetzMotion.SmoothIntOffsetSpec,
                    targetOffset = { it },
                ) + fadeOut(animationSpec = tween(180), targetAlpha = 0.9f)
            },
        ) {
            composable(route = NetzRoutes.AUTH) {
                val authViewModel: AuthViewModel = viewModel(
                    factory = AuthViewModel.factory(container.authRepository),
                )
                AuthScreen(viewModel = authViewModel)
            }

            composable(route = NetzRoutes.CHATS) {
                val chatsViewModel: ChatsViewModel = viewModel(
                    factory = ChatsViewModel.factory(
                        chatRepository = container.chatRepository,
                        messageRepository = container.messageRepository,
                        authRepository = container.authRepository,
                        userRepository = container.userRepository,
                        mediaRepository = container.mediaRepository,
                        settingsRepository = container.settingsRepository,
                        netzCoreRegistry = container.netzCoreRegistry,
                    ),
                )
                ChatsScreen(
                    viewModel = chatsViewModel,
                    onOpenChat = { chatId ->
                        navController.navigate(NetzRoutes.chatRoute(chatId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenMessage = { chatId, messageId ->
                        navController.navigate(NetzRoutes.chatRoute(chatId, messageId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSettings = {
                        navController.navigate(NetzRoutes.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                    onStopPlaybackForChat = { targetChatId ->
                        VoicePlayerManager.stopIfPlayingChat(targetChatId)
                    },
                )
            }

            composable(
                route = NetzRoutes.CHAT,
                arguments = listOf(
                    navArgument(NetzRoutes.ARG_CHAT_ID) {
                        type = NavType.LongType
                    },
                    navArgument(NetzRoutes.ARG_TARGET_MESSAGE_ID) {
                        type = NavType.LongType
                        defaultValue = 0L
                    },
                ),
            ) { entry ->
                val chatId = entry.arguments?.getLong(NetzRoutes.ARG_CHAT_ID) ?: return@composable
                val chatViewModel: ChatViewModel = viewModel(
                    key = "chat_$chatId",
                    factory = ChatViewModel.factory(
                        chatId = chatId,
                        chatRepository = container.chatRepository,
                        messageRepository = container.messageRepository,
                        mediaRepository = container.mediaRepository,
                        userRepository = container.userRepository,
                        settingsRepository = container.settingsRepository,
                    ),
                )
                val targetMessageId by entry.savedStateHandle
                    .getStateFlow(NetzRoutes.ARG_TARGET_MESSAGE_ID, 0L)
                    .collectAsStateWithLifecycle()
                ChatScreen(
                    viewModel = chatViewModel,
                    mediaRepository = container.mediaRepository,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenProfile = {
                        navController.navigate(NetzRoutes.chatProfileRoute(chatId)) {
                            launchSingleTop = true
                        }
                    },
                    onChatDeleted = {
                        navController.popBackStack(NetzRoutes.CHATS, inclusive = false)
                    },
                    onStopPlaybackForChat = { targetChatId ->
                        VoicePlayerManager.stopIfPlayingChat(targetChatId)
                    },
                    initialTargetMessageId = targetMessageId.takeIf { it != 0L },
                    onInitialTargetConsumed = {
                        entry.savedStateHandle[NetzRoutes.ARG_TARGET_MESSAGE_ID] = 0L
                    },
                )
            }

            composable(
                route = NetzRoutes.CHAT_PROFILE,
                arguments = listOf(
                    navArgument(NetzRoutes.ARG_CHAT_ID) {
                        type = NavType.LongType
                    },
                ),
            ) { entry ->
                val chatId = entry.arguments?.getLong(NetzRoutes.ARG_CHAT_ID) ?: return@composable
                val profileViewModel: ChatProfileViewModel = viewModel(
                    key = "chat_profile_$chatId",
                    factory = ChatProfileViewModel.factory(
                        chatId = chatId,
                        chatRepository = container.chatRepository,
                        mediaRepository = container.mediaRepository,
                        settingsRepository = container.settingsRepository,
                    ),
                )
                ChatProfileScreen(
                    viewModel = profileViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    chatRepository = container.chatRepository,
                    messageRepository = container.messageRepository,
                    onOpenMessage = { messageId ->
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set(NetzRoutes.ARG_TARGET_MESSAGE_ID, messageId)
                        navController.popBackStack()
                    },
                    onChatDeleted = {
                        navController.popBackStack(NetzRoutes.CHATS, inclusive = false)
                    },
                    onStopPlaybackForChat = { targetChatId ->
                        VoicePlayerManager.stopIfPlayingChat(targetChatId)
                    },
                )
            }

            composable(route = NetzRoutes.SETTINGS) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.factory(
                        userRepository = container.userRepository,
                        settingsRepository = container.settingsRepository,
                        netzCoreRegistry = container.netzCoreRegistry,
                        authRepository = container.authRepository,
                        mediaRepository = container.mediaRepository,
                        messageRepository = container.messageRepository,
                    ),
                )
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenVault = {
                        navController.navigate(NetzRoutes.VAULT) {
                            launchSingleTop = true
                        }
                    },
                    onOpenAppearance = {
                        navController.navigate(NetzRoutes.APPEARANCE) {
                            launchSingleTop = true
                        }
                    },
                    onOpenStorage = {
                        navController.navigate(NetzRoutes.STORAGE) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(route = NetzRoutes.APPEARANCE) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.factory(
                        userRepository = container.userRepository,
                        settingsRepository = container.settingsRepository,
                        netzCoreRegistry = container.netzCoreRegistry,
                        authRepository = container.authRepository,
                        mediaRepository = container.mediaRepository,
                        messageRepository = container.messageRepository,
                    ),
                )
                val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                AppearanceScreen(
                    appearance = uiState.appearance,
                    onBack = { navController.popBackStack() },
                    onUpdateThemeAmoled = settingsViewModel::updateTrueAmoled,
                    onUpdateAccent = settingsViewModel::updateAccent,
                    onUpdateBubbleCornerRadius = settingsViewModel::updateBubbleCornerRadius,
                    onUpdateFontScale = settingsViewModel::updateFontScale,
                    onUpdateStickerSize = settingsViewModel::updateStickerSize,
                    onUpdateShowSeconds = settingsViewModel::updateShowTimeWithSeconds,
                    onUpdateHidePhone = settingsViewModel::updateHidePhoneNumber,
                    onUpdateDoubleTapAction = settingsViewModel::updateDoubleTapAction,
                    onUpdateDisableVoiceAutoplay = settingsViewModel::updateDisableNextVoiceAutoplay,
                    onUpdateCompactMenu = settingsViewModel::updateCompactMessageMenu,
                    onUpdateAutoTranslate = settingsViewModel::updateAutoTranslateChats,
                )
            }

            composable(route = NetzRoutes.STORAGE) {
                val context = LocalContext.current
                val coilCacheDir = androidx.compose.runtime.remember(context) {
                    File(context.cacheDir, "coil_image_cache")
                }
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.factory(
                        userRepository = container.userRepository,
                        settingsRepository = container.settingsRepository,
                        netzCoreRegistry = container.netzCoreRegistry,
                        authRepository = container.authRepository,
                        mediaRepository = container.mediaRepository,
                        messageRepository = container.messageRepository,
                    ),
                )
                val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) {
                    settingsViewModel.refreshStorageStats(coilCacheDir)
                }
                StorageScreen(
                    storageStats = uiState.storageStats,
                    cacheStats = uiState.cacheStats,
                    autoCacheClear = uiState.appearance.autoCacheClear,
                    isLoading = uiState.isLoadingStorageStats,
                    isClearing = uiState.isClearingCache,
                    onBack = { navController.popBackStack() },
                    onRefresh = { settingsViewModel.refreshStorageStats(coilCacheDir) },
                    onClearCache = { settingsViewModel.confirmClearCache(coilCacheDir) },
                    onUpdateAutoCacheClear = settingsViewModel::updateAutoCacheClear,
                    errorMessage = uiState.errorMessage,
                    snackbarMessage = uiState.snackbarMessage,
                    onDismissError = settingsViewModel::dismissError,
                    onConsumeSnackbar = settingsViewModel::consumeSnackbar,
                )
            }

            composable(route = NetzRoutes.VAULT) {
                val vaultViewModel: VaultViewModel = viewModel(
                    factory = VaultViewModel.factory(
                        messageRepository = container.messageRepository,
                    ),
                )
                VaultScreen(
                    viewModel = vaultViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenChat = { chatId ->
                        navController.navigate(NetzRoutes.chatRoute(chatId)) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            }
        }

        NetzSplashOverlay(
            visible = authState is AuthState.Initializing,
            statusText = splashStatusText,
        )
    }
}
