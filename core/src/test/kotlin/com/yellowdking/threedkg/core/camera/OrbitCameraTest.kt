package com.yellowdking.threedkg.core.camera

import com.yellowdking.threedkg.core.math.CameraWorldBasis
import com.yellowdking.threedkg.core.math.SignedAxis
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.ViewAxisMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

class OrbitCameraTest {
    @Test
    fun allPresetsProduceValidInvertibleViewMatricesAndMatchViewAxisMapper() {
        val base = OrbitCameraState()
        for (preset in CameraPreset.entries) {
            val cam = base.withPreset(preset)
            val view = cam.viewMatrix()
            val inv = view.invert()
            assertNotNull("Preset $preset view matrix must be invertible", inv)
            for (v in view.copyValues()) {
                assertTrue("Preset $preset contains NaN/Infinite", v.isFinite())
            }
            val basis = ViewAxisMapper.resolveBasis(view)
            assertEquals(basis.back.unit, basis.right.unit.cross(basis.up.unit))
        }

        val topBasis = ViewAxisMapper.resolveBasis(base.withPreset(CameraPreset.TOP).viewMatrix())
        assertEquals(
            CameraWorldBasis(SignedAxis.POS_X, SignedAxis.NEG_Z, SignedAxis.POS_Y),
            topBasis,
        )

        val frontBasis = ViewAxisMapper.resolveBasis(base.withPreset(CameraPreset.FRONT).viewMatrix())
        assertEquals(
            CameraWorldBasis(SignedAxis.POS_X, SignedAxis.POS_Y, SignedAxis.POS_Z),
            frontBasis,
        )
    }

    @Test
    fun orthoAndPerspectiveMatchApparentTargetSpan() {
        val aspect = 1080f / 1920f
        val orthoCam = OrbitCameraState(projectionMode = ProjectionMode.ORTHOGRAPHIC)
        val perspCam = orthoCam.toggleProjection()
        assertEquals(ProjectionMode.PERSPECTIVE, perspCam.projectionMode)

        val orthoProj = orthoCam.projMatrix(aspect) * orthoCam.viewMatrix()
        val perspProj = perspCam.projMatrix(aspect) * perspCam.viewMatrix()

        val pTop = orthoCam.target + orthoCam.cameraUp() * orthoCam.orthoHalfHeight
        val ndcOrtho = orthoProj.transformPoint(pTop)
        val ndcPersp = perspProj.transformPoint(pTop)

        assertEquals(1.0f, ndcOrtho.y, 1e-3f)
        assertTrue(
            "Perspective apparent height should closely match orthographic span",
            abs(ndcPersp.y - ndcOrtho.y) < 0.1f,
        )
    }

    @Test
    fun orbitZoomAndPanRespectClamps() {
        val cam = OrbitCameraState()
        val pitchedUp = cam.orbitBy(deltaYawRadians = 0.5f, deltaPitchRadians = 10f)
        assertEquals((PI * 0.5).toFloat(), pitchedUp.pitchRadians, 1e-5f)

        val zoomedIn = cam.zoomBy(100f)
        assertEquals(1.4f, zoomedIn.orthoHalfHeight, 1e-5f)

        val zoomedOut = cam.zoomBy(0.01f)
        assertEquals(16.0f, zoomedOut.orthoHalfHeight, 1e-5f)

        val panned = OrbitCameraState().withPreset(CameraPreset.FRONT).panByWorldScreenDelta(1f, 2f)
        assertEquals(cam.target.x - 1f, panned.target.x, 1e-4f)
        assertEquals(cam.target.y + 2f, panned.target.y, 1e-4f)
        assertEquals(cam.target.z, panned.target.z, 1e-4f)
    }
}
