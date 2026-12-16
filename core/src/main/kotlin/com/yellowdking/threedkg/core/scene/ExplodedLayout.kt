package com.yellowdking.threedkg.core.scene

import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.model.AssemblyPiece

/**
 * Computes pure render-layer exploded-view offsets without altering integer logic coordinates.
 */
object ExplodedLayout {
    fun computeRenderOffsets(
        pieces: List<AssemblyPiece>,
        explodeFactor: Float,
        maxSpreadMultiplier: Float = 1.25f,
    ): Map<String, Vec3f> {
        val factor = explodeFactor.coerceIn(0f, 1f)
        val activePieces = pieces.filter { it.visible && it.voxels.isNotEmpty() }
        if (activePieces.isEmpty() || factor <= 0f) {
            return pieces.associate { it.id to Vec3f.ZERO }
        }

        val centroids = HashMap<String, Vec3f>(activePieces.size)
        var sumX = 0f
        var sumY = 0f
        var sumZ = 0f
        var totalVoxels = 0

        for (piece in activePieces) {
            val c = piece.worldCentroid()
            centroids[piece.id] = c
            val count = piece.voxels.size
            sumX += c.x * count
            sumY += c.y * count
            sumZ += c.z * count
            totalVoxels += count
        }

        val globalCentroid = if (totalVoxels > 0) {
            Vec3f(sumX / totalVoxels, sumY / totalVoxels, sumZ / totalVoxels)
        } else {
            Vec3f.ZERO
        }

        val scale = factor * maxSpreadMultiplier
        return pieces.associate { piece ->
            val pieceCentroid = centroids[piece.id]
            val offset = if (pieceCentroid != null) {
                (pieceCentroid - globalCentroid) * scale
            } else {
                Vec3f.ZERO
            }
            piece.id to offset
        }
    }
}
