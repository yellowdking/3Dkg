package com.yellowdking.threedkg.core.math

import kotlin.math.sqrt

/**
 * Pure floating-point 3D vector for camera math, raycasting, and render interpolation.
 */
data class Vec3f(
    val x: Float,
    val y: Float,
    val z: Float,
) {
    operator fun plus(other: Vec3f): Vec3f = Vec3f(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: Vec3f): Vec3f = Vec3f(x - other.x, y - other.y, z - other.z)

    operator fun unaryMinus(): Vec3f = Vec3f(-x, -y, -z)

    operator fun times(scalar: Float): Vec3f = Vec3f(x * scalar, y * scalar, z * scalar)

    operator fun div(scalar: Float): Vec3f = Vec3f(x / scalar, y / scalar, z / scalar)

    operator fun get(axisIndex: Int): Float = when (axisIndex) {
        0 -> x
        1 -> y
        2 -> z
        else -> throw IndexOutOfBoundsException("Axis index must be 0..2, got $axisIndex")
    }

    fun dot(other: Vec3f): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3f): Vec3f = Vec3f(
        x = y * other.z - z * other.y,
        y = z * other.x - x * other.z,
        z = x * other.y - y * other.x,
    )

    fun lengthSquared(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSquared())

    fun normalized(): Vec3f {
        val len = length()
        return if (len > 1e-6f) this / len else ZERO
    }

    fun lerp(target: Vec3f, t: Float): Vec3f = Vec3f(
        x = x + (target.x - x) * t,
        y = y + (target.y - y) * t,
        z = z + (target.z - z) * t,
    )

    companion object {
        val ZERO = Vec3f(0f, 0f, 0f)
        val ONE = Vec3f(1f, 1f, 1f)
    }
}
