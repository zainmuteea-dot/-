package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.AlertError
import kotlinx.coroutines.delay

private val SuccessGreen = Color(0xFF16A34A)
private val SuccessGreenSurface = Color(0xFFF0FDF4)
private val SuccessGreenBorder = Color(0xFF86EFAC)
private val SuccessGreenText = Color(0xFF14532D)

private val ErrorRedSurface = Color(0xFFFEF2F2)
private val ErrorRedBorder = Color(0xFFFCA5A5)
private val ErrorRedText = Color(0xFF7F1D1D)

@Immutable
data class SaveFeedbackData(
    val id: Long = System.nanoTime(),
    val isSuccess: Boolean,
    val title: String,
    val subtitle: String
)

/**
 * Animated top feedback banner that slides down from the top with a stroke-drawn
 * green checkmark (success) or red X (failure), triggers a gentle haptic pulse,
 * and auto-dismisses upward after [durationMillis] ms.
 */
@Composable
fun SaveFeedbackBanner(
    feedback: SaveFeedbackData?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    durationMillis: Long = 2500L
) {
    val view = LocalView.current

    // Keep last non-null payload so exit animation still renders its content smoothly
    val lastFeedback = remember { mutableListOf<SaveFeedbackData>() }
    if (feedback != null) {
        lastFeedback.clear()
        lastFeedback.add(feedback)
    }
    val displayed = feedback ?: lastFeedback.firstOrNull()

    val drawProgress = remember(feedback?.id) { Animatable(0f) }

    LaunchedEffect(feedback?.id) {
        if (feedback != null) {
            val hapticConst = if (feedback.isSuccess) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.VIRTUAL_KEY
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.REJECT
                } else {
                    HapticFeedbackConstants.LONG_PRESS
                }
            }
            runCatching { view.performHapticFeedback(hapticConst) }

            drawProgress.snapTo(0f)
            delay(80L)
            drawProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
            delay((durationMillis - 500L).coerceAtLeast(1000L))
            onDismiss()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(20f)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = feedback != null,
            enter = slideInVertically(
                initialOffsetY = { -it - 60 },
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(durationMillis = 220)),
            exit = slideOutVertically(
                targetOffsetY = { -it - 60 },
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(durationMillis = 180))
        ) {
            if (displayed != null) {
                val isSuccess = displayed.isSuccess
                val accentColor = if (isSuccess) SuccessGreen else AlertError
                val surfaceColor = if (isSuccess) SuccessGreenSurface else ErrorRedSurface
                val borderColor = if (isSuccess) SuccessGreenBorder else ErrorRedBorder
                val textColor = if (isSuccess) SuccessGreenText else ErrorRedText

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = surfaceColor,
                    border = BorderStroke(1.2.dp, borderColor),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 460.dp)
                        .clickable(onClick = onDismiss)
                        .testTag(if (isSuccess) "save_success_banner" else "save_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(24.dp)) {
                                val stroke = Stroke(
                                    width = 3.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                                if (isSuccess) {
                                    val fullPath = Path().apply {
                                        moveTo(size.width * 0.18f, size.height * 0.52f)
                                        lineTo(size.width * 0.42f, size.height * 0.76f)
                                        lineTo(size.width * 0.84f, size.height * 0.26f)
                                    }
                                    val measure = PathMeasure().apply { setPath(fullPath, false) }
                                    val partialPath = Path()
                                    measure.getSegment(
                                        startDistance = 0f,
                                        stopDistance = measure.length * drawProgress.value,
                                        destination = partialPath,
                                        startWithMoveTo = true
                                    )
                                    drawPath(path = partialPath, color = accentColor, style = stroke)
                                } else {
                                    val p = drawProgress.value
                                    val seg1 = (p * 2f).coerceIn(0f, 1f)
                                    val seg2 = ((p - 0.5f) * 2f).coerceIn(0f, 1f)
                                    if (seg1 > 0f) {
                                        val path1 = Path().apply {
                                            moveTo(size.width * 0.24f, size.height * 0.24f)
                                            lineTo(
                                                size.width * (0.24f + 0.52f * seg1),
                                                size.height * (0.24f + 0.52f * seg1)
                                            )
                                        }
                                        drawPath(path = path1, color = accentColor, style = stroke)
                                    }
                                    if (seg2 > 0f) {
                                        val path2 = Path().apply {
                                            moveTo(size.width * 0.76f, size.height * 0.24f)
                                            lineTo(
                                                size.width * (0.76f - 0.52f * seg2),
                                                size.height * (0.24f + 0.52f * seg2)
                                            )
                                        }
                                        drawPath(path = path2, color = accentColor, style = stroke)
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = displayed.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp
                                ),
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (displayed.subtitle.isNotBlank()) {
                                Text(
                                    text = displayed.subtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    ),
                                    color = textColor.copy(alpha = 0.88f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
