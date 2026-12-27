package com.netzgram.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.netzgram.core.designsystem.NetzAvatar
import com.netzgram.core.designsystem.NetzErrorBanner
import com.netzgram.core.designsystem.NetzLogoMark
import com.netzgram.core.designsystem.NetzMonoFontFamily
import com.netzgram.core.designsystem.NetzOutlinedButton
import com.netzgram.core.designsystem.NetzPrimaryButton
import com.netzgram.core.designsystem.NetzSectionCard
import com.netzgram.core.designsystem.NetzTextField
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.ChatDensity
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.NetzCoreCategory
import com.netzgram.core.model.NetzCoreFeatureState
import com.netzgram.core.model.UserPresence
import com.netzgram.core.model.UserProfile
import com.netzgram.core.model.VideoNoteQuality
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onOpenVault: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NetzTheme.colors
    val context = LocalContext.current
    val coilCacheDir = remember(context) { File(context.cacheDir, "coil_image_cache") }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.obsidianBg,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = colors.surfaceElevated,
                    contentColor = colors.textPrimary,
                    actionColor = colors.neonMint,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Profile & Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.obsidianBg,
                    scrolledContainerColor = colors.surface,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (uiState.isLoadingProfile || uiState.isSigningOut) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.neonMint,
                    trackColor = colors.surfaceElevated,
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!uiState.errorMessage.isNullOrBlank()) {
                    item(key = "error_banner") {
                        NetzErrorBanner(
                            message = uiState.errorMessage!!,
                            onRetry = { viewModel.refreshProfile() },
                            onDismiss = { viewModel.dismissError() },
                        )
                    }
                }

                item(key = "profile_card") {
                    ProfileHeaderCard(
                        user = uiState.currentUser,
                        avatarPath = uiState.avatarPath,
                        hidePhoneNumber = uiState.appearance.hidePhoneNumber,
                        isLoading = uiState.isLoadingProfile,
                        onEditClick = { viewModel.openEditProfileDialog() },
                        onCopyId = { userId ->
                            copyToClipboard(context, "Netzgram User ID", userId.toString())
                            viewModel.showMessage("ID copied: $userId")
                        },
                    )
                }

                item(key = "netz_core_section") {
                    NetzCoreSection(
                        features = uiState.netzCoreFeatures,
                        vaultDeletedCount = uiState.vaultDeletedCount,
                        vaultEditedCount = uiState.vaultEditedCount,
                        onToggleFeature = viewModel::toggleCoreFeature,
                        onOpenVault = onOpenVault,
                    )
                }

                item(key = "privacy_security_section") {
                    PrivacySecuritySection(
                        appearance = uiState.appearance,
                        onHidePhoneNumberChanged = viewModel::updateHidePhoneNumber,
                        onOpenChatLockPin = viewModel::openChatLockPinDialog,
                        onShowTimeWithSecondsChanged = viewModel::updateShowTimeWithSeconds,
                    )
                }

                item(key = "chat_media_tweaks_section") {
                    ChatMediaTweaksSection(
                        appearance = uiState.appearance,
                        onDoubleTapActionSelected = viewModel::updateDoubleTapAction,
                        onStickerSizeChanged = viewModel::updateStickerSize,
                        onDisableNextVoiceAutoplayChanged = viewModel::updateDisableNextVoiceAutoplay,
                        onCompactMessageMenuChanged = viewModel::updateCompactMessageMenu,
                        onVideoNoteQualitySelected = viewModel::updateVideoNoteQuality,
                    )
                }

                item(key = "appearance_studio") {
                    AppearanceStudioSection(
                        appearance = uiState.appearance,
                        onAccentSelected = viewModel::updateAccent,
                        onTrueAmoledChanged = viewModel::updateTrueAmoled,
                        onDensitySelected = viewModel::updateDensity,
                        onBubbleRadiusChanged = viewModel::updateBubbleCornerRadius,
                        onFontScaleChanged = viewModel::updateFontScale,
                        onOpenAppearance = onOpenAppearance,
                    )
                }

                item(key = "storage_cache") {
                    StorageCacheSection(
                        stats = uiState.cacheStats,
                        autoCacheClear = uiState.appearance.autoCacheClear,
                        isClearing = uiState.isClearingCache,
                        onAutoCacheClearSelected = viewModel::updateAutoCacheClear,
                        onRefresh = { viewModel.refreshCacheStats() },
                        onClearClick = { viewModel.requestClearCache() },
                        onOpenStorage = onOpenStorage,
                    )
                }

                item(key = "danger_zone") {
                    DangerZoneSection(
                        isSigningOut = uiState.isSigningOut,
                        onSignOutClick = { viewModel.requestSignOut() },
                    )
                }

                item(key = "footer_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (uiState.showEditProfileDialog) {
        EditProfileDialog(
            user = uiState.currentUser,
            isSaving = uiState.isSavingProfile,
            errorMessage = uiState.profileSaveError,
            onDismiss = { viewModel.dismissEditProfileDialog() },
            onSave = viewModel::saveProfile,
        )
    }

    if (uiState.showChatLockPinDialog) {
        ChatLockPinDialog(
            hasExistingPin = uiState.appearance.hasChatLockPin,
            lockedChatsCount = uiState.appearance.lockedChatIds.size,
            errorMessage = uiState.chatLockPinError,
            onDismiss = { viewModel.dismissChatLockPinDialog() },
            onClearError = { viewModel.clearChatLockPinError() },
            onSavePin = viewModel::saveChatLockPin,
            onClearPin = { viewModel.clearChatLockPin() },
        )
    }

    if (uiState.showClearCacheDialog) {
        ConfirmClearCacheDialog(
            stats = uiState.cacheStats,
            onDismiss = { viewModel.dismissClearCacheDialog() },
            onConfirm = { viewModel.confirmClearCache(coilCacheDir) },
        )
    }

    if (uiState.showSignOutDialog) {
        ConfirmSignOutDialog(
            onDismiss = { viewModel.dismissSignOutDialog() },
            onConfirm = { viewModel.confirmSignOut() },
        )
    }
}

@Composable
private fun ProfileHeaderCard(
    user: UserProfile?,
    avatarPath: String?,
    hidePhoneNumber: Boolean,
    isLoading: Boolean,
    onEditClick: () -> Unit,
    onCopyId: (Long) -> Unit,
) {
    val colors = NetzTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(colors.emerald.copy(alpha = 0.45f), colors.border),
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.emeraldSubtle.copy(alpha = 0.45f),
                            Color.Transparent,
                        ),
                    ),
                )
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NetzAvatar(
                title = user?.fullName ?: "Netzgram",
                initials = user?.initials ?: "N",
                avatarPath = avatarPath,
                size = 84.dp,
                isOnline = user?.presence == UserPresence.ONLINE,
                showEmeraldRing = true,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = user?.fullName ?: if (isLoading) "Loading profile…" else "Netzgram User",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (user?.isVerified == true) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "Verified",
                        tint = colors.neonMint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (user?.isPremium == true) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Premium",
                        tint = colors.emerald,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            if (!user?.username.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AlternateEmail,
                        contentDescription = null,
                        tint = colors.emerald,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = user!!.username!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.emerald,
                    )
                }
            }

            if (hidePhoneNumber && user != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Phone hidden",
                        tint = colors.emerald,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Phone hidden",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = NetzMonoFontFamily),
                        color = colors.textMuted,
                    )
                }
            } else if (!user?.phoneNumber.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Phone,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = user!!.phoneNumber!!,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = NetzMonoFontFamily),
                        color = colors.textSecondary,
                    )
                }
            }

            if (user != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onCopyId(user.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "ID: ${user.id}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = NetzMonoFontFamily,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.neonMint,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy ID",
                            tint = colors.emerald,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = user?.bio?.takeIf { it.isNotBlank() } ?: "No bio set yet. Tap Edit Profile to add one.",
                style = MaterialTheme.typography.bodySmall,
                color = if (user?.bio.isNullOrBlank()) colors.textMuted else colors.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(16.dp))

            NetzOutlinedButton(
                text = "Edit Profile",
                leadingIcon = Icons.Rounded.Edit,
                onClick = onEditClick,
                enabled = user != null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun NetzCoreSection(
    features: List<NetzCoreFeatureState>,
    vaultDeletedCount: Int,
    vaultEditedCount: Int,
    onToggleFeature: (String, Boolean) -> Unit,
    onOpenVault: () -> Unit,
) {
    val colors = NetzTheme.colors
    val totalVaultCount = vaultDeletedCount + vaultEditedCount
    val grouped = remember(features) {
        val order = listOf(
            NetzCoreCategory.STEALTH,
            NetzCoreCategory.PRIVACY,
            NetzCoreCategory.ARCHIVE,
            NetzCoreCategory.NETWORK,
            NetzCoreCategory.EXPERIMENTAL,
        )
        features
            .groupBy { it.descriptor.category }
            .entries
            .sortedBy { entry -> order.indexOf(entry.key).let { if (it == -1) Int.MAX_VALUE else it } }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(
            1.25.dp,
            Brush.linearGradient(
                listOf(colors.neonMint.copy(alpha = 0.7f), colors.emerald.copy(alpha = 0.35f)),
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.emeraldSubtle.copy(alpha = 0.55f),
                            colors.surface,
                        ),
                    ),
                )
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NetzLogoMark(size = 34.dp, glowing = true)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Netz Core",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Stealth, privacy & archive interceptors",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.emerald.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, colors.neonMint.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = if (features.isNotEmpty()) {
                            "${features.count { it.enabled }}/${features.size} ACTIVE"
                        } else {
                            "EXTENSIBLE ENGINE"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = NetzMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = colors.neonMint,
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenVault),
                shape = RoundedCornerShape(14.dp),
                color = colors.emeraldSubtle.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, colors.emerald.copy(alpha = 0.55f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.emerald.copy(alpha = 0.2f))
                            .border(1.dp, colors.neonMint.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = colors.neonMint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Anti-Delete & Edit Vault",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$vaultDeletedCount deleted · $vaultEditedCount edited archived locally",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 26.dp, minHeight = 24.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.emerald)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (totalVaultCount > 999) "999+" else totalVaultCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = NetzMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF031A12),
                            ),
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Open Anti-Delete & Edit Vault",
                        tint = colors.neonMint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (grouped.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Text(
                        text = "No Netz Core modules are registered yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                grouped.forEachIndexed { groupIndex, (category, items) ->
                    if (groupIndex > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        Icon(
                            imageVector = categoryIcon(category),
                            contentDescription = null,
                            tint = colors.emerald,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = category.displayName.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = NetzMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.emerald,
                            ),
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            items.forEachIndexed { idx, featureState ->
                                NetzCoreFeatureRow(
                                    state = featureState,
                                    onToggle = { enabled ->
                                        onToggleFeature(featureState.descriptor.id, enabled)
                                    },
                                )
                                if (idx < items.lastIndex) {
                                    HorizontalDivider(
                                        color = colors.border,
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = colors.obsidianBg.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, colors.border),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = colors.neonMint,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Connected to NetzCoreInterceptor extension point. All registered stealth, privacy & vault modules update live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun NetzCoreFeatureRow(
    state: NetzCoreFeatureState,
    onToggle: (Boolean) -> Unit,
) {
    val colors = NetzTheme.colors
    val descriptor = state.descriptor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = descriptor.isAvailable) { onToggle(!state.enabled) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = descriptor.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (descriptor.isAvailable) colors.textPrimary else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!descriptor.badge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.emerald.copy(alpha = 0.14f),
                        border = BorderStroke(0.5.dp, colors.emerald.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = descriptor.badge!!,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = NetzMonoFontFamily,
                                color = colors.neonMint,
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = descriptor.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = state.enabled,
            onCheckedChange = onToggle,
            enabled = descriptor.isAvailable,
            colors = netzSwitchColors(),
        )
    }
}

@Composable
private fun PrivacySecuritySection(
    appearance: AppearanceSettings,
    onHidePhoneNumberChanged: (Boolean) -> Unit,
    onOpenChatLockPin: () -> Unit,
    onShowTimeWithSecondsChanged: (Boolean) -> Unit,
) {
    val colors = NetzTheme.colors
    val lockedCount = appearance.lockedChatIds.size
    val lockedSummary = when (lockedCount) {
        0 -> "0 locked chats"
        1 -> "1 locked chat"
        else -> "$lockedCount locked chats"
    }

    NetzSectionCard(
        title = "Privacy & Security",
        subtitle = "Phone number masking, chat lock PIN & precise timestamps",
    ) {
        SettingsSwitchRow(
            title = "Hide Phone Number",
            subtitle = "Mask your phone number in profile and drawer surfaces",
            checked = appearance.hidePhoneNumber,
            onCheckedChange = onHidePhoneNumberChanged,
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenChatLockPin)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (appearance.hasChatLockPin) colors.emeraldSubtle else colors.surfaceElevated,
                    )
                    .border(
                        1.dp,
                        if (appearance.hasChatLockPin) colors.emerald.copy(alpha = 0.5f) else colors.border,
                        RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = if (appearance.hasChatLockPin) colors.neonMint else colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Chat Lock PIN",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (appearance.hasChatLockPin) {
                            colors.emerald.copy(alpha = 0.16f)
                        } else {
                            colors.surfaceElevated
                        },
                        border = BorderStroke(
                            0.75.dp,
                            if (appearance.hasChatLockPin) colors.emerald.copy(alpha = 0.5f) else colors.border,
                        ),
                    ) {
                        Text(
                            text = if (appearance.hasChatLockPin) "Configured" else "Not set",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = NetzMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = if (appearance.hasChatLockPin) colors.neonMint else colors.textMuted,
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$lockedSummary · Tap to ${if (appearance.hasChatLockPin) "change or clear" else "configure"} 4-digit PIN",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Configure Chat Lock PIN",
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsSwitchRow(
            title = "Show Exact Time with Seconds",
            subtitle = "Display exact HH:mm:ss timestamps on messages",
            checked = appearance.showTimeWithSeconds,
            onCheckedChange = onShowTimeWithSecondsChanged,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatMediaTweaksSection(
    appearance: AppearanceSettings,
    onDoubleTapActionSelected: (DoubleTapAction) -> Unit,
    onStickerSizeChanged: (Int) -> Unit,
    onDisableNextVoiceAutoplayChanged: (Boolean) -> Unit,
    onCompactMessageMenuChanged: (Boolean) -> Unit,
    onVideoNoteQualitySelected: (VideoNoteQuality) -> Unit,
) {
    val colors = NetzTheme.colors
    var sliderStickerSize by remember(appearance.stickerSizeDp) {
        mutableFloatStateOf(appearance.stickerSizeDp.toFloat())
    }

    NetzSectionCard(
        title = "Chat & Media Tweaks",
        subtitle = "Double-tap gestures, sticker sizing, voice playback & video notes",
    ) {
        Text(
            text = "Double-Tap Action",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Action triggered when double-tapping a message bubble",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DoubleTapAction.entries.forEach { action ->
                val selected = action == appearance.doubleTapAction
                FilterChip(
                    selected = selected,
                    onClick = { onDoubleTapActionSelected(action) },
                    label = {
                        Text(
                            text = action.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = netzFilterChipColors(),
                    border = netzFilterChipBorder(selected = selected),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sticker Size",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
            )
            Text(
                text = "${sliderStickerSize.roundToInt()} dp",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = NetzMonoFontFamily),
                color = colors.neonMint,
            )
        }
        Slider(
            value = sliderStickerSize,
            onValueChange = { sliderStickerSize = it },
            onValueChangeFinished = { onStickerSizeChanged(sliderStickerSize.roundToInt()) },
            valueRange = SettingsViewModel.MIN_STICKER_SIZE_DP.toFloat()..SettingsViewModel.MAX_STICKER_SIZE_DP.toFloat(),
            steps = 11,
            colors = SliderDefaults.colors(
                thumbColor = colors.neonMint,
                activeTrackColor = colors.emerald,
                inactiveTrackColor = colors.surfaceHighlight,
            ),
        )

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsSwitchRow(
            title = "Disable Next Voice Autoplay",
            subtitle = "Stop after each voice message instead of auto-playing the next",
            checked = appearance.disableNextVoiceAutoplay,
            onCheckedChange = onDisableNextVoiceAutoplayChanged,
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(10.dp))

        SettingsSwitchRow(
            title = "Compact Message Menu",
            subtitle = "Use a streamlined compact action menu on message long-press",
            checked = appearance.compactMessageMenu,
            onCheckedChange = onCompactMessageMenuChanged,
        )

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Video Note Quality",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Capture resolution for circular video messages",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VideoNoteQuality.entries.forEach { quality ->
                val selected = quality == appearance.videoNoteQuality
                FilterChip(
                    selected = selected,
                    onClick = { onVideoNoteQualitySelected(quality) },
                    label = {
                        Text(
                            text = quality.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = netzFilterChipColors(),
                    border = netzFilterChipBorder(selected = selected),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = NetzTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = netzSwitchColors(),
        )
    }
}

@Composable
private fun AppearanceStudioSection(
    appearance: AppearanceSettings,
    onAccentSelected: (EmeraldAccent) -> Unit,
    onTrueAmoledChanged: (Boolean) -> Unit,
    onDensitySelected: (ChatDensity) -> Unit,
    onBubbleRadiusChanged: (Int) -> Unit,
    onFontScaleChanged: (Float) -> Unit,
    onOpenAppearance: () -> Unit,
) {
    val colors = NetzTheme.colors
    var sliderRadius by remember(appearance.bubbleCornerRadiusDp) {
        mutableFloatStateOf(appearance.bubbleCornerRadiusDp.toFloat())
    }
    var sliderFontScale by remember(appearance.fontScale) {
        mutableFloatStateOf(appearance.fontScale)
    }

    NetzSectionCard(
        title = "Appearance Studio",
        subtitle = "Customize accents, OLED contrast, density & typography",
    ) {
        Text(
            text = "Emerald Accent",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EmeraldAccent.entries.forEach { accent ->
                val selected = accent == appearance.accent
                val primary = Color(accent.primaryHex)
                val glow = Color(accent.glowHex)
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onAccentSelected(accent) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) colors.surfaceHighlight else colors.surfaceElevated,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) glow else colors.border,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(primary, glow)))
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) colors.textPrimary else Color.Transparent,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = Color(0xFF031A12),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = accent.displayName.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(12.dp))

        SettingsSwitchRow(
            title = "True AMOLED Black",
            subtitle = "Pure #000000 surfaces for OLED panels",
            checked = appearance.useTrueAmoledBlack,
            onCheckedChange = onTrueAmoledChanged,
        )

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Chat Density",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChatDensity.entries.forEach { density ->
                val selected = density == appearance.density
                FilterChip(
                    selected = selected,
                    onClick = { onDensitySelected(density) },
                    label = {
                        Text(
                            text = density.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = netzFilterChipColors(),
                    border = netzFilterChipBorder(selected = selected),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Bubble Corner Radius",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
            )
            Text(
                text = "${sliderRadius.roundToInt()} dp",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = NetzMonoFontFamily),
                color = colors.neonMint,
            )
        }
        Slider(
            value = sliderRadius,
            onValueChange = { sliderRadius = it },
            onValueChangeFinished = { onBubbleRadiusChanged(sliderRadius.roundToInt()) },
            valueRange = SettingsViewModel.MIN_BUBBLE_RADIUS_DP.toFloat()..SettingsViewModel.MAX_BUBBLE_RADIUS_DP.toFloat(),
            steps = (SettingsViewModel.MAX_BUBBLE_RADIUS_DP - SettingsViewModel.MIN_BUBBLE_RADIUS_DP) - 1,
            colors = SliderDefaults.colors(
                thumbColor = colors.neonMint,
                activeTrackColor = colors.emerald,
                inactiveTrackColor = colors.surfaceHighlight,
            ),
        )

        BubbleMiniPreview(
            cornerRadiusDp = sliderRadius.roundToInt(),
            density = appearance.density,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Font Scale",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
            )
            Text(
                text = "${(sliderFontScale * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = NetzMonoFontFamily),
                color = colors.neonMint,
            )
        }
        Slider(
            value = sliderFontScale,
            onValueChange = { sliderFontScale = it },
            onValueChangeFinished = {
                val rounded = (sliderFontScale * 20f).roundToInt() / 20f
                onFontScaleChanged(rounded)
            },
            valueRange = SettingsViewModel.MIN_FONT_SCALE..SettingsViewModel.MAX_FONT_SCALE,
            steps = 7,
            colors = SliderDefaults.colors(
                thumbColor = colors.neonMint,
                activeTrackColor = colors.emerald,
                inactiveTrackColor = colors.surfaceHighlight,
            ),
        )

        Spacer(modifier = Modifier.height(12.dp))
        NetzOutlinedButton(
            text = "Open Full Appearance Studio",
            onClick = onOpenAppearance,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BubbleMiniPreview(
    cornerRadiusDp: Int,
    density: ChatDensity,
) {
    val colors = NetzTheme.colors
    val verticalPad = when (density) {
        ChatDensity.COMPACT -> 6.dp
        ChatDensity.COMFORTABLE -> 9.dp
        ChatDensity.SPACIOUS -> 12.dp
    }
    val radius = cornerRadiusDp.dp
    val tail = (cornerRadiusDp / 3).coerceAtLeast(4).dp

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.obsidianBg,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = radius,
                        topEnd = radius,
                        bottomEnd = radius,
                        bottomStart = tail,
                    ),
                    color = colors.incomingBubble,
                    border = BorderStroke(1.dp, colors.incomingBubbleBorder),
                ) {
                    Text(
                        text = "Netz Core active · zero read leaks",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = verticalPad),
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = radius,
                        topEnd = radius,
                        bottomStart = radius,
                        bottomEnd = tail,
                    ),
                    color = colors.outgoingBubble,
                    border = BorderStroke(1.dp, colors.outgoingBubbleBorder),
                ) {
                    Text(
                        text = "Looks sharp. Emerald tuned.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = verticalPad),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StorageCacheSection(
    stats: CacheStats,
    autoCacheClear: AutoCacheClearInterval,
    isClearing: Boolean,
    onAutoCacheClearSelected: (AutoCacheClearInterval) -> Unit,
    onRefresh: () -> Unit,
    onClearClick: () -> Unit,
    onOpenStorage: () -> Unit,
) {
    val colors = NetzTheme.colors
    NetzSectionCard(
        title = "Storage & Cache",
        subtitle = "Local Room database, cached media & auto-pruning",
    ) {
        Text(
            text = "Auto-Clear Old Cache",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Automatically prune old cached media files by age",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AutoCacheClearInterval.entries.forEach { interval ->
                val selected = interval == autoCacheClear
                FilterChip(
                    selected = selected,
                    onClick = { onAutoCacheClearSelected(interval) },
                    label = {
                        Text(
                            text = interval.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = netzFilterChipColors(),
                    border = netzFilterChipBorder(selected = selected),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = colors.border)
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CacheStatTile(
                icon = Icons.Rounded.ChatBubbleOutline,
                label = "Chats",
                value = stats.cachedChatsCount.toString(),
                modifier = Modifier.weight(1f),
            )
            CacheStatTile(
                icon = Icons.Rounded.Message,
                label = "Messages",
                value = stats.cachedMessagesCount.toString(),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CacheStatTile(
                icon = Icons.Rounded.PeopleOutline,
                label = "Users",
                value = stats.cachedUsersCount.toString(),
                modifier = Modifier.weight(1f),
            )
            CacheStatTile(
                icon = Icons.Rounded.Storage,
                label = "Media Cache",
                value = formatBytes(stats.mediaCacheBytes),
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NetzOutlinedButton(
                text = "Refresh",
                onClick = onRefresh,
                enabled = !isClearing,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onClearClick,
                enabled = !isClearing,
                modifier = Modifier
                    .weight(1.4f)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.surfaceHighlight,
                    contentColor = colors.textPrimary,
                    disabledContainerColor = colors.surfaceElevated,
                    disabledContentColor = colors.textMuted,
                ),
                border = BorderStroke(1.dp, colors.border),
            ) {
                if (isClearing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.emerald,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = "Clear Local Cache",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        NetzOutlinedButton(
            text = "Storage Breakdown & Details",
            onClick = onOpenStorage,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CacheStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.emeraldSubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.emerald,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = NetzMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DangerZoneSection(
    isSigningOut: Boolean,
    onSignOutClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.danger.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = "Session",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Sign out of your Telegram account on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onSignOutClick,
                enabled = !isSigningOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.danger.copy(alpha = 0.16f),
                    contentColor = colors.danger,
                    disabledContainerColor = colors.surfaceHighlight,
                    disabledContentColor = colors.textMuted,
                ),
                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f)),
            ) {
                if (isSigningOut) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.danger,
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Sign Out",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun EditProfileDialog(
    user: UserProfile?,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (firstName: String, lastName: String, bio: String) -> Unit,
) {
    val colors = NetzTheme.colors
    var firstName by rememberSaveable(user?.id) { mutableStateOf(user?.firstName.orEmpty()) }
    var lastName by rememberSaveable(user?.id) { mutableStateOf(user?.lastName.orEmpty()) }
    var bio by rememberSaveable(user?.id) { mutableStateOf(user?.bio.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Edit Profile",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NetzTextField(
                    value = firstName,
                    onValueChange = { firstName = it },
                    label = "First Name",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                NetzTextField(
                    value = lastName,
                    onValueChange = { lastName = it },
                    label = "Last Name",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                NetzTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = "Bio",
                    placeholder = "Tell people about yourself",
                    singleLine = false,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
            }
        },
        confirmButton = {
            NetzPrimaryButton(
                text = "Save",
                isLoading = isSaving,
                onClick = { onSave(firstName, lastName, bio) },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(text = "Cancel", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun ChatLockPinDialog(
    hasExistingPin: Boolean,
    lockedChatsCount: Int,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onClearError: () -> Unit,
    onSavePin: (pin: String, confirmPin: String) -> Unit,
    onClearPin: () -> Unit,
) {
    val colors = NetzTheme.colors
    var pin by rememberSaveable { mutableStateOf("") }
    var confirmPin by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.neonMint,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasExistingPin) "Manage Chat Lock PIN" else "Set Chat Lock PIN",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (hasExistingPin) {
                        "PIN is currently configured ($lockedChatsCount locked chat${if (lockedChatsCount == 1) "" else "s"}). Enter a new 4-digit PIN below or clear it."
                    } else {
                        "Create a 4-digit numeric PIN to guard locked chats ($lockedChatsCount currently locked)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )

                NetzTextField(
                    value = pin,
                    onValueChange = { raw ->
                        pin = raw.filter { it.isDigit() }.take(SettingsViewModel.CHAT_LOCK_PIN_LENGTH)
                        onClearError()
                    },
                    label = if (hasExistingPin) "New 4-Digit PIN" else "4-Digit PIN",
                    placeholder = "••••",
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )

                NetzTextField(
                    value = confirmPin,
                    onValueChange = { raw ->
                        confirmPin = raw.filter { it.isDigit() }.take(SettingsViewModel.CHAT_LOCK_PIN_LENGTH)
                        onClearError()
                    },
                    label = "Confirm PIN",
                    placeholder = "••••",
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }

                if (hasExistingPin) {
                    OutlinedButton(
                        onClick = onClearPin,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.danger,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Clear PIN",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        },
        confirmButton = {
            NetzPrimaryButton(
                text = if (hasExistingPin) "Update PIN" else "Save PIN",
                enabled = pin.length == SettingsViewModel.CHAT_LOCK_PIN_LENGTH &&
                    confirmPin.length == SettingsViewModel.CHAT_LOCK_PIN_LENGTH,
                onClick = { onSavePin(pin, confirmPin) },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun ConfirmClearCacheDialog(
    stats: CacheStats,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = NetzTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Clear Local Cache?") },
        text = {
            Text(
                "This will remove ${stats.cachedChatsCount} chats, ${stats.cachedMessagesCount} messages, ${stats.cachedUsersCount} users, and ${formatBytes(stats.mediaCacheBytes)} of cached media from local storage. Your cloud chats remain safe.",
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.emerald,
                    contentColor = Color(0xFF031A12),
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Clear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun ConfirmSignOutDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = NetzTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Sign Out?") },
        text = {
            Text("Are you sure you want to sign out of Netzgram on this device?")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.danger,
                    contentColor = Color.White,
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Sign Out")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun netzSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color(0xFF031A12),
    checkedTrackColor = NetzTheme.colors.neonMint,
    checkedBorderColor = NetzTheme.colors.neonMint,
    uncheckedThumbColor = NetzTheme.colors.textSecondary,
    uncheckedTrackColor = NetzTheme.colors.surface,
    uncheckedBorderColor = NetzTheme.colors.border,
)

@Composable
private fun netzFilterChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = NetzTheme.colors.surfaceElevated,
    labelColor = NetzTheme.colors.textSecondary,
    selectedContainerColor = NetzTheme.colors.emeraldSubtle,
    selectedLabelColor = NetzTheme.colors.neonMint,
)

@Composable
private fun netzFilterChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = NetzTheme.colors.border,
    selectedBorderColor = NetzTheme.colors.emerald,
)

private fun categoryIcon(category: NetzCoreCategory): ImageVector = when (category) {
    NetzCoreCategory.STEALTH -> Icons.Rounded.VisibilityOff
    NetzCoreCategory.PRIVACY -> Icons.Rounded.Lock
    NetzCoreCategory.ARCHIVE -> Icons.Rounded.Archive
    NetzCoreCategory.NETWORK -> Icons.Rounded.Lan
    NetzCoreCategory.EXPERIMENTAL -> Icons.Rounded.Science
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}
