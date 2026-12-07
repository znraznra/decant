package com.example.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.domain.ColorblindPattern
import com.example.domain.PourAnimationState
import com.example.domain.TUBE_CAPACITY
import com.example.domain.TubeModel
import com.example.ui.theme.BottleShapeStyle
import com.example.ui.theme.LiquidColorSpec
import com.example.ui.theme.StudioThemeSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val SHAKE_PATTERN = floatArrayOf(-10f, 10f, -7f, 7f, -4f, 0f)
private val STRIPE_OFFSETS = floatArrayOf(-0.45f, 0f, 0.45f)
private val GLASS_REFLECTION_COLORS = listOf(
    Color.White.copy(alpha = 0.55f),
    Color.White.copy(alpha = 0.12f)
)
private val EXTRA_TUBE_DASH = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

enum class HintTubeRole {
    SOURCE,
    TARGET
}

@Composable
fun WaterTubeItem(
    index: Int,
    tube: TubeModel,
    theme: StudioThemeSpec,
    isSelected: Boolean,
    isValidTarget: Boolean = false,
    hintRole: HintTubeRole? = null,
    glowingColorId: Int? = null,
    shakeTrigger: Int,
    pourAnimation: PourAnimationState?,
    colorblindEnabled: Boolean,
    tubeWidth: Dp,
    tubeHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liftOffset by animateDpAsState(
        targetValue = if (isSelected) (-14).dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tubeLift"
    )

    val selectionScale by animateFloatAsState(
        targetValue = if (isSelected) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "tubeScale"
    )

    val shakeAnim = remember { Animatable(0f) }
    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0) {
            shakeAnim.snapTo(0f)
            for (target in SHAKE_PATTERN) {
                shakeAnim.animateTo(target, tween(45))
            }
        }
    }

    val hasVisibleGlowingFluid = remember(tube.segments, tube.hiddenCount, glowingColorId) {
        if (glowingColorId == null) {
            false
        } else {
            val hidden = tube.effectiveHiddenCount
            tube.segments.indices.any { idx -> idx >= hidden && tube.segments[idx] == glowingColorId }
        }
    }
    val animatesGlow = hasVisibleGlowingFluid ||
        (glowingColorId != null &&
            pourAnimation?.colorId == glowingColorId &&
            (pourAnimation.fromIndex == index || pourAnimation.toIndex == index))

    val glowPhase = if (animatesGlow) {
        val infiniteTransition = rememberInfiniteTransition(label = "puzzleFluidGlow")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1700, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "puzzleGlowPhase"
        ).value
    } else {
        0f
    }

    val colorNames = remember(tube.segments, tube.hiddenCount, theme.id) {
        if (tube.segments.isEmpty()) "empty"
        else {
            val hidden = tube.effectiveHiddenCount
            tube.segments.mapIndexed { idx, colorId ->
                if (idx < hidden) "mystery" else theme.liquids.getOrElse(colorId) { theme.liquids.first() }.name
            }.reversed().joinToString(", ")
        }
    }
    val accessibilityLabel = remember(index, tube.isCompleted, tube.isExtraTube, hasVisibleGlowingFluid, colorNames) {
        buildString {
            append("Tube ${index + 1}, ")
            if (tube.isCompleted) append("completed, ")
            if (tube.isExtraTube) append("extra rescue tube, ")
            if (hasVisibleGlowingFluid) append("contains glowing puzzle piece fluid, ")
            append(colorNames)
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val interiorPath = remember { Path() }
    val scratchPath = remember { Path() }

    Box(
        modifier = modifier
            .offset { IntOffset(shakeAnim.value.roundToInt(), liftOffset.roundToPx()) }
            .size(width = tubeWidth, height = tubeHeight)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = selectionScale
                scaleY = selectionScale
            }
            .testTag("tube_$index")
            .semantics { contentDescription = accessibilityLabel }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = tubeWidth * 0.7f),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawWaterTube(
                interiorPath = interiorPath,
                scratchPath = scratchPath,
                index = index,
                tube = tube,
                theme = theme,
                isSelected = isSelected,
                isValidTarget = isValidTarget,
                hintRole = hintRole,
                glowingColorId = glowingColorId,
                hasVisibleGlowingFluid = hasVisibleGlowingFluid,
                glowPhase = glowPhase,
                pourAnimation = pourAnimation,
                colorblindEnabled = colorblindEnabled
            )
        }
    }
}

private fun DrawScope.drawWaterTube(
    interiorPath: Path,
    scratchPath: Path,
    index: Int,
    tube: TubeModel,
    theme: StudioThemeSpec,
    isSelected: Boolean,
    isValidTarget: Boolean,
    hintRole: HintTubeRole?,
    glowingColorId: Int?,
    hasVisibleGlowingFluid: Boolean,
    glowPhase: Float,
    pourAnimation: PourAnimationState?,
    colorblindEnabled: Boolean
) {
    val w = size.width
    val h = size.height
    val rimHeight = h * 0.085f
    val bodyTop = rimHeight * 1.1f
    val bodyBottom = h * 0.96f
    val bodyHeight = bodyBottom - bodyTop

    val bodyInset = when (theme.bottleStyle) {
        BottleShapeStyle.APOTHECARY -> w * 0.10f
        BottleShapeStyle.SLIM_NEON -> w * 0.16f
        BottleShapeStyle.ROUNDED_LAB -> w * 0.13f
        BottleShapeStyle.CERAMIC_VIAL -> w * 0.12f
    }
    val bodyLeft = bodyInset
    val bodyRight = w - bodyInset
    val bodyWidth = bodyRight - bodyLeft
    val bottomRadius = when (theme.bottleStyle) {
        BottleShapeStyle.APOTHECARY -> bodyWidth * 0.48f
        BottleShapeStyle.SLIM_NEON -> bodyWidth * 0.34f
        BottleShapeStyle.ROUNDED_LAB -> bodyWidth * 0.45f
        BottleShapeStyle.CERAMIC_VIAL -> bodyWidth * 0.28f
    }

    interiorPath.rewind()
    interiorPath.addRoundRect(
        RoundRect(
            rect = Rect(bodyLeft, bodyTop, bodyRight, bodyBottom),
            topLeft = CornerRadius(4f, 4f),
            topRight = CornerRadius(4f, 4f),
            bottomLeft = CornerRadius(bottomRadius, bottomRadius),
            bottomRight = CornerRadius(bottomRadius, bottomRadius)
        )
    )

    val glowPulseWave = (0.5f + 0.5f * sin(glowPhase * 2f * PI.toFloat())).coerceIn(0f, 1f)

    // Soft ambient glow when selected, hinted, valid pour target, completed, or hiding puzzle piece
    if (isSelected || hintRole != null || isValidTarget || tube.isCompleted || hasVisibleGlowingFluid) {
        val glowColor = when {
            hintRole == HintTubeRole.TARGET -> theme.tubeCompletedGlow
            hintRole == HintTubeRole.SOURCE -> theme.accent
            tube.isCompleted -> theme.tubeCompletedGlow
            isSelected -> theme.tubeSelectedStroke
            hasVisibleGlowingFluid -> Color(0xFFFFD54F)
            else -> theme.accent
        }
        val glowAlpha = when {
            hintRole != null -> if (theme.isDark) 0.30f else 0.22f
            isSelected || tube.isCompleted -> if (theme.isDark) 0.26f else 0.16f
            hasVisibleGlowingFluid -> (if (theme.isDark) 0.20f else 0.16f) + 0.12f * glowPulseWave
            else -> if (theme.isDark) 0.14f else 0.09f
        }
        drawRoundRect(
            color = glowColor.copy(alpha = glowAlpha),
            topLeft = Offset(bodyLeft - 5.dp.toPx(), bodyTop - 4.dp.toPx()),
            size = Size(bodyWidth + 10.dp.toPx(), bodyHeight + 10.dp.toPx()),
            cornerRadius = CornerRadius(bottomRadius + 4.dp.toPx(), bottomRadius + 4.dp.toPx())
        )
    }

    // Glass interior tint
    drawPath(path = interiorPath, color = theme.tubeGlassFill)

    // Compute animated liquid rendering state
    val isPourSource = pourAnimation?.fromIndex == index
    val isPourTarget = pourAnimation?.toIndex == index

    val segmentHeight = (bodyHeight * 0.88f) / TUBE_CAPACITY
    val liquidBottom = bodyBottom - bodyHeight * 0.03f

    clipPath(interiorPath) {
        val segments = tube.segments
        val hiddenCount = tube.effectiveHiddenCount
        val animUnits = pourAnimation?.units ?: 0
        val animProgress = pourAnimation?.progress ?: 0f

        if (isPourSource) {
            val baseCount = (segments.size - animUnits).coerceAtLeast(0)
            for (sIdx in 0 until baseCount) {
                val bottomY = liquidBottom - sIdx * segmentHeight
                if (sIdx < hiddenCount) {
                    drawMysterySegment(
                        scratchPath = scratchPath,
                        left = bodyLeft,
                        right = bodyRight,
                        bottomY = bottomY,
                        layerHeight = segmentHeight,
                        theme = theme
                    )
                } else {
                    val segColorId = segments[sIdx]
                    val colorSpec = theme.liquids.getOrElse(segColorId) { theme.liquids.first() }
                    drawLiquidLayer(
                        scratchPath = scratchPath,
                        left = bodyLeft,
                        right = bodyRight,
                        bottomY = bottomY,
                        layerHeight = segmentHeight,
                        spec = colorSpec,
                        isTopLayer = false,
                        colorblindEnabled = colorblindEnabled,
                        wavePhase = 0f,
                        isGlowingPuzzleFluid = glowingColorId == segColorId,
                        glowPhase = glowPhase
                    )
                }
            }
            val remainingFraction = (1f - animProgress) * animUnits
            if (remainingFraction > 0.01f) {
                val pouringColorId = pourAnimation.colorId
                val colorSpec = theme.liquids.getOrElse(pouringColorId) { theme.liquids.first() }
                drawLiquidLayer(
                    scratchPath = scratchPath,
                    left = bodyLeft,
                    right = bodyRight,
                    bottomY = liquidBottom - baseCount * segmentHeight,
                    layerHeight = segmentHeight * remainingFraction,
                    spec = colorSpec,
                    isTopLayer = true,
                    colorblindEnabled = colorblindEnabled && remainingFraction >= 0.45f,
                    wavePhase = animProgress * 2f * PI.toFloat(),
                    isGlowingPuzzleFluid = glowingColorId == pouringColorId,
                    glowPhase = glowPhase
                )
            }
        } else if (isPourTarget) {
            for (sIdx in segments.indices) {
                val bottomY = liquidBottom - sIdx * segmentHeight
                if (sIdx < hiddenCount) {
                    drawMysterySegment(
                        scratchPath = scratchPath,
                        left = bodyLeft,
                        right = bodyRight,
                        bottomY = bottomY,
                        layerHeight = segmentHeight,
                        theme = theme
                    )
                } else {
                    val segColorId = segments[sIdx]
                    val colorSpec = theme.liquids.getOrElse(segColorId) { theme.liquids.first() }
                    drawLiquidLayer(
                        scratchPath = scratchPath,
                        left = bodyLeft,
                        right = bodyRight,
                        bottomY = bottomY,
                        layerHeight = segmentHeight,
                        spec = colorSpec,
                        isTopLayer = false,
                        colorblindEnabled = colorblindEnabled,
                        wavePhase = 0f,
                        isGlowingPuzzleFluid = glowingColorId == segColorId,
                        glowPhase = glowPhase
                    )
                }
            }
            val addedFraction = animProgress * animUnits
            if (addedFraction > 0.01f) {
                val pouringColorId = pourAnimation.colorId
                val colorSpec = theme.liquids.getOrElse(pouringColorId) { theme.liquids.first() }
                drawLiquidLayer(
                    scratchPath = scratchPath,
                    left = bodyLeft,
                    right = bodyRight,
                    bottomY = liquidBottom - segments.size * segmentHeight,
                    layerHeight = segmentHeight * addedFraction,
                    spec = colorSpec,
                    isTopLayer = true,
                    colorblindEnabled = colorblindEnabled && addedFraction >= 0.45f,
                    wavePhase = animProgress * 3f * PI.toFloat(),
                    isGlowingPuzzleFluid = glowingColorId == pouringColorId,
                    glowPhase = glowPhase
                )
            }
        } else {
            for (sIdx in segments.indices) {
                val bottomY = liquidBottom - sIdx * segmentHeight
                if (sIdx < hiddenCount) {
                    drawMysterySegment(
                        scratchPath = scratchPath,
                        left = bodyLeft,
                        right = bodyRight,
                        bottomY = bottomY,
                        layerHeight = segmentHeight,
                        theme = theme
                    )
                } else {
                    val segColorId = segments[sIdx]
                    val colorSpec = theme.liquids.getOrElse(segColorId) { theme.liquids.first() }
                    drawLiquidLayer(
                        scratchPath = scratchPath,
                        left = bodyLeft,
                        right = bodyRight,
                        bottomY = bottomY,
                        layerHeight = segmentHeight,
                        spec = colorSpec,
                        isTopLayer = sIdx == segments.lastIndex,
                        colorblindEnabled = colorblindEnabled,
                        wavePhase = 0f,
                        isGlowingPuzzleFluid = glowingColorId == segColorId,
                        glowPhase = glowPhase
                    )
                }
            }
        }
    }

    // Specular glass reflection streak on left side
    drawLine(
        brush = Brush.verticalGradient(
            colors = GLASS_REFLECTION_COLORS,
            startY = bodyTop + bodyHeight * 0.08f,
            endY = bodyBottom - bodyHeight * 0.14f
        ),
        start = Offset(bodyLeft + bodyWidth * 0.17f, bodyTop + bodyHeight * 0.08f),
        end = Offset(bodyLeft + bodyWidth * 0.17f, bodyBottom - bodyHeight * 0.14f),
        strokeWidth = (w * 0.055f).coerceAtLeast(2.dp.toPx()),
        cap = StrokeCap.Round
    )

    // Tube outer glass stroke
    val borderColor = when {
        hintRole == HintTubeRole.TARGET -> theme.tubeCompletedGlow
        hintRole == HintTubeRole.SOURCE -> theme.accent
        isSelected -> theme.tubeSelectedStroke
        tube.isCompleted -> theme.tubeCompletedGlow
        hasVisibleGlowingFluid -> Color(0xFFFFCA28)
        else -> theme.tubeStroke
    }
    val strokeWidth = if (isSelected || hintRole != null || tube.isCompleted || hasVisibleGlowingFluid) {
        2.5.dp.toPx()
    } else {
        1.8.dp.toPx()
    }
    val dashEffect = if (tube.isExtraTube && tube.isEmpty && !isSelected) EXTRA_TUBE_DASH else null

    drawPath(
        path = interiorPath,
        color = borderColor,
        style = Stroke(width = strokeWidth, pathEffect = dashEffect, join = StrokeJoin.Round)
    )

    // Flared top bottle rim
    val rimOverhang = w * 0.05f
    val rimRect = RoundRect(
        left = bodyLeft - rimOverhang,
        top = bodyTop - rimHeight * 0.85f,
        right = bodyRight + rimOverhang,
        bottom = bodyTop + rimHeight * 0.2f,
        cornerRadius = CornerRadius(rimHeight * 0.5f, rimHeight * 0.5f)
    )
    scratchPath.rewind()
    scratchPath.addRoundRect(rimRect)
    drawPath(path = scratchPath, color = theme.tubeGlassFill)
    drawPath(
        path = scratchPath,
        color = borderColor,
        style = Stroke(width = strokeWidth * 0.9f)
    )

    // Completed crown star / checkmark badge at rim
    if (tube.isCompleted) {
        val badgeCenter = Offset(w * 0.5f, bodyTop - rimHeight * 0.35f)
        drawCircle(
            color = theme.tubeCompletedGlow,
            radius = w * 0.11f,
            center = badgeCenter
        )
        drawCheckGlyph(scratchPath = scratchPath, center = badgeCenter, radius = w * 0.06f, color = Color.White)
    }
}

private fun DrawScope.drawLiquidLayer(
    scratchPath: Path,
    left: Float,
    right: Float,
    bottomY: Float,
    layerHeight: Float,
    spec: LiquidColorSpec,
    isTopLayer: Boolean,
    colorblindEnabled: Boolean,
    wavePhase: Float,
    isGlowingPuzzleFluid: Boolean = false,
    glowPhase: Float = 0f
) {
    val topY = bottomY - layerHeight
    val width = right - left
    val brush = Brush.verticalGradient(
        colors = spec.gradientColors,
        startY = topY,
        endY = bottomY
    )

    if (isTopLayer) {
        val waveAmp = if (wavePhase == 0f) layerHeight * 0.04f else layerHeight * 0.09f
        scratchPath.rewind()
        scratchPath.moveTo(left, bottomY + 1f)
        scratchPath.lineTo(left, topY)
        val steps = 16
        for (i in 0..steps) {
            val frac = i.toFloat() / steps
            val x = left + width * frac
            val yOffset = sin(frac * PI.toFloat() * 2f + wavePhase) * waveAmp
            scratchPath.lineTo(x, topY + yOffset)
        }
        scratchPath.lineTo(right, bottomY + 1f)
        scratchPath.close()
        drawPath(path = scratchPath, brush = brush)

        if (isGlowingPuzzleFluid) {
            val pulse = 0.5f + 0.5f * sin(glowPhase * 2f * PI.toFloat())
            drawPath(
                path = scratchPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFF8C4).copy(alpha = 0.24f + 0.22f * pulse),
                        Color(0xFFFFD54F).copy(alpha = 0.14f + 0.14f * pulse)
                    ),
                    startY = topY,
                    endY = bottomY
                )
            )
        }

        // Subtle meniscus rim highlight
        drawLine(
            color = if (isGlowingPuzzleFluid) {
                Color(0xFFFFF9D6).copy(alpha = 0.85f)
            } else {
                Color.White.copy(alpha = 0.38f)
            },
            start = Offset(left + width * 0.12f, topY + 1.5.dp.toPx()),
            end = Offset(right - width * 0.12f, topY + 1.5.dp.toPx()),
            strokeWidth = if (isGlowingPuzzleFluid) 2.2.dp.toPx() else 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
    } else {
        drawRect(
            brush = brush,
            topLeft = Offset(left, topY),
            size = Size(width, layerHeight + 1.5f)
        )
        if (isGlowingPuzzleFluid) {
            val pulse = 0.5f + 0.5f * sin(glowPhase * 2f * PI.toFloat())
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFF6B3).copy(alpha = 0.16f + 0.18f * pulse),
                        Color(0xFFFFCA28).copy(alpha = 0.24f + 0.20f * pulse),
                        Color(0xFFFFF6B3).copy(alpha = 0.14f + 0.14f * pulse)
                    ),
                    startY = topY,
                    endY = bottomY
                ),
                topLeft = Offset(left, topY),
                size = Size(width, layerHeight + 1.5f)
            )
        }
    }

    if (isGlowingPuzzleFluid && layerHeight > 6f) {
        // Rising luminous shimmer band + twinkling star sparkles inside the glowing fluid
        val sweepY = bottomY - ((glowPhase * 1.25f) % 1f) * layerHeight
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFFFFF9C4).copy(alpha = 0.35f),
                    Color.Transparent
                ),
                startY = sweepY - layerHeight * 0.25f,
                endY = sweepY + layerHeight * 0.25f
            ),
            topLeft = Offset(left, topY),
            size = Size(width, layerHeight)
        )
        val starRadius = (minOf(width, layerHeight) * 0.14f).coerceIn(3f, 8f)
        val sparklePositions = arrayOf(
            Offset(left + width * 0.28f, topY + layerHeight * 0.34f) to 0.0f,
            Offset(left + width * 0.72f, topY + layerHeight * 0.66f) to 0.35f,
            Offset(left + width * 0.52f, topY + layerHeight * 0.48f) to 0.7f
        )
        sparklePositions.forEachIndexed { idx, (pos, phaseOffset) ->
            if (!colorblindEnabled || idx != 2) {
                val twinkle = (0.35f + 0.65f * (0.5f + 0.5f * sin((glowPhase + phaseOffset) * 2f * PI.toFloat())))
                    .coerceIn(0.2f, 1f)
                drawSparkleStar(
                    scratchPath = scratchPath,
                    center = pos,
                    radius = starRadius * (0.75f + 0.4f * twinkle),
                    color = Color(0xFFFFFCE0).copy(alpha = twinkle * 0.92f)
                )
            }
        }
    }

    if (colorblindEnabled) {
        drawColorblindPattern(
            scratchPath = scratchPath,
            center = Offset((left + right) * 0.5f, (topY + bottomY) * 0.5f),
            boxSize = minOf(width, layerHeight) * 0.52f,
            pattern = spec.pattern,
            color = spec.symbolColor.copy(alpha = 0.88f)
        )
    }
}

private fun DrawScope.drawSparkleStar(
    scratchPath: Path,
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.28f
    scratchPath.rewind()
    scratchPath.moveTo(center.x, center.y - radius)
    scratchPath.lineTo(center.x + inner, center.y - inner)
    scratchPath.lineTo(center.x + radius, center.y)
    scratchPath.lineTo(center.x + inner, center.y + inner)
    scratchPath.lineTo(center.x, center.y + radius)
    scratchPath.lineTo(center.x - inner, center.y + inner)
    scratchPath.lineTo(center.x - radius, center.y)
    scratchPath.lineTo(center.x - inner, center.y - inner)
    scratchPath.close()
    drawPath(path = scratchPath, color = color)
}

fun DrawScope.drawColorblindPattern(
    center: Offset,
    boxSize: Float,
    pattern: ColorblindPattern,
    color: Color,
    scratchPath: Path = Path()
) {
    val r = boxSize * 0.5f
    val stroke = Stroke(width = (boxSize * 0.14f).coerceAtLeast(1.5f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (pattern) {
        ColorblindPattern.CIRCLE -> {
            drawCircle(color = color, radius = r * 0.72f, center = center)
        }
        ColorblindPattern.TRIANGLE -> {
            scratchPath.rewind()
            scratchPath.moveTo(center.x, center.y - r * 0.8f)
            scratchPath.lineTo(center.x + r * 0.78f, center.y + r * 0.65f)
            scratchPath.lineTo(center.x - r * 0.78f, center.y + r * 0.65f)
            scratchPath.close()
            drawPath(scratchPath, color = color, style = stroke)
        }
        ColorblindPattern.DIAMOND -> {
            scratchPath.rewind()
            scratchPath.moveTo(center.x, center.y - r * 0.85f)
            scratchPath.lineTo(center.x + r * 0.75f, center.y)
            scratchPath.lineTo(center.x, center.y + r * 0.85f)
            scratchPath.lineTo(center.x - r * 0.75f, center.y)
            scratchPath.close()
            drawPath(scratchPath, color = color)
        }
        ColorblindPattern.WAVES -> {
            scratchPath.rewind()
            scratchPath.moveTo(center.x - r, center.y)
            scratchPath.quadraticTo(center.x - r * 0.5f, center.y - r * 0.65f, center.x, center.y)
            scratchPath.quadraticTo(center.x + r * 0.5f, center.y + r * 0.65f, center.x + r, center.y)
            drawPath(scratchPath, color = color, style = stroke)
        }
        ColorblindPattern.STRIPES -> {
            for (offset in STRIPE_OFFSETS) {
                drawLine(
                    color = color,
                    start = Offset(center.x + r * (offset - 0.35f), center.y + r * 0.6f),
                    end = Offset(center.x + r * (offset + 0.35f), center.y - r * 0.6f),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
            }
        }
        ColorblindPattern.DOTS -> {
            val dotR = r * 0.24f
            drawCircle(color, dotR, Offset(center.x - r * 0.45f, center.y - r * 0.35f))
            drawCircle(color, dotR, Offset(center.x + r * 0.45f, center.y - r * 0.35f))
            drawCircle(color, dotR, Offset(center.x, center.y + r * 0.42f))
        }
        ColorblindPattern.STAR -> {
            scratchPath.rewind()
            for (i in 0 until 10) {
                val angle = -PI / 2.0 + i * PI / 5.0
                val rad = if (i % 2 == 0) r * 0.9f else r * 0.4f
                val px = center.x + (cos(angle) * rad).toFloat()
                val py = center.y + (sin(angle) * rad).toFloat()
                if (i == 0) scratchPath.moveTo(px, py) else scratchPath.lineTo(px, py)
            }
            scratchPath.close()
            drawPath(scratchPath, color = color)
        }
        ColorblindPattern.PLUS -> {
            drawLine(color, Offset(center.x - r * 0.7f, center.y), Offset(center.x + r * 0.7f, center.y), strokeWidth = stroke.width * 1.25f, cap = StrokeCap.Round)
            drawLine(color, Offset(center.x, center.y - r * 0.7f), Offset(center.x, center.y + r * 0.7f), strokeWidth = stroke.width * 1.25f, cap = StrokeCap.Round)
        }
        ColorblindPattern.RING -> {
            drawCircle(color = color, radius = r * 0.72f, center = center, style = stroke)
        }
        ColorblindPattern.HEXAGON -> {
            scratchPath.rewind()
            for (i in 0 until 6) {
                val angle = i * PI / 3.0
                val px = center.x + (cos(angle) * r * 0.8f).toFloat()
                val py = center.y + (sin(angle) * r * 0.8f).toFloat()
                if (i == 0) scratchPath.moveTo(px, py) else scratchPath.lineTo(px, py)
            }
            scratchPath.close()
            drawPath(scratchPath, color = color, style = stroke)
        }
        ColorblindPattern.CHEVRON -> {
            scratchPath.rewind()
            scratchPath.moveTo(center.x - r * 0.7f, center.y + r * 0.3f)
            scratchPath.lineTo(center.x, center.y - r * 0.45f)
            scratchPath.lineTo(center.x + r * 0.7f, center.y + r * 0.3f)
            drawPath(scratchPath, color = color, style = stroke)
        }
        ColorblindPattern.GRID -> {
            val d = r * 0.38f
            drawLine(color, Offset(center.x - r * 0.7f, center.y - d), Offset(center.x + r * 0.7f, center.y - d), strokeWidth = stroke.width * 0.85f)
            drawLine(color, Offset(center.x - r * 0.7f, center.y + d), Offset(center.x + r * 0.7f, center.y + d), strokeWidth = stroke.width * 0.85f)
            drawLine(color, Offset(center.x - d, center.y - r * 0.7f), Offset(center.x - d, center.y + r * 0.7f), strokeWidth = stroke.width * 0.85f)
            drawLine(color, Offset(center.x + d, center.y - r * 0.7f), Offset(center.x + d, center.y + r * 0.7f), strokeWidth = stroke.width * 0.85f)
        }
    }
}

private fun DrawScope.drawMysterySegment(
    scratchPath: Path,
    left: Float,
    right: Float,
    bottomY: Float,
    layerHeight: Float,
    theme: StudioThemeSpec
) {
    val topY = bottomY - layerHeight
    val width = right - left
    val bgTop = if (theme.isDark) Color(0xFF282E3B) else Color(0xFF333742)
    val bgBottom = if (theme.isDark) Color(0xFF1A1F28) else Color(0xFF242730)

    drawRect(
        brush = Brush.verticalGradient(colors = listOf(bgTop, bgBottom), startY = topY, endY = bottomY),
        topLeft = Offset(left, topY),
        size = Size(width, layerHeight + 1.5f)
    )
    // Subtle band divider so mystery layers remain countable like the puzzle silhouette
    drawLine(
        color = Color.White.copy(alpha = 0.14f),
        start = Offset(left, topY + 0.5f),
        end = Offset(right, topY + 0.5f),
        strokeWidth = 1.dp.toPx()
    )

    // Geometric '?' glyph centered inside covered segment
    val cx = (left + right) * 0.5f
    val cy = (topY + bottomY) * 0.5f
    val r = minOf(width, layerHeight) * 0.23f
    val qStroke = (r * 0.34f).coerceAtLeast(1.8f)

    scratchPath.rewind()
    scratchPath.moveTo(cx - r * 0.55f, cy - r * 0.35f)
    scratchPath.cubicTo(
        cx - r * 0.55f, cy - r * 1.15f,
        cx + r * 0.65f, cy - r * 1.15f,
        cx + r * 0.55f, cy - r * 0.25f
    )
    scratchPath.cubicTo(
        cx + r * 0.48f, cy + r * 0.12f,
        cx, cy + r * 0.10f,
        cx, cy + r * 0.45f
    )
    drawPath(
        path = scratchPath,
        color = Color.White.copy(alpha = 0.88f),
        style = Stroke(width = qStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.90f),
        radius = qStroke * 0.62f,
        center = Offset(cx, cy + r * 0.88f)
    )
}

private fun DrawScope.drawCheckGlyph(scratchPath: Path, center: Offset, radius: Float, color: Color) {
    scratchPath.rewind()
    scratchPath.moveTo(center.x - radius * 0.7f, center.y)
    scratchPath.lineTo(center.x - radius * 0.15f, center.y + radius * 0.55f)
    scratchPath.lineTo(center.x + radius * 0.75f, center.y - radius * 0.5f)
    drawPath(
        path = scratchPath,
        color = color,
        style = Stroke(width = (radius * 0.38f).coerceAtLeast(2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}
