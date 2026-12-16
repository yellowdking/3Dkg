package com.yellowdking.threedkg.core.picking

import com.yellowdking.threedkg.core.math.Vec3f

/**
 * 3D ray in world space (`origin + t * direction`, `t >= 0`).
 */
data class Ray3f(
    val origin: Vec3f,
    val direction: Vec3f,
) {
    fun at(t: Float): Vec3f = origin + direction * t
}
