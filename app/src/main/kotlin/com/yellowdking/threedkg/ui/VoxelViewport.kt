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
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnOrbit by rememberUpdatedState(onOrbitDelta)
    val currentOnPan by rememberUpdatedState(onPanDelta)
    val currentOnZoom by rememberUpdatedState(onZoomScale)

    val glView = remember(context) {
        VoxelGlSurfaceView(
            context = context,
            onTap = { x, y, w, h -> currentOnTap(x, y, w, h) },
            onOrbitDelta = { yaw, pitch -> currentOnOrbit(yaw, pitch) },
            onPanDelta = { dx, dy, h -> currentOnPan(dx, dy, h) },
            onZoomScale = { scale -> currentOnZoom(scale) },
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
