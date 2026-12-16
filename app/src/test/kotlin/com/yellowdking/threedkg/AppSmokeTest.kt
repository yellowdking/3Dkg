package com.yellowdking.threedkg

import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.editor.EditorEngine
import com.yellowdking.threedkg.core.editor.EditorState
import com.yellowdking.threedkg.core.math.DiscreteRotation
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.picking.Ray3f
import com.yellowdking.threedkg.core.sandbox.SandboxEngine
import com.yellowdking.threedkg.render.RenderSceneSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSmokeTest {
    @Test
    fun coreEngineEditorAndSandboxSnapshotsAreWired() {
        assertEquals(24, DiscreteRotation.ALL_24.size)

        val editor = EditorState(gridSize = 4)
        val result = EditorEngine.handleRayTap(
            editor,
            Ray3f(Vec3f(1.2f, 5f, 2.2f), Vec3f(0f, -1f, 0f)),
        )
        assertTrue(result.mutated)

        val sandbox = SandboxEngine.loadDemoScene()
        val snapshot = RenderSceneSnapshot(
            pieces = sandbox.pieces,
            selectedPieceIds = sandbox.selectedPieceIds,
            camera = OrbitCameraState(target = sandbox.sceneCenter()),
            gridSize = result.state.gridSize,
            overlapCells = sandbox.overlapReport.overlappingCells.keys,
            xrayFocusedPieceId = sandbox.xrayFocusedPieceId,
            explodeFactor = 0.25f,
            showReferenceCage = false,
        )
        assertEquals(3, snapshot.pieces.size)
        assertEquals(0.25f, snapshot.explodeFactor, 1e-5f)
    }
}
