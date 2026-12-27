package com.netzgram.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netzgram.core.designsystem.NetzErrorBanner
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.StorageCategoryStat
import com.netzgram.core.model.StorageStats
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(
    appearance: AppearanceSettings,
    onBack: () -> Unit,
    onUpdateThemeAmoled: (Boolean) -> Unit,
    onUpdateAccent: (EmeraldAccent) -> Unit,
    onUpdateBubbleCornerRadius: (Int) -> Unit,
    onUpdateFontScale: (Float) -> Unit,
    onUpdateStickerSize: (Int) -> Unit,
    onUpdateShowSeconds: (Boolean) -> Unit,
    onUpdateHidePhone: (Boolean) -> Unit,
    onUpdateDoubleTapAction: (DoubleTapAction) -> Unit,
    onUpdateDisableVoiceAutoplay: (Boolean) -> Unit,
    onUpdateCompactMenu: (Boolean) -> Unit,
    onUpdateAutoTranslate: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    var sliderRadius by remember(appearance.bubbleCornerRadiusDp) {
        mutableFloatStateOf(appearance.bubbleCornerRadiusDp.toFloat())
    }
    var sliderFontScale by remember(appearance.fontScale) {
        mutableFloatStateOf(appearance.fontScale)
    }
    var sliderStickerSize by remember(appearance.stickerSizeDp) {
        mutableFloatStateOf(appearance.stickerSizeDp.toFloat())
    }
    val previewAppearance = remember(appearance, sliderRadius, sliderFontScale, sliderStickerSize) {
        appearance.copy(
            bubbleCornerRadiusDp = sliderRadius.roundToInt()
                .coerceIn(SettingsViewModel.MIN_BUBBLE_RADIUS_DP, SettingsViewModel.MAX_BUBBLE_RADIUS_DP),
            fontScale = sliderFontScale
                .coerceIn(SettingsViewModel.MIN_FONT_SCALE, SettingsViewModel.MAX_FONT_SCALE),
            stickerSizeDp = sliderStickerSize.roundToInt()
                .coerceIn(SettingsViewModel.MIN_STICKER_SIZE_DP, SettingsViewModel.MAX_STICKER_SIZE_DP),
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.obsidianBg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.obsidianBg,
                    titleContentColor = colors.textPrimary,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "preview") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Live Preview")
                    MessageBubblePreviewCard(appearance = previewAppearance)
                }
            }

            item(key = "theme") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Base Theme")
                    ThemeModeSelector(
                        useTrueAmoled = appearance.useTrueAmoledBlack,
                        onSelect = onUpdateThemeAmoled,
                    )
                }
            }

            item(key = "accent") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Accent Color")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                EmeraldAccent.entries.forEach { accent ->
                                    AccentSwatch(
                                        accent = accent,
                                        selected = appearance.accent == accent,
                                        onClick = { onUpdateAccent(accent) },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Active: ${appearance.accent.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }

            item(key = "sliders") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Geometry & Scale")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            AppearanceSliderRow(
                                label = "Bubble Corner Radius",
                                valueText = "${sliderRadius.roundToInt()} dp",
                                value = sliderRadius,
                                valueRange = SettingsViewModel.MIN_BUBBLE_RADIUS_DP.toFloat()..SettingsViewModel.MAX_BUBBLE_RADIUS_DP.toFloat(),
                                steps = SettingsViewModel.MAX_BUBBLE_RADIUS_DP - SettingsViewModel.MIN_BUBBLE_RADIUS_DP - 1,
                                onValueChange = { sliderRadius = it },
                                onValueChangeFinished = {
                                    onUpdateBubbleCornerRadius(sliderRadius.roundToInt())
                                },
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 12.dp),
                                color = colors.border.copy(alpha = 0.6f),
                            )

                            AppearanceSliderRow(
                                label = "Font Scale",
                                valueText = "${(sliderFontScale * 100f).roundToInt()}%",
                                value = sliderFontScale,
                                valueRange = SettingsViewModel.MIN_FONT_SCALE..SettingsViewModel.MAX_FONT_SCALE,
                                steps = 7,
                                onValueChange = { sliderFontScale = it },
                                onValueChangeFinished = {
                                    val stepped = ((sliderFontScale * 20f).roundToInt() / 20f)
                                        .coerceIn(SettingsViewModel.MIN_FONT_SCALE, SettingsViewModel.MAX_FONT_SCALE)
                                    sliderFontScale = stepped
                                    onUpdateFontScale(stepped)
                                },
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 12.dp),
                                color = colors.border.copy(alpha = 0.6f),
                            )

                            AppearanceSliderRow(
                                label = "Sticker Size",
                                valueText = "${sliderStickerSize.roundToInt()} dp",
                                value = sliderStickerSize,
                                valueRange = SettingsViewModel.MIN_STICKER_SIZE_DP.toFloat()..SettingsViewModel.MAX_STICKER_SIZE_DP.toFloat(),
                                steps = ((SettingsViewModel.MAX_STICKER_SIZE_DP - SettingsViewModel.MIN_STICKER_SIZE_DP) / 10) - 1,
                                onValueChange = { sliderStickerSize = it },
                                onValueChangeFinished = {
                                    val snapped = ((sliderStickerSize / 10f).roundToInt() * 10)
                                        .coerceIn(SettingsViewModel.MIN_STICKER_SIZE_DP, SettingsViewModel.MAX_STICKER_SIZE_DP)
                                    sliderStickerSize = snapped.toFloat()
                                    onUpdateStickerSize(snapped)
                                },
                            )
                        }
                    }
                }
            }

            item(key = "double_tap") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Double-Tap Message Action")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Choose what happens when you double-tap a message bubble.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DoubleTapAction.entries.forEach { action ->
                                    val isSelected = appearance.doubleTapAction == action
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onUpdateDoubleTapAction(action) },
                                        label = {
                                            Text(
                                                text = action.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        },
                                        leadingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Done,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = colors.surfaceElevated,
                                            labelColor = colors.textSecondary,
                                            selectedContainerColor = colors.emeraldSubtle,
                                            selectedLabelColor = colors.neonMint,
                                            selectedLeadingIconColor = colors.neonMint,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = colors.border,
                                            selectedBorderColor = colors.emerald.copy(alpha = 0.7f),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "toggles") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Chat Behavior & Display")
                    AppearanceCard {
                        Column {
                            AppearanceSwitchRow(
                                title = "Show Time with Seconds",
                                subtitle = "Display HH:mm:ss timestamps on messages",
                                checked = appearance.showTimeWithSeconds,
                                onCheckedChange = onUpdateShowSeconds,
                            )
                            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                            AppearanceSwitchRow(
                                title = "Hide Phone Number",
                                subtitle = "Mask your phone number in Settings and drawers",
                                checked = appearance.hidePhoneNumber,
                                onCheckedChange = onUpdateHidePhone,
                            )
                            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                            AppearanceSwitchRow(
                                title = "Disable Next Voice Autoplay",
                                subtitle = "Stop voice messages from automatically queuing",
                                checked = appearance.disableNextVoiceAutoplay,
                                onCheckedChange = onUpdateDisableVoiceAutoplay,
                            )
                            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                            AppearanceSwitchRow(
                                title = "Compact Message Menu",
                                subtitle = "Use tighter spacing inside message action sheets",
                                checked = appearance.compactMessageMenu,
                                onCheckedChange = onUpdateCompactMenu,
                            )
                            HorizontalDivider(color = colors.border.copy(alpha = 0.6f))
                            AppearanceSwitchRow(
                                title = "Auto-Translate Chats",
                                subtitle = "Offer instant translation bar inside foreign chats",
                                checked = appearance.autoTranslateChats,
                                onCheckedChange = onUpdateAutoTranslate,
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun MessageBubblePreviewCard(appearance: AppearanceSettings) {
    val colors = NetzTheme.colors
    val radius = appearance.bubbleCornerRadiusDp.dp
    val tailRadius = (appearance.bubbleCornerRadiusDp / 3).coerceAtLeast(4).dp
    val incomingShape = RoundedCornerShape(
        topStart = radius,
        topEnd = radius,
        bottomEnd = radius,
        bottomStart = tailRadius,
    )
    val outgoingShape = RoundedCornerShape(
        topStart = radius,
        topEnd = radius,
        bottomStart = radius,
        bottomEnd = tailRadius,
    )
    val sampleTime = if (appearance.showTimeWithSeconds) "14:28:42" else "14:28"
    val stickerFraction = ((appearance.stickerSizeDp - SettingsViewModel.MIN_STICKER_SIZE_DP).toFloat() /
        (SettingsViewModel.MAX_STICKER_SIZE_DP - SettingsViewModel.MIN_STICKER_SIZE_DP).toFloat()).coerceIn(0f, 1f)
    val previewStickerSize = (42 + (stickerFraction * 26)).dp

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.obsidianBg,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface.copy(alpha = 0.55f))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
            ) {
                Surface(
                    shape = incomingShape,
                    color = colors.incomingBubble,
                    border = BorderStroke(1.dp, colors.incomingBubbleBorder),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = "New emerald theme looks sharp!",
                            color = colors.textPrimary,
                            fontSize = (14f * appearance.fontScale).sp,
                            lineHeight = (19f * appearance.fontScale).sp,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sampleTime,
                            color = colors.textMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.End),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Surface(
                    shape = outgoingShape,
                    color = colors.outgoingBubble,
                    border = BorderStroke(1.dp, colors.outgoingBubbleBorder),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = "Thanks — corner radius ${appearance.bubbleCornerRadiusDp}dp.",
                            color = colors.textPrimary,
                            fontSize = (14f * appearance.fontScale).sp,
                            lineHeight = (19f * appearance.fontScale).sp,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = sampleTime,
                                color = colors.emerald.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Done,
                                contentDescription = null,
                                tint = colors.neonMint,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sticker preview (${appearance.stickerSizeDp} dp)",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
                Box(
                    modifier = Modifier
                        .size(previewStickerSize)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.emeraldSubtle)
                        .border(1.dp, colors.emerald.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "\u2728",
                        fontSize = (18f + stickerFraction * 10f).sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeModeSelector(
    useTrueAmoled: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    val colors = NetzTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ThemeOptionCard(
            modifier = Modifier.weight(1f),
            title = "Netz Emerald Dark",
            subtitle = "Deep obsidian slate",
            previewBg = Color(0xFF0B0F0E),
            previewSurface = Color(0xFF171E1B),
            selected = !useTrueAmoled,
            onClick = { onSelect(false) },
        )
        ThemeOptionCard(
            modifier = Modifier.weight(1f),
            title = "AMOLED Pure Black",
            subtitle = "True #000000 OLED",
            previewBg = Color(0xFF000000),
            previewSurface = Color(0xFF0F1512),
            selected = useTrueAmoled,
            onClick = { onSelect(true) },
        )
    }
    if (useTrueAmoled) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "True black saves battery on OLED displays.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ThemeOptionCard(
    title: String,
    subtitle: String,
    previewBg: Color,
    previewSurface: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.emerald else colors.border,
        animationSpec = tween(180),
        label = "theme_border",
    )
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(previewBg)
                    .border(1.dp, colors.border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(colors.emerald),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(previewSurface),
                        )
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(previewSurface.copy(alpha = 0.7f)),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(colors.emerald),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color(0xFF031A12),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccentSwatch(
    accent: EmeraldAccent,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = NetzTheme.colors
    val primaryColor = Color(accent.primaryHex)
    val glowColor = Color(accent.glowHex)
    val shortLabel = accent.displayName.substringBefore(" ")

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (selected) glowColor.copy(alpha = 0.25f) else Color.Transparent)
                .padding(3.dp)
                .clip(CircleShape)
                .background(primaryColor)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) glowColor else colors.border,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = accent.displayName,
                    tint = Color(0xFF031A12),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.textPrimary else colors.textMuted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun AppearanceSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val colors = NetzTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = colors.neonMint,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps.coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = colors.neonMint,
                activeTrackColor = colors.emerald,
                inactiveTrackColor = colors.surfaceHighlight,
                activeTickColor = colors.obsidianBg.copy(alpha = 0.45f),
                inactiveTickColor = colors.border,
            ),
        )
    }
}

@Composable
private fun AppearanceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = NetzTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium,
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
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF031A12),
                checkedTrackColor = colors.emerald,
                uncheckedThumbColor = colors.textMuted,
                uncheckedTrackColor = colors.surfaceHighlight,
                uncheckedBorderColor = colors.border,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StorageScreen(
    storageStats: StorageStats,
    cacheStats: CacheStats,
    autoCacheClear: AutoCacheClearInterval,
    isLoading: Boolean,
    isClearing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onClearCache: () -> Unit,
    onUpdateAutoCacheClear: (AutoCacheClearInterval) -> Unit,
    errorMessage: String? = null,
    snackbarMessage: String? = null,
    onDismissError: () -> Unit = {},
    onConsumeSnackbar: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    var showConfirmClearDialog by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onConsumeSnackbar()
    }

    val normalizedCategories = remember(storageStats.categories) {
        buildNormalizedStorageCategories(storageStats.categories)
    }
    val maxCategoryBytes = remember(normalizedCategories) {
        (normalizedCategories.maxOfOrNull { it.sizeBytes } ?: 0L).coerceAtLeast(1L)
    }
    val totalWithCoilBytes = storageStats.totalSizeBytes + storageStats.coilCacheBytes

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
                        text = "Storage & Cache",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                        )
                    }
                },
                actions = {
                    if (isLoading) {
                        Box(
                            modifier = Modifier.padding(end = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = colors.emerald,
                            )
                        }
                    } else {
                        IconButton(onClick = onRefresh, enabled = !isClearing) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh storage stats",
                                tint = colors.textPrimary,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.obsidianBg,
                    titleContentColor = colors.textPrimary,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!errorMessage.isNullOrBlank()) {
                item(key = "storage_error") {
                    NetzErrorBanner(
                        message = errorMessage,
                        onRetry = onRefresh,
                        onDismiss = onDismissError,
                    )
                }
            }

            item(key = "summary") {
                StorageSummaryCard(
                    totalBytes = totalWithCoilBytes,
                    totalFileCount = storageStats.totalFileCount,
                    cacheStats = cacheStats,
                    isClearing = isClearing,
                    onClearCache = { showConfirmClearDialog = true },
                )
            }

            item(key = "breakdown") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Storage Breakdown")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            normalizedCategories.forEachIndexed { index, category ->
                                StorageCategoryBarRow(
                                    category = category,
                                    totalBytes = storageStats.totalSizeBytes.coerceAtLeast(1L),
                                    maxBytes = maxCategoryBytes,
                                    barColor = storageCategoryColor(category.category),
                                )
                                if (index < normalizedCategories.lastIndex) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 14.dp),
                                color = colors.border.copy(alpha = 0.7f),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Coil Disk Cache",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "Avatars & decoded image thumbnails",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
                                    )
                                }
                                Text(
                                    text = formatStorageBytes(storageStats.coilCacheBytes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.neonMint,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "auto_clear") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Auto-Clear Cache TTL")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Automatically prune cached media files older than the selected duration.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AutoCacheClearInterval.entries.forEach { interval ->
                                    val isSelected = autoCacheClear == interval
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onUpdateAutoCacheClear(interval) },
                                        label = {
                                            Text(
                                                text = interval.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                        },
                                        leadingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Done,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = colors.surfaceElevated,
                                            labelColor = colors.textSecondary,
                                            selectedContainerColor = colors.emeraldSubtle,
                                            selectedLabelColor = colors.neonMint,
                                            selectedLeadingIconColor = colors.neonMint,
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = colors.border,
                                            selectedBorderColor = colors.emerald.copy(alpha = 0.7f),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "storage_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showConfirmClearDialog) {
        AlertDialog(
            onDismissRequest = { if (!isClearing) showConfirmClearDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Clear Local Cache?",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = "This removes ${formatStorageBytes(totalWithCoilBytes)} of cached media, avatars, and local database cache. Your cloud messages and Vault remain safe.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmClearDialog = false
                        onClearCache()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.emerald,
                        contentColor = Color(0xFF031A12),
                    ),
                ) {
                    Text("Clear Cache")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun StorageSummaryCard(
    totalBytes: Long,
    totalFileCount: Int,
    cacheStats: CacheStats,
    isClearing: Boolean,
    onClearCache: () -> Unit,
) {
    val colors = NetzTheme.colors
    AppearanceCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Text(
                text = "TOTAL LOCAL USAGE",
                style = MaterialTheme.typography.labelSmall,
                color = colors.emerald,
                letterSpacing = 1.1.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatStorageBytes(totalBytes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "$totalFileCount ${if (totalFileCount == 1) "file" else "files"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StorageStatChip(
                    modifier = Modifier.weight(1f),
                    label = "Chats",
                    value = cacheStats.cachedChatsCount.toString(),
                )
                StorageStatChip(
                    modifier = Modifier.weight(1f),
                    label = "Messages",
                    value = cacheStats.cachedMessagesCount.toString(),
                )
                StorageStatChip(
                    modifier = Modifier.weight(1f),
                    label = "Users",
                    value = cacheStats.cachedUsersCount.toString(),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onClearCache,
                enabled = !isClearing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.emerald,
                    contentColor = Color(0xFF031A12),
                    disabledContainerColor = colors.surfaceHighlight,
                    disabledContentColor = colors.textMuted,
                ),
            ) {
                if (isClearing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Clearing Cache...",
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Clear Cache",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
            )
        }
    }
}

@Composable
private fun StorageCategoryBarRow(
    category: StorageCategoryStat,
    totalBytes: Long,
    maxBytes: Long,
    barColor: Color,
) {
    val colors = NetzTheme.colors
    val targetFraction = if (category.sizeBytes <= 0L) {
        0f
    } else {
        (category.sizeBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.04f, 1f)
    }
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 320),
        label = "storage_bar_${category.category}",
    )
    val sharePercent = if (category.sizeBytes <= 0L || totalBytes <= 0L) {
        0
    } else {
        ((category.sizeBytes.toDouble() / totalBytes.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(barColor),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = category.category,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "(${category.fileCount})",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
            }
            Text(
                text = "${formatStorageBytes(category.sizeBytes)} \u00B7 $sharePercent%",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.surfaceHighlight),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = animatedFraction)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
private fun AppearanceSectionHeader(text: String) {
    Text(
        text = text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelSmall,
        color = NetzTheme.colors.emerald,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.1.sp,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun AppearanceCard(content: @Composable () -> Unit) {
    val colors = NetzTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        content = content,
    )
}

private val DEFAULT_STORAGE_CATEGORIES = listOf(
    "Photo",
    "Video",
    "Stickers",
    "Documents",
    "Voice",
    "Audio",
    "Other",
)

private fun buildNormalizedStorageCategories(raw: List<StorageCategoryStat>): List<StorageCategoryStat> {
    val byCanonical = linkedMapOf<String, StorageCategoryStat>()
    DEFAULT_STORAGE_CATEGORIES.forEach { name ->
        byCanonical[name] = StorageCategoryStat(category = name, sizeBytes = 0L, fileCount = 0)
    }
    raw.forEach { stat ->
        val canonical = canonicalCategoryName(stat.category)
        val existing = byCanonical[canonical]
        if (existing != null) {
            byCanonical[canonical] = existing.copy(
                sizeBytes = existing.sizeBytes + stat.sizeBytes,
                fileCount = existing.fileCount + stat.fileCount,
            )
        } else {
            byCanonical[canonical] = stat.copy(category = canonical)
        }
    }
    return byCanonical.values.toList()
}

private fun canonicalCategoryName(raw: String): String {
    val lower = raw.trim().lowercase(Locale.getDefault())
    return when {
        lower.contains("photo") || lower.contains("image") -> "Photo"
        lower.contains("video") || lower.contains("animation") || lower.contains("gif") -> "Video"
        lower.contains("sticker") -> "Stickers"
        lower.contains("doc") || lower.contains("file") -> "Documents"
        lower.contains("voice") -> "Voice"
        lower.contains("audio") || lower.contains("music") -> "Audio"
        else -> "Other"
    }
}

private fun storageCategoryColor(category: String): Color = when (category) {
    "Photo" -> Color(0xFF10B981)
    "Video" -> Color(0xFF06B6D4)
    "Stickers" -> Color(0xFF8B5CF6)
    "Documents" -> Color(0xFFF59E0B)
    "Voice" -> Color(0xFF00E676)
    "Audio" -> Color(0xFF14B8A6)
    else -> Color(0xFF64748B)
}

private fun formatStorageBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(0, units.lastIndex)
    val value = bytes / 1024.0.pow(digitGroups.toDouble())
    return if (digitGroups == 0) {
        "$bytes B"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[digitGroups])
    }
}
