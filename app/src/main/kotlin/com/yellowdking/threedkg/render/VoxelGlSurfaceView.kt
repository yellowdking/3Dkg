package com.yellowdking.threedkg.render

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import kotlin.math.PI
import kotlin.math.hypot

/**
 * OpenGL ES 3.0 `GLSurfaceView` with on-demand dirty/continuous render mode switching,
 * tap vs. orbit-drag vs. selected-piece magnetic drag disambiguation, and 2-finger pinch-zoom/pan.
 */
@SuppressLint("ViewConstructor")
class VoxelGlSurfaceView(
    context: Context,
    private val onTap: (screenX: Float, screenY: Float, viewportWidthPx: Int, viewportHeightPx: Int) -> Unit,
    private val onOrbitDelta: (deltaYawRad: Float, deltaPitchRad: Float) -> Unit,
    private val onPanDelta: (deltaRightPx: Float, deltaUpPx: Float, viewportHeightPx: Int) -> Unit,
    private val onZoomScale: (scaleFactor: Float) -> Unit,
    private val onTryStartPieceDrag: (x: Float, y: Float, w: Int, h: Int) -> Boolean = { _, _, _, _ -> false },
    private val onPieceDragMove: (x: Float, y: Float, w: Int, h: Int) -> Unit = { _, _, _, _ -> },
    private val onPieceDragEnd: () -> Unit = {},
) : GLSurfaceView(context) {

    private val renderer: VoxelGlRenderer
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private var activePointerCount = 0
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var isOrbitDragging = false
    private var isPieceDragCandidate = false
    private var isPieceDragging = false
    private var hadMultiTouch = false
    private var isTouchActive = false
    private var isRendererContinuous = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor
                if (factor.isFinite() && factor > 0.05f) {
                    onZoomScale(factor)
                }
                return true
            }
        },
    )

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true

        val density = context.resources.displayMetrics.density
        renderer = VoxelGlRenderer(
            density = density,
            onAnimationStateChanged = { continuous ->
                post {
                    isRendererContinuous = continuous
                    syncRenderMode()
                }
            },
        )
        setRenderer(renderer)
        syncRenderMode()
    }

    private fun syncRenderMode() {
        val target = if (isTouchActive || isRendererContinuous) {
            RENDERMODE_CONTINUOUSLY
        } else {
            RENDERMODE_WHEN_DIRTY
        }
        if (renderMode != target) {
            renderMode = target
        }
    }

    override fun onPause() {
        isTouchActive = false
        syncRenderMode()
        super.onPause()
    }

    fun submitSnapshot(snapshot: RenderSceneSnapshot) {
        renderer.updateSnapshot(snapshot)
        requestRender()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isTouchActive = true
                syncRenderMode()
                activePointerCount = 1
                lastX = event.x
                lastY = event.y
                downX = event.x
                downY = event.y
                downTimeMs = event.eventTime
                isOrbitDragging = false
                isPieceDragging = false
                hadMultiTouch = false
                isPieceDragCandidate = width > 0 && height > 0 &&
                    onTryStartPieceDrag(event.x, event.y, width, height)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (isPieceDragging) {
                    onPieceDragEnd()
                    isPieceDragging = false
                }
                isPieceDragCandidate = false
                activePointerCount = event.pointerCount
                hadMultiTouch = true
                isOrbitDragging = false
                lastX = centroidX(event)
                lastY = centroidY(event)
            }

            MotionEvent.ACTION_MOVE -> {
                val count = event.pointerCount
                if (count != activePointerCount) {
                    activePointerCount = count
                    lastX = centroidX(event)
                    lastY = centroidY(event)
                    return true
                }

                val cx = centroidX(event)
                val cy = centroidY(event)
                val dx = cx - lastX
                val dy = cy - lastY

                if (count == 1 && !scaleDetector.isInProgress && !hadMultiTouch) {
                    if (!isOrbitDragging && !isPieceDragging) {
                        val travel = hypot(cx - downX, cy - downY)
                        if (travel >= touchSlopPx) {
                            if (isPieceDragCandidate) {
                                isPieceDragging = true
                                onPieceDragMove(cx, cy, width, height)
                            } else {
                                isOrbitDragging = true
                            }
                            lastX = cx
                            lastY = cy
                        }
                        return true
                    }

                    lastX = cx
                    lastY = cy
                    if (isPieceDragging) {
                        onPieceDragMove(cx, cy, width, height)
                    } else {
                        val minDim = width.coerceAtMost(height).coerceAtLeast(1).toFloat()
                        val sensitivity = (PI * 1.35 / minDim).toFloat()
                        onOrbitDelta(-dx * sensitivity, dy * sensitivity)
                    }
                } else if (count >= 2) {
                    lastX = cx
                    lastY = cy
                    onPanDelta(dx, -dy, height.coerceAtLeast(1))
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val remaining = event.pointerCount - 1
                activePointerCount = remaining
                if (remaining > 0) {
                    val upIdx = event.actionIndex
                    var sx = 0f
                    var sy = 0f
                    for (i in 0 until event.pointerCount) {
                        if (i == upIdx) continue
                        sx += event.getX(i)
                        sy += event.getY(i)
                    }
                    lastX = sx / remaining
                    lastY = sy / remaining
                }
            }

            MotionEvent.ACTION_UP -> {
                if (isPieceDragging) {
                    onPieceDragEnd()
                } else {
                    if (isPieceDragCandidate) {
                        onPieceDragEnd()
                    }
                    val isTap = !hadMultiTouch &&
                        !isOrbitDragging &&
                        (event.eventTime - downTimeMs) < TAP_MAX_DURATION_MS &&
                        hypot(event.x - downX, event.y - downY) < touchSlopPx
                    if (isTap && width > 0 && height > 0) {
                        onTap(event.x, event.y, width, height)
                    }
                }
                activePointerCount = 0
                isOrbitDragging = false
                isPieceDragCandidate = false
                isPieceDragging = false
                hadMultiTouch = false
                isTouchActive = false
                syncRenderMode()
            }

            MotionEvent.ACTION_CANCEL -> {
                if (isPieceDragging || isPieceDragCandidate) {
                    onPieceDragEnd()
                }
                activePointerCount = 0
                isOrbitDragging = false
                isPieceDragCandidate = false
                isPieceDragging = false
                hadMultiTouch = false
                isTouchActive = false
                syncRenderMode()
            }
        }
        return true
    }

    fun releaseRenderer() {
        queueEvent {
            renderer.release()
        }
    }

    private fun centroidX(e: MotionEvent): Float {
        var sum = 0f
        for (i in 0 until e.pointerCount) sum += e.getX(i)
        return sum / e.pointerCount.coerceAtLeast(1)
    }

    private fun centroidY(e: MotionEvent): Float {
        var sum = 0f
        for (i in 0 until e.pointerCount) sum += e.getY(i)
        return sum / e.pointerCount.coerceAtLeast(1)
    }

    companion object {
        private const val TAP_MAX_DURATION_MS = 350L
    }
}
