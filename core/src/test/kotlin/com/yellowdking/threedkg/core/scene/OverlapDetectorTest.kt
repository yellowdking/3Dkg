package com.yellowdking.threedkg.core.scene

import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlapDetectorTest {
    @Test
    fun detectsDisjointTwoWayThreeWayAndResolvedOverlaps() {
        val pieceA = AssemblyPiece(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "A"),
            ),
        )
        val pieceB = AssemblyPiece(
            id = "B",
            displayName = "B",
            optionColorId = 1,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.DARK, "B"),
                LocalVoxel(Vec3i(0, 1, 0), BlockTone.WHITE, "B"),
            ),
            worldOffset = Vec3i(2, 0, 0),
        )
        val pieceC = AssemblyPiece(
            id = "C",
            displayName = "C",
            optionColorId = 2,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "C"),
            ),
            worldOffset = Vec3i(0, 2, 0),
        )

        val disjoint = OverlapDetector.analyze(listOf(pieceA, pieceB, pieceC))
        assertFalse(disjoint.hasOverlap)
        assertEquals(0, disjoint.overlapCellCount)
        assertEquals(5, disjoint.occupiedCells.size)

        // Move B to overlap A at (1, 0, 0), and C to overlap the same cell (1, 0, 0) -> 3-way overlap
        val overlappingB = pieceB.translatedBy(Vec3i(-1, 0, 0))
        val overlappingC = pieceC.translatedBy(Vec3i(1, -2, 0))
        val threeWay = OverlapDetector.analyze(listOf(pieceA, overlappingB, overlappingC))
        assertTrue(threeWay.hasOverlap)
        assertEquals(1, threeWay.overlapCellCount)
        assertEquals(3, threeWay.overlappingCells.getValue(Vec3i(1, 0, 0)).size)

        // Hidden piece should be ignored by default
        val hiddenB = overlappingB.copy(visible = false)
        val hiddenReport = OverlapDetector.analyze(listOf(pieceA, hiddenB))
        assertFalse(hiddenReport.hasOverlap)
    }

    @Test
    fun explodedLayoutSeparatesCentroidsWithoutMutatingLogicPositions() {
        val pieceA = AssemblyPiece(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A")),
            worldOffset = Vec3i(0, 0, 0),
        )
        val pieceB = AssemblyPiece(
            id = "B",
            displayName = "B",
            optionColorId = 1,
            voxels = listOf(LocalVoxel(Vec3i(0, 0, 0), BlockTone.DARK, "B")),
            worldOffset = Vec3i(2, 0, 0),
        )

        val zeroOffsets = ExplodedLayout.computeRenderOffsets(listOf(pieceA, pieceB), 0f)
        assertEquals(Vec3f.ZERO, zeroOffsets.getValue("A"))
        assertEquals(Vec3f.ZERO, zeroOffsets.getValue("B"))

        val fullOffsets = ExplodedLayout.computeRenderOffsets(listOf(pieceA, pieceB), 1f)
        assertTrue(fullOffsets.getValue("A").x < -1f)
        assertTrue(fullOffsets.getValue("B").x > 1f)
        // Integer logic coordinates remain unchanged
        assertEquals(Vec3i(0, 0, 0), pieceA.worldOffset)
        assertEquals(Vec3i(2, 0, 0), pieceB.worldOffset)
    }
}
