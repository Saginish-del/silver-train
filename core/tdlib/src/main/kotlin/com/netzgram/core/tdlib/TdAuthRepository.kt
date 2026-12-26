package com.netzgram.core.tdlib

import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AuthRepository
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.ConnectionStatus
import com.netzgram.core.model.LocalCacheStore
import com.netzgram.core.model.map
import kotlinx.coroutines.flow.StateFlow
import org.drinkless.tdlib.TdApi

class TdAuthRepository(
    private val clientManager: TdClientManager,
    private val localCacheStore: LocalCacheStore,
) : AuthRepository {

    override val authState: StateFlow<AuthState> = clientManager.authState
    override val connectionStatus: StateFlow<ConnectionStatus> = clientManager.connectionStatus

    override fun start() {
        clientManager.start()
    }

    override suspend fun submitPhoneNumber(phoneNumber: String): AppResult<Unit> {
        val settings = TdApi.PhoneNumberAuthenticationSettings(
            false,
            false,
            false,
            false,
            false,
            null,
            emptyArray(),
        )
        return clientManager
            .send(TdApi.SetAuthenticationPhoneNumber(phoneNumber.trim(), settings))
            .map { Unit }
    }

    override suspend fun submitAuthCode(code: String): AppResult<Unit> {
        return clientManager
            .send(TdApi.CheckAuthenticationCode(code.trim()))
            .map { Unit }
    }

    override suspend fun resendAuthCode(): AppResult<Unit> {
        return clientManager
            .send(TdApi.ResendAuthenticationCode(null))
            .map { Unit }
    }

    override suspend fun submitPassword(password: String): AppResult<Unit> {
        return clientManager
            .send(TdApi.CheckAuthenticationPassword(password))
            .map { Unit }
    }

    override suspend fun registerUser(firstName: String, lastName: String): AppResult<Unit> {
        return clientManager
            .send(TdApi.RegisterUser(firstName.trim(), lastName.trim(), false))
            .map { Unit }
    }

    override suspend fun logOut(): AppResult<Unit> {
        val result = clientManager.send(TdApi.LogOut()).map { Unit }
        if (result is AppResult.Success) {
            localCacheStore.clearAllCache()
        }
        return result
    }
}
