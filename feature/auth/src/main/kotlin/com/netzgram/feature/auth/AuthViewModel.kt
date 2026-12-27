package com.netzgram.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.netzgram.core.model.AppResult
import com.netzgram.core.model.AuthRepository
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.ConnectionStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val authState: AuthState = AuthState.Initializing,
    val connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTING,
    val phoneNumber: String = "",
    val code: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val firstName: String = "",
    val lastName: String = "",
    val resendSecondsRemaining: Int = 0,
    val isLoading: Boolean = false,
    val isResendingCode: Boolean = false,
    val isEditingPhoneNumber: Boolean = false,
    val errorMessage: String? = null,
    val phoneError: String? = null,
    val codeError: String? = null,
    val passwordError: String? = null,
    val firstNameError: String? = null,
) {
    val effectiveAuthState: AuthState
        get() = if (isEditingPhoneNumber && authState is AuthState.WaitCode) {
            AuthState.WaitPhoneNumber
        } else {
            authState
        }

    val canResendCode: Boolean
        get() = resendSecondsRemaining <= 0 && !isResendingCode && !isLoading
}

class AuthViewModel(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(
            authState = authRepository.authState.value,
            connectionStatus = authRepository.connectionStatus.value,
        ),
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var resendTimerJob: Job? = null
    private var lastWaitCodeKey: String? = null

    init {
        authRepository.start()
        observeAuthState()
        observeConnectionStatus()
    }

    private fun observeAuthState() {
        viewModelScope.launch {
            authRepository.authState.collect { newState ->
                when (newState) {
                    is AuthState.WaitCode -> {
                        val stateKey = "${newState.phoneNumber}_${newState.deliveryType}_${newState.timeoutSeconds}"
                        val shouldResetTimer = stateKey != lastWaitCodeKey
                        lastWaitCodeKey = stateKey
                        _uiState.update { current ->
                            current.copy(
                                authState = newState,
                                isLoading = false,
                                isResendingCode = false,
                                isEditingPhoneNumber = false,
                                errorMessage = null,
                                codeError = null,
                                phoneNumber = current.phoneNumber.ifBlank { newState.phoneNumber },
                                code = if (shouldResetTimer) "" else current.code,
                            )
                        }
                        if (shouldResetTimer) {
                            startResendTimer(newState.timeoutSeconds)
                        }
                    }
                    is AuthState.WaitPhoneNumber -> {
                        cancelResendTimer()
                        lastWaitCodeKey = null
                        _uiState.update {
                            it.copy(
                                authState = newState,
                                isLoading = false,
                                isResendingCode = false,
                                isEditingPhoneNumber = false,
                                code = "",
                                password = "",
                                errorMessage = null,
                            )
                        }
                    }
                    is AuthState.WaitPassword -> {
                        cancelResendTimer()
                        lastWaitCodeKey = null
                        _uiState.update {
                            it.copy(
                                authState = newState,
                                isLoading = false,
                                isResendingCode = false,
                                isEditingPhoneNumber = false,
                                errorMessage = null,
                                passwordError = null,
                            )
                        }
                    }
                    is AuthState.WaitRegistration -> {
                        cancelResendTimer()
                        lastWaitCodeKey = null
                        _uiState.update {
                            it.copy(
                                authState = newState,
                                isLoading = false,
                                isResendingCode = false,
                                isEditingPhoneNumber = false,
                                errorMessage = null,
                                firstNameError = null,
                            )
                        }
                    }
                    is AuthState.Ready -> {
                        cancelResendTimer()
                        lastWaitCodeKey = null
                        _uiState.update {
                            it.copy(
                                authState = newState,
                                isLoading = false,
                                isResendingCode = false,
                                isEditingPhoneNumber = false,
                                errorMessage = null,
                                password = "",
                                code = "",
                            )
                        }
                    }
                    else -> {
                        if (newState !is AuthState.Initializing) {
                            cancelResendTimer()
                        }
                        _uiState.update {
                            it.copy(
                                authState = newState,
                                isLoading = false,
                                isResendingCode = false,
                                isEditingPhoneNumber = false,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun observeConnectionStatus() {
        viewModelScope.launch {
            authRepository.connectionStatus.collect { status ->
                _uiState.update { it.copy(connectionStatus = status) }
            }
        }
    }

    fun onPhoneNumberChanged(value: String) {
        val sanitized = value.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }
        val limited = if (sanitized.length > 24) sanitized.take(24) else sanitized
        _uiState.update {
            it.copy(
                phoneNumber = limited,
                phoneError = null,
                errorMessage = null,
            )
        }
    }

    fun onCodeChanged(value: String) {
        val maxLen = (_uiState.value.authState as? AuthState.WaitCode)?.codeLength ?: 6
        val digitsOnly = value.filter { it.isDigit() }.take(maxLen)
        _uiState.update {
            it.copy(
                code = digitsOnly,
                codeError = null,
                errorMessage = null,
            )
        }
        if (digitsOnly.length == maxLen && _uiState.value.authState is AuthState.WaitCode && !_uiState.value.isLoading) {
            submitCode()
        }
    }

    fun onPasswordChanged(value: String) {
        _uiState.update {
            it.copy(
                password = value,
                passwordError = null,
                errorMessage = null,
            )
        }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun onFirstNameChanged(value: String) {
        _uiState.update {
            it.copy(
                firstName = value,
                firstNameError = null,
                errorMessage = null,
            )
        }
    }

    fun onLastNameChanged(value: String) {
        _uiState.update {
            it.copy(
                lastName = value,
                errorMessage = null,
            )
        }
    }

    fun editPhoneNumber() {
        _uiState.update {
            it.copy(
                isEditingPhoneNumber = true,
                code = "",
                codeError = null,
                errorMessage = null,
            )
        }
    }

    fun dismissError() {
        _uiState.update {
            it.copy(
                errorMessage = null,
                phoneError = null,
                codeError = null,
                passwordError = null,
                firstNameError = null,
            )
        }
    }

    fun submitPhoneNumber() {
        val raw = _uiState.value.phoneNumber
        val normalized = normalizePhoneNumber(raw)
        val digits = normalized.removePrefix("+")
        if (digits.length < 7 || digits.length > 15 || !digits.all { it.isDigit() }) {
            _uiState.update {
                it.copy(
                    phoneError = "Введите корректный международный номер телефона (например, +7 999 123 45 67).",
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                phoneNumber = normalized,
                isLoading = true,
                phoneError = null,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            when (val result = authRepository.submitPhoneNumber(normalized)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEditingPhoneNumber = false,
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message.ifBlank {
                                "Не удалось отправить номер телефона. Попробуйте ещё раз."
                            },
                        )
                    }
                }
            }
        }
    }

    fun submitCode() {
        val waitCode = _uiState.value.authState as? AuthState.WaitCode ?: return
        val code = _uiState.value.code.trim()
        val expectedLength = waitCode.codeLength.coerceAtLeast(1)
        if (code.length < expectedLength) {
            val digitsWord = when {
                expectedLength % 100 in 11..14 -> "цифр"
                expectedLength % 10 == 1 -> "цифру"
                expectedLength % 10 in 2..4 -> "цифры"
                else -> "цифр"
            }
            val prompt = if (expectedLength == 1) {
                "Введите 1 цифру кода подтверждения."
            } else {
                "Введите все $expectedLength $digitsWord кода подтверждения."
            }
            _uiState.update {
                it.copy(codeError = prompt)
            }
            return
        }

        _uiState.update {
            it.copy(
                isLoading = true,
                codeError = null,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            when (val result = authRepository.submitAuthCode(code)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false) }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message.ifBlank {
                                "Неверный код подтверждения. Проверьте и попробуйте ещё раз."
                            },
                        )
                    }
                }
            }
        }
    }

    fun resendCode() {
        if (!_uiState.value.canResendCode) return

        _uiState.update {
            it.copy(
                isResendingCode = true,
                errorMessage = null,
                codeError = null,
            )
        }

        viewModelScope.launch {
            when (val result = authRepository.resendAuthCode()) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isResendingCode = false,
                            code = "",
                        )
                    }
                    val fallbackTimeout = (_uiState.value.authState as? AuthState.WaitCode)
                        ?.timeoutSeconds
                        ?.takeIf { it > 0 }
                        ?: DEFAULT_RESEND_TIMEOUT_SECONDS
                    startResendTimer(fallbackTimeout)
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isResendingCode = false,
                            errorMessage = result.message.ifBlank {
                                "Не удалось отправить код повторно."
                            },
                        )
                    }
                }
            }
        }
    }

    fun submitPassword() {
        val password = _uiState.value.password
        if (password.isBlank()) {
            _uiState.update {
                it.copy(passwordError = "Введите пароль двухэтапной аутентификации.")
            }
            return
        }

        _uiState.update {
            it.copy(
                isLoading = true,
                passwordError = null,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            when (val result = authRepository.submitPassword(password)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false) }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message.ifBlank {
                                "Неверный пароль. Попробуйте ещё раз."
                            },
                        )
                    }
                }
            }
        }
    }

    fun registerUser() {
        val firstName = _uiState.value.firstName.trim()
        val lastName = _uiState.value.lastName.trim()
        if (firstName.isBlank()) {
            _uiState.update {
                it.copy(firstNameError = "Введите имя, чтобы создать аккаунт.")
            }
            return
        }

        _uiState.update {
            it.copy(
                isLoading = true,
                firstNameError = null,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            when (val result = authRepository.registerUser(firstName, lastName)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false) }
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message.ifBlank {
                                "Не удалось завершить регистрацию. Попробуйте ещё раз."
                            },
                        )
                    }
                }
            }
        }
    }

    fun retryConnection() {
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
            )
        }
        authRepository.start()
        viewModelScope.launch {
            delay(800)
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    private fun startResendTimer(timeoutSeconds: Int) {
        cancelResendTimer()
        val safeSeconds = timeoutSeconds.coerceAtLeast(0)
        _uiState.update { it.copy(resendSecondsRemaining = safeSeconds) }
        if (safeSeconds == 0) return

        resendTimerJob = viewModelScope.launch {
            var remaining = safeSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
                _uiState.update { it.copy(resendSecondsRemaining = remaining) }
            }
        }
    }

    private fun cancelResendTimer() {
        resendTimerJob?.cancel()
        resendTimerJob = null
        _uiState.update { it.copy(resendSecondsRemaining = 0) }
    }

    private fun normalizePhoneNumber(input: String): String {
        val trimmed = input.trim()
        val digitsOnly = trimmed.filter { it.isDigit() }
        return if (digitsOnly.isEmpty()) "" else "+$digitsOnly"
    }

    override fun onCleared() {
        super.onCleared()
        cancelResendTimer()
    }

    companion object {
        private const val DEFAULT_RESEND_TIMEOUT_SECONDS = 60

        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(AuthViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return AuthViewModel(authRepository) as T
                }
            }
        }
    }
}
