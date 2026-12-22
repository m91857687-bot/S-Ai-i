package com.sai.app.core.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance

object ElectricBluePalette {
    val CyanGlow = Color(0xFF00E5FF)
    val ElectricBlue = Color(0xFF0095FF)
    val DeepBlue = Color(0xFF2962FF)
    val LightModeAccent = Color(0xFF006BE6)
    val SuccessGreenDark = Color(0xFF22C55E)
    val SuccessGreenLight = Color(0xFF0E8A44)

    @Composable
    fun adaptiveAccent(): Color {
        val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        return if (isLight) LightModeAccent else CyanGlow
    }

    @Composable
    fun adaptivePrimary(): Color {
        val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        return if (isLight) LightModeAccent else ElectricBlue
    }

    @Composable
    fun adaptiveSuccess(): Color {
        val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        return if (isLight) SuccessGreenLight else SuccessGreenDark
    }
}

@Composable
fun Modifier.interactivePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.965f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "interactive_press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Adds a layered luminous electric-blue glowing outline and crisp gradient border
 * around ChatGPT-style composer inputs and message containers.
 */
@Composable
fun Modifier.electricBlueGlowBorder(
    cornerRadius: Dp = 24.dp,
    borderWidth: Dp = 1.5.dp,
    glowIntensity: Float = 1f,
    animated: Boolean = true
): Modifier = composed {
    val pulse = if (animated) {
        val transition = rememberInfiniteTransition(label = "electric_blue_glow")
        val value by transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glow_pulse"
        )
        value
    } else {
        0.85f
    }

    val effectiveIntensity = (glowIntensity * pulse).coerceIn(0f, 1.2f)
    val glowBrush = Brush.linearGradient(
        colors = listOf(
            ElectricBluePalette.CyanGlow.copy(alpha = 0.95f * effectiveIntensity.coerceAtMost(1f)),
            ElectricBluePalette.ElectricBlue,
            ElectricBluePalette.DeepBlue,
            ElectricBluePalette.CyanGlow.copy(alpha = 0.9f * effectiveIntensity.coerceAtMost(1f))
        )
    )

    this
        .drawBehind {
            val radiusPx = cornerRadius.toPx()
            val layers = listOf(
                11.dp.toPx() to (0.10f * effectiveIntensity),
                6.dp.toPx() to (0.18f * effectiveIntensity),
                3.dp.toPx() to (0.30f * effectiveIntensity)
            )
            layers.forEach { (spread, alpha) ->
                val halfSpread = spread / 2f
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            ElectricBluePalette.CyanGlow.copy(alpha = alpha),
                            ElectricBluePalette.ElectricBlue.copy(alpha = alpha),
                            ElectricBluePalette.DeepBlue.copy(alpha = alpha)
                        )
                    ),
                    topLeft = Offset(-halfSpread, -halfSpread),
                    size = Size(size.width + spread, size.height + spread),
                    cornerRadius = CornerRadius(radiusPx + halfSpread, radiusPx + halfSpread),
                    style = Stroke(width = spread)
                )
            }
        }
        .border(
            width = borderWidth,
            brush = glowBrush,
            shape = RoundedCornerShape(cornerRadius)
        )
}
