package com.yellowdking.threedkg.core.math

import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Unit quaternion `(x, y, z, w)` dedicated to smooth Slerp orientation interpolation in the renderer.
 */
data class Quatf(
    val x: Float,
    val y: Float,
    val z: Float,
    val w: Float,
) {
    fun normalized(): Quatf {
        val len = sqrt(x * x + y * y + z * z + w * w)
        return if (len > 1e-6f) {
            Quatf(x / len, y / len, z / len, w / len)
        } else {
            IDENTITY
        }
    }

    fun conjugate(): Quatf = Quatf(-x, -y, -z, w)

    fun dot(other: Quatf): Float = x * other.x + y * other.y + z * other.z + w * other.w

    operator fun times(other: Quatf): Quatf = Quatf(
        x = w * other.x + x * other.w + y * other.z - z * other.y,
        y = w * other.y - x * other.z + y * other.w + z * other.x,
        z = w * other.z + x * other.y - y * other.x + z * other.w,
        w = w * other.w - x * other.x - y * other.y - z * other.z,
    )

    fun rotate(v: Vec3f): Vec3f {
        val qv = Vec3f(x, y, z)
        val t = qv.cross(v) * 2f
        return v + (t * w) + qv.cross(t)
    }

    fun toMat4f(): Mat4f {
        val n = normalized()
        val xx = n.x * n.x
        val yy = n.y * n.y
        val zz = n.z * n.z
        val xy = n.x * n.y
        val xz = n.x * n.z
        val yz = n.y * n.z
        val wx = n.w * n.x
        val wy = n.w * n.y
        val wz = n.w * n.z
        return Mat4f(
            floatArrayOf(
                1f - 2f * (yy + zz), 2f * (xy + wz), 2f * (xz - wy), 0f,
                2f * (xy - wz), 1f - 2f * (xx + zz), 2f * (yz + wx), 0f,
                2f * (xz + wy), 2f * (yz - wx), 1f - 2f * (xx + yy), 0f,
                0f, 0f, 0f, 1f,
            )
        )
    }

    companion object {
        val IDENTITY = Quatf(0f, 0f, 0f, 1f)

        /**
         * Shortest-arc spherical linear interpolation between [a] and [b] for `t in [0, 1]`.
         */
        fun slerp(a: Quatf, b: Quatf, t: Float): Quatf {
            val qa = a.normalized()
            var qb = b.normalized()
            var cosHalfTheta = qa.dot(qb)
            if (cosHalfTheta < 0f) {
                qb = Quatf(-qb.x, -qb.y, -qb.z, -qb.w)
                cosHalfTheta = -cosHalfTheta
            }
            if (cosHalfTheta > 0.9995f) {
                return Quatf(
                    x = qa.x + (qb.x - qa.x) * t,
                    y = qa.y + (qb.y - qa.y) * t,
                    z = qa.z + (qb.z - qa.z) * t,
                    w = qa.w + (qb.w - qa.w) * t,
                ).normalized()
            }
            val clamped = cosHalfTheta.coerceIn(-1f, 1f)
            val halfTheta = acos(clamped)
            val sinHalfTheta = sin(halfTheta)
            if (sinHalfTheta < 1e-6f) {
                return qa
            }
            val ratioA = sin((1f - t) * halfTheta) / sinHalfTheta
            val ratioB = sin(t * halfTheta) / sinHalfTheta
            return Quatf(
                x = qa.x * ratioA + qb.x * ratioB,
                y = qa.y * ratioA + qb.y * ratioB,
                z = qa.z * ratioA + qb.z * ratioB,
                w = qa.w * ratioA + qb.w * ratioB,
            ).normalized()
        }
    }
}
