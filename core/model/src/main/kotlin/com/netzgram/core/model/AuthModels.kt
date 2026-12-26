package com.netzgram.core.model

enum class CodeDeliveryType {
    TELEGRAM_MESSAGE,
    SMS,
    CALL,
    FRAGMENT,
    OTHER,
}

sealed interface AuthState {
    data object Initializing : AuthState
    data class MissingCredentials(val reason: String) : AuthState
    data object WaitPhoneNumber : AuthState
    data class WaitCode(
        val phoneNumber: String,
        val codeLength: Int,
        val deliveryType: CodeDeliveryType,
        val nextDeliveryType: CodeDeliveryType? = null,
        val timeoutSeconds: Int = 0,
    ) : AuthState
    data class WaitPassword(
        val passwordHint: String,
        val hasRecoveryEmail: Boolean,
        val recoveryEmailPattern: String,
    ) : AuthState
    data class WaitRegistration(
        val termsOfServiceText: String,
    ) : AuthState
    data object Ready : AuthState
    data object LoggingOut : AuthState
    data object Closing : AuthState
    data object Closed : AuthState
}

enum class ConnectionStatus {
    WAITING_FOR_NETWORK,
    CONNECTING_TO_PROXY,
    CONNECTING,
    UPDATING,
    READY,
}
