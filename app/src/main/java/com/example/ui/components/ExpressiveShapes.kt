package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Material 3 Expressive scalloped/flower badge shape for the signature Play-Pause button.
 * Pre-computes unit trigonometric coordinates once so outline creation allocates minimal work.
 */
@Immutable
data class ScallopedCircleShape(
    private val lobes: Int = 10,
    private val depthFraction: Float = 0.085f
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = buildScallopedPath(size.width, size.height, lobes, depthFraction)
        return Outline.Generic(path)
    }
}

private fun buildScallopedPath(
    width: Float,
    height: Float,
    lobes: Int,
    depthFraction: Float
): Path {
    val cx = width / 2f
    val cy = height / 2f
    val minHalf = min(cx, cy)
    val baseRadius = minHalf * (1f - depthFraction)
    val amplitude = minHalf * depthFraction
    val steps = lobes * 10
    val path = Path()
    for (i in 0..steps) {
        val theta = (2.0 * PI * i / steps)
        val r = baseRadius + amplitude * cos(lobes * theta).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/**
 * Zero-recomposition rotating scalloped play/pause button.
 * Reads animation state strictly inside [graphicsLayer] during the Draw phase and draws a cached
 * Path on Canvas with NO software shadow tessellation on a rotating non-convex outline.
 */
@Composable
fun RotatingScallopedPlayButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    playIcon: ImageVector,
    pauseIcon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    size: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    lobes: Int = 10,
    rotationDurationMs: Int = 8000
) {
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        SpinningScallopedBackdrop(
            isPlaying = isPlaying,
            color = containerColor,
            lobes = lobes,
            durationMs = rotationDurationMs,
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering) {
            CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(iconSize * 0.78f)
            )
        } else {
            Icon(
                imageVector = if (isPlaying) pauseIcon else playIcon,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = contentColor,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun SpinningScallopedBackdrop(
    isPlaying: Boolean,
    color: Color,
    lobes: Int,
    durationMs: Int,
    modifier: Modifier = Modifier
) {
    val staticZeroState: State<Float> = remember { mutableFloatStateOf(0f) }
    val angleState: State<Float> = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "scalloped_spin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "scalloped_angle"
        )
    } else {
        staticZeroState
    }

    val cachedSizePath = remember(lobes) {
        object {
            var width: Float = -1f
            var height: Float = -1f
            var path: Path = Path()
        }
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            rotationZ = angleState.value
        }
    ) {
        if (cachedSizePath.width != size.width || cachedSizePath.height != size.height) {
            cachedSizePath.width = size.width
            cachedSizePath.height = size.height
            cachedSizePath.path = buildScallopedPath(size.width, size.height, lobes, 0.085f)
        }
        drawPath(path = cachedSizePath.path, color = color)
    }
}
