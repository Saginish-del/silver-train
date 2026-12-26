package com.netzgram.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.netzgram.core.model.AppearanceSettings

@Immutable
data class NetzExtendedColors(
    val obsidianBg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighlight: Color,
    val border: Color,
    val emerald: Color,
    val neonMint: Color,
    val emeraldSubtle: Color,
    val outgoingBubble: Color,
    val outgoingBubbleBorder: Color,
    val incomingBubble: Color,
    val incomingBubbleBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color,
    val warning: Color,
    val onlineDot: Color,
    val deletedVaultTint: Color,
)

private fun createExtendedColors(appearance: AppearanceSettings): NetzExtendedColors {
    val obsidianBg = if (appearance.useTrueAmoledBlack) Color(0xFF000000) else Color(0xFF0B0F0E)
    val surface = if (appearance.useTrueAmoledBlack) Color(0xFF080C0A) else Color(0xFF111614)
    val surfaceElevated = if (appearance.useTrueAmoledBlack) Color(0xFF0F1512) else Color(0xFF171E1B)
    val surfaceHighlight = if (appearance.useTrueAmoledBlack) Color(0xFF161E1A) else Color(0xFF1E2723)

    val emerald = Color(appearance.accent.primaryHex)
    val neonMint = Color(appearance.accent.glowHex)
    val emeraldSubtle = lerp(surfaceElevated, emerald, 0.18f)
    val outgoingBubble = lerp(Color(0xFF0B1F18), emerald, 0.14f)

    return NetzExtendedColors(
        obsidianBg = obsidianBg,
        surface = surface,
        surfaceElevated = surfaceElevated,
        surfaceHighlight = surfaceHighlight,
        border = Color(0xFF24302B),
        emerald = emerald,
        neonMint = neonMint,
        emeraldSubtle = emeraldSubtle,
        outgoingBubble = outgoingBubble,
        outgoingBubbleBorder = emerald.copy(alpha = 0.35f),
        incomingBubble = Color(0xFF151C19),
        incomingBubbleBorder = Color(0xFF25332D),
        textPrimary = Color(0xFFECFDF5),
        textSecondary = Color(0xFF98ACA3),
        textMuted = Color(0xFF62756D),
        danger = Color(0xFFEF4444),
        warning = Color(0xFFF59E0B),
        onlineDot = neonMint,
        deletedVaultTint = Color(0xFF1C1710),
    )
}

private val LocalNetzColors = staticCompositionLocalOf {
    createExtendedColors(AppearanceSettings())
}

private val LocalNetzAppearance = staticCompositionLocalOf {
    AppearanceSettings()
}

object NetzTheme {
    val colors: NetzExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalNetzColors.current

    val appearance: AppearanceSettings
        @Composable
        @ReadOnlyComposable
        get() = LocalNetzAppearance.current
}

private val NetzShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun NetzTheme(
    appearance: AppearanceSettings = AppearanceSettings(),
    content: @Composable () -> Unit,
) {
    val extendedColors = createExtendedColors(appearance)
    val colorScheme = darkColorScheme(
        primary = extendedColors.emerald,
        onPrimary = Color(0xFF031A12),
        primaryContainer = Color(0xFF064E3B),
        onPrimaryContainer = Color(0xFFA7F3D0),
        secondary = extendedColors.neonMint,
        onSecondary = Color(0xFF031A12),
        secondaryContainer = extendedColors.surfaceHighlight,
        onSecondaryContainer = extendedColors.textPrimary,
        tertiary = extendedColors.warning,
        onTertiary = Color(0xFF1F1300),
        background = extendedColors.obsidianBg,
        onBackground = extendedColors.textPrimary,
        surface = extendedColors.surface,
        onSurface = extendedColors.textPrimary,
        surfaceVariant = extendedColors.surfaceElevated,
        onSurfaceVariant = extendedColors.textSecondary,
        outline = extendedColors.border,
        outlineVariant = extendedColors.incomingBubbleBorder,
        error = extendedColors.danger,
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF450A0A),
        onErrorContainer = Color(0xFFFECACA),
    )

    CompositionLocalProvider(
        LocalNetzColors provides extendedColors,
        LocalNetzAppearance provides appearance,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = createNetzTypography(appearance.fontScale),
            shapes = NetzShapes,
            content = content,
        )
    }
}
