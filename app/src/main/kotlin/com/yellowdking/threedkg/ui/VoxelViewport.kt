package com.yellowdking.threedkg.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yellowdking.threedkg.render.RenderSceneSnapshot
import com.yellowdking.threedkg.render.VoxelGlSurfaceView

/**
 * Compose wrapper hosting [VoxelGlSurfaceView] with automatic lifecycle resume/pause
 * and snapshot pushing.
 */
@Composable
fun VoxelViewport(
    snapshot: RenderSceneSnapshot,
    onTap: (screenX: Float, screenY: Float, viewportWidthPx: Int, viewportHeightPx: Int) -> Unit,
    onOrbitDelta: (deltaYawRad: Float, deltaPitchRad: Float) -> Unit,
    onPanDelta: (deltaRightPx: Float, deltaUpPx: Float, viewportHeightPx: Int) -> Unit,
    onZoomScale: (scaleFactor: Float) -> Unit,
    modifier: Modifier = Modifier,
    onTryStartPieceDrag: (x: Float, y: Float, w: Int, h: Int) -> Boolean = { _, _, _, _ -> false },
    onPieceDragMove: (x: Float, y: Float, w: Int, h: Int) -> Unit = { _, _, _, _ -> },
    onPieceDragEnd: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnOrbit by rememberUpdatedState(onOrbitDelta)
    val currentOnPan by rememberUpdatedState(onPanDelta)
    val currentOnZoom by rememberUpdatedState(onZoomScale)
    val currentTryStartDrag by rememberUpdatedState(onTryStartPieceDrag)
    val currentDragMove by rememberUpdatedState(onPieceDragMove)
    val currentDragEnd by rememberUpdatedState(onPieceDragEnd)

    val glView = remember(context) {
        VoxelGlSurfaceView(
            context = context,
            onTap = { x, y, w, h -> currentOnTap(x, y, w, h) },
            onOrbitDelta = { yaw, pitch -> currentOnOrbit(yaw, pitch) },
            onPanDelta = { dx, dy, h -> currentOnPan(dx, dy, h) },
            onZoomScale = { scale -> currentOnZoom(scale) },
            onTryStartPieceDrag = { x, y, w, h -> currentTryStartDrag(x, y, w, h) },
            onPieceDragMove = { x, y, w, h -> currentDragMove(x, y, w, h) },
            onPieceDragEnd = { currentDragEnd() },
        )
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.releaseRenderer()
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier,
        update = { view ->
            view.submitSnapshot(snapshot)
        },
    )
}
