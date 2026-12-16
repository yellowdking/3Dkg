package com.yellowdking.threedkg.core.sandbox

import com.yellowdking.threedkg.core.camera.CameraPreset
import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.camera.ProjectionMode
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import com.yellowdking.threedkg.core.picking.VoxelRaycaster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MagneticDragMathTest {
    @Test
    fun beginAndUpdateDragSnapsToExactIntegerGridStepsInOrthoAndPerspective() {
        val piece = AssemblyPiece(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(LocalVoxel(Vec3i.ZERO, BlockTone.WHITE, "A")),
            worldOffset = Vec3i(0, 0, 0),
        )
        val width = 1080f
        val height = 1920f
        val aspect = width / height

        val cameras = listOf(
            OrbitCameraState(
                target = Vec3f.ZERO,
                projectionMode = ProjectionMode.ORTHOGRAPHIC,
            ).withPreset(CameraPreset.FRONT, newTarget = Vec3f.ZERO),
            OrbitCameraState(
                target = Vec3f.ZERO,
                projectionMode = ProjectionMode.PERSPECTIVE,
            ).withPreset(CameraPreset.FRONT, newTarget = Vec3f.ZERO),
        )

        for (cam in cameras) {
            val view = cam.viewMatrix()
            val proj = cam.projMatrix(aspect)
            val vp = proj * view

            // Click dead center on (0, 0, 0.5)
            val startNdc = vp.transformPoint(Vec3f(0f, 0f, 0.5f))
            val startScreenX = (startNdc.x + 1f) * 0.5f * width
            val startScreenY = (1f - startNdc.y) * 0.5f * height
            val downRay = VoxelRaycaster.unprojectScreenRay(
                startScreenX,
                startScreenY,
                width,
                height,
                view,
                proj,
            )!!

            val session = MagneticDragMath.beginDrag(piece, downRay, view)
            assertNotNull(session)

            // Drag to world (2.0, 1.0, 0.5) on the front plane
            val endNdc = vp.transformPoint(Vec3f(2.0f, 1.0f, 0.5f))
            val endScreenX = (endNdc.x + 1f) * 0.5f * width
            val endScreenY = (1f - endNdc.y) * 0.5f * height
            val moveRay = VoxelRaycaster.unprojectScreenRay(
                endScreenX,
                endScreenY,
                width,
                height,
                view,
                proj,
            )!!

            val update = MagneticDragMath.updateDrag(session!!, moveRay)
            assertNotNull(update)
            assertEquals(Vec3i(2, 1, 0), update!!.stepDelta)
            assertEquals(Vec3i(2, 1, 0), update.session.lastGridDelta)

            // Missing the piece returns null so camera orbits instead
            val missNdc = vp.transformPoint(Vec3f(5f, 5f, 0.5f))
            val missRay = VoxelRaycaster.unprojectScreenRay(
                (missNdc.x + 1f) * 0.5f * width,
                (1f - missNdc.y) * 0.5f * height,
                width,
                height,
                view,
                proj,
            )!!
            assertNull(MagneticDragMath.beginDrag(piece, missRay, view))
        }
    }
}
