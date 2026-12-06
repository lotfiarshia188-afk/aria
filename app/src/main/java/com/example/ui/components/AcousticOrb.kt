package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.PI
import kotlin.math.sin

enum class OrbVisualMode {
    STANDBY,
    LISTENING,
    THINKING,
    SPEAKING
}

@Composable
fun AcousticOrb(
    mode: OrbVisualMode,
    rmsLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    orbSize: Dp = 112.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_transition")

    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "breath_phase"
    )

    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_angle"
    )

    val wavePulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_pulse"
    )

    val smoothRms by animateFloatAsState(
        targetValue = rmsLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
        label = "smooth_rms"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val activeAccent by animateColorAsState(
        targetValue = when (mode) {
            OrbVisualMode.STANDBY -> primaryColor
            OrbVisualMode.LISTENING -> primaryColor
            OrbVisualMode.THINKING -> secondaryColor
            OrbVisualMode.SPEAKING -> tertiaryColor
        },
        animationSpec = tween(300),
        label = "orb_accent"
    )

    val orbDescription = stringResource(R.string.cd_aria_orb)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(orbSize)
            .clip(CircleShape)
            .semantics { contentDescription = orbDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val minDim = size.minDimension
            val breathOffset = sin(breathPhase) * (minDim * 0.025f)
            val rmsBoost = when (mode) {
                OrbVisualMode.LISTENING -> smoothRms * (minDim * 0.12f)
                OrbVisualMode.SPEAKING -> (wavePulse - 0.85f) * (minDim * 0.22f)
                else -> 0f
            }

            // Outer ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeAccent.copy(alpha = 0.34f),
                        secondaryColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.5f
                ),
                radius = minDim * 0.5f,
                center = center
            )

            // Outer harmonic ripple ring
            val outerRadius = (minDim * 0.36f) + breathOffset + rmsBoost
            drawCircle(
                color = activeAccent.copy(alpha = if (mode == OrbVisualMode.STANDBY) 0.28f else 0.52f),
                radius = outerRadius,
                center = center,
                style = Stroke(width = minDim * 0.022f)
            )

            // Thinking rotating luminous arc
            if (mode == OrbVisualMode.THINKING) {
                rotate(degrees = spinAngle, pivot = center) {
                    val arcRadius = minDim * 0.34f
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                primaryColor,
                                secondaryColor,
                                Color.Transparent
                            ),
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = 210f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                        size = Size(arcRadius * 2f, arcRadius * 2f),
                        style = Stroke(width = minDim * 0.045f, cap = StrokeCap.Round)
                    )
                }
            }

            // Inner glowing core sphere
            val coreRadius = (minDim * 0.25f) + (rmsBoost * 0.35f)
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        activeAccent.copy(alpha = 0.92f),
                        secondaryColor.copy(alpha = 0.88f)
                    ),
                    start = Offset(center.x - coreRadius, center.y - coreRadius),
                    end = Offset(center.x + coreRadius, center.y + coreRadius)
                ),
                radius = coreRadius,
                center = center
            )
        }

        val icon = when (mode) {
            OrbVisualMode.STANDBY -> Icons.Rounded.Mic
            OrbVisualMode.LISTENING -> Icons.Rounded.GraphicEq
            OrbVisualMode.THINKING -> Icons.Rounded.AutoAwesome
            OrbVisualMode.SPEAKING -> Icons.Rounded.VolumeUp
        }

        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(orbSize * 0.28f)
        )
    }
}
