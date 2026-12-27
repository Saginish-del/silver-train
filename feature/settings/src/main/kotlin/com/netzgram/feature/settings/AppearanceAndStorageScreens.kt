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
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netzgram.core.designsystem.NetzErrorBanner
import com.netzgram.core.designsystem.NetzHairlineDivider
import com.netzgram.core.designsystem.NetzMotion
import com.netzgram.core.designsystem.NetzRussianFormat
import com.netzgram.core.designsystem.NetzShimmerBox
import com.netzgram.core.designsystem.NetzSquircleIcon
import com.netzgram.core.designsystem.NetzTheme
import com.netzgram.core.designsystem.netzPressScale
import com.netzgram.core.designsystem.netzTranslucentBarColor
import com.netzgram.core.model.AppearanceSettings
import com.netzgram.core.model.AutoCacheClearInterval
import com.netzgram.core.model.CacheStats
import com.netzgram.core.model.DoubleTapAction
import com.netzgram.core.model.EmeraldAccent
import com.netzgram.core.model.StorageCategoryStat
import com.netzgram.core.model.StorageStats
import java.util.Locale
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
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Оформление",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.netzPressScale(scale = 0.9f),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Назад",
                                tint = colors.textPrimary,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = netzTranslucentBarColor(alpha = 0.92f),
                        titleContentColor = colors.textPrimary,
                    ),
                )
                NetzHairlineDivider()
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "preview") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Предпросмотр")
                    MessageBubblePreviewCard(appearance = previewAppearance)
                }
            }

            item(key = "theme") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Базовая тема")
                    ThemeModeSelector(
                        useTrueAmoled = appearance.useTrueAmoledBlack,
                        onSelect = onUpdateThemeAmoled,
                    )
                }
            }

            item(key = "accent") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Акцентный цвет")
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
                                text = "Выбран: ${localizedAccentName(appearance.accent)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }

            item(key = "sliders") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Размеры и геометрия")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            AppearanceSliderRow(
                                label = "Скругление сообщений",
                                valueText = "${sliderRadius.roundToInt()} dp",
                                value = sliderRadius,
                                valueRange = SettingsViewModel.MIN_BUBBLE_RADIUS_DP.toFloat()..SettingsViewModel.MAX_BUBBLE_RADIUS_DP.toFloat(),
                                steps = SettingsViewModel.MAX_BUBBLE_RADIUS_DP - SettingsViewModel.MIN_BUBBLE_RADIUS_DP - 1,
                                onValueChange = { sliderRadius = it },
                                onValueChangeFinished = {
                                    onUpdateBubbleCornerRadius(sliderRadius.roundToInt())
                                },
                            )

                            NetzHairlineDivider(modifier = Modifier.padding(vertical = 12.dp))

                            AppearanceSliderRow(
                                label = "Масштаб текста",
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

                            NetzHairlineDivider(modifier = Modifier.padding(vertical = 12.dp))

                            AppearanceSliderRow(
                                label = "Размер стикеров",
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
                    AppearanceSectionHeader(text = "Двойное нажатие на сообщение")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Выберите действие при двойном нажатии на пузырь сообщения.",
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
                                        modifier = Modifier.netzPressScale(scale = 0.95f),
                                        label = {
                                            Text(
                                                text = localizedDoubleTapName(action),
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
                    AppearanceSectionHeader(text = "Отображение и поведение чатов")
                    AppearanceCard {
                        Column {
                            AppearanceSwitchRow(
                                icon = Icons.Rounded.DateRange,
                                iconTint = Color(0xFF10B981),
                                title = "Время с секундами",
                                subtitle = "Показывать формат ЧЧ:ММ:СС на сообщениях",
                                checked = appearance.showTimeWithSeconds,
                                onCheckedChange = onUpdateShowSeconds,
                            )
                            NetzHairlineDivider(modifier = Modifier.padding(start = 66.dp))
                            AppearanceSwitchRow(
                                icon = Icons.Rounded.Lock,
                                iconTint = Color(0xFF06B6D4),
                                title = "Скрывать номер телефона",
                                subtitle = "Маскировать ваш номер в настройках и боковом меню",
                                checked = appearance.hidePhoneNumber,
                                onCheckedChange = onUpdateHidePhone,
                            )
                            NetzHairlineDivider(modifier = Modifier.padding(start = 66.dp))
                            AppearanceSwitchRow(
                                icon = Icons.Rounded.PlayArrow,
                                iconTint = Color(0xFFF59E0B),
                                title = "Без автовоспроизведения голосовых",
                                subtitle = "Не запускать следующее голосовое сообщение подряд",
                                checked = appearance.disableNextVoiceAutoplay,
                                onCheckedChange = onUpdateDisableVoiceAutoplay,
                            )
                            NetzHairlineDivider(modifier = Modifier.padding(start = 66.dp))
                            AppearanceSwitchRow(
                                icon = Icons.Rounded.Menu,
                                iconTint = Color(0xFF8B5CF6),
                                title = "Компактное меню сообщений",
                                subtitle = "Уменьшенные отступы в панели действий",
                                checked = appearance.compactMessageMenu,
                                onCheckedChange = onUpdateCompactMenu,
                            )
                            NetzHairlineDivider(modifier = Modifier.padding(start = 66.dp))
                            AppearanceSwitchRow(
                                icon = Icons.Rounded.Email,
                                iconTint = Color(0xFF14B8A6),
                                title = "Автоперевод",
                                subtitle = "Предлагать мгновенный перевод сообщений в чатах",
                                checked = appearance.autoTranslateChats,
                                onCheckedChange = onUpdateAutoTranslate,
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(20.dp))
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
        shape = RoundedCornerShape(20.dp),
        color = colors.obsidianBg,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface.copy(alpha = 0.58f))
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
                    border = BorderStroke(0.5.dp, colors.incomingBubbleBorder),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = "Новое оформление выглядит отлично!",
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
                    border = BorderStroke(0.5.dp, colors.outgoingBubbleBorder),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = "Спасибо — скругление ${appearance.bubbleCornerRadiusDp} dp.",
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

            NetzHairlineDivider(modifier = Modifier.padding(vertical = 2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Размер стикера (${appearance.stickerSizeDp} dp)",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
                Box(
                    modifier = Modifier
                        .size(previewStickerSize)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.emeraldSubtle)
                        .border(0.5.dp, colors.emerald.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = colors.neonMint,
                        modifier = Modifier.size((20f + stickerFraction * 12f).dp),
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ThemeOptionCard(
                modifier = Modifier.weight(1f),
                title = "Тёмная",
                subtitle = "Глубокий графит",
                previewBg = Color(0xFF0B0F0E),
                previewSurface = Color(0xFF171E1B),
                selected = !useTrueAmoled,
                onClick = { onSelect(false) },
            )
            ThemeOptionCard(
                modifier = Modifier.weight(1f),
                title = "AMOLED",
                subtitle = "Чистый #000000",
                previewBg = Color(0xFF000000),
                previewSurface = Color(0xFF0F1512),
                selected = useTrueAmoled,
                onClick = { onSelect(true) },
            )
        }
        if (useTrueAmoled) {
            Text(
                text = "Настоящий чёрный цвет экономит заряд на OLED-экранах.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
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
        targetValue = if (selected) colors.emerald else colors.border.copy(alpha = 0.7f),
        animationSpec = tween(180),
        label = "theme_border",
    )
    Surface(
        modifier = modifier
            .netzPressScale(scale = 0.96f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(if (selected) 1.5.dp else 0.5.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(previewBg)
                    .border(0.5.dp, colors.border.copy(alpha = 0.6f), RoundedCornerShape(11.dp))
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
    val shortLabel = localizedAccentName(accent).substringBefore(" ")

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .netzPressScale(scale = 0.92f)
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
                    contentDescription = localizedAccentName(accent),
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
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = NetzTheme.colors
    val haptic = LocalHapticFeedback.current
    val toggle: (Boolean) -> Unit = { newValue ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onCheckedChange(newValue)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .netzPressScale(scale = 0.985f, haptic = false)
            .clickable { toggle(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        NetzSquircleIcon(
            icon = icon,
            tint = iconTint,
            size = 36.dp,
            iconSize = 19.dp,
            cornerRadius = 11.dp,
        )
        Spacer(modifier = Modifier.width(14.dp))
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
            onCheckedChange = toggle,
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
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = "Данные и память",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.netzPressScale(scale = 0.9f),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Назад",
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
                            IconButton(
                                onClick = onRefresh,
                                enabled = !isClearing,
                                modifier = Modifier.netzPressScale(scale = 0.9f, enabled = !isClearing),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Обновить статистику",
                                    tint = colors.textPrimary,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = netzTranslucentBarColor(alpha = 0.92f),
                        titleContentColor = colors.textPrimary,
                    ),
                )
                NetzHairlineDivider()
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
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
                    isLoading = isLoading,
                    isClearing = isClearing,
                    onClearCache = { showConfirmClearDialog = true },
                )
            }

            item(key = "breakdown") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Распределение памяти")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            if (isLoading && storageStats.totalSizeBytes == 0L) {
                                repeat(5) { idx ->
                                    StorageCategoryShimmerRow()
                                    if (idx < 4) {
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                }
                            } else {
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
                            }

                            NetzHairlineDivider(modifier = Modifier.padding(vertical = 14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NetzSquircleIcon(
                                        icon = Icons.Rounded.Build,
                                        tint = colors.neonMint,
                                        size = 34.dp,
                                        iconSize = 18.dp,
                                        cornerRadius = 10.dp,
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Дисковый кэш Coil",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = "Аватары и миниатюры изображений",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted,
                                        )
                                    }
                                }
                                if (isLoading && storageStats.coilCacheBytes == 0L) {
                                    NetzShimmerBox(
                                        modifier = Modifier
                                            .width(60.dp)
                                            .height(16.dp),
                                        shape = RoundedCornerShape(6.dp),
                                    )
                                } else {
                                    Text(
                                        text = NetzRussianFormat.formatBytes(storageStats.coilCacheBytes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.neonMint,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "auto_clear") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceSectionHeader(text = "Автоочистка кэша")
                    AppearanceCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NetzSquircleIcon(
                                    icon = Icons.Rounded.Settings,
                                    tint = Color(0xFFF59E0B),
                                    size = 34.dp,
                                    iconSize = 18.dp,
                                    cornerRadius = 10.dp,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Автоматически удалять старые медиафайлы из кэша по истечении срока.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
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
                                        modifier = Modifier.netzPressScale(scale = 0.95f),
                                        label = {
                                            Text(
                                                text = localizedAutoClearName(interval),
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
                Spacer(modifier = Modifier.height(20.dp))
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
            icon = {
                NetzSquircleIcon(
                    icon = Icons.Rounded.Delete,
                    tint = colors.emerald,
                    size = 44.dp,
                    iconSize = 22.dp,
                    cornerRadius = 14.dp,
                )
            },
            title = {
                Text(
                    text = "Очистить кэш?",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = "Будет удалено ${NetzRussianFormat.formatBytes(totalWithCoilBytes)} локального кэша TDLib, медиафайлов и Coil. Сообщения в облаке и «Избранное» останутся в сохранности.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmClearDialog = false
                        onClearCache()
                    },
                    modifier = Modifier.netzPressScale(scale = 0.96f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.emerald,
                        contentColor = Color(0xFF031A12),
                    ),
                ) {
                    Text("Очистить кэш")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmClearDialog = false },
                    modifier = Modifier.netzPressScale(scale = 0.96f),
                ) {
                    Text("Отмена", color = colors.textSecondary)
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
    isLoading: Boolean,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "ВСЕГО НА УСТРОЙСТВЕ",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.emerald,
                    letterSpacing = 1.0.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                NetzSquircleIcon(
                    icon = Icons.Rounded.Info,
                    tint = colors.emerald,
                    size = 30.dp,
                    iconSize = 16.dp,
                    cornerRadius = 9.dp,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (isLoading && totalBytes == 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    NetzShimmerBox(
                        modifier = Modifier
                            .width(136.dp)
                            .height(32.dp),
                        shape = RoundedCornerShape(10.dp),
                    )
                    NetzShimmerBox(
                        modifier = Modifier
                            .width(72.dp)
                            .height(16.dp),
                        shape = RoundedCornerShape(6.dp),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = NetzRussianFormat.formatBytes(totalBytes),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = NetzRussianFormat.formatFiles(totalFileCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StorageStatChip(
                    modifier = Modifier.weight(1f),
                    valueText = cacheStats.cachedChatsCount.toString(),
                    subtitle = NetzRussianFormat.pluralize(cacheStats.cachedChatsCount, "чат", "чата", "чатов"),
                    isLoading = isLoading && cacheStats.cachedChatsCount == 0,
                )
                StorageStatChip(
                    modifier = Modifier.weight(1f),
                    valueText = cacheStats.cachedMessagesCount.toString(),
                    subtitle = NetzRussianFormat.pluralize(cacheStats.cachedMessagesCount, "сообщение", "сообщения", "сообщений"),
                    isLoading = isLoading && cacheStats.cachedMessagesCount == 0,
                )
                StorageStatChip(
                    modifier = Modifier.weight(1f),
                    valueText = cacheStats.cachedUsersCount.toString(),
                    subtitle = NetzRussianFormat.pluralize(cacheStats.cachedUsersCount, "контакт", "контакта", "контактов"),
                    isLoading = isLoading && cacheStats.cachedUsersCount == 0,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onClearCache,
                enabled = !isClearing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .netzPressScale(scale = 0.97f, enabled = !isClearing),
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
                        text = "Очистка кэша…",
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
                        text = "Очистить кэш",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageStatChip(
    valueText: String,
    subtitle: String,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isLoading) {
                NetzShimmerBox(
                    modifier = Modifier
                        .width(34.dp)
                        .height(16.dp),
                    shape = RoundedCornerShape(5.dp),
                )
                Spacer(modifier = Modifier.height(4.dp))
                NetzShimmerBox(
                    modifier = Modifier
                        .width(46.dp)
                        .height(10.dp),
                    shape = RoundedCornerShape(4.dp),
                )
            } else {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StorageCategoryShimmerRow() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NetzShimmerBox(
                modifier = Modifier
                    .width(108.dp)
                    .height(14.dp),
                shape = RoundedCornerShape(6.dp),
            )
            NetzShimmerBox(
                modifier = Modifier
                    .width(74.dp)
                    .height(12.dp),
                shape = RoundedCornerShape(5.dp),
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        NetzShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            shape = RoundedCornerShape(4.dp),
        )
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
        animationSpec = NetzMotion.SmoothFloatSpec,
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
                text = "${NetzRussianFormat.formatBytes(category.sizeBytes)} · $sharePercent%",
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
        text = text.uppercase(NetzRussianFormat.LOCALE_RU),
        style = MaterialTheme.typography.labelSmall,
        color = NetzTheme.colors.emerald,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.0.sp,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun AppearanceCard(content: @Composable () -> Unit) {
    val colors = NetzTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.7f)),
        content = content,
    )
}

private fun localizedAccentName(accent: EmeraldAccent): String {
    val key = accent.name.uppercase(Locale.ROOT)
    val raw = accent.displayName.lowercase(Locale.ROOT)
    return when {
        key.contains("EMERALD") || raw.contains("emerald") -> "Изумруд"
        key.contains("MINT") || raw.contains("mint") -> "Мята"
        key.contains("TEAL") || raw.contains("teal") -> "Бирюза"
        key.contains("CYAN") || raw.contains("cyan") -> "Циан"
        key.contains("JADE") || raw.contains("jade") -> "Нефрит"
        key.contains("LIME") || raw.contains("lime") -> "Лайм"
        key.contains("FOREST") || raw.contains("forest") -> "Хвоя"
        key.contains("NEON") || raw.contains("neon") -> "Неон"
        key.contains("MATRIX") || raw.contains("matrix") -> "Матрица"
        key.contains("AMBER") || key.contains("GOLD") || raw.contains("amber") -> "Янтарь"
        key.contains("BLUE") || key.contains("AZURE") || raw.contains("blue") -> "Лазурь"
        key.contains("VIOLET") || key.contains("PURPLE") || raw.contains("violet") -> "Аметист"
        else -> accent.displayName
    }
}

private fun localizedDoubleTapName(action: DoubleTapAction): String {
    val key = action.name.uppercase(Locale.ROOT)
    return when {
        key.contains("NONE") -> "Нет"
        key.contains("REPLY") -> "Ответить"
        key.contains("REACT") -> "Реакция"
        key.contains("FORWARD") -> "Переслать"
        key.contains("COPY") -> "Копировать"
        key.contains("EDIT") -> "Изменить"
        key.contains("PIN") -> "Закрепить"
        key.contains("SAVE") -> "В избранное"
        key.contains("DELETE") -> "Удалить"
        else -> action.displayName
    }
}

private fun localizedAutoClearName(interval: AutoCacheClearInterval): String {
    val key = interval.name.uppercase(Locale.ROOT)
    return when {
        key.contains("NEVER") || key.contains("OFF") -> "Никогда"
        key.contains("ONE_DAY") || key == "DAY_1" || key == "DAY" || key == "DAYS_1" -> "1 день"
        key.contains("THREE_DAYS") || key == "DAYS_3" -> "3 дня"
        key.contains("TWO_WEEKS") || key == "DAYS_14" -> "2 недели"
        key.contains("WEEK") || key == "DAYS_7" -> "1 неделя"
        key.contains("MONTH") || key == "DAYS_30" -> "1 месяц"
        else -> interval.displayName
    }
}

private val DEFAULT_STORAGE_CATEGORIES = listOf(
    "Фото",
    "Видео",
    "Стикеры",
    "Документы",
    "Голосовые",
    "Аудио",
    "Другое",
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
    val lower = raw.trim().lowercase(Locale.ROOT)
    return when {
        lower.contains("photo") || lower.contains("image") || lower.contains("фото") -> "Фото"
        lower.contains("video") || lower.contains("animation") || lower.contains("gif") || lower.contains("видео") -> "Видео"
        lower.contains("sticker") || lower.contains("стикер") -> "Стикеры"
        lower.contains("doc") || lower.contains("file") || lower.contains("документ") -> "Документы"
        lower.contains("voice") || lower.contains("голосов") -> "Голосовые"
        lower.contains("audio") || lower.contains("music") || lower.contains("аудио") -> "Аудио"
        else -> "Другое"
    }
}

private fun storageCategoryColor(category: String): Color = when (category) {
    "Фото" -> Color(0xFF10B981)
    "Видео" -> Color(0xFF06B6D4)
    "Стикеры" -> Color(0xFF8B5CF6)
    "Документы" -> Color(0xFFF59E0B)
    "Голосовые" -> Color(0xFF00E676)
    "Аудио" -> Color(0xFF14B8A6)
    else -> Color(0xFF64748B)
}
