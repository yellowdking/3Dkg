package com.yellowdking.threedkg.core.picking

import com.yellowdking.threedkg.core.math.Mat4f
import com.yellowdking.threedkg.core.math.SignedAxis
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.WorldVoxel
import kotlin.math.abs
import kotlin.math.floor

/**
 * Result of intersecting a picking ray against a unit voxel cube.
 */
data class VoxelRayHit(
    val pieceId: String?,
    val voxelPos: Vec3i,
    val faceNormal: SignedAxis,
    val distance: Float,
    val hitPoint: Vec3f,
) {
    /**
     * Neighboring integer grid cell adjacent to the hit face (for Editor "Add" growth).
     */
    val spawnNeighborPos: Vec3i
        get() = voxelPos + faceNormal.unit
}

/**
 * Result of intersecting a picking ray against the Editor base floor grid (`y = floorY`).
 */
data class FloorGridHit(
    val gridPos: Vec3i,
    val faceNormal: SignedAxis = SignedAxis.POS_Y,
    val distance: Float,
    val hitPoint: Vec3f,
)

/**
 * Exact ray unprojection and ray-AABB voxel picking supporting both Orthographic and Perspective cameras.
 */
object VoxelRaycaster {
    fun unprojectScreenRay(
        screenX: Float,
        screenY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        viewMatrix: Mat4f,
        projMatrix: Mat4f,
    ): Ray3f? {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return null
        val invVp = (projMatrix * viewMatrix).invert() ?: return null

        val ndcX = (2f * screenX) / viewportWidth - 1f
        val ndcY = 1f - (2f * screenY) / viewportHeight
        val nearWorld = invVp.transformPoint(Vec3f(ndcX, ndcY, -1f))
        val farWorld = invVp.transformPoint(Vec3f(ndcX, ndcY, 1f))
        val direction = (farWorld - nearWorld).normalized()
        if (direction.lengthSquared() < 1e-12f) return null
        return Ray3f(origin = nearWorld, direction = direction)
    }

    fun intersectVoxel(
        ray: Ray3f,
        voxelPos: Vec3i,
        pieceId: String? = null,
    ): VoxelRayHit? {
        val box = Aabb3f.forVoxel(voxelPos)
        var tEnter = Float.NEGATIVE_INFINITY
        var tExit = Float.POSITIVE_INFINITY
        var hitAxis = -1
        var hitSign = 0

        for (axis in 0 until 3) {
            val d = ray.direction[axis]
            val o = ray.origin[axis]
            val bMin = box.min[axis]
            val bMax = box.max[axis]

            if (abs(d) < 1e-7f) {
                if (o < bMin || o > bMax) {
                    return null
                }
            } else {
                val invD = 1f / d
                var t1 = (bMin - o) * invD
                var t2 = (bMax - o) * invD
                val enterSign = if (invD >= 0f) -1 else 1
                if (t1 > t2) {
                    val tmp = t1
                    t1 = t2
                    t2 = tmp
                }
                if (t1 > tEnter) {
                    tEnter = t1
                    hitAxis = axis
                    hitSign = enterSign
                }
                if (t2 < tExit) {
                    tExit = t2
                }
                if (tEnter > tExit) {
                    return null
                }
            }
        }

        if (tExit < 0f || tEnter < 0f || hitAxis == -1) {
            return null
        }

        return VoxelRayHit(
            pieceId = pieceId,
            voxelPos = voxelPos,
            faceNormal = SignedAxis.of(hitAxis, hitSign),
            distance = tEnter,
            hitPoint = ray.at(tEnter),
        )
    }

    fun raycastVoxels(
        ray: Ray3f,
        voxels: Iterable<Vec3i>,
        filter: (Vec3i) -> Boolean = { true },
    ): VoxelRayHit? {
        var best: VoxelRayHit? = null
        for (pos in voxels) {
            if (!filter(pos)) continue
            val hit = intersectVoxel(ray, pos, pieceId = null) ?: continue
            if (isBetterHit(hit, best)) {
                best = hit
            }
        }
        return best
    }

    fun raycastPieces(
        ray: Ray3f,
        pieces: Iterable<AssemblyPiece>,
        includeHidden: Boolean = false,
        filter: (WorldVoxel) -> Boolean = { true },
    ): VoxelRayHit? {
        var best: VoxelRayHit? = null
        for (piece in pieces) {
            if (!includeHidden && !piece.visible) continue
            for (voxel in piece.worldVoxels()) {
                if (!filter(voxel)) continue
                val hit = intersectVoxel(ray, voxel.worldPos, pieceId = piece.id) ?: continue
                if (isBetterHit(hit, best)) {
                    best = hit
                }
            }
        }
        return best
    }

    /**
     * Intersects [ray] against the Editor base floor plane `y = floorY` (default `-0.5f`
     * matching the bottom faces of layer `y = 0` cubes) within `0 until gridSize` on X and Z.
     */
    fun raycastFloorGrid(
        ray: Ray3f,
        gridSize: Int,
        floorY: Float = -0.5f,
    ): FloorGridHit? {
        if (gridSize <= 0) return null
        if (ray.direction.y >= -1e-6f) return null
        val t = (floorY - ray.origin.y) / ray.direction.y
        if (t < 0f) return null

        val hitPoint = ray.at(t)
        val gx = floor(hitPoint.x + 0.5f).toInt()
        val gz = floor(hitPoint.z + 0.5f).toInt()
        if (gx !in 0 until gridSize || gz !in 0 until gridSize) {
            return null
        }
        return FloorGridHit(
            gridPos = Vec3i(gx, 0, gz),
            faceNormal = SignedAxis.POS_Y,
            distance = t,
            hitPoint = hitPoint,
        )
    }

    private fun isBetterHit(candidate: VoxelRayHit, currentBest: VoxelRayHit?): Boolean {
        if (currentBest == null) return true
        val delta = candidate.distance - currentBest.distance
        if (delta < -1e-5f) return true
        if (delta > 1e-5f) return false
        val candCenterDist = (candidate.hitPoint - candidate.voxelPos.toVec3f()).lengthSquared()
        val bestCenterDist = (currentBest.hitPoint - currentBest.voxelPos.toVec3f()).lengthSquared()
        return candCenterDist < bestCenterDist
    }
}
