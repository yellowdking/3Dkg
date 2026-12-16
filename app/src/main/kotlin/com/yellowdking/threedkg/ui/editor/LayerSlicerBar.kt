package com.yellowdking.threedkg.ui.editor

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Right-edge vertical Layer Slicer supporting both direct tap and smooth vertical scrubbing.
 * Top slot is `全部` (`null`), followed by layers `gridSize downTo 1`.
 */
@Composable
fun LayerSlicerBar(
    gridSize: Int,
    sliceMaxLayer: Int?,
    onSliceChanged: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val currentOnSliceChanged by rememberUpdatedState(onSliceChanged)
    val currentSlice by rememberUpdatedState(sliceMaxLayer)

    // Ordered top-to-bottom: null ("全部"), gridSize, ..., 1
    val options = remember(gridSize) {
        buildList<Int?> {
            add(null)
            for (layer in gridSize downTo 1) add(layer)
        }
    }
    var barHeightPx by remember { mutableIntStateOf(1) }

    fun selectFromOffsetY(offsetY: Float) {
        val h = barHeightPx.coerceAtLeast(1).toFloat()
        val frac = (offsetY / h).coerceIn(0f, 0.9999f)
        val index = (frac * options.size).toInt().coerceIn(0, options.lastIndex)
        val target = options[index]
        if (target != currentSlice) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            currentOnSliceChanged(target)
        }
    }

    Surface(
        modifier = modifier
            .systemGestureExclusion()
            .onSizeChanged { barHeightPx = it.height }
            .pointerInput(options) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    selectFromOffsetY(change.position.y)
                }
            },
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF2FFFFFF),
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (item in options) {
                val selected = sliceMaxLayer == item
                val label = item?.toString() ?: "全部"
                Box(
                    modifier = Modifier
                        .widthIn(min = 38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) Color(0xFF2563EB) else Color.Transparent,
                        )
                        .clickable {
                            if (sliceMaxLayer != item) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSliceChanged(item)
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) Color.White else Color(0xFF374151),
                    )
                }
            }
        }
    }
}
