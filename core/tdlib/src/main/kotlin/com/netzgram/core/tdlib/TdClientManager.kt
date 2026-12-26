package com.netzgram.core.tdlib

import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.ConnectionStatus
import com.netzgram.core.model.TdLibConfig
import com.netzgram.core.tdlib.TdMappers.toDomain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import kotlin.coroutines.resume

class TdClientManager(
    val config: TdLibConfig,
    private val externalScope: CoroutineScope,
) {
    private val lock = Any()

    @Volatile
    private var client: Client? = null

    @Volatile
    private var isShuttingDown: Boolean = false

    private var tdlibParametersSent: Boolean = false

    private val _updates = MutableSharedFlow<TdApi.Update>(
        extraBufferCapacity = 512,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val updates: SharedFlow<TdApi.Update> = _updates.asSharedFlow()

    private val _authState = MutableStateFlow<AuthState>(AuthState.Initializing)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.CONNECTING)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    fun start() {
        synchronized(lock) {
            if (!config.hasValidCredentials) {
                _authState.value = AuthState.MissingCredentials(
                    "Telegram API credentials are missing or invalid. Please configure TG_API_ID and TG_API_HASH in local.properties.",
                )
                return
            }
            if (client != null) {
                return
            }
            isShuttingDown = false
            createClientLocked()
        }
    }

    private fun createClientLocked() {
        runCatching {
            File(config.databaseDirectory).mkdirs()
            File(config.filesDirectory).mkdirs()
        }

        runCatching {
            Client.execute(TdApi.SetLogVerbosityLevel(1))
        }

        _authState.value = AuthState.Initializing
        tdlibParametersSent = false

        val updateHandler = Client.ResultHandler { obj ->
            handleIncomingObject(obj)
        }
        val exceptionHandler = Client.ExceptionHandler { _ ->
            // Exceptions from TDLib update/default handlers are isolated here
            // so the native TDLib thread is never terminated unexpectedly.
        }

        client = Client.create(updateHandler, exceptionHandler, exceptionHandler)
    }

    private fun handleIncomingObject(obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> handleAuthorizationState(obj.authorizationState)
            is TdApi.UpdateConnectionState -> {
                _connectionStatus.value = obj.state.toDomain()
            }
        }
        if (obj is TdApi.Update) {
            _updates.tryEmit(obj)
        }
    }

    private fun handleAuthorizationState(state: TdApi.AuthorizationState) {
        val mapped = state.toDomain()
        _authState.value = mapped

        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val shouldSend = synchronized(lock) {
                    if (tdlibParametersSent || client == null) {
                        false
                    } else {
                        tdlibParametersSent = true
                        true
                    }
                }
                if (shouldSend) {
                    externalScope.launch {
                        sendTdlibParameters()
                    }
                }
            }
            is TdApi.AuthorizationStateClosed -> {
                synchronized(lock) {
                    client = null
                    tdlibParametersSent = false
                    if (!isShuttingDown && config.hasValidCredentials) {
                        createClientLocked()
                    }
                }
            }
            else -> Unit
        }
    }

    private suspend fun sendTdlibParameters() {
        if (!config.hasValidCredentials) {
            _authState.value = AuthState.MissingCredentials(
                "Telegram API credentials are missing or invalid. Please configure TG_API_ID and TG_API_HASH in local.properties.",
            )
            return
        }
        val params = TdApi.SetTdlibParameters(
            config.useTestDc,
            config.databaseDirectory,
            config.filesDirectory,
            ByteArray(0),
            true,
            true,
            true,
            false,
            config.apiId,
            config.apiHash,
            config.systemLanguageCode,
            config.deviceModel,
            config.systemVersion,
            config.appVersion,
        )
        val result = send(params)
        if (result is AppResult.Error &&
            result.message.contains("Unexpected setTdlibParameters", ignoreCase = true)
        ) {
            // TDLib already advanced past AuthorizationStateWaitTdlibParameters; ignore benign race.
            return
        }
    }

    suspend fun <T : TdApi.Object> send(function: TdApi.Function<T>): AppResult<T> {
        val activeClient = synchronized(lock) { client }
            ?: return AppResult.Error(code = -1, message = "TDLib client is not initialized")

        return suspendCancellableCoroutine { continuation ->
            try {
                activeClient.send(function) { result ->
                    if (!continuation.isActive) return@send
                    when (result) {
                        is TdApi.Error -> {
                            continuation.resume(
                                AppResult.Error(
                                    code = result.code,
                                    message = result.message.orEmpty().ifBlank { "TDLib error ${result.code}" },
                                ),
                            )
                        }
                        else -> {
                            try {
                                @Suppress("UNCHECKED_CAST")
                                continuation.resume(AppResult.Success(result as T))
                            } catch (e: ClassCastException) {
                                continuation.resume(
                                    AppResult.Error(
                                        code = -2,
                                        message = "Unexpected TDLib response type: ${result::class.java.simpleName}",
                                        cause = e,
                                    ),
                                )
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                if (continuation.isActive) {
                    continuation.resume(
                        AppResult.Error(
                            code = -3,
                            message = t.message ?: "Failed to dispatch TDLib request",
                            cause = t,
                        ),
                    )
                }
            }
        }
    }

    fun shutdown() {
        val activeClient = synchronized(lock) {
            isShuttingDown = true
            val current = client
            client = null
            current
        }
        if (activeClient != null) {
            runCatching {
                activeClient.send(TdApi.Close()) {}
            }
        }
    }
}
