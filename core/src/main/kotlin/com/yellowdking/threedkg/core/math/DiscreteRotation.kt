package com.yellowdking.threedkg.core.math

import kotlinx.serialization.Serializable
import kotlin.math.sqrt

/**
 * Element of the 24-element proper octahedral rotation group SO(3, Z).
 *
 * Stored as an exact 3x3 integer matrix whose entries are in `{-1, 0, 1}`,
 * columns/rows are orthonormal, and determinant is `+1`.
 */
@Serializable
data class DiscreteRotation(
    val m00: Int,
    val m01: Int,
    val m02: Int,
    val m10: Int,
    val m11: Int,
    val m12: Int,
    val m20: Int,
    val m21: Int,
    val m22: Int,
) {
    init {
        val entries = intArrayOf(m00, m01, m02, m10, m11, m12, m20, m21, m22)
        require(entries.all { it in -1..1 }) { "All DiscreteRotation entries must be in -1..1" }

        // Orthonormal columns: R^T * R == I
        val c0Dot0 = m00 * m00 + m10 * m10 + m20 * m20
        val c1Dot1 = m01 * m01 + m11 * m11 + m21 * m21
        val c2Dot2 = m02 * m02 + m12 * m12 + m22 * m22
        val c0Dot1 = m00 * m01 + m10 * m11 + m20 * m21
        val c0Dot2 = m00 * m02 + m10 * m12 + m20 * m22
        val c1Dot2 = m01 * m02 + m11 * m12 + m21 * m22
        require(
            c0Dot0 == 1 && c1Dot1 == 1 && c2Dot2 == 1 &&
                c0Dot1 == 0 && c0Dot2 == 0 && c1Dot2 == 0
        ) {
            "DiscreteRotation columns must be orthonormal"
        }

        val det = m00 * (m11 * m22 - m12 * m21) -
            m01 * (m10 * m22 - m12 * m20) +
            m02 * (m10 * m21 - m11 * m20)
        require(det == 1) { "DiscreteRotation must have determinant +1, got $det" }
    }

    fun rotate(v: Vec3i): Vec3i = Vec3i(
        x = m00 * v.x + m01 * v.y + m02 * v.z,
        y = m10 * v.x + m11 * v.y + m12 * v.z,
        z = m20 * v.x + m21 * v.y + m22 * v.z,
    )

    fun rotate(v: Vec3f): Vec3f = Vec3f(
        x = m00 * v.x + m01 * v.y + m02 * v.z,
        y = m10 * v.x + m11 * v.y + m12 * v.z,
        z = m20 * v.x + m21 * v.y + m22 * v.z,
    )

    operator fun times(other: DiscreteRotation): DiscreteRotation = DiscreteRotation(
        m00 = m00 * other.m00 + m01 * other.m10 + m02 * other.m20,
        m01 = m00 * other.m01 + m01 * other.m11 + m02 * other.m21,
        m02 = m00 * other.m02 + m01 * other.m12 + m02 * other.m22,
        m10 = m10 * other.m00 + m11 * other.m10 + m12 * other.m20,
        m11 = m10 * other.m01 + m11 * other.m11 + m12 * other.m21,
        m12 = m10 * other.m02 + m11 * other.m12 + m12 * other.m22,
        m20 = m20 * other.m00 + m21 * other.m10 + m22 * other.m20,
        m21 = m20 * other.m01 + m21 * other.m11 + m22 * other.m21,
        m22 = m20 * other.m02 + m21 * other.m12 + m22 * other.m22,
    )

    fun inverse(): DiscreteRotation = DiscreteRotation(
        m00 = m00, m01 = m10, m02 = m20,
        m10 = m01, m11 = m11, m12 = m21,
        m20 = m02, m21 = m12, m22 = m22,
    )

    /**
     * Rotates this orientation around the specified world [axis] by `quarterTurns * 90` degrees
     * using the right-hand rule.
     */
    fun rotatedAroundWorldAxis(axis: SignedAxis, quarterTurns: Int = 1): DiscreteRotation {
        return worldAxisRotation(axis, quarterTurns) * this
    }

    fun columnAxis(colIndex: Int): SignedAxis {
        val unit = when (colIndex) {
            0 -> Vec3i(m00, m10, m20)
            1 -> Vec3i(m01, m11, m21)
            2 -> Vec3i(m02, m12, m22)
            else -> throw IndexOutOfBoundsException("Column index must be 0..2, got $colIndex")
        }
        return SignedAxis.fromUnitOrNull(unit)
            ?: error("Column $colIndex is not a unit axis: $unit")
    }

    /**
     * Converts this discrete rotation matrix to a unit quaternion for smooth Slerp rendering.
     * Uses Shepperd's 4-branch selection so all 24 matrices (including 180° turns) stay exact.
     */
    fun toQuaternion(): Quatf {
        val trace = m00 + m11 + m22
        return when {
            trace > 0 -> {
                val s = 2f * sqrt(1f + trace.toFloat())
                Quatf(
                    x = (m21 - m12) / s,
                    y = (m02 - m20) / s,
                    z = (m10 - m01) / s,
                    w = 0.25f * s,
                ).normalized()
            }

            m00 > m11 && m00 > m22 -> {
                val s = 2f * sqrt(1f + (m00 - m11 - m22).toFloat())
                Quatf(
                    x = 0.25f * s,
                    y = (m01 + m10) / s,
                    z = (m02 + m20) / s,
                    w = (m21 - m12) / s,
                ).normalized()
            }

            m11 > m22 -> {
                val s = 2f * sqrt(1f + (m11 - m00 - m22).toFloat())
                Quatf(
                    x = (m01 + m10) / s,
                    y = 0.25f * s,
                    z = (m12 + m21) / s,
                    w = (m02 - m20) / s,
                ).normalized()
            }

            else -> {
                val s = 2f * sqrt(1f + (m22 - m00 - m11).toFloat())
                Quatf(
                    x = (m02 + m20) / s,
                    y = (m12 + m21) / s,
                    z = 0.25f * s,
                    w = (m10 - m01) / s,
                ).normalized()
            }
        }
    }

    fun toMat4f(): Mat4f = Mat4f(
        floatArrayOf(
            m00.toFloat(), m10.toFloat(), m20.toFloat(), 0f,
            m01.toFloat(), m11.toFloat(), m21.toFloat(), 0f,
            m02.toFloat(), m12.toFloat(), m22.toFloat(), 0f,
            0f, 0f, 0f, 1f,
        )
    )

    companion object {
        val IDENTITY = DiscreteRotation(
            1, 0, 0,
            0, 1, 0,
            0, 0, 1,
        )

        val ROT_POS_X_90 = DiscreteRotation(
            1, 0, 0,
            0, 0, -1,
            0, 1, 0,
        )

        val ROT_NEG_X_90 = ROT_POS_X_90.inverse()

        val ROT_POS_Y_90 = DiscreteRotation(
            0, 0, 1,
            0, 1, 0,
            -1, 0, 0,
        )

        val ROT_NEG_Y_90 = ROT_POS_Y_90.inverse()

        val ROT_POS_Z_90 = DiscreteRotation(
            0, -1, 0,
            1, 0, 0,
            0, 0, 1,
        )

        val ROT_NEG_Z_90 = ROT_POS_Z_90.inverse()

        fun worldAxisRotation(axis: SignedAxis, quarterTurns: Int = 1): DiscreteRotation {
            val steps = Math.floorMod(quarterTurns, 4)
            if (steps == 0) return IDENTITY
            val stepMatrix = when (axis) {
                SignedAxis.POS_X -> ROT_POS_X_90
                SignedAxis.NEG_X -> ROT_NEG_X_90
                SignedAxis.POS_Y -> ROT_POS_Y_90
                SignedAxis.NEG_Y -> ROT_NEG_Y_90
                SignedAxis.POS_Z -> ROT_POS_Z_90
                SignedAxis.NEG_Z -> ROT_NEG_Z_90
            }
            var acc = IDENTITY
            repeat(steps) {
                acc = stepMatrix * acc
            }
            return acc
        }

        val ALL_24: List<DiscreteRotation> by lazy {
            val generators = listOf(ROT_POS_X_90, ROT_POS_Y_90, ROT_POS_Z_90)
            val discovered = LinkedHashSet<DiscreteRotation>(24)
            val queue = ArrayDeque<DiscreteRotation>()
            discovered.add(IDENTITY)
            queue.addLast(IDENTITY)
            while (queue.isNotEmpty()) {
                val current = queue.removeFirst()
                for (gen in generators) {
                    val next = gen * current
                    if (discovered.add(next)) {
                        queue.addLast(next)
                    }
                }
            }
            check(discovered.size == 24) { "Expected 24 octahedral rotations, found ${discovered.size}" }
            discovered.toList()
        }
    }
}
