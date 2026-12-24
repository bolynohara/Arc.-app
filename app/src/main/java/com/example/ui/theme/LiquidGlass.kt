package com.example.ui.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Ensures accent colors remain clearly legible when used as foreground text or icons
 * on light or dark glass surfaces.
 */
fun ensureReadableAccent(color: Color, isDark: Boolean): Color {
    val lum = color.luminance()
    return if (isDark) {
        when {
            lum < 0.12f -> lerp(color, Color.White, 0.52f)
            lum < 0.24f -> lerp(color, Color.White, 0.36f)
            lum < 0.34f -> lerp(color, Color.White, 0.20f)
            else -> color
        }
    } else {
        when {
            lum > 0.55f -> lerp(color, Color(0xFF0F172A), 0.52f)
            lum > 0.38f -> lerp(color, Color(0xFF0F172A), 0.42f)
            lum > 0.24f -> lerp(color, Color(0xFF0F172A), 0.28f)
            else -> color
        }
    }
}

/**
 * Picks dark ink or white foreground text/icon color based on solid fill luminance.
 */
fun accessibleOnAccent(background: Color): Color {
    return if (background.luminance() > 0.42f) Color(0xFF0F172A) else Color.White
}

/**
 * Shared spring specification for navigation bar and category pill sliding indicators.
 */
val HarmoniSlideSpring = spring<Dp>(
    dampingRatio = 0.80f,
    stiffness = 460f
)

private val HarmoniSlideFloatSpring = spring<Float>(
    dampingRatio = 0.82f,
    stiffness = 500f
)
private val SegmentedTrackShape = RoundedCornerShape(22.dp)
private val SegmentedPillShape = RoundedCornerShape(18.dp)

/**
 * Provides a shared draw-phase shimmer clock (0f..1f) so multiple Liquid Glass cards
 * can catch a coordinated diagonal specular wave without recomposing per frame.
 * Returns -1f when disabled (e.g. Lite Mode, reduced motion, or off-screen tab).
 */
@Composable
fun rememberLiquidGlassShimmerPhase(
    enabled: Boolean,
    cycleDurationMillis: Int = 5400
): State<Float> {
    if (!enabled) {
        return remember { mutableFloatStateOf(-1f) }
    }
    val transition = rememberInfiniteTransition(label = "liquid_glass_shimmer")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleDurationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "liquid_glass_shimmer_phase"
    )
}

/**
 * Clean Liquid Glass backdrop with a non-blocking, draw-phase glowing Material You
 * accent aura that tracks touch gestures across the screen (zero recompositions, zero lag).
 */
@Composable
fun LiquidAuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val config = LocalLiquidGlassConfig.current
    val cs = MaterialTheme.colorScheme
    val isDark = config.isDark
    val glowEnabled = !config.liteMode && config.smoothAnimations
    val intensity = config.intensity.coerceIn(0f, 1f)

    val style = if (config.liteMode) UiStyle.MINIMALISM else config.uiStyle
    val baseColor = when {
        style == UiStyle.CLAYMORPHISM && isDark -> lerp(Color(0xFF161C2E), cs.primary, 0.08f)
        style == UiStyle.CLAYMORPHISM -> lerp(Color(0xFFEEF3FA), cs.primary, 0.09f)
        style == UiStyle.MINIMALISM -> cs.background
        style == UiStyle.GLASSMORPHISM && isDark -> lerp(Color(0xFF091324), cs.primary, 0.14f)
        style == UiStyle.GLASSMORPHISM -> lerp(Color(0xFFE4EFFA), cs.primary, 0.11f)
        style == UiStyle.AURORA_GRADIENT && isDark -> lerp(ObsidianBackgroundDark, cs.secondary, 0.08f)
        style == UiStyle.AURORA_GRADIENT -> lerp(MistBackgroundLight, cs.primary, 0.06f)
        config.useCustomAurora -> cs.background
        isDark -> lerp(ObsidianBackgroundDark, cs.primary, 0.05f)
        else -> lerp(MistBackgroundLight, cs.primary, 0.04f)
    }

    val touchPos = remember { mutableStateOf(Offset.Unspecified) }
    val glowAlpha = remember { Animatable(0f) }
    val glowScope = rememberCoroutineScope()

    val auroraModifier = if (!config.liteMode && style != UiStyle.MINIMALISM) {
        val styleBoost = when (style) {
            UiStyle.AURORA_GRADIENT -> 1.65f
            UiStyle.GLASSMORPHISM -> 1.32f
            UiStyle.CLAYMORPHISM -> 0.55f
            else -> 1.0f
        }
        val topStrength = ((if (isDark) 0.24f else 0.16f) * (0.55f + 0.45f * intensity) * styleBoost).coerceAtMost(0.54f)
        val midStrength = ((if (isDark) 0.18f else 0.12f) * (0.55f + 0.45f * intensity) * styleBoost).coerceAtMost(0.46f)
        val botStrength = ((if (isDark) 0.16f else 0.11f) * (0.55f + 0.45f * intensity) * styleBoost).coerceAtMost(0.42f)
        Modifier.drawWithContent {
            val w = size.width
            val h = size.height
            val r1 = max(w, h) * 0.65f
            val r2 = max(w, h) * 0.58f
            val r3 = max(w, h) * 0.60f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to cs.primary.copy(alpha = topStrength),
                        0.45f to cs.primary.copy(alpha = topStrength * 0.36f),
                        1.0f to Color.Transparent
                    ),
                    center = Offset(w * 0.12f, h * 0.08f),
                    radius = r1
                ),
                radius = r1,
                center = Offset(w * 0.12f, h * 0.08f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to cs.secondary.copy(alpha = midStrength),
                        0.48f to cs.secondary.copy(alpha = midStrength * 0.32f),
                        1.0f to Color.Transparent
                    ),
                    center = Offset(w * 0.92f, h * 0.34f),
                    radius = r2
                ),
                radius = r2,
                center = Offset(w * 0.92f, h * 0.34f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to cs.tertiary.copy(alpha = botStrength),
                        0.50f to cs.tertiary.copy(alpha = botStrength * 0.28f),
                        1.0f to Color.Transparent
                    ),
                    center = Offset(w * 0.28f, h * 0.88f),
                    radius = r3
                ),
                radius = r3,
                center = Offset(w * 0.28f, h * 0.88f)
            )
            if (style == UiStyle.AURORA_GRADIENT) {
                val r4 = max(w, h) * 0.52f
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to cs.tertiary.copy(alpha = (topStrength * 0.72f).coerceAtMost(0.38f)),
                            0.55f to cs.secondary.copy(alpha = (midStrength * 0.35f).coerceAtMost(0.22f)),
                            1.0f to Color.Transparent
                        ),
                        center = Offset(w * 0.82f, h * 0.14f),
                        radius = r4
                    ),
                    radius = r4,
                    center = Offset(w * 0.82f, h * 0.14f)
                )
            }
            drawContent()
        }
    } else {
        Modifier
    }

    val glowModifier = if (glowEnabled) {
        Modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touchPos.value = down.position
                    glowScope.launch {
                        glowAlpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                        )
                    }
                    do {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.pressed }
                        if (active != null) {
                            touchPos.value = active.position
                        }
                    } while (event.changes.any { it.pressed })
                    glowScope.launch {
                        glowAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                        )
                    }
                }
            }
            .drawWithContent {
                val a = glowAlpha.value
                val p = touchPos.value
                if (a > 0.005f && p != Offset.Unspecified) {
                    val radius = max(size.width, size.height) * 0.42f
                    val primaryStrength = (if (isDark) 0.22f else 0.14f) * (0.55f + 0.45f * intensity) * a
                    val secondaryStrength = (if (isDark) 0.11f else 0.07f) * (0.55f + 0.45f * intensity) * a
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to cs.primary.copy(alpha = primaryStrength),
                                0.42f to cs.secondary.copy(alpha = secondaryStrength),
                                1.0f to Color.Transparent
                            ),
                            center = p,
                            radius = radius
                        ),
                        radius = radius,
                        center = p
                    )
                }
                drawContent()
            }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
            .then(auroraModifier)
            .then(glowModifier)
    ) {
        CompositionLocalProvider(LocalContentColor provides cs.onSurface) {
            content()
        }
    }
}

/**
 * Core translucent Liquid Glass surface with multi-stop frosted blur gradient fill,
 * luminous Material You glowing gradient border, safe tint compositing (preserves text contrast
 * in light, dark, and lite modes), and optional spring press feedback.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tintColor: Color? = null,
    padding: Dp = 16.dp,
    glowBorder: Boolean = false,
    shimmerPhase: State<Float>? = null,
    shimmerOffset: Float = 0f,
    shimmerStrength: Float = 1f,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val config = LocalLiquidGlassConfig.current
    val cs = MaterialTheme.colorScheme
    val isDark = config.isDark
    val intensity = config.intensity
    val isLite = config.liteMode
    val style = if (isLite) UiStyle.MINIMALISM else config.uiStyle

    val baseSurface = when (style) {
        UiStyle.MINIMALISM -> if (isDark) cs.surfaceContainerLow else cs.surface
        UiStyle.GLASSMORPHISM -> {
            val a = if (isDark) (0.38f + 0.18f * intensity) else (0.52f + 0.18f * intensity)
            (if (isDark) Color(0xFF182842) else Color.White).copy(alpha = a)
        }
        UiStyle.CLAYMORPHISM -> {
            if (isDark) lerp(Color(0xFF20283E), cs.primary, 0.10f)
            else lerp(Color(0xFFF7FAFF), cs.primary, 0.08f)
        }
        UiStyle.AURORA_GRADIENT -> {
            val a = if (isDark) (0.58f + 0.22f * intensity) else (0.74f + 0.18f * intensity)
            (if (isDark) Color(0xFF13223A) else Color.White).copy(alpha = a)
        }
        UiStyle.LIQUID_GLASS -> {
            val fillAlpha = if (isDark) (0.62f + 0.24f * intensity) else (0.78f + 0.18f * intensity)
            (if (isDark) Color(0xFF112038) else Color.White).copy(alpha = fillAlpha)
        }
    }

    val fillColor = if (tintColor != null) {
        val maxTintAlpha = if (isDark) 0.22f else 0.14f
        val effectiveAlpha = if (tintColor.alpha >= 0.99f) {
            if (isDark) 0.17f else 0.10f
        } else {
            tintColor.alpha.coerceIn(0f, maxTintAlpha)
        }
        val tintedBase = when {
            style == UiStyle.MINIMALISM -> if (isDark) cs.surfaceContainerLow else cs.surface
            isDark -> Color(0xFF122036)
            else -> Color.White
        }
        val blended = tintColor.copy(alpha = effectiveAlpha).compositeOver(tintedBase)
        if (style == UiStyle.MINIMALISM || style == UiStyle.CLAYMORPHISM) blended
        else blended.copy(alpha = baseSurface.alpha.coerceAtLeast(if (style == UiStyle.GLASSMORPHISM) 0.42f else 0.80f))
    } else {
        baseSurface
    }

    val accentEdge = if (tintColor != null && tintColor.alpha > 0f) {
        tintColor.copy(alpha = 1f)
    } else {
        cs.primary
    }
    val secondaryEdge = if (tintColor != null && tintColor.alpha > 0f) {
        cs.primary
    } else {
        cs.secondary
    }

    val borderBrush = when (style) {
        UiStyle.MINIMALISM -> Brush.linearGradient(
            colors = listOf(
                cs.outlineVariant.copy(alpha = if (isDark) 0.52f else 0.58f),
                cs.outlineVariant.copy(alpha = if (isDark) 0.48f else 0.54f)
            )
        )
        UiStyle.GLASSMORPHISM -> Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = if (isDark) 0.62f else 0.98f),
                0.40f to Color.White.copy(alpha = if (isDark) 0.22f else 0.64f),
                1.0f to accentEdge.copy(alpha = if (isDark) 0.42f else 0.30f)
            )
        )
        UiStyle.CLAYMORPHISM -> Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = if (isDark) 0.28f else 0.98f),
                0.50f to accentEdge.copy(alpha = if (isDark) 0.26f else 0.18f),
                1.0f to (if (isDark) Color.Black.copy(alpha = 0.48f) else cs.primary.copy(alpha = 0.26f))
            )
        )
        UiStyle.AURORA_GRADIENT -> {
            val boost = if (glowBorder) 0.20f else 0.08f
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to accentEdge.copy(alpha = (0.50f + boost).coerceAtMost(0.84f)),
                    0.42f to cs.tertiary.copy(alpha = (0.38f + boost * 0.85f).coerceAtMost(0.72f)),
                    0.78f to secondaryEdge.copy(alpha = (0.36f + boost).coerceAtMost(0.70f)),
                    1.0f to Color.White.copy(alpha = if (isDark) 0.28f else 0.78f)
                )
            )
        }
        UiStyle.LIQUID_GLASS -> if (isDark) {
            val boost = if (glowBorder) 0.18f else 0f
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = (0.34f + 0.18f * intensity + boost).coerceAtMost(0.78f)),
                    0.30f to accentEdge.copy(alpha = (0.28f + 0.18f * intensity + boost).coerceAtMost(0.70f)),
                    0.68f to secondaryEdge.copy(alpha = (0.16f + 0.14f * intensity + boost * 0.6f).coerceAtMost(0.52f)),
                    1.0f to Color.White.copy(alpha = 0.12f + 0.10f * intensity)
                )
            )
        } else {
            val boost = if (glowBorder) 0.16f else 0f
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.98f),
                    0.32f to accentEdge.copy(alpha = (0.22f + 0.16f * intensity + boost).coerceAtMost(0.56f)),
                    0.70f to secondaryEdge.copy(alpha = (0.14f + 0.10f * intensity + boost * 0.5f).coerceAtMost(0.38f)),
                    1.0f to cs.outlineVariant.copy(alpha = 0.38f + 0.16f * intensity)
                )
            )
        }
    }

    val fillBrush = when (style) {
        UiStyle.MINIMALISM -> null
        UiStyle.CLAYMORPHISM -> Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to (if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.95f)).compositeOver(fillColor),
                0.52f to fillColor,
                1.0f to (if (isDark) Color.Black.copy(alpha = 0.24f) else cs.primary.copy(alpha = 0.14f)).compositeOver(fillColor)
            )
        )
        UiStyle.AURORA_GRADIENT -> Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to accentEdge.copy(alpha = if (isDark) 0.22f else 0.15f).compositeOver(fillColor),
                0.48f to cs.tertiary.copy(alpha = if (isDark) 0.12f else 0.08f).compositeOver(fillColor),
                1.0f to secondaryEdge.copy(alpha = if (isDark) 0.18f else 0.13f).compositeOver(fillColor)
            )
        )
        UiStyle.GLASSMORPHISM -> Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = if (isDark) 0.16f else 0.62f).compositeOver(fillColor),
                0.52f to fillColor,
                1.0f to Color.White.copy(alpha = if (isDark) 0.06f else 0.28f).compositeOver(fillColor)
            )
        )
        UiStyle.LIQUID_GLASS -> if (isDark) {
            val sheenTop = Color.White.copy(alpha = 0.10f + 0.06f * intensity).compositeOver(fillColor)
            val sheenMid = fillColor
            val sheenBottom = accentEdge.copy(alpha = if (glowBorder) 0.10f else 0.05f).compositeOver(fillColor)
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to sheenTop,
                    0.40f to sheenMid,
                    1.0f to sheenBottom
                )
            )
        } else {
            val sheenTop = Color.White.copy(alpha = (0.88f + 0.09f * intensity).coerceAtMost(0.98f)).compositeOver(fillColor)
            val sheenBottom = accentEdge.copy(alpha = if (glowBorder) 0.08f else 0.04f).compositeOver(fillColor)
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to sheenTop,
                    0.48f to fillColor,
                    1.0f to sheenBottom
                )
            )
        }
    }

    val interactionSource = if (onClick != null && !isLite && config.smoothAnimations) {
        remember { MutableInteractionSource() }
    } else null

    val scaleModifier = if (interactionSource != null) {
        val pressScale = remember { Animatable(1f) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(interactionSource) {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        scope.launch {
                            pressScale.animateTo(
                                targetValue = 0.952f,
                                animationSpec = spring(
                                    dampingRatio = 0.72f,
                                    stiffness = 950f
                                )
                            )
                        }
                    }
                    is PressInteraction.Release -> {
                        scope.launch {
                            // Ensure even ultra-fast taps register a subtle tactile dip before rebounding.
                            if (pressScale.value > 0.985f) {
                                pressScale.animateTo(
                                    targetValue = 0.962f,
                                    animationSpec = tween(durationMillis = 55, easing = FastOutSlowInEasing)
                                )
                            }
                            pressScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.56f,
                                    stiffness = 560f
                                )
                            )
                        }
                    }
                    is PressInteraction.Cancel -> {
                        scope.launch {
                            pressScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.75f,
                                    stiffness = 620f
                                )
                            )
                        }
                    }
                }
            }
        }
        Modifier.graphicsLayer {
            val s = pressScale.value
            if (s != 1f) {
                scaleX = s
                scaleY = s
            }
        }
    } else {
        Modifier
    }

    val clickableModifier = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = onClick
            )
    } else if (padding == 0.dp) {
        Modifier.clip(shape)
    } else {
        Modifier
    }

    // Card-local glowing Material You accent spotlight & luminous rim highlight on touch
    val cardGlowModifier = if (onClick != null && !isLite && config.smoothAnimations) {
        val localTouch = remember { mutableStateOf(Offset.Unspecified) }
        val localGlowAlpha = remember { Animatable(0f) }
        val localScope = rememberCoroutineScope()
        val glowPrimary = cs.primary
        val glowSecondary = cs.secondary
        val glowRadiusFallback = with(LocalDensity.current) { 180.dp.toPx() }
        val glowStrokePx = with(LocalDensity.current) { 1.4.dp.toPx() }

        Modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    localTouch.value = down.position
                    localScope.launch {
                        localGlowAlpha.animateTo(1f, tween(90, easing = FastOutSlowInEasing))
                    }
                    do {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val active = event.changes.firstOrNull { it.pressed }
                        if (active != null) {
                            localTouch.value = active.position
                        }
                    } while (event.changes.any { it.pressed })
                    localScope.launch {
                        localGlowAlpha.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                    }
                }
            }
            .drawWithContent {
                drawContent()
                val a = localGlowAlpha.value
                val p = localTouch.value
                if (a > 0.008f && p != Offset.Unspecified) {
                    val r = max(size.width, size.height).coerceAtLeast(glowRadiusFallback) * 0.85f
                    val centerAlpha = (if (isDark) 0.24f else 0.16f) * (0.5f + 0.5f * intensity) * a
                    val rimAlpha = (if (isDark) 0.65f else 0.45f) * a
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to glowPrimary.copy(alpha = centerAlpha),
                                0.5f to glowSecondary.copy(alpha = centerAlpha * 0.4f),
                                1.0f to Color.Transparent
                            ),
                            center = p,
                            radius = r
                        )
                    )
                    val outline = shape.createOutline(size, layoutDirection, this)
                    drawOutline(
                        outline = outline,
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to glowPrimary.copy(alpha = rimAlpha),
                                0.65f to glowSecondary.copy(alpha = rimAlpha * 0.35f),
                                1.0f to Color.Transparent
                            ),
                            center = p,
                            radius = r * 0.9f
                        ),
                        style = Stroke(width = glowStrokePx)
                    )
                }
            }
    } else {
        Modifier
    }

    val borderWidth = when {
        style == UiStyle.CLAYMORPHISM -> 2.dp
        style == UiStyle.MINIMALISM -> 0.85.dp
        glowBorder && !isLite -> 1.25.dp
        else -> 1.dp
    }
    val bgModifier = if (fillBrush != null) {
        Modifier.background(fillBrush, shape)
    } else {
        Modifier.background(fillColor, shape)
    }
    val haloModifier = if (glowBorder && !isLite && style != UiStyle.MINIMALISM && style != UiStyle.CLAYMORPHISM) {
        val haloStrokePx = with(LocalDensity.current) { 2.0.dp.toPx() }
        val haloAlpha = if (isDark) 0.28f else 0.18f
        Modifier.drawWithContent {
            drawContent()
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
                outline = outline,
                brush = Brush.linearGradient(
                    colors = listOf(
                        accentEdge.copy(alpha = haloAlpha),
                        secondaryEdge.copy(alpha = haloAlpha * 0.72f),
                        accentEdge.copy(alpha = haloAlpha * 0.45f)
                    )
                ),
                style = Stroke(width = haloStrokePx)
            )
        }
    } else {
        Modifier
    }

    val shimmerModifier = if (shimmerPhase != null && !isLite && config.smoothAnimations && style != UiStyle.MINIMALISM) {
        val shimmerStrokePx = with(LocalDensity.current) { 1.35.dp.toPx() }
        val sheenPeak = (if (isDark) 0.14f else 0.42f) * (0.55f + 0.45f * intensity) * shimmerStrength.coerceIn(0f, 1.5f)
        val tintPeak = (if (isDark) 0.08f else 0.10f) * shimmerStrength.coerceIn(0f, 1.5f)
        val rimPeak = (if (isDark) 0.36f else 0.52f) * (0.55f + 0.45f * intensity) * shimmerStrength.coerceIn(0f, 1.5f)
        Modifier.drawWithContent {
            drawContent()
            val phaseValue = shimmerPhase.value
            if (phaseValue < 0f) return@drawWithContent
            val raw = ((phaseValue + shimmerOffset) % 1f + 1f) % 1f
            // Active diagonal sweep occupies 34% of each cycle; 66% rests cleanly for a calm glass feel.
            val sweepWindow = 0.34f
            if (raw > sweepWindow) return@drawWithContent
            val eased = FastOutSlowInEasing.transform((raw / sweepWindow).coerceIn(0f, 1f))
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawWithContent
            val span = w + h * 0.55f
            val bandWidth = max(w * 0.34f, 72f)
            val centerX = -bandWidth * 0.7f + eased * (span + bandWidth * 1.4f)
            val start = Offset(centerX - bandWidth, 0f)
            val end = Offset(centerX + bandWidth * 0.35f, h)

            drawRect(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.34f to accentEdge.copy(alpha = tintPeak),
                        0.50f to Color.White.copy(alpha = sheenPeak),
                        0.66f to secondaryEdge.copy(alpha = tintPeak * 0.75f),
                        1.0f to Color.Transparent
                    ),
                    start = start,
                    end = end
                )
            )
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
                outline = outline,
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.42f to accentEdge.copy(alpha = rimPeak * 0.45f),
                        0.50f to Color.White.copy(alpha = rimPeak),
                        0.58f to secondaryEdge.copy(alpha = rimPeak * 0.40f),
                        1.0f to Color.Transparent
                    ),
                    start = start,
                    end = end
                ),
                style = Stroke(width = shimmerStrokePx)
            )
        }
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .then(scaleModifier)
            .clip(shape)
            .then(clickableModifier)
            .then(bgModifier)
            .border(width = borderWidth, brush = borderBrush, shape = shape)
            .then(haloModifier)
            .then(shimmerModifier)
            .then(cardGlowModifier)
            .padding(padding),
        content = {
            CompositionLocalProvider(LocalContentColor provides cs.onSurface) {
                content()
            }
        }
    )
}

@Composable
fun LiquidGlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    icon: ImageVector? = null
) {
    val config = LocalLiquidGlassConfig.current
    val fgColor = ensureReadableAccent(color, config.isDark)
    val bgAlpha = if (config.isDark) 0.22f else 0.14f
    val borderAlpha = if (config.isDark) 0.42f else 0.34f
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = bgAlpha))
            .border(0.8.dp, fgColor.copy(alpha = borderAlpha), CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = fgColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class TabBounds(val xPx: Float, val widthPx: Float, val heightPx: Float)

/**
 * Category segmented tabs with a single unified sliding pill indicator
 * matching the bottom navigation bar animation. Responds immediately on tap
 * without sluggish per-tab color tweens.
 */
@Composable
fun LiquidGlassSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "subtab",
    fitEvenly: Boolean = false
) {
    val config = LocalLiquidGlassConfig.current
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val isLite = config.liteMode
    val smooth = !isLite && config.smoothAnimations
    val intensity = config.intensity.coerceIn(0f, 1f)
    val isGlassActive = !isLite && intensity > 0.35f
    val hasSelection = selectedIndex in tabs.indices
    val safeIndex = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))

    val containerBg = when {
        isLite -> cs.surfaceContainerHigh
        config.isDark && isGlassActive -> Color(0xFF0E1B31).copy(alpha = 0.58f + 0.28f * intensity)
        config.isDark -> cs.surfaceContainerHigh
        isGlassActive -> Color.White.copy(alpha = 0.66f + 0.26f * intensity)
        else -> cs.surfaceContainerHigh
    }
    val containerBorder = when {
        isLite -> cs.outlineVariant.copy(alpha = 0.55f)
        config.isDark && isGlassActive -> Color.White.copy(alpha = 0.14f + 0.12f * intensity)
        config.isDark -> cs.outlineVariant.copy(alpha = 0.35f)
        isGlassActive -> Color.White.copy(alpha = 0.72f + 0.22f * intensity)
        else -> cs.outlineVariant.copy(alpha = 0.45f)
    }
    val pillBg = when {
        isGlassActive && config.isDark -> cs.primary.copy(alpha = 0.28f + 0.24f * intensity)
        isGlassActive -> cs.primary.copy(alpha = 0.14f)
        else -> cs.primary
    }
    val pillBorder = when {
        isGlassActive && config.isDark -> cs.primary.copy(alpha = 0.55f)
        isGlassActive -> cs.primary.copy(alpha = 0.32f)
        else -> Color.Transparent
    }

    val scrollState = rememberScrollState()
    val boundsMap = remember(tabs.size) { mutableStateMapOf<Int, TabBounds>() }
    val activeBounds = boundsMap[safeIndex]

    val targetLeftPx = activeBounds?.xPx ?: 0f
    val targetRightPx = (activeBounds?.xPx ?: 0f) + (activeBounds?.widthPx ?: 0f)
    val targetHeightPx = activeBounds?.heightPx ?: 0f
    val targetHeightDp = with(density) { targetHeightPx.toDp() }

    val edgeLeft = remember { Animatable(targetLeftPx) }
    val edgeRight = remember { Animatable(targetRightPx) }
    val rippleProgress = remember { Animatable(1f) }
    val lastTabIndex = remember { intArrayOf(safeIndex) }
    val moveDir = remember { floatArrayOf(1f) }

    LaunchedEffect(hasSelection, safeIndex, targetLeftPx, targetRightPx, smooth) {
        if (!hasSelection || targetRightPx <= targetLeftPx) return@LaunchedEffect
        val prev = lastTabIndex[0]
        lastTabIndex[0] = safeIndex
        if (!smooth || edgeRight.value <= edgeLeft.value) {
            edgeLeft.snapTo(targetLeftPx)
            edgeRight.snapTo(targetRightPx)
            rippleProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (prev != safeIndex) {
            val movingRight = safeIndex > prev
            moveDir[0] = if (movingRight) 1f else -1f
            rippleProgress.snapTo(0f)
            val leadSpring = spring<Float>(dampingRatio = 0.60f, stiffness = 560f)
            val trailSpring = spring<Float>(dampingRatio = 0.74f, stiffness = 270f)
            launch {
                rippleProgress.animateTo(1f, tween(durationMillis = 440, easing = FastOutSlowInEasing))
            }
            if (movingRight) {
                launch { edgeRight.animateTo(targetRightPx, leadSpring) }
                launch { edgeLeft.animateTo(targetLeftPx, trailSpring) }
            } else {
                launch { edgeLeft.animateTo(targetLeftPx, leadSpring) }
                launch { edgeRight.animateTo(targetRightPx, trailSpring) }
            }
        } else {
            edgeLeft.snapTo(targetLeftPx)
            edgeRight.snapTo(targetRightPx)
        }
    }

    // Keep the selected tab comfortably scrolled into view for scrollable tab strips
    LaunchedEffect(hasSelection, safeIndex, activeBounds) {
        if (hasSelection && tabs.size > 2 && activeBounds != null) {
            val viewport = scrollState.viewportSize
            if (viewport > 0) {
                val targetScroll = (activeBounds.xPx + activeBounds.widthPx / 2f - viewport / 2f)
                    .roundToInt()
                    .coerceIn(0, scrollState.maxValue)
                if (smooth) {
                    scrollState.animateScrollTo(targetScroll, tween(220))
                } else {
                    scrollState.scrollTo(targetScroll)
                }
            }
        }
    }

    var trackWidthPx by remember { mutableIntStateOf(0) }
    val innerWidth = with(density) { trackWidthPx.toDp() }
    val useWeighted = tabs.size == 2 || fitEvenly
    val trackModifier = if (useWeighted) {
        Modifier.fillMaxWidth()
    } else {
        Modifier
            .horizontalScroll(scrollState)
            .let { if (innerWidth > 0.dp) it.widthIn(min = innerWidth) else it }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(SegmentedTrackShape)
            .background(containerBg)
            .border(1.dp, containerBorder, SegmentedTrackShape)
            .padding(4.dp)
            .onSizeChanged { size ->
                if (size.width > 0 && size.width != trackWidthPx) {
                    trackWidthPx = size.width
                }
            }
    ) {
        Box(modifier = trackModifier) {
            // Water-like refractive glass sliding droplet behind tab labels (GPU Canvas)
            if (hasSelection && activeBounds != null && targetHeightDp > 0.dp) {
                val pillPrimary = cs.primary
                val pillSecondary = cs.secondary
                val isDarkTheme = config.isDark
                androidx.compose.foundation.Canvas(
                    modifier = Modifier
                        .matchParentSize()
                ) {
                    val l = kotlin.math.min(edgeLeft.value, edgeRight.value - 24f).coerceAtLeast(0f)
                    val r = kotlin.math.max(edgeRight.value, l + 24f).coerceAtMost(size.width)
                    val pillW = (r - l).coerceAtLeast(24f)
                    val pillH = size.height
                    val corner = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                    val rt = rippleProgress.value

                    if (!isGlassActive) {
                        drawRoundRect(
                            color = pillBg,
                            topLeft = Offset(l, 0f),
                            size = androidx.compose.ui.geometry.Size(pillW, pillH),
                            cornerRadius = corner
                        )
                    } else {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to (if (isDarkTheme) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.85f)),
                                    0.48f to pillPrimary.copy(alpha = if (isDarkTheme) 0.30f else 0.15f),
                                    1.0f to pillSecondary.copy(alpha = if (isDarkTheme) 0.22f else 0.10f)
                                )
                            ),
                            topLeft = Offset(l, 0f),
                            size = androidx.compose.ui.geometry.Size(pillW, pillH),
                            cornerRadius = corner
                        )
                        if (smooth && rt < 0.99f) {
                            val rAlpha = (1f - rt) * (if (isDarkTheme) 0.42f else 0.52f)
                            val cx = if (moveDir[0] >= 0f) l + pillW * 0.7f else l + pillW * 0.3f
                            drawCircle(
                                color = Color.White.copy(alpha = rAlpha),
                                radius = max(pillW, pillH) * (0.15f + 0.6f * rt),
                                center = Offset(cx, pillH * 0.5f),
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.White.copy(alpha = if (isDarkTheme) 0.46f else 0.90f),
                                    0.5f to pillPrimary.copy(alpha = if (isDarkTheme) 0.50f else 0.34f),
                                    1.0f to pillSecondary.copy(alpha = if (isDarkTheme) 0.28f else 0.20f)
                                )
                            ),
                            topLeft = Offset(l, 0f),
                            size = androidx.compose.ui.geometry.Size(pillW, pillH),
                            cornerRadius = corner,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = if (useWeighted) Modifier.fillMaxWidth() else Modifier.widthIn(min = innerWidth),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, title ->
                    val selected = hasSelection && index == selectedIndex
                    val fgColor = when {
                        selected && isGlassActive && config.isDark -> Color.White
                        selected && isGlassActive -> ensureReadableAccent(cs.primary, isDark = false)
                        selected -> cs.onPrimary
                        else -> cs.onSurfaceVariant
                    }

                    Box(
                        modifier = (if (useWeighted) Modifier.weight(1f) else Modifier)
                            .onGloballyPositioned { coords ->
                                val x = coords.positionInParent().x
                                val w = coords.size.width.toFloat()
                                val h = coords.size.height.toFloat()
                                val prev = boundsMap[index]
                                if (prev == null ||
                                    abs(prev.xPx - x) > 0.75f ||
                                    abs(prev.widthPx - w) > 0.75f ||
                                    abs(prev.heightPx - h) > 0.75f
                                ) {
                                    boundsMap[index] = TabBounds(x, w, h)
                                }
                            }
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { if (index != selectedIndex) onSelect(index) }
                            )
                            .padding(
                                horizontal = if (fitEvenly && tabs.size >= 4) 4.dp else 14.dp,
                                vertical = 8.dp
                            )
                            .testTag("${tagPrefix}_${index}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = if (fitEvenly && tabs.size >= 4) {
                                MaterialTheme.typography.labelMedium
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            color = fgColor,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Snappy direction-aware tab content transition with zero fade-in delay so
 * tapping categories feels instant and cohesive across all screens.
 */
@Composable
fun HarmoniTabTransition(
    targetIndex: Int,
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit
) {
    val config = LocalLiquidGlassConfig.current
    if (config.liteMode || !config.smoothAnimations) {
        Box(modifier = modifier) {
            content(targetIndex)
        }
        return
    }

    AnimatedContent(
        targetState = targetIndex,
        transitionSpec = {
            val forward = targetState > initialState
            val slideIn = slideInHorizontally(animationSpec = tween(170)) { width ->
                val offset = (width * 0.08f).roundToInt()
                if (forward) offset else -offset
            } + fadeIn(animationSpec = tween(150))
            val slideOut = slideOutHorizontally(animationSpec = tween(110)) { width ->
                val offset = (width * 0.06f).roundToInt()
                if (forward) -offset else offset
            } + fadeOut(animationSpec = tween(90))
            slideIn togetherWith slideOut
        },
        modifier = modifier,
        label = label
    ) { index ->
        content(index)
    }
}

/**
 * Unified theme-following fill color for compact glass icon/action controls placed next to search bars or inside reader headers.
 */
@Composable
fun harmoniGlassControlFill(selected: Boolean = false): Color {
    val config = LocalLiquidGlassConfig.current
    val cs = MaterialTheme.colorScheme
    val style = if (config.liteMode) UiStyle.MINIMALISM else config.uiStyle
    return when {
        selected -> cs.primary.copy(alpha = if (config.isDark) 0.24f else 0.16f)
        style == UiStyle.MINIMALISM -> if (config.isDark) cs.surfaceContainerLow else cs.surface
        style == UiStyle.GLASSMORPHISM -> (if (config.isDark) Color(0xFF1A2942) else Color.White).copy(alpha = if (config.isDark) 0.36f else 0.52f)
        style == UiStyle.CLAYMORPHISM -> if (config.isDark) lerp(Color(0xFF1E263B), cs.primary, 0.08f) else lerp(Color(0xFFF6F9FE), cs.primary, 0.07f)
        config.isDark -> Color(0xFF122036).copy(alpha = (0.62f + 0.22f * config.intensity).coerceAtMost(0.88f))
        else -> Color.White.copy(alpha = (0.78f + 0.16f * config.intensity).coerceAtMost(0.95f))
    }
}

/**
 * Unified theme-following border color for compact glass icon/action controls and detail pills.
 */
@Composable
fun harmoniGlassControlBorder(selected: Boolean = false): Color {
    val config = LocalLiquidGlassConfig.current
    val cs = MaterialTheme.colorScheme
    val style = if (config.liteMode) UiStyle.MINIMALISM else config.uiStyle
    return when {
        selected -> cs.primary.copy(alpha = if (config.isDark) 0.72f else 0.60f)
        style == UiStyle.MINIMALISM -> cs.outlineVariant.copy(alpha = if (config.isDark) 0.55f else 0.68f)
        style == UiStyle.GLASSMORPHISM -> Color.White.copy(alpha = if (config.isDark) 0.42f else 0.85f)
        style == UiStyle.CLAYMORPHISM -> cs.primary.copy(alpha = if (config.isDark) 0.30f else 0.24f)
        config.isDark -> cs.primary.copy(alpha = 0.36f)
        else -> cs.primary.copy(alpha = 0.28f)
    }
}

/**
 * Shared OutlinedTextField color palette whose outline, icons, cursor, and translucent glass container
 * consistently follow the active Material You / Liquid Glass theme across Ibadah & Sepak Bola.
 */
@Composable
fun harmoniSearchFieldColors(): TextFieldColors {
    val config = LocalLiquidGlassConfig.current
    val cs = MaterialTheme.colorScheme
    val container = harmoniGlassControlFill(selected = false)
    val unfocusedOutline = harmoniGlassControlBorder(selected = false)
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = container.copy(alpha = 0.5f),
        focusedBorderColor = cs.primary,
        unfocusedBorderColor = unfocusedOutline,
        focusedLeadingIconColor = cs.primary,
        unfocusedLeadingIconColor = cs.primary.copy(alpha = if (config.isDark) 0.85f else 0.75f),
        focusedTrailingIconColor = cs.onSurface,
        unfocusedTrailingIconColor = cs.onSurfaceVariant,
        cursorColor = cs.primary,
        focusedTextColor = cs.onSurface,
        unfocusedTextColor = cs.onSurface,
        focusedPlaceholderColor = cs.onSurfaceVariant.copy(alpha = 0.78f),
        unfocusedPlaceholderColor = cs.onSurfaceVariant.copy(alpha = 0.78f)
    )
}

