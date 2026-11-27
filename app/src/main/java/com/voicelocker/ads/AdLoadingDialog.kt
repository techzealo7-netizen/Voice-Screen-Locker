package com.voicelocker.ads

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Beautiful rotating segmented circular comet loader matching the reference design.
 * Features a thick arc with a solid rounded head and stepped translucent circular lobes tapering down the tail.
 */
@Composable
fun AdLoadingSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    strokeWidth: Dp = 12.dp,
    color: Color = Color(0xFF4C7EFF)
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ad_loader_spin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ad_loader_rotation"
    )

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation }
    ) {
        val sw = strokeWidth.toPx()
        val arcSize = Size(this.size.width - sw, this.size.height - sw)
        val topLeft = Offset(sw / 2f, sw / 2f)

        // Segmented overlapping lobes matching reference:
        // Stepped angles with round stroke caps produce the 3 distinct tapering circular lobes at the tail
        // Lobe 3 (tail): light blue Color(0xFFC4D3FF)
        // Lobe 2: medium-light blue Color(0xFF9CB6FF)
        // Lobe 1: medium-deep blue Color(0xFF82A2FF)
        // Main arc (head): solid vibrant blue Color(0xFF4C7EFF)
        val layers = listOf(
            0f to Color(0xFFC4D3FF),
            19f to Color(0xFF9CB6FF),
            38f to Color(0xFF82A2FF),
            57f to color
        )

        val totalSweep = 180f

        for ((startAngle, layerColor) in layers) {
            val sweep = totalSweep - startAngle
            drawArc(
                color = layerColor,
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Clean full-screen ad loading indicator for Interstitials and App Open Resume ads.
 * Displays only the centered custom circular spinner over the screen (no dialog box, no card, no text)
 * and absorbs touch events so the user cannot perform accidental clicks while the ad loads.
 */
@Composable
fun AdLoadingDialog(
    isVisible: Boolean,
    message: String = "Loading Ad...",
    forceDarkMode: Boolean? = null
) {
    if (!isVisible) return

    Dialog(
        onDismissRequest = { /* Non-dismissable while ad is loading */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.2f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            contentAlignment = Alignment.Center
        ) {
            AdLoadingSpinner(
                size = 64.dp,
                strokeWidth = 12.dp,
                color = Color(0xFF4C7EFF)
            )
        }
    }
}
