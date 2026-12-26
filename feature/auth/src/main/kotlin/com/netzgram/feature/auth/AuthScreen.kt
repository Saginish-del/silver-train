package com.netzgram.feature.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netzgram.core.designsystem.NetzConnectionBanner
import com.netzgram.core.designsystem.NetzErrorBanner
import com.netzgram.core.designsystem.NetzLogoMark
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzOutlinedButton
import com.netzgram.core.designsystem.NetzPrimaryButton
import com.netzgram.core.designsystem.NetzSectionCard
import com.netzgram.core.designsystem.NetzTextField
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.model.AuthState
import com.netzgram.core.model.CodeDeliveryType

@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = NetzTheme.colors
    val effectiveState = uiState.effectiveAuthState
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.obsidianBg,
                        colors.surface,
                        colors.obsidianBg,
                    ),
                ),
            ),
    ) {
        // Subtle ambient emerald radial glow at the top
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colors.emerald.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        radius = 520f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            NetzConnectionBanner(status = uiState.connectionStatus)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    NetzLogoMark(size = 72.dp, glowing = true)

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Netzgram",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Fast, private Telegram client",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )

                    val stepIndex = effectiveState.stepIndex()
                    if (stepIndex != null) {
                        Spacer(modifier = Modifier.height(20.dp))
                        AuthStepProgressIndicator(
                            currentStep = stepIndex,
                            totalSteps = 4,
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    AnimatedVisibility(
                        visible = !uiState.errorMessage.isNullOrBlank(),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column {
                            NetzErrorBanner(
                                message = uiState.errorMessage.orEmpty(),
                                onDismiss = viewModel::dismissError,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                    }

                    AnimatedContent(
                        targetState = effectiveState,
                        transitionSpec = {
                            val forward = targetState.stepOrder() >= initialState.stepOrder()
                            val slideIn = slideInHorizontally(
                                animationSpec = tween(280),
                                initialOffsetX = { width -> if (forward) width / 3 else -width / 3 },
                            ) + fadeIn(animationSpec = tween(260))
                            val slideOut = slideOutHorizontally(
                                animationSpec = tween(240),
                                targetOffsetX = { width -> if (forward) -width / 3 else width / 3 },
                            ) + fadeOut(animationSpec = tween(180))
                            slideIn togetherWith slideOut
                        },
                        contentKey = { it::class },
                        label = "auth_step_transition",
                    ) { state ->
                        when (state) {
                            is AuthState.WaitPhoneNumber -> {
                                PhoneNumberStep(
                                    phoneNumber = uiState.phoneNumber,
                                    phoneError = uiState.phoneError,
                                    isLoading = uiState.isLoading,
                                    onPhoneChanged = viewModel::onPhoneNumberChanged,
                                    onSubmit = viewModel::submitPhoneNumber,
                                )
                            }
                            is AuthState.WaitCode -> {
                                CodeVerificationStep(
                                    state = state,
                                    code = uiState.code,
                                    codeError = uiState.codeError,
                                    resendSecondsRemaining = uiState.resendSecondsRemaining,
                                    canResend = uiState.canResendCode,
                                    isLoading = uiState.isLoading,
                                    isResending = uiState.isResendingCode,
                                    onCodeChanged = viewModel::onCodeChanged,
                                    onSubmit = viewModel::submitCode,
                                    onResend = viewModel::resendCode,
                                    onEditPhone = viewModel::editPhoneNumber,
                                )
                            }
                            is AuthState.WaitPassword -> {
                                PasswordStep(
                                    state = state,
                                    password = uiState.password,
                                    passwordError = uiState.passwordError,
                                    isPasswordVisible = uiState.isPasswordVisible,
                                    isLoading = uiState.isLoading,
                                    onPasswordChanged = viewModel::onPasswordChanged,
                                    onToggleVisibility = viewModel::togglePasswordVisibility,
                                    onSubmit = viewModel::submitPassword,
                                )
                            }
                            is AuthState.WaitRegistration -> {
                                RegistrationStep(
                                    state = state,
                                    firstName = uiState.firstName,
                                    lastName = uiState.lastName,
                                    firstNameError = uiState.firstNameError,
                                    isLoading = uiState.isLoading,
                                    onFirstNameChanged = viewModel::onFirstNameChanged,
                                    onLastNameChanged = viewModel::onLastNameChanged,
                                    onSubmit = viewModel::registerUser,
                                )
                            }
                            is AuthState.MissingCredentials -> {
                                MissingCredentialsCard(
                                    reason = state.reason,
                                    isLoading = uiState.isLoading,
                                    onRetry = viewModel::retryConnection,
                                )
                            }
                            is AuthState.Ready -> {
                                StatusTransitionCard(
                                    title = "Signed in",
                                    subtitle = "Opening your chats…",
                                    showRetry = false,
                                    isLoading = false,
                                    onRetry = viewModel::retryConnection,
                                )
                            }
                            is AuthState.LoggingOut -> {
                                StatusTransitionCard(
                                    title = "Signing out…",
                                    subtitle = "Clearing local session state safely.",
                                    showRetry = false,
                                    isLoading = false,
                                    onRetry = viewModel::retryConnection,
                                )
                            }
                            is AuthState.Closing -> {
                                StatusTransitionCard(
                                    title = "Closing session…",
                                    subtitle = "Shutting down TDLib client.",
                                    showRetry = false,
                                    isLoading = false,
                                    onRetry = viewModel::retryConnection,
                                )
                            }
                            is AuthState.Closed -> {
                                StatusTransitionCard(
                                    title = "Connection closed",
                                    subtitle = "Tap retry to reconnect to Telegram servers.",
                                    showRetry = true,
                                    isLoading = uiState.isLoading,
                                    onRetry = viewModel::retryConnection,
                                )
                            }
                            is AuthState.Initializing -> {
                                StatusTransitionCard(
                                    title = "Connecting to Netzgram…",
                                    subtitle = "Initializing encrypted TDLib session.",
                                    showRetry = true,
                                    isLoading = uiState.isLoading,
                                    onRetry = viewModel::retryConnection,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "End-to-end TDLib session • Powered by Telegram API",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthStepProgressIndicator(
    currentStep: Int,
    totalSteps: Int,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (step in 1..totalSteps) {
            val isCompleted = step < currentStep
            val isCurrent = step == currentStep
            val barColor = when {
                isCurrent -> colors.neonMint
                isCompleted -> colors.emerald
                else -> colors.surfaceHighlight
            }
            val width = if (isCurrent) 32.dp else 16.dp
            Box(
                modifier = Modifier
                    .height(4.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}

@Composable
private fun PhoneNumberStep(
    phoneNumber: String,
    phoneError: String?,
    isLoading: Boolean,
    onPhoneChanged: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    NetzSectionCard(
        title = "Sign in with phone",
        subtitle = "Enter your international phone number including country code.",
    ) {
        NetzTextField(
            value = phoneNumber,
            onValueChange = onPhoneChanged,
            label = "Phone number",
            placeholder = "+1 555 010 9988",
            isError = phoneError != null,
            errorText = phoneError,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Phone,
                    contentDescription = null,
                    tint = NetzTheme.colors.emerald,
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onSubmit() },
            ),
        )

        Spacer(modifier = Modifier.height(16.dp))

        NetzPrimaryButton(
            text = "Continue",
            onClick = onSubmit,
            isLoading = isLoading,
            leadingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CodeVerificationStep(
    state: AuthState.WaitCode,
    code: String,
    codeError: String?,
    resendSecondsRemaining: Int,
    canResend: Boolean,
    isLoading: Boolean,
    isResending: Boolean,
    onCodeChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onResend: () -> Unit,
    onEditPhone: () -> Unit,
) {
    val colors = NetzTheme.colors
    val (deliveryLabel, deliveryIcon) = when (state.deliveryType) {
        CodeDeliveryType.TELEGRAM_MESSAGE -> "Sent to your Telegram app" to Icons.Rounded.MarkEmailRead
        CodeDeliveryType.SMS -> "Sent via SMS" to Icons.Rounded.Sms
        CodeDeliveryType.CALL -> "Incoming verification call" to Icons.Rounded.Call
        CodeDeliveryType.FRAGMENT -> "Sent via Fragment" to Icons.Rounded.Security
        CodeDeliveryType.OTHER -> "Verification code sent" to Icons.Rounded.MarkEmailRead
    }

    NetzSectionCard(
        title = "Enter verification code",
        subtitle = if (state.phoneNumber.isNotBlank()) {
            "We sent a ${state.codeLength}-digit code to ${state.phoneNumber}"
        } else {
            "Enter the ${state.codeLength}-digit code you received"
        },
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.emeraldSubtle,
            border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = deliveryIcon,
                    contentDescription = null,
                    tint = colors.neonMint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = deliveryLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = code,
                onValueChange = onCodeChanged,
                label = { Text("${state.codeLength}-digit code") },
                placeholder = {
                    Text(
                        text = "•".repeat(state.codeLength.coerceIn(4, 8)),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = NetzMonoFontFamily,
                            letterSpacing = 6.sp,
                            color = colors.textMuted,
                        ),
                    )
                },
                singleLine = true,
                isError = codeError != null,
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = NetzMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 8.sp,
                    textAlign = TextAlign.Center,
                    color = colors.textPrimary,
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onSubmit() },
                ),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.emerald,
                    unfocusedBorderColor = colors.border,
                    errorBorderColor = colors.danger,
                    focusedContainerColor = colors.surfaceElevated,
                    unfocusedContainerColor = colors.surface,
                    errorContainerColor = colors.surface,
                    focusedLabelColor = colors.emerald,
                    unfocusedLabelColor = colors.textSecondary,
                    errorLabelColor = colors.danger,
                    cursorColor = colors.neonMint,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (!codeError.isNullOrBlank()) {
                Text(
                    text = codeError,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.danger,
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        NetzPrimaryButton(
            text = "Verify Code",
            onClick = onSubmit,
            isLoading = isLoading,
            leadingIcon = Icons.Rounded.CheckCircle,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onEditPhone) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Change number",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
            }

            if (resendSecondsRemaining > 0) {
                Text(
                    text = "Resend in ${formatTimer(resendSecondsRemaining)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = NetzMonoFontFamily,
                        color = colors.textMuted,
                    ),
                )
            } else {
                TextButton(
                    onClick = onResend,
                    enabled = canResend,
                ) {
                    if (isResending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = colors.emerald,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = "Resend code",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (canResend) colors.emerald else colors.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordStep(
    state: AuthState.WaitPassword,
    password: String,
    passwordError: String?,
    isPasswordVisible: Boolean,
    isLoading: Boolean,
    onPasswordChanged: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = NetzTheme.colors
    NetzSectionCard(
        title = "Two-Step Verification",
        subtitle = "Your account is protected with an additional cloud password.",
    ) {
        if (state.passwordHint.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = colors.emerald,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Hint: ${state.passwordHint}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        NetzTextField(
            value = password,
            onValueChange = onPasswordChanged,
            label = "Cloud password",
            placeholder = "Enter your password",
            isError = passwordError != null,
            errorText = passwordError,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = colors.emerald,
                )
            },
            trailingIcon = {
                IconButton(onClick = onToggleVisibility) {
                    Icon(
                        imageVector = if (isPasswordVisible) {
                            Icons.Rounded.VisibilityOff
                        } else {
                            Icons.Rounded.Visibility
                        },
                        contentDescription = if (isPasswordVisible) {
                            "Hide password"
                        } else {
                            "Show password"
                        },
                        tint = colors.textSecondary,
                    )
                }
            },
            visualTransformation = if (isPasswordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onSubmit() },
            ),
        )

        if (state.hasRecoveryEmail && state.recoveryEmailPattern.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Recovery email: ${state.recoveryEmailPattern}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        NetzPrimaryButton(
            text = "Unlock Account",
            onClick = onSubmit,
            isLoading = isLoading,
            leadingIcon = Icons.Rounded.Lock,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun RegistrationStep(
    state: AuthState.WaitRegistration,
    firstName: String,
    lastName: String,
    firstNameError: String?,
    isLoading: Boolean,
    onFirstNameChanged: (String) -> Unit,
    onLastNameChanged: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = NetzTheme.colors
    NetzSectionCard(
        title = "Create your profile",
        subtitle = "Enter your name to complete registration on Netzgram.",
    ) {
        NetzTextField(
            value = firstName,
            onValueChange = onFirstNameChanged,
            label = "First name",
            placeholder = "Alex",
            isError = firstNameError != null,
            errorText = firstNameError,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = colors.emerald,
                )
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )

        Spacer(modifier = Modifier.height(12.dp))

        NetzTextField(
            value = lastName,
            onValueChange = onLastNameChanged,
            label = "Last name (optional)",
            placeholder = "Mercer",
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onSubmit() },
            ),
        )

        if (state.termsOfServiceText.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.termsOfServiceText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        NetzPrimaryButton(
            text = "Start Messaging",
            onClick = onSubmit,
            isLoading = isLoading,
            leadingIcon = Icons.Rounded.CheckCircle,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MissingCredentialsCard(
    reason: String,
    isLoading: Boolean,
    onRetry: () -> Unit,
) {
    val colors = NetzTheme.colors
    NetzSectionCard(
        title = "API Credentials Required",
        subtitle = "TDLib cannot connect without Telegram developer keys.",
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.warning.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = reason.ifBlank {
                        "Please add TG_API_ID and TG_API_HASH to your local.properties file and rebuild the app."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.obsidianBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "TG_API_ID=12345678\nTG_API_HASH=your_api_hash_here",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = NetzMonoFontFamily,
                    color = colors.neonMint,
                ),
                modifier = Modifier.padding(12.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        NetzOutlinedButton(
            text = if (isLoading) "Checking…" else "Retry Initialization",
            onClick = onRetry,
            enabled = !isLoading,
            leadingIcon = Icons.Rounded.Refresh,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StatusTransitionCard(
    title: String,
    subtitle: String,
    showRetry: Boolean,
    isLoading: Boolean,
    onRetry: () -> Unit,
) {
    val colors = NetzTheme.colors
    NetzSectionCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                strokeWidth = 3.dp,
                color = colors.emerald,
                trackColor = colors.surfaceHighlight,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            if (showRetry) {
                Spacer(modifier = Modifier.height(18.dp))
                NetzOutlinedButton(
                    text = "Retry",
                    onClick = onRetry,
                    enabled = !isLoading,
                    leadingIcon = Icons.Rounded.Refresh,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun AuthState.stepIndex(): Int? = when (this) {
    is AuthState.WaitPhoneNumber -> 1
    is AuthState.WaitCode -> 2
    is AuthState.WaitPassword -> 3
    is AuthState.WaitRegistration -> 4
    else -> null
}

private fun AuthState.stepOrder(): Int = when (this) {
    is AuthState.Initializing -> 0
    is AuthState.MissingCredentials -> 0
    is AuthState.WaitPhoneNumber -> 1
    is AuthState.WaitCode -> 2
    is AuthState.WaitPassword -> 3
    is AuthState.WaitRegistration -> 4
    is AuthState.Ready -> 5
    is AuthState.LoggingOut -> 6
    is AuthState.Closing -> 6
    is AuthState.Closed -> 6
}

private fun formatTimer(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return "%02d:%02d".format(minutes, seconds)
}
