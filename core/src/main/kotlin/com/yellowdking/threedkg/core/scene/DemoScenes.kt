package com.yellowdking.threedkg.core.scene

import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel

/**
 * Built-in test scenes used for rendering verification and quick inspection.
 */
object DemoScenes {
    const val DEFAULT_GRID_SIZE = 5

    /**
     * Hardcoded Phase 2 concave multi-option scene featuring:
     * - A merged concave `A+B` group with dual-origin edge colors (`A` blue, `B` orange)
     * - A concave U-notch `C` piece with adjacent dark blocks and inner silhouette corners
     * - A 3D corner step `D` piece mixing white and dark blocks
     */
    fun createPhase2ShowcaseScene(): List<AssemblyPiece> {
        val pieceA = AssemblyPiece(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "A"),
                LocalVoxel(Vec3i(0, 1, 0), BlockTone.WHITE, "A"),
                LocalVoxel(Vec3i(0, 0, 1), BlockTone.DARK, "A"),
            ),
            worldOffset = Vec3i(0, 0, 0),
        )

        val pieceB = AssemblyPiece(
            id = "B",
            displayName = "B",
            optionColorId = 1,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.DARK, "B"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "B"),
                LocalVoxel(Vec3i(1, 0, 1), BlockTone.WHITE, "B"),
            ),
            worldOffset = Vec3i(1, 1, 0),
        )

        val mergedAb = AssemblyPiece.merge(
            pieces = listOf(pieceA, pieceB),
            mergedId = "group_ab",
            mergedDisplayName = "A+B",
            mergedColorId = 0,
        )

        val pieceC = AssemblyPiece(
            id = "C",
            displayName = "C",
            optionColorId = 2,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "C"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "C"),
                LocalVoxel(Vec3i(2, 0, 0), BlockTone.DARK, "C"),
                LocalVoxel(Vec3i(0, 1, 0), BlockTone.DARK, "C"),
                LocalVoxel(Vec3i(2, 1, 0), BlockTone.WHITE, "C"),
            ),
            worldOffset = Vec3i(1, 0, 3),
        )

        val pieceD = AssemblyPiece(
            id = "D",
            displayName = "D",
            optionColorId = 3,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "D"),
                LocalVoxel(Vec3i(0, 1, 0), BlockTone.DARK, "D"),
                LocalVoxel(Vec3i(0, 2, 0), BlockTone.WHITE, "D"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "D"),
                LocalVoxel(Vec3i(0, 0, 1), BlockTone.DARK, "D"),
            ),
            worldOffset = Vec3i(3, 0, 0),
        )

        return listOf(mergedAb, pieceC, pieceD)
    }
}
