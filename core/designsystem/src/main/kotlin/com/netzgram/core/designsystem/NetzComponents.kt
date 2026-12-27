package com.netzgram.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.netzgram.core.model.ConnectionStatus
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun NetzLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    glowing: Boolean = true,
) {
    val colors = NetzTheme.colors
    val infiniteTransition = rememberInfiniteTransition(label = "netz_logo_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val radius = this.size.minDimension / 2f

        if (glowing) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.neonMint.copy(alpha = pulseAlpha),
                        colors.emerald.copy(alpha = pulseAlpha * 0.35f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius * 1.15f,
                ),
                radius = radius * 1.15f,
                center = center,
            )
        }

        val hexRadius = radius * 0.78f
        val hexPath = Path().apply {
            for (i in 0 until 6) {
                val angle = (PI / 3.0 * i - PI / 2.0).toFloat()
                val x = center.x + hexRadius * cos(angle)
                val y = center.y + hexRadius * sin(angle)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }

        drawPath(
            path = hexPath,
            brush = Brush.linearGradient(
                colors = listOf(
                    colors.surfaceElevated,
                    colors.outgoingBubble,
                ),
            ),
        )
        drawPath(
            path = hexPath,
            brush = Brush.linearGradient(
                colors = listOf(colors.neonMint, colors.emerald),
            ),
            style = Stroke(
                width = (radius * 0.11f).coerceAtLeast(2f),
                join = StrokeJoin.Round,
            ),
        )

        // Crisp geometric 'N' cyber-node glyph
        val nW = hexRadius * 0.44f
        val nH = hexRadius * 0.48f
        val glyphPath = Path().apply {
            moveTo(center.x - nW, center.y + nH)
            lineTo(center.x - nW, center.y - nH)
            lineTo(center.x + nW, center.y + nH)
            lineTo(center.x + nW, center.y - nH)
        }
        drawPath(
            path = glyphPath,
            color = colors.textPrimary,
            style = Stroke(
                width = (radius * 0.14f).coerceAtLeast(2.5f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun NetzPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    val colors = NetzTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier
            .netzPressScale(scale = 0.96f, haptic = true, enabled = enabled && !isLoading)
            .height(50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.emerald,
            contentColor = Color(0xFF031A12),
            disabledContainerColor = colors.surfaceHighlight,
            disabledContentColor = colors.textMuted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color(0xFF031A12),
            )
            Spacer(modifier = Modifier.width(10.dp))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun NetzOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val colors = NetzTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .netzPressScale(scale = 0.96f, haptic = true, enabled = enabled)
            .height(50.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (enabled) colors.emerald.copy(alpha = 0.6f) else colors.border),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = colors.emerald,
            disabledContentColor = colors.textMuted,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun NetzTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    isError: Boolean = false,
    errorText: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = NetzTheme.colors
    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(text = label) },
            placeholder = if (placeholder.isNotEmpty()) {
                { Text(text = placeholder, color = colors.textMuted) }
            } else {
                null
            },
            singleLine = singleLine,
            isError = isError,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            shape = RoundedCornerShape(14.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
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
        if (isError && !errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp),
            )
        }
    }
}

@Composable
fun NetzAvatar(
    title: String,
    initials: String,
    avatarPath: String?,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    showEmeraldRing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    val palette = listOf(
        Color(0xFF064E3B) to Color(0xFF10B981),
        Color(0xFF0F3D3E) to Color(0xFF14B8A6),
        Color(0xFF1A3A2A) to Color(0xFF34D399),
        Color(0xFF1E2E3B) to Color(0xFF2DD4BF),
        Color(0xFF143326) to Color(0xFF059669),
    )
    val pair = palette[(title.hashCode().let { if (it < 0) -it else it }) % palette.size]
    val displayInitials = initials.trim().take(2).uppercase().ifBlank {
        title.trim().take(1).uppercase().ifBlank { "N" }
    }

    Box(modifier = modifier.size(size)) {
        val ringModifier = if (showEmeraldRing) {
            Modifier
                .fillMaxSize()
                .border(2.dp, colors.neonMint, CircleShape)
                .padding(3.dp)
        } else {
            Modifier.fillMaxSize()
        }

        Box(
            modifier = ringModifier
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(colors = listOf(pair.first, pair.second.copy(alpha = 0.45f))),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = displayInitials,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                ),
                maxLines = 1,
            )

            if (!avatarPath.isNullOrBlank()) {
                val context = LocalContext.current
                val isLocalPath = avatarPath.startsWith("/")
                val localFile = remember(avatarPath) {
                    if (isLocalPath) File(avatarPath) else null
                }
                val fileReady = if (isLocalPath) {
                    localFile != null && localFile.exists() && localFile.length() > 0L
                } else {
                    true
                }
                val fileLengthKey = if (isLocalPath && fileReady) {
                    localFile?.length() ?: 0L
                } else {
                    -1L
                }
                if (fileReady) {
                    key(avatarPath, fileLengthKey) {
                        val request = remember(avatarPath, fileLengthKey, context) {
                            ImageRequest.Builder(context)
                                .data(localFile ?: avatarPath)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        if (isOnline) {
            val dotSize = (size * 0.27f).coerceIn(10.dp, 15.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(colors.obsidianBg)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.onlineDot),
            )
        }
    }
}

@Composable
fun NetzUnreadBadge(
    count: Int,
    isMuted: Boolean = false,
    isMarkedUnread: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (count <= 0 && !isMarkedUnread) return
    val colors = NetzTheme.colors
    val bgColor = if (isMuted) colors.surfaceHighlight else colors.emerald
    val textColor = if (isMuted) colors.textSecondary else Color(0xFF031A12)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(bgColor)
            .padding(horizontal = if (count <= 0) 0.dp else 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (count > 0) {
            NetzAnimatedCounter(
                count = count,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = textColor,
                maxDisplay = 999,
            )
        }
    }
}

@Composable
fun NetzConnectionBanner(
    status: ConnectionStatus,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    AnimatedVisibility(
        visible = status != ConnectionStatus.READY,
        enter = NetzMotion.panelEnter(),
        exit = NetzMotion.panelExit(),
        modifier = modifier,
    ) {
        val (label, icon, tint) = when (status) {
            ConnectionStatus.WAITING_FOR_NETWORK -> Triple("Ожидание сети…", Icons.Rounded.WifiOff, colors.warning)
            ConnectionStatus.CONNECTING_TO_PROXY -> Triple("Подключение к прокси…", Icons.Rounded.Sync, colors.emerald)
            ConnectionStatus.CONNECTING -> Triple("Подключение…", Icons.Rounded.Sync, colors.emerald)
            ConnectionStatus.UPDATING -> Triple("Обновление…", Icons.Rounded.Sync, colors.neonMint)
            ConnectionStatus.READY -> Triple("Подключено", Icons.Rounded.Sync, colors.emerald)
        }

        Surface(
            color = colors.surfaceElevated,
            border = BorderStroke(0.5.dp, colors.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
fun NetzEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(colors.emeraldSubtle)
                .border(1.dp, colors.emerald.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.emerald,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            NetzPrimaryButton(
                text = actionLabel,
                onClick = onAction,
            )
        }
    }
}

@Composable
fun NetzErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NetzTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.danger.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colors.danger,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.netzPressScale(scale = 0.94f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "Повторить", color = colors.danger)
                }
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(28.dp)
                        .netzPressScale(scale = 0.92f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Закрыть",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun NetzSectionCard(
    title: String? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NetzTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(0.5.dp, colors.border.copy(alpha = 0.85f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            if (!title.isNullOrBlank() || !subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
            }
            content()
        }
    }
}
