package com.yellowdking.threedkg.core.math

import kotlin.math.tan

/**
 * Column-major 4x4 matrix (`values[col * 4 + row]`) matching OpenGL ES 3.0 uniform layout.
 */
class Mat4f(
    rawValues: FloatArray,
) {
    private val m: FloatArray = rawValues.copyOf(16)

    init {
        require(rawValues.size == 16) { "Mat4f requires 16 elements, got ${rawValues.size}" }
    }

    fun copyValues(): FloatArray = m.copyOf()

    operator fun get(row: Int, col: Int): Float = m[col * 4 + row]

    operator fun times(other: Mat4f): Mat4f {
        val out = FloatArray(16)
        for (col in 0 until 4) {
            for (row in 0 until 4) {
                var sum = 0f
                for (k in 0 until 4) {
                    sum += m[k * 4 + row] * other.m[col * 4 + k]
                }
                out[col * 4 + row] = sum
            }
        }
        return Mat4f(out)
    }

    /**
     * Transforms a 3D point `(p, 1)` with perspective divide.
     */
    fun transformPoint(p: Vec3f): Vec3f {
        val x = m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]
        val y = m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]
        val z = m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14]
        val w = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15]
        return if (kotlin.math.abs(w) > 1e-7f) {
            Vec3f(x / w, y / w, z / w)
        } else {
            Vec3f(x, y, z)
        }
    }

    /**
     * Transforms a 3D direction `(d, 0)` without translation.
     */
    fun transformDirection(d: Vec3f): Vec3f = Vec3f(
        x = m[0] * d.x + m[4] * d.y + m[8] * d.z,
        y = m[1] * d.x + m[5] * d.y + m[9] * d.z,
        z = m[2] * d.x + m[6] * d.y + m[10] * d.z,
    )

    /**
     * World-space right vector extracted from row 0 of a view matrix (`v_eye = V * v_world`).
     */
    fun cameraRight(): Vec3f = Vec3f(m[0], m[4], m[8]).normalized()

    /**
     * World-space up vector extracted from row 1 of a view matrix.
     */
    fun cameraUp(): Vec3f = Vec3f(m[1], m[5], m[9]).normalized()

    /**
     * World-space vector pointing out of the screen toward the viewer (row 2 of view matrix).
     */
    fun cameraBack(): Vec3f = Vec3f(m[2], m[6], m[10]).normalized()

    /**
     * World-space viewing direction pointing into the screen (`-cameraBack()`).
     */
    fun cameraForward(): Vec3f = -cameraBack()

    fun invert(): Mat4f? {
        val inv = FloatArray(16)
        inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] +
            m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10]
        inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] -
            m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10]
        inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] +
            m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9]
        inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] -
            m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9]

        inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] -
            m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10]
        inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] +
            m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10]
        inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] -
            m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9]
        inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] +
            m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9]

        inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] +
            m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6]
        inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] -
            m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6]
        inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] +
            m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5]
        inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] -
            m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5]

        inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] -
            m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6]
        inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] +
            m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6]
        inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] -
            m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5]
        inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] +
            m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5]

        val det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12]
        if (kotlin.math.abs(det) < 1e-12f) {
            return null
        }
        val invDet = 1f / det
        for (i in 0 until 16) {
            inv[i] *= invDet
        }
        return Mat4f(inv)
    }

    companion object {
        fun identity(): Mat4f = Mat4f(
            floatArrayOf(
                1f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0f, 0f, 0f, 1f,
            )
        )

        fun translation(offset: Vec3f): Mat4f = Mat4f(
            floatArrayOf(
                1f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f,
                0f, 0f, 1f, 0f,
                offset.x, offset.y, offset.z, 1f,
            )
        )

        fun ortho(
            left: Float,
            right: Float,
            bottom: Float,
            top: Float,
            near: Float,
            far: Float,
        ): Mat4f {
            val rMl = right - left
            val tMb = top - bottom
            val fMn = far - near
            return Mat4f(
                floatArrayOf(
                    2f / rMl, 0f, 0f, 0f,
                    0f, 2f / tMb, 0f, 0f,
                    0f, 0f, -2f / fMn, 0f,
                    -(right + left) / rMl, -(top + bottom) / tMb, -(far + near) / fMn, 1f,
                )
            )
        }

        fun perspective(
            fovYRadians: Float,
            aspect: Float,
            near: Float,
            far: Float,
        ): Mat4f {
            val f = 1f / tan(fovYRadians * 0.5f)
            val rangeInv = 1f / (near - far)
            return Mat4f(
                floatArrayOf(
                    f / aspect, 0f, 0f, 0f,
                    0f, f, 0f, 0f,
                    0f, 0f, (far + near) * rangeInv, -1f,
                    0f, 0f, 2f * far * near * rangeInv, 0f,
                )
            )
        }

        fun lookAt(eye: Vec3f, target: Vec3f, up: Vec3f): Mat4f {
            val f = (target - eye).normalized()
            val s = f.cross(up).normalized()
            val u = s.cross(f)
            return Mat4f(
                floatArrayOf(
                    s.x, u.x, -f.x, 0f,
                    s.y, u.y, -f.y, 0f,
                    s.z, u.z, -f.z, 0f,
                    -s.dot(eye), -u.dot(eye), f.dot(eye), 1f,
                )
            )
        }
    }
}
