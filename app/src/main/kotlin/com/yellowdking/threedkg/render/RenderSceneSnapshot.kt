package com.yellowdking.threedkg.render

import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.scene.DemoScenes

/**
 * Immutable render-layer snapshot pushed from UI/state into the GL renderer thread.
 */
data class RenderSceneSnapshot(
    val pieces: List<AssemblyPiece> = emptyList(),
    val selectedPieceIds: Set<String> = emptySet(),
    val camera: OrbitCameraState = OrbitCameraState(),
    val gridSize: Int = DemoScenes.DEFAULT_GRID_SIZE,
    val subtleTintEnabled: Boolean = false,
    val explodeFactor: Float = 0f,
    val sliceMaxLayer: Int? = null,
    val overlapCells: Set<Vec3i> = emptySet(),
    val xrayFocusedPieceId: String? = null,
    val showReferenceCage: Boolean = true,
)
