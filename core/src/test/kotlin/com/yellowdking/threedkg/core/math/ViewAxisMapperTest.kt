package com.yellowdking.threedkg.core.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class ViewAxisMapperTest {
    @Test
    fun canonicalViewsMapToExactCardinalBases() {
        val frontView = Mat4f.lookAt(Vec3f(0f, 0f, 10f), Vec3f.ZERO, Vec3f(0f, 1f, 0f))
        assertEquals(
            CameraWorldBasis(SignedAxis.POS_X, SignedAxis.POS_Y, SignedAxis.POS_Z),
            ViewAxisMapper.resolveBasis(frontView),
        )

        val rightView = Mat4f.lookAt(Vec3f(10f, 0f, 0f), Vec3f.ZERO, Vec3f(0f, 1f, 0f))
        assertEquals(
            CameraWorldBasis(SignedAxis.NEG_Z, SignedAxis.POS_Y, SignedAxis.POS_X),
            ViewAxisMapper.resolveBasis(rightView),
        )

        val backView = Mat4f.lookAt(Vec3f(0f, 0f, -10f), Vec3f.ZERO, Vec3f(0f, 1f, 0f))
        assertEquals(
            CameraWorldBasis(SignedAxis.NEG_X, SignedAxis.POS_Y, SignedAxis.NEG_Z),
            ViewAxisMapper.resolveBasis(backView),
        )

        val topView = Mat4f.lookAt(Vec3f(0f, 10f, 0f), Vec3f.ZERO, Vec3f(0f, 0f, -1f))
        assertEquals(
            CameraWorldBasis(SignedAxis.POS_X, SignedAxis.NEG_Z, SignedAxis.POS_Y),
            ViewAxisMapper.resolveBasis(topView),
        )
    }

    @Test
    fun orbitCamerasIncludingIsometricProduceIntuitiveScreenSpaceFlips() {
        val testEyes = buildList {
            // Exact 45-degree isometric camera
            add(Vec3f(10f, 10f, 10f))
            add(Vec3f(-10f, 10f, 10f))
            add(Vec3f(10f, -10f, -10f))
            // 36 orbit positions around yaw & pitch
            for (yawDeg in 0 until 360 step 30) {
                for (pitchDeg in listOf(-55, -20, 20, 55)) {
                    val yaw = (yawDeg * PI / 180.0).toFloat()
                    val pitch = (pitchDeg * PI / 180.0).toFloat()
                    val r = 12f
                    val x = r * cos(pitch) * sin(yaw)
                    val y = r * sin(pitch)
                    val z = r * cos(pitch) * cos(yaw)
                    add(Vec3f(x, y, z))
                }
            }
        }

        for (eye in testEyes) {
            val view = Mat4f.lookAt(eye, Vec3f.ZERO, Vec3f(0f, 1f, 0f))
            val basis = ViewAxisMapper.resolveBasis(view)
            assertEquals(basis.back.unit, basis.right.unit.cross(basis.up.unit))

            val frontFaceWorld = basis.back.toVec3f()

            val tiltRightWorld = DiscreteRotation.worldAxisRotation(
                ViewAxisMapper.worldRotationAxisForFlip(view, ScreenFlipDirection.TILT_RIGHT)
            ).rotate(frontFaceWorld)
            val tiltRightEye = view.transformDirection(tiltRightWorld)
            assertTrue("TILT_RIGHT must move front face to screen +X for eye=$eye", tiltRightEye.x > 0.4f)

            val tiltLeftWorld = DiscreteRotation.worldAxisRotation(
                ViewAxisMapper.worldRotationAxisForFlip(view, ScreenFlipDirection.TILT_LEFT)
            ).rotate(frontFaceWorld)
            val tiltLeftEye = view.transformDirection(tiltLeftWorld)
            assertTrue("TILT_LEFT must move front face to screen -X for eye=$eye", tiltLeftEye.x < -0.4f)

            val tiltUpWorld = DiscreteRotation.worldAxisRotation(
                ViewAxisMapper.worldRotationAxisForFlip(view, ScreenFlipDirection.TILT_UP)
            ).rotate(frontFaceWorld)
            val tiltUpEye = view.transformDirection(tiltUpWorld)
            assertTrue("TILT_UP must move front face to screen +Y for eye=$eye", tiltUpEye.y > 0.4f)

            val tiltDownWorld = DiscreteRotation.worldAxisRotation(
                ViewAxisMapper.worldRotationAxisForFlip(view, ScreenFlipDirection.TILT_DOWN)
            ).rotate(frontFaceWorld)
            val tiltDownEye = view.transformDirection(tiltDownWorld)
            assertTrue("TILT_DOWN must move front face to screen -Y for eye=$eye", tiltDownEye.y < -0.4f)

            val rightEdgeWorld = basis.right.toVec3f()
            val spinCcwWorld = DiscreteRotation.worldAxisRotation(
                ViewAxisMapper.worldRotationAxisForFlip(view, ScreenFlipDirection.SPIN_CCW)
            ).rotate(rightEdgeWorld)
            val spinCcwEye = view.transformDirection(spinCcwWorld)
            assertTrue("SPIN_CCW must rotate screen-right toward screen-up for eye=$eye", spinCcwEye.y > 0.4f)

            val spinCwWorld = DiscreteRotation.worldAxisRotation(
                ViewAxisMapper.worldRotationAxisForFlip(view, ScreenFlipDirection.SPIN_CW)
            ).rotate(rightEdgeWorld)
            val spinCwEye = view.transformDirection(spinCwWorld)
            assertTrue("SPIN_CW must rotate screen-right toward screen-down for eye=$eye", spinCwEye.y < -0.4f)
        }
    }
}
