package com.yellowdking.threedkg.core.math

import kotlinx.serialization.Serializable

/**
 * Pure integer 3D coordinate on the discrete voxel lattice.
 *
 * Each grid point `(x, y, z)` represents the center of a unit cube occupying
 * `[x - 0.5, x + 0.5] x [y - 0.5, y + 0.5] x [z - 0.5, z + 0.5]`.
 */
@Serializable
data class Vec3i(
    val x: Int,
    val y: Int,
    val z: Int,
) {
    operator fun plus(other: Vec3i): Vec3i = Vec3i(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: Vec3i): Vec3i = Vec3i(x - other.x, y - other.y, z - other.z)

    operator fun unaryMinus(): Vec3i = Vec3i(-x, -y, -z)

    operator fun times(scalar: Int): Vec3i = Vec3i(x * scalar, y * scalar, z * scalar)

    fun dot(other: Vec3i): Int = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3i): Vec3i = Vec3i(
        x = y * other.z - z * other.y,
        y = z * other.x - x * other.z,
        z = x * other.y - y * other.x,
    )

    fun manhattanDistanceTo(other: Vec3i): Int =
        kotlin.math.abs(x - other.x) + kotlin.math.abs(y - other.y) + kotlin.math.abs(z - other.z)

    fun squaredDistanceTo(other: Vec3i): Int {
        val dx = x - other.x
        val dy = y - other.y
        val dz = z - other.z
        return dx * dx + dy * dy + dz * dz
    }

    fun toVec3f(): Vec3f = Vec3f(x.toFloat(), y.toFloat(), z.toFloat())

    companion object {
        val ZERO = Vec3i(0, 0, 0)
    }
}

/**
 * Axis-aligned inclusive integer bounding box over voxel coordinates.
 */
data class IntBounds3(
    val min: Vec3i,
    val max: Vec3i,
) {
    init {
        require(min.x <= max.x && min.y <= max.y && min.z <= max.z) {
            "Invalid IntBounds3: min=$min must be <= max=$max"
        }
    }

    val size: Vec3i
        get() = Vec3i(
            x = max.x - min.x + 1,
            y = max.y - min.y + 1,
            z = max.z - min.z + 1,
        )

    fun contains(p: Vec3i): Boolean =
        p.x in min.x..max.x && p.y in min.y..max.y && p.z in min.z..max.z

    /**
     * Floor-averaged center `(min + max) / 2` using [Math.floorDiv] so negative coordinates
     * preserve exact translation equivariance when choosing a new discrete anchor.
     */
    fun centerFloor(): Vec3i = Vec3i(
        x = Math.floorDiv(min.x + max.x, 2),
        y = Math.floorDiv(min.y + max.y, 2),
        z = Math.floorDiv(min.z + max.z, 2),
    )

    companion object {
        fun of(points: Iterable<Vec3i>): IntBounds3 {
            var minX = Int.MAX_VALUE
            var minY = Int.MAX_VALUE
            var minZ = Int.MAX_VALUE
            var maxX = Int.MIN_VALUE
            var maxY = Int.MIN_VALUE
            var maxZ = Int.MIN_VALUE
            var any = false
            for (p in points) {
                any = true
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.z < minZ) minZ = p.z
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
                if (p.z > maxZ) maxZ = p.z
            }
            require(any) { "Cannot compute IntBounds3 of an empty point set" }
            return IntBounds3(Vec3i(minX, minY, minZ), Vec3i(maxX, maxY, maxZ))
        }
    }
}
