package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant

/**
 * Draws an ambient green-and-white radial glow and subtle geometric accents
 * behind the main screen canvas without adding layout overhead.
 */
fun Modifier.emeraldAmbientBackdrop(): Modifier = composed {
    val primaryGlow = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    val accentGlow = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    val lineTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.045f)

    drawBehind {
        if (size.width <= 1f || size.height <= 1f) return@drawBehind
        val r1 = (size.width * 0.85f).coerceAtLeast(1f)
        val r2 = (size.width * 0.65f).coerceAtLeast(1f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryGlow, Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.06f),
                radius = r1
            ),
            radius = r1,
            center = Offset(size.width * 0.85f, size.height * 0.06f)
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentGlow, Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.30f),
                radius = r2
            ),
            radius = r2,
            center = Offset(size.width * 0.12f, size.height * 0.30f)
        )

        // Subtle geometric diamond arcs at top corners
        val diamondSize = size.width * 0.24f
        val path = Path().apply {
            moveTo(size.width - diamondSize, 0f)
            lineTo(size.width, diamondSize)
            lineTo(size.width - diamondSize, diamondSize * 2f)
            lineTo(size.width - diamondSize * 2f, diamondSize)
            close()
        }
        drawPath(
            path = path,
            color = lineTint,
            style = Stroke(width = 2.dp.toPx())
        )
    }
}

/**
 * Smooth diagonal light sheen across hero emerald surfaces.
 */
@Composable
fun ShimmeringSheenOverlay(
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "hero_sheen")
    val progress by infiniteTransition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sheen_progress"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                if (size.width <= 1f || size.height <= 1f) return@drawBehind
                val startX = size.width * progress
                val endX = startX + size.width * 0.45f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.09f),
                            Color.Transparent
                        ),
                        start = Offset(startX, 0f),
                        end = Offset(endX, size.height)
                    )
                )
            }
    )
}

/**
 * Breathing live indicator dot for active shop status.
 */
@Composable
fun AnimatedPulseDot(
    color: Color = com.example.ui.theme.BrandOrange,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_dot")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    Box(
        modifier = modifier.size(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .scale(pulseScale)
                .alpha(pulseAlpha)
                .background(color, CircleShape)
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(color, CircleShape)
        )
    }
}

@Composable
fun rememberAnimatedAmount(targetValue: Double): Double {
    val animated by animateFloatAsState(
        targetValue = targetValue.toFloat(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "animated_amount"
    )
    return animated.toDouble()
}

@Composable
fun rememberAnimatedCount(targetValue: Int): Int {
    val animated by animateFloatAsState(
        targetValue = targetValue.toFloat(),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "animated_count"
    )
    return kotlin.math.round(animated).toInt()
}
