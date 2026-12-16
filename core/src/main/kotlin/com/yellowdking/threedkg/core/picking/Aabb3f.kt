package com.yellowdking.threedkg.core.picking

import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i

/**
 * Axis-aligned bounding box in world floating-point coordinates.
 */
data class Aabb3f(
    val min: Vec3f,
    val max: Vec3f,
) {
    companion object {
        /**
         * Unit cube AABB centered on integer grid coordinate [pos].
         */
        fun forVoxel(pos: Vec3i): Aabb3f = Aabb3f(
            min = Vec3f(pos.x - 0.5f, pos.y - 0.5f, pos.z - 0.5f),
            max = Vec3f(pos.x + 0.5f, pos.y + 0.5f, pos.z + 0.5f),
        )
    }
}
