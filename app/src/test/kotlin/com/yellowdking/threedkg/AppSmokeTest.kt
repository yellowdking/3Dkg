package com.yellowdking.threedkg

import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.camera.ProjectionMode
import com.yellowdking.threedkg.core.math.DiscreteRotation
import com.yellowdking.threedkg.core.math.ScreenFlipDirection
import com.yellowdking.threedkg.core.math.ViewAxisMapper
import com.yellowdking.threedkg.core.scene.DemoScenes
import com.yellowdking.threedkg.render.RenderSceneSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppSmokeTest {
    @Test
    fun coreEngineAndRenderSnapshotAreWired() {
        assertEquals(24, DiscreteRotation.ALL_24.size)
        val pieces = DemoScenes.createPhase2ShowcaseScene()
        val camera = OrbitCameraState()
        val snapshot = RenderSceneSnapshot(
            pieces = pieces,
            selectedPieceIds = setOf(pieces.first().id),
            camera = camera,
            subtleTintEnabled = false,
        )
        assertEquals(ProjectionMode.ORTHOGRAPHIC, snapshot.camera.projectionMode)
        assertFalse(snapshot.subtleTintEnabled)

        val axis = ViewAxisMapper.worldRotationAxisForFlip(
            camera.viewMatrix(),
            ScreenFlipDirection.TILT_RIGHT,
        )
        val rotated = pieces.first().rotatedAroundWorldPivot(axis)
        assertEquals(pieces.first().voxels.size, rotated.voxels.size)
    }
}
