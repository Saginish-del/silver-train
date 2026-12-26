package com.netzgram.feature.auth

import com.netzgram.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private class FakeAuthRepository : AuthRepository {
        private val _authState = MutableStateFlow<AuthState>(AuthState.WaitPhoneNumber)
        override val authState: StateFlow<AuthState> = _authState.asStateFlow()

        private val _connectionStatus = MutableStateFlow(ConnectionStatus.READY)
        override val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

        var submitPhoneNumberCalls = mutableListOf<String>()
        var submitCodeCalls = mutableListOf<String>()
        var submitPasswordCalls = mutableListOf<String>()
        var registerUserCalls = mutableListOf<Pair<String, String>>()

        var nextSubmitPhoneNumberResult: AppResult<Unit> = AppResult.Success(Unit)
        var nextSubmitCodeResult: AppResult<Unit> = AppResult.Success(Unit)
        var nextSubmitPasswordResult: AppResult<Unit> = AppResult.Success(Unit)

        override fun start() {}

        override suspend fun submitPhoneNumber(phoneNumber: String): AppResult<Unit> {
            submitPhoneNumberCalls.add(phoneNumber)
            val result = nextSubmitPhoneNumberResult
            if (result is AppResult.Success) {
                _authState.value = AuthState.WaitCode(
                    phoneNumber = phoneNumber,
                    codeLength = 5,
                    deliveryType = CodeDeliveryType.SMS,
                    timeoutSeconds = 60
                )
            }
            return result
        }

        override suspend fun submitAuthCode(code: String): AppResult<Unit> {
            submitCodeCalls.add(code)
            val result = nextSubmitCodeResult
            if (result is AppResult.Success) {
                _authState.value = AuthState.WaitPassword(
                    passwordHint = "Hint",
                    hasRecoveryEmail = false,
                    recoveryEmailPattern = ""
                )
            }
            return result
        }

        override suspend fun resendAuthCode(): AppResult<Unit> = AppResult.Success(Unit)

        override suspend fun submitPassword(password: String): AppResult<Unit> {
            submitPasswordCalls.add(password)
            val result = nextSubmitPasswordResult
            if (result is AppResult.Success) {
                _authState.value = AuthState.Ready
            }
            return result
        }

        override suspend fun registerUser(firstName: String, lastName: String): AppResult<Unit> {
            registerUserCalls.add(firstName to lastName)
            _authState.value = AuthState.Ready
            return AppResult.Success(Unit)
        }

        override suspend fun logOut(): AppResult<Unit> = AppResult.Success(Unit)
    }

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeAuthRepository = FakeAuthRepository()
        viewModel = AuthViewModel(fakeAuthRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testPhoneValidationInvalidTooShort() = runTest {
        viewModel.onPhoneNumberChanged("123")
        viewModel.submitPhoneNumber()

        assertNotNull(viewModel.uiState.value.phoneError)
        assertTrue(fakeAuthRepository.submitPhoneNumberCalls.isEmpty())
    }

    @Test
    fun testSubmitPhoneNumberSuccess() = runTest {
        viewModel.onPhoneNumberChanged("+1 (555) 019-9988")
        viewModel.submitPhoneNumber()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("+15550199988"), fakeAuthRepository.submitPhoneNumberCalls)
        assertTrue(viewModel.uiState.value.authState is AuthState.WaitCode)
    }

    @Test
    fun testFullAuthFlowSuccess() = runTest {
        viewModel.onPhoneNumberChanged("+15550199988")
        viewModel.submitPhoneNumber()
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.authState is AuthState.WaitCode)

        viewModel.onCodeChanged("12345")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf("12345"), fakeAuthRepository.submitCodeCalls)
        assertTrue(viewModel.uiState.value.authState is AuthState.WaitPassword)

        viewModel.onPasswordChanged("secret")
        viewModel.submitPassword()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf("secret"), fakeAuthRepository.submitPasswordCalls)
        assertEquals(AuthState.Ready, viewModel.uiState.value.authState)
    }

    @Test
    fun testRepositoryErrorHandlingAndDismissal() = runTest {
        fakeAuthRepository.nextSubmitPhoneNumberResult = AppResult.Error(message = "Network error")

        viewModel.onPhoneNumberChanged("+15550199988")
        viewModel.submitPhoneNumber()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Network error", viewModel.uiState.value.errorMessage)

        viewModel.onPhoneNumberChanged("+15550199989")
        assertNull(viewModel.uiState.value.errorMessage)
    }
}
