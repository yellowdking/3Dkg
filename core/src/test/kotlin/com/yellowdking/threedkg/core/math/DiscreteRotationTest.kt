package com.yellowdking.threedkg.core.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class DiscreteRotationTest {
    @Test
    fun all24RotationsAreDistinctValidAndClosedUnderMultiplication() {
        val all = DiscreteRotation.ALL_24
        assertEquals(24, all.size)
        assertEquals(24, all.toSet().size)
        assertEquals(DiscreteRotation.IDENTITY, all.first())

        val allSet = all.toSet()
        for (a in all) {
            assertEquals(DiscreteRotation.IDENTITY, a * a.inverse())
            assertEquals(DiscreteRotation.IDENTITY, a.inverse() * a)
            for (b in all) {
                assertTrue("Product must stay in group", (a * b) in allSet)
            }
        }
    }

    @Test
    fun worldAxis90DegreeTurnsCycleAndFollowRightHandRule() {
        for (axis in SignedAxis.entries) {
            var rot = DiscreteRotation.IDENTITY
            repeat(4) {
                rot = rot.rotatedAroundWorldAxis(axis)
            }
            assertEquals("4 turns around $axis must return to identity", DiscreteRotation.IDENTITY, rot)
        }

        // Right-hand rule spot checks:
        // +X: +Y -> +Z, +Z -> -Y
        assertEquals(Vec3i(0, 0, 1), DiscreteRotation.ROT_POS_X_90.rotate(Vec3i(0, 1, 0)))
        assertEquals(Vec3i(0, -1, 0), DiscreteRotation.ROT_POS_X_90.rotate(Vec3i(0, 0, 1)))
        // +Y: +Z -> +X, +X -> -Z
        assertEquals(Vec3i(1, 0, 0), DiscreteRotation.ROT_POS_Y_90.rotate(Vec3i(0, 0, 1)))
        assertEquals(Vec3i(0, 0, -1), DiscreteRotation.ROT_POS_Y_90.rotate(Vec3i(1, 0, 0)))
        // +Z: +X -> +Y, +Y -> -X
        assertEquals(Vec3i(0, 1, 0), DiscreteRotation.ROT_POS_Z_90.rotate(Vec3i(1, 0, 0)))
        assertEquals(Vec3i(-1, 0, 0), DiscreteRotation.ROT_POS_Z_90.rotate(Vec3i(0, 1, 0)))
    }

    @Test
    fun randomThousandStepRotationChainUnwindsExactly() {
        val rng = Random(20261216)
        val axes = SignedAxis.entries
        val history = ArrayList<SignedAxis>(1000)
        var rot = DiscreteRotation.IDENTITY
        val initialVec = Vec3i(2, -3, 5)
        var v = initialVec

        repeat(1000) {
            val axis = axes[rng.nextInt(axes.size)]
            history.add(axis)
            rot = rot.rotatedAroundWorldAxis(axis)
            v = DiscreteRotation.worldAxisRotation(axis).rotate(v)
        }

        assertEquals(v, rot.rotate(initialVec))

        for (i in history.indices.reversed()) {
            val inverseAxis = history[i].opposite()
            rot = rot.rotatedAroundWorldAxis(inverseAxis)
            v = DiscreteRotation.worldAxisRotation(inverseAxis).rotate(v)
        }

        assertEquals(DiscreteRotation.IDENTITY, rot)
        assertEquals(initialVec, v)
    }

    @Test
    fun quaternionConversionAndSlerpMatchAll24Matrices() {
        val testVectors = listOf(
            Vec3i(1, 0, 0),
            Vec3i(0, 1, 0),
            Vec3i(0, 0, 1),
            Vec3i(1, -2, 3),
        )

        var traceMinusOneCount = 0
        for (rot in DiscreteRotation.ALL_24) {
            if (rot.m00 + rot.m11 + rot.m22 == -1) {
                traceMinusOneCount++
            }
            val q = rot.toQuaternion()
            val normSq = q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w
            assertEquals(1f, normSq, 1e-4f)

            val matFromQ = q.toMat4f()
            for (vi in testVectors) {
                val expected = rot.rotate(vi).toVec3f()
                val actualQ = q.rotate(vi.toVec3f())
                val actualM = matFromQ.transformDirection(vi.toVec3f())
                assertTrue(abs(expected.x - actualQ.x) < 1e-4f)
                assertTrue(abs(expected.y - actualQ.y) < 1e-4f)
                assertTrue(abs(expected.z - actualQ.z) < 1e-4f)
                assertTrue(abs(expected.x - actualM.x) < 1e-4f)
                assertTrue(abs(expected.y - actualM.y) < 1e-4f)
                assertTrue(abs(expected.z - actualM.z) < 1e-4f)
            }
        }
        assertTrue("Expected 180-degree rotations with trace == -1", traceMinusOneCount > 0)

        // Slerp shortest-arc test even when target quaternion has negated sign (-q)
        val qStart = DiscreteRotation.IDENTITY.toQuaternion()
        val qTarget = DiscreteRotation.ROT_POS_Y_90.toQuaternion()
        val qTargetNegated = Quatf(-qTarget.x, -qTarget.y, -qTarget.z, -qTarget.w)
        val mid = Quatf.slerp(qStart, qTargetNegated, 0.5f)
        assertEquals(1f, mid.dot(mid), 1e-4f)
        assertTrue("Shortest-arc midpoint must keep positive dot with start", mid.dot(qStart) > 0.7f)
    }
}
