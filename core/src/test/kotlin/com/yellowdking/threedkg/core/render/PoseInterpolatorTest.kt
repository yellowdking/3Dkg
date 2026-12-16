package com.yellowdking.threedkg.core.render

import com.yellowdking.threedkg.core.math.SignedAxis
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PoseInterpolatorTest {
    private fun samplePiece(
        id: String = "A",
        offset: Vec3i = Vec3i.ZERO,
    ): AssemblyPiece = AssemblyPiece(
        id = id,
        displayName = id,
        optionColorId = 0,
        voxels = listOf(LocalVoxel(Vec3i.ZERO, BlockTone.WHITE, id)),
        worldOffset = offset,
    )

    @Test
    fun initialSyncSnapsImmediatelyAndTranslationCompletesIn70ms() {
        val interpolator = PoseInterpolator()
        val initial = samplePiece(offset = Vec3i(0, 0, 0))
        interpolator.syncTargets(listOf(initial))
        assertFalse(interpolator.isAnimating())
        assertEquals(0f, interpolator.poseOf("A")!!.offset.x, 1e-5f)

        val moved = initial.translatedBy(Vec3i(2, 0, 0))
        interpolator.syncTargets(listOf(moved))
        assertTrue(interpolator.isAnimating())

        // Halfway at 35ms (easeOutCubic(0.5) = 0.875 -> 1.75)
        assertTrue(interpolator.advance(0.035f))
        assertEquals(1.75f, interpolator.poseOf("A")!!.offset.x, 1e-4f)

        // Complete at 70ms total
        assertFalse(interpolator.advance(0.035f))
        assertFalse(interpolator.isAnimating())
        assertEquals(2.0f, interpolator.poseOf("A")!!.offset.x, 1e-5f)
    }

    @Test
    fun rotationInterpolatesSmoothlyOver140msAndRemovesStalePieces() {
        val interpolator = PoseInterpolator()
        val pA = samplePiece(id = "A")
        val pB = samplePiece(id = "B", offset = Vec3i(2, 0, 0))
        interpolator.syncTargets(listOf(pA, pB))

        val rotatedA = pA.rotatedAroundWorldAxis(SignedAxis.POS_Y, 1)
        interpolator.syncTargets(listOf(rotatedA))
        assertNull("Removed piece B should be evicted", interpolator.poseOf("B"))
        assertTrue(interpolator.isAnimating())

        assertTrue(interpolator.advance(0.070f))
        val midPose = interpolator.poseOf("A")
        assertNotNull(midPose)
        assertEquals(1f, midPose!!.rotation.dot(midPose.rotation), 1e-4f)

        assertFalse(interpolator.advance(0.070f))
        val endQuat = interpolator.poseOf("A")!!.rotation
        val targetQuat = rotatedA.rotation.toQuaternion()
        assertTrue(kotlin.math.abs(endQuat.dot(targetQuat)) > 0.9999f)
    }

    @Test
    fun largeIdleDeltaIsClampedSoAnimationStartsSmoothly() {
        val interpolator = PoseInterpolator()
        val initial = samplePiece(id = "A")
        interpolator.syncTargets(listOf(initial))

        val rotated = initial.rotatedAroundWorldAxis(com.yellowdking.threedkg.core.math.SignedAxis.POS_X, 1)
        interpolator.syncTargets(listOf(rotated))
        assertTrue(interpolator.advance(5.0f))
        assertTrue(interpolator.isAnimating())
    }
}
