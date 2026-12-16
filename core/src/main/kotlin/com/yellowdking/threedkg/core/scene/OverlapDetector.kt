package com.yellowdking.threedkg.core.scene

import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.WorldVoxel

/**
 * Snapshot of world-space lattice occupancy and non-blocking overlap conflicts.
 */
data class OverlapReport(
    val occupiedCells: Map<Vec3i, List<WorldVoxel>>,
    val overlappingCells: Map<Vec3i, List<WorldVoxel>>,
) {
    val overlapCellCount: Int
        get() = overlappingCells.size

    val hasOverlap: Boolean
        get() = overlappingCells.isNotEmpty()
}

/**
 * Computes occupied and overlapping world grid cells across active pieces without blocking movement.
 */
object OverlapDetector {
    fun analyze(
        pieces: Iterable<AssemblyPiece>,
        includeHidden: Boolean = false,
    ): OverlapReport {
        val grouped = LinkedHashMap<Vec3i, MutableList<WorldVoxel>>()
        for (piece in pieces) {
            if (!includeHidden && !piece.visible) continue
            for (voxel in piece.worldVoxels()) {
                grouped.getOrPut(voxel.worldPos) { ArrayList(2) }.add(voxel)
            }
        }
        val overlapping = LinkedHashMap<Vec3i, List<WorldVoxel>>()
        for ((pos, list) in grouped) {
            if (list.size >= 2) {
                overlapping[pos] = list
            }
        }
        return OverlapReport(
            occupiedCells = grouped,
            overlappingCells = overlapping,
        )
    }
}
