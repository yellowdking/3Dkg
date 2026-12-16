package com.yellowdking.threedkg

import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.editor.EditorEngine
import com.yellowdking.threedkg.core.editor.EditorState
import com.yellowdking.threedkg.core.math.DiscreteRotation
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.picking.Ray3f
import com.yellowdking.threedkg.render.RenderSceneSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSmokeTest {
    @Test
    fun coreEngineAndEditorSnapshotAreWired() {
        assertEquals(24, DiscreteRotation.ALL_24.size)

        val editor = EditorState(gridSize = 4)
        val result = EditorEngine.handleRayTap(
            editor,
            Ray3f(Vec3f(1.2f, 5f, 2.2f), Vec3f(0f, -1f, 0f)),
        )
        assertTrue(result.mutated)

        val snapshot = RenderSceneSnapshot(
            pieces = listOf(result.state.activeSlot.toAssemblyPiece()),
            selectedPieceIds = setOf(result.state.activeSlotId),
            camera = OrbitCameraState(target = result.state.gridCenter),
            gridSize = result.state.gridSize,
            sliceMaxLayer = 2,
        )
        assertEquals(2, snapshot.sliceMaxLayer)
        assertEquals(4, snapshot.gridSize)
    }
}
