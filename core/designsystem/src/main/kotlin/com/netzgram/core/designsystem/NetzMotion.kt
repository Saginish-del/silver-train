package com.netzgram.core.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Единые spring-пресеты и GPU-дружелюбные примитивы анимаций Netzgram
 * в духе современного Telegram (60–120 FPS без лишних relayout).
 */
object NetzMotion {
    const val SNAPPY_DAMPING = 0.78f
    const val SNAPPY_STIFFNESS = 550f

    const val SMOOTH_DAMPING = 0.85f
    const val SMOOTH_STIFFNESS = 380f

    const val BOUNCY_DAMPING = 0.62f
    const val BOUNCY_STIFFNESS = 480f

    val SnappyFloatSpec: SpringSpec<Float> = spring(
        dampingRatio = SNAPPY_DAMPING,
        stiffness = SNAPPY_STIFFNESS,
    )

    val SmoothFloatSpec: SpringSpec<Float> = spring(
        dampingRatio = SMOOTH_DAMPING,
        stiffness = SMOOTH_STIFFNESS,
    )

    val BouncyFloatSpec: SpringSpec<Float> = spring(
        dampingRatio = BOUNCY_DAMPING,
        stiffness = BOUNCY_STIFFNESS,
    )

    val SnappyDpSpec: SpringSpec<Dp> = spring(
        dampingRatio = SNAPPY_DAMPING,
        stiffness = SNAPPY_STIFFNESS,
    )

    val SmoothDpSpec: SpringSpec<Dp> = spring(
        dampingRatio = SMOOTH_DAMPING,
        stiffness = SMOOTH_STIFFNESS,
    )

    val BouncyDpSpec: SpringSpec<Dp> = spring(
        dampingRatio = BOUNCY_DAMPING,
        stiffness = BOUNCY_STIFFNESS,
    )

    val SmoothIntOffsetSpec: SpringSpec<IntOffset> = spring(
        dampingRatio = SMOOTH_DAMPING,
        stiffness = SMOOTH_STIFFNESS,
    )

    val SnappyIntOffsetSpec: SpringSpec<IntOffset> = spring(
        dampingRatio = SNAPPY_DAMPING,
        stiffness = SNAPPY_STIFFNESS,
    )

    val SmoothIntSizeSpec: SpringSpec<IntSize> = spring(
        dampingRatio = SMOOTH_DAMPING,
        stiffness = SMOOTH_STIFFNESS,
    )

    fun <T> snappySpring(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = SNAPPY_DAMPING,
        stiffness = SNAPPY_STIFFNESS,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> smoothSpring(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = SMOOTH_DAMPING,
        stiffness = SMOOTH_STIFFNESS,
        visibilityThreshold = visibilityThreshold,
    )

    fun <T> bouncySpring(visibilityThreshold: T? = null): SpringSpec<T> = spring(
        dampingRatio = BOUNCY_DAMPING,
        stiffness = BOUNCY_STIFFNESS,
        visibilityThreshold = visibilityThreshold,
    )

    fun panelEnter(): EnterTransition =
        expandVertically(animationSpec = SmoothIntSizeSpec) +
            fadeIn(animationSpec = tween(180))

    fun panelExit(): ExitTransition =
        shrinkVertically(animationSpec = SmoothIntSizeSpec) +
            fadeOut(animationSpec = tween(140))

    fun popEnter(): EnterTransition =
        scaleIn(initialScale = 0.82f, animationSpec = BouncyFloatSpec) +
            fadeIn(animationSpec = tween(150))

    fun popExit(): ExitTransition =
        scaleOut(targetScale = 0.82f, animationSpec = SnappyFloatSpec) +
            fadeOut(animationSpec = tween(130))
}

/**
 * Упругое пружинное прожимание через graphicsLayer (без relayout) и короткий тактильный отклик
 * на завершённом нажатии (не срабатывает случайно при начале скролла).
 */
fun Modifier.netzPressScale(
    scale: Float = 0.96f,
    haptic: Boolean = true,
    enabled: Boolean = true,
): Modifier = composed {
    if (!enabled) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    val animatedScale by animateFloatAsState(
        targetValue = if (isPressed) scale else 1f,
        animationSpec = NetzMotion.SnappyFloatSpec,
        label = "netz_press_scale",
    )
    val hapticFeedback = LocalHapticFeedback.current

    this
        .graphicsLayer {
            scaleX = animatedScale
            scaleY = animatedScale
        }
        .pointerInput(haptic) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                val up = waitForUpOrCancellation()
                isPressed = false
                if (haptic && up != null) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
}

/**
 * Плавное перелистывание цифр счётчика: при росте число въезжает снизу вверх,
 * при уменьшении — сверху вниз.
 */
@Composable
fun NetzAnimatedCounter(
    count: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
    color: Color = NetzTheme.colors.textPrimary,
    maxDisplay: Int = 999,
    formatter: (Int) -> String = { value ->
        if (value > maxDisplay) "$maxDisplay+" else value.toString()
    },
) {
    AnimatedContent(
        targetState = count,
        transitionSpec = {
            val growing = targetState >= initialState
            val enter = slideInVertically(
                animationSpec = NetzMotion.SnappyIntOffsetSpec,
                initialOffsetY = { height -> if (growing) height else -height },
            ) + fadeIn(animationSpec = tween(150))
            val exit = slideOutVertically(
                animationSpec = NetzMotion.SnappyIntOffsetSpec,
                targetOffsetY = { height -> if (growing) -height else height },
            ) + fadeOut(animationSpec = tween(120))
            ContentTransform(
                targetContentEnter = enter,
                initialContentExit = exit,
                sizeTransform = SizeTransform(clip = false),
            )
        },
        modifier = modifier,
        label = "netz_animated_counter",
    ) { targetCount ->
        Text(
            text = formatter(targetCount),
            style = style,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * Иконка в цветном скруглённом квадрате (squircle) в стиле Telegram / Material 3 Expressive.
 */
@Composable
fun NetzSquircleIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = tint.copy(alpha = 0.16f),
    borderColor: Color = tint.copy(alpha = 0.28f),
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    cornerRadius: Dp = 11.dp,
    contentDescription: String? = null,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(containerColor)
            .border(BorderStroke(0.5.dp, borderColor), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Тонкий 0.5.dp разделитель единого визуального языка.
 */
@Composable
fun NetzHairlineDivider(
    modifier: Modifier = Modifier,
    color: Color = NetzTheme.colors.border.copy(alpha = 0.55f),
) {
    HorizontalDivider(
        modifier = modifier.fillMaxWidth(),
        thickness = 0.5.dp,
        color = color,
    )
}

/**
 * Три плавно бегущие точки для индикатора «печатает...» через graphicsLayer.
 */
@Composable
fun NetzTypingDots(
    modifier: Modifier = Modifier,
    color: Color = NetzTheme.colors.emerald,
    dotSize: Dp = 4.dp,
) {
    val transition = rememberInfiniteTransition(label = "netz_typing_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "typing_dots_phase",
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 3) {
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        val distance = kotlin.math.abs(phase - (i + 0.5f))
                        val wave = (1f - (distance / 0.85f).coerceIn(0f, 1f))
                        translationY = -wave * 3.5f
                        alpha = 0.35f + wave * 0.65f
                        val s = 0.85f + wave * 0.3f
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

/**
 * Живой 4-полосный мини-эквалайзер для аудио и мини-плеера (GPU scaleY, 0 relayout).
 */
@Composable
fun NetzAudioEqualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = NetzTheme.colors.neonMint,
    barWidth: Dp = 2.5.dp,
    maxHeight: Dp = 14.dp,
) {
    val transition = rememberInfiniteTransition(label = "netz_eq")
    val bar0 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_0",
    )
    val bar1 by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(480, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(390, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_3",
    )

    val idleLevels = remember { floatArrayOf(0.32f, 0.56f, 0.42f, 0.28f) }
    val activeLevels = floatArrayOf(bar0, bar1, bar2, bar3)

    Row(
        modifier = modifier.height(maxHeight),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (i in 0 until 4) {
            val targetLevel = if (isPlaying) activeLevels[i] else idleLevels[i]
            val smoothLevel by animateFloatAsState(
                targetValue = targetLevel,
                animationSpec = if (isPlaying) NetzMotion.SnappyFloatSpec else NetzMotion.SmoothFloatSpec,
                label = "eq_bar_$i",
            )
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxHeight)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        scaleY = smoothLevel.coerceIn(0.2f, 1f)
                    }
                    .clip(RoundedCornerShape(999.dp))
                    .background(color),
            )
        }
    }
}

/**
 * Полупрозрачный цвет поверхности для топ-баров и нижних панелей (scrim).
 */
@Composable
fun netzTranslucentBarColor(alpha: Float = 0.90f): Color =
    NetzTheme.colors.surface.copy(alpha = alpha)
