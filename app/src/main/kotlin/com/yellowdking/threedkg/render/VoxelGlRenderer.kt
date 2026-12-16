package com.yellowdking.threedkg.render

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.OptionPalette
import com.yellowdking.threedkg.core.render.PoseInterpolator
import com.yellowdking.threedkg.core.scene.ExplodedLayout
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sin

/**
 * Two-pass OpenGL ES 3.0 renderer:
 * - Pass 1a: Offscreen MRT (solid instanced cubes into `ColorTexture` & `IdTexture`)
 * - Pass 1b: Floor grid, slice wireframes, ghost X-ray cubes, and pulsing overlap boxes (`ColorTexture` only)
 * - Pass 2: Fullscreen Euclidean ID-jump concave silhouette outline & selection glow
 */
internal class VoxelGlRenderer(
    private val density: Float,
    private val onAnimationStateChanged: (Boolean) -> Unit,
) : GLSurfaceView.Renderer {

    @Volatile
    private var latestSnapshot = RenderSceneSnapshot()

    @Volatile
    private var snapshotDirty = true

    private val interpolator = PoseInterpolator()
    private var startTimeNanos = 0L
    private var lastFrameNanos = 0L
    private var lastReportedContinuous = false
    private var wasIdle = true

    private var viewportWidth = 1
    private var viewportHeight = 1

    private var voxelProgram = 0
    private var lineProgram = 0
    private var outlineProgram = 0
    private var fullscreenVaoId = 0

    // Cached uniform locations
    private var uVoxelViewProj = -1
    private var uVoxelSubtleTint = -1
    private var uVoxelEdgeWidthPx = -1
    private var uVoxelAlpha = -1
    private var uLineViewProj = -1
    private var uOutlineColorTex = -1
    private var uOutlineIdTex = -1
    private var uOutlineTexSize = -1
    private var uOutlineColors = -1
    private var uOutlineOuterPx = -1
    private var uOutlineSelectedOuterPx = -1
    private var uOutlineInnerPx = -1
    private var uOutlineGlowPx = -1

    private var solidCubeMesh: InstancedCubeMesh? = null
    private var ghostCubeMesh: InstancedCubeMesh? = null
    private var gridMesh: ReferenceGridMesh? = null
    private var sliceOverlayMesh: SliceOverlayMesh? = null
    private var overlapBoxMesh: OverlapBoxMesh? = null
    private val mrtFbo = OffscreenMrtFbo()
    private val slicedAwayScratch = ArrayList<Vec3i>()

    private val optionColorPaletteFlat: FloatArray = FloatArray(16 * 3).apply {
        for (i in 0 until 16) {
            val rgb = OptionPalette.rgbFloatsForColorId(i)
            this[i * 3] = rgb[0]
            this[i * 3 + 1] = rgb[1]
            this[i * 3 + 2] = rgb[2]
        }
    }

    private val clearBgColor = floatArrayOf(0.953f, 0.961f, 0.973f, 1.0f)
    private val clearZeroId = floatArrayOf(0.0f, 0.0f, 0.0f, 0.0f)
    private val mrtAttachments = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_COLOR_ATTACHMENT1)
    private val colorOnlyAttachment = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0)

    fun updateSnapshot(snapshot: RenderSceneSnapshot) {
        latestSnapshot = snapshot
        snapshotDirty = true
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        voxelProgram = GlUtils.linkProgram(
            VoxelShaders.VOXEL_INSTANCED_VERT,
            VoxelShaders.VOXEL_INSTANCED_FRAG,
        )
        lineProgram = GlUtils.linkProgram(
            VoxelShaders.LINE_VERT,
            VoxelShaders.LINE_FRAG,
        )
        outlineProgram = GlUtils.linkProgram(
            VoxelShaders.OUTLINE_COMPOSITE_VERT,
            VoxelShaders.OUTLINE_COMPOSITE_FRAG,
        )

        uVoxelViewProj = GLES30.glGetUniformLocation(voxelProgram, "uViewProj")
        uVoxelSubtleTint = GLES30.glGetUniformLocation(voxelProgram, "uSubtleTint")
        uVoxelEdgeWidthPx = GLES30.glGetUniformLocation(voxelProgram, "uEdgeWidthPx")
        uVoxelAlpha = GLES30.glGetUniformLocation(voxelProgram, "uAlpha")

        uLineViewProj = GLES30.glGetUniformLocation(lineProgram, "uViewProj")

        uOutlineColorTex = GLES30.glGetUniformLocation(outlineProgram, "uColorTex")
        uOutlineIdTex = GLES30.glGetUniformLocation(outlineProgram, "uIdTex")
        uOutlineTexSize = GLES30.glGetUniformLocation(outlineProgram, "uTexSize")
        uOutlineColors = GLES30.glGetUniformLocation(outlineProgram, "uOptionColors")
        uOutlineOuterPx = GLES30.glGetUniformLocation(outlineProgram, "uOuterPx")
        uOutlineSelectedOuterPx = GLES30.glGetUniformLocation(outlineProgram, "uSelectedOuterPx")
        uOutlineInnerPx = GLES30.glGetUniformLocation(outlineProgram, "uInnerPx")
        uOutlineGlowPx = GLES30.glGetUniformLocation(outlineProgram, "uGlowPx")

        val vaos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        fullscreenVaoId = vaos[0]

        solidCubeMesh = InstancedCubeMesh()
        ghostCubeMesh = InstancedCubeMesh()
        gridMesh = ReferenceGridMesh()
        sliceOverlayMesh = SliceOverlayMesh()
        overlapBoxMesh = OverlapBoxMesh()
        startTimeNanos = System.nanoTime()
        lastFrameNanos = startTimeNanos
        snapshotDirty = true

        GlUtils.drainGlErrors("onSurfaceCreated")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        mrtFbo.ensureSize(viewportWidth, viewportHeight)
        GlUtils.drainGlErrors("onSurfaceChanged")
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNanos = System.nanoTime()
        val rawDtSeconds = if (lastFrameNanos == 0L) {
            0f
        } else {
            ((nowNanos - lastFrameNanos) / 1_000_000_000.0).toFloat()
        }
        lastFrameNanos = nowNanos

        val snapshot = latestSnapshot
        var wokeFromIdle = false
        if (snapshotDirty) {
            snapshotDirty = false
            wokeFromIdle = wasIdle
            val explodedOffsets = ExplodedLayout.computeRenderOffsets(
                pieces = snapshot.pieces,
                explodeFactor = snapshot.explodeFactor,
            )
            interpolator.syncTargets(snapshot.pieces, explodedOffsets)
        }

        val dtSeconds = if (wokeFromIdle) 0f else rawDtSeconds.coerceIn(0f, 0.033f)
        val isAnimating = interpolator.advance(dtSeconds)
        val hasOverlapPulse = snapshot.overlapCells.isNotEmpty()
        val needsContinuous = isAnimating || hasOverlapPulse
        wasIdle = !needsContinuous
        if (needsContinuous != lastReportedContinuous) {
            lastReportedContinuous = needsContinuous
            onAnimationStateChanged(needsContinuous)
        }

        mrtFbo.ensureSize(viewportWidth, viewportHeight)
        val solidMesh = solidCubeMesh ?: return
        val ghostMesh = ghostCubeMesh ?: return
        val grid = gridMesh ?: return
        val sliceOverlay = sliceOverlayMesh ?: return
        val overlapMesh = overlapBoxMesh ?: return

        val visiblePieces = snapshot.pieces.filter { it.visible && it.voxels.isNotEmpty() }
        val xrayFocusId = snapshot.xrayFocusedPieceId?.takeIf { id ->
            visiblePieces.any { it.id == id }
        }
        val maxLayer = snapshot.sliceMaxLayer
        slicedAwayScratch.clear()

        val solidPieces = if (xrayFocusId == null) {
            visiblePieces
        } else {
            visiblePieces.filter { it.id == xrayFocusId }
        }
        val ghostPieces = if (xrayFocusId == null) {
            emptyList()
        } else {
            visiblePieces.filter { it.id != xrayFocusId }
        }

        val solidCount = countRenderableVoxels(solidPieces, maxLayer, collectSliced = slicedAwayScratch)
        packPieceInstances(solidMesh, solidCount, solidPieces, visiblePieces, snapshot.selectedPieceIds, maxLayer)

        val ghostCount = if (ghostPieces.isEmpty()) 0 else countRenderableVoxels(ghostPieces, maxLayer, null)
        packPieceInstances(ghostMesh, ghostCount, ghostPieces, visiblePieces, snapshot.selectedPieceIds, maxLayer)

        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        val viewProj = (snapshot.camera.projMatrix(aspect) * snapshot.camera.viewMatrix()).copyValues()

        // --- Pass 1: Offscreen MRT ---
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, mrtFbo.fboId)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
        GLES30.glDrawBuffers(2, mrtAttachments, 0)

        GLES30.glClearBufferfv(GLES30.GL_COLOR, 0, clearBgColor, 0)
        GLES30.glClearBufferfv(GLES30.GL_COLOR, 1, clearZeroId, 0)
        GLES30.glDepthMask(true)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        // Pass 1a: Solid instanced voxels into ColorTexture + IdTexture
        GLES30.glUseProgram(voxelProgram)
        GLES30.glUniformMatrix4fv(uVoxelViewProj, 1, false, viewProj, 0)
        GLES30.glUniform1i(uVoxelSubtleTint, if (snapshot.subtleTintEnabled) 1 else 0)
        GLES30.glUniform1f(uVoxelEdgeWidthPx, (1.15f * density).coerceIn(1.1f, 3.6f))
        GLES30.glUniform1f(uVoxelAlpha, 1.0f)
        solidMesh.drawAll()

        // Pass 1b: ColorTexture-only overlays (grid, slice wireframes, X-ray translucent pieces, overlap pulse)
        grid.ensureGridSize(snapshot.gridSize, snapshot.showReferenceCage)
        sliceOverlay.update(snapshot.gridSize, maxLayer, slicedAwayScratch)
        val elapsedSec = ((nowNanos - startTimeNanos) / 1_000_000_000.0).toFloat()
        val pulse01 = 0.5f + 0.5f * sin(elapsedSec * 5.2f)
        overlapMesh.update(snapshot.overlapCells, pulse01)

        GLES30.glDrawBuffers(1, colorOnlyAttachment, 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        if (ghostCount > 0) {
            GLES30.glUniform1f(uVoxelAlpha, 0.22f)
            ghostMesh.drawAll()
        }

        GLES30.glUseProgram(lineProgram)
        GLES30.glUniformMatrix4fv(uLineViewProj, 1, false, viewProj, 0)
        grid.draw()
        sliceOverlay.draw()
        overlapMesh.draw()

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)

        // --- Pass 2: Fullscreen Silhouette Composite ---
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        GLES30.glUseProgram(outlineProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mrtFbo.colorTextureId)
        GLES30.glUniform1i(uOutlineColorTex, 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mrtFbo.idTextureId)
        GLES30.glUniform1i(uOutlineIdTex, 1)

        GLES30.glUniform2i(uOutlineTexSize, viewportWidth, viewportHeight)
        GLES30.glUniform3fv(uOutlineColors, 16, optionColorPaletteFlat, 0)
        GLES30.glUniform1f(uOutlineOuterPx, (1.55f * density).coerceIn(1.5f, 4.8f))
        GLES30.glUniform1f(uOutlineSelectedOuterPx, (2.45f * density).coerceIn(2.4f, 6.8f))
        GLES30.glUniform1f(uOutlineInnerPx, (0.80f * density).coerceIn(0.8f, 2.5f))
        GLES30.glUniform1f(uOutlineGlowPx, (2.60f * density).coerceIn(2.0f, 5.5f))

        GLES30.glBindVertexArray(fullscreenVaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)

        GlUtils.drainGlErrors("onDrawFrame")
    }

    private fun countRenderableVoxels(
        pieces: List<AssemblyPiece>,
        maxLayer: Int?,
        collectSliced: MutableList<Vec3i>?,
    ): Int {
        var count = 0
        for (piece in pieces) {
            if (maxLayer == null) {
                count += piece.voxels.size
            } else {
                for (voxel in piece.voxels) {
                    val worldPos = piece.worldOffset + piece.rotation.rotate(voxel.localPos)
                    if (worldPos.y < maxLayer) {
                        count++
                    } else {
                        collectSliced?.add(worldPos)
                    }
                }
            }
        }
        return count
    }

    private fun packPieceInstances(
        mesh: InstancedCubeMesh,
        instanceCount: Int,
        subset: List<AssemblyPiece>,
        allVisible: List<AssemblyPiece>,
        selectedIds: Set<String>,
        maxLayer: Int?,
    ) {
        mesh.updateInstances(instanceCount) { out ->
            var cursor = 0
            for (piece in subset) {
                val pieceIdx = allVisible.indexOfFirst { it.id == piece.id }.coerceAtLeast(0)
                val pose = interpolator.poseOf(piece.id)
                val offset = pose?.offset ?: piece.worldOffset.toVec3f()
                val quat = pose?.rotation ?: piece.rotation.toQuaternion()
                val pieceSlotNorm = ((pieceIdx % 255) + 1) / 255f
                val colorSlotNorm = (Math.floorMod(piece.optionColorId, 16) + 1) / 255f
                val selectedFlag = if (piece.id in selectedIds) 1f else 0f

                for (voxel in piece.voxels) {
                    if (maxLayer != null) {
                        val worldY = (piece.worldOffset + piece.rotation.rotate(voxel.localPos)).y
                        if (worldY >= maxLayer) continue
                    }
                    val edgeRgb = OptionPalette.rgbFloatsForOptionId(
                        originOptionId = voxel.originOptionId,
                        fallbackColorId = piece.optionColorId,
                    )
                    out[cursor++] = offset.x
                    out[cursor++] = offset.y
                    out[cursor++] = offset.z
                    out[cursor++] = quat.x
                    out[cursor++] = quat.y
                    out[cursor++] = quat.z
                    out[cursor++] = quat.w
                    out[cursor++] = voxel.localPos.x.toFloat()
                    out[cursor++] = voxel.localPos.y.toFloat()
                    out[cursor++] = voxel.localPos.z.toFloat()
                    out[cursor++] = edgeRgb[0]
                    out[cursor++] = edgeRgb[1]
                    out[cursor++] = edgeRgb[2]
                    out[cursor++] = if (voxel.tone == BlockTone.DARK) 1f else 0f
                    out[cursor++] = pieceSlotNorm
                    out[cursor++] = colorSlotNorm
                    out[cursor++] = selectedFlag
                }
            }
        }
    }

    fun release() {
        solidCubeMesh?.release()
        solidCubeMesh = null
        ghostCubeMesh?.release()
        ghostCubeMesh = null
        gridMesh?.release()
        gridMesh = null
        sliceOverlayMesh?.release()
        sliceOverlayMesh = null
        overlapBoxMesh?.release()
        overlapBoxMesh = null
        mrtFbo.release()
        if (fullscreenVaoId != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(fullscreenVaoId), 0)
            fullscreenVaoId = 0
        }
        if (voxelProgram != 0) {
            GLES30.glDeleteProgram(voxelProgram)
            voxelProgram = 0
        }
        if (lineProgram != 0) {
            GLES30.glDeleteProgram(lineProgram)
            lineProgram = 0
        }
        if (outlineProgram != 0) {
            GLES30.glDeleteProgram(outlineProgram)
            outlineProgram = 0
        }
    }
}
