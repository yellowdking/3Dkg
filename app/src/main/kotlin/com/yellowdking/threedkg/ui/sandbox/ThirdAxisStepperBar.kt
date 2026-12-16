package com.yellowdking.threedkg.ui.sandbox

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Right-edge 3rd-axis vertical step slider for moving the selected piece along the camera
 * depth axis (1 integer grid step per scrub tick, with haptic feedback).
 */
@Composable
fun ThirdAxisStepperBar(
    axisLabel: String,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val stepThresholdPx = remember(density) { with(density) { 24.dp.toPx() } }
    val currentOnStep by rememberUpdatedState(onStep)
    var accumulatedDy by remember { mutableFloatStateOf(0f) }

    Surface(
        modifier = modifier.systemGestureExclusion(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF2FFFFFF),
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF3F4F6))
                    .clickable {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        currentOnStep(1)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+1",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF111827),
                )
            }

            Box(
                modifier = Modifier
                    .widthIn(min = 38.dp)
                    .height(84.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFEFF6FF))
                    .pointerInput(stepThresholdPx) {
                        detectVerticalDragGestures(
                            onDragStart = { accumulatedDy = 0f },
                            onDragEnd = { accumulatedDy = 0f },
                            onDragCancel = { accumulatedDy = 0f },
                        ) { change, dragAmount ->
                            change.consume()
                            accumulatedDy -= dragAmount
                            while (accumulatedDy >= stepThresholdPx) {
                                accumulatedDy -= stepThresholdPx
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                currentOnStep(1)
                            }
                            while (accumulatedDy <= -stepThresholdPx) {
                                accumulatedDy += stepThresholdPx
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                currentOnStep(-1)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = axisLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF2563EB),
                    fontWeight = FontWeight.Medium,
                )
            }

            Box(
                modifier = Modifier
                    .widthIn(min = 38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF3F4F6))
                    .clickable {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        currentOnStep(-1)
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "-1",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF111827),
                )
            }
        }
    }
}
