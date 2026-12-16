package com.yellowdking.threedkg.core.model

import com.yellowdking.threedkg.core.math.DiscreteRotation
import com.yellowdking.threedkg.core.math.SignedAxis
import com.yellowdking.threedkg.core.math.Vec3i
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssemblyPieceMergeSplitTest {
    private data class VoxelSignature(
        val worldPos: Vec3i,
        val tone: BlockTone,
        val originOptionId: String,
    )

    private fun AssemblyPiece.signatureSet(): Set<VoxelSignature> =
        worldVoxels().map { VoxelSignature(it.worldPos, it.tone, it.originOptionId) }.toSet()

    @Test
    fun mergeRotateTranslateAndSplitRestoresExactWorldVoxelsAndOriginIds() {
        val pieceA = AssemblyPiece(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "A"),
                LocalVoxel(Vec3i(0, 1, 0), BlockTone.WHITE, "A"),
            ),
            worldOffset = Vec3i(1, 0, 2),
        )
        val pieceB = AssemblyPiece(
            id = "B",
            displayName = "B",
            optionColorId = 1,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.DARK, "B"),
                LocalVoxel(Vec3i(0, 0, 1), BlockTone.WHITE, "B"),
                LocalVoxel(Vec3i(1, 1, 0), BlockTone.DARK, "B"),
            ),
            worldOffset = Vec3i(3, 1, 2),
            rotation = DiscreteRotation.ROT_POS_Y_90,
        )

        val expectedBeforeTransform = pieceA.signatureSet() + pieceB.signatureSet()
        val merged = AssemblyPiece.merge(listOf(pieceA, pieceB), mergedId = "group_ab")
        assertTrue(merged.isComposite)
        assertEquals("A+B", merged.displayName)
        assertEquals(expectedBeforeTransform, merged.signatureSet())

        // Verify originOptionId stays intact on voxels inside the merged piece
        assertEquals(3, merged.voxels.count { it.originOptionId == "A" })
        assertEquals(3, merged.voxels.count { it.originOptionId == "B" })

        // Rotate and translate merged piece across negative coordinates
        val transformed = merged
            .rotatedAroundWorldAxis(SignedAxis.POS_X, quarterTurns = 1)
            .rotatedAroundWorldAxis(SignedAxis.NEG_Z, quarterTurns = 2)
            .translatedBy(Vec3i(-5, 3, -2))
            .rotatedAroundWorldPivot(SignedAxis.POS_Y, quarterTurns = 1)

        val expectedCombinedAfterTransform = transformed.signatureSet()
        val splitPieces = transformed.split()
        assertEquals(2, splitPieces.size)
        assertFalse(splitPieces[0].isComposite)
        assertFalse(splitPieces[1].isComposite)

        val actualCombinedFromChildren = splitPieces.flatMap { it.signatureSet() }.toSet()
        assertEquals(expectedCombinedAfterTransform, actualCombinedFromChildren)
    }

    @Test
    fun hierarchicalNestedMergeAndSplitPreservesZeroDrift() {
        val pieceA = AssemblyPiece(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "A"),
            ),
            worldOffset = Vec3i(-2, 0, 1),
        )
        val pieceB = AssemblyPiece(
            id = "B",
            displayName = "B",
            optionColorId = 1,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.DARK, "B"),
                LocalVoxel(Vec3i(0, 1, 0), BlockTone.WHITE, "B"),
            ),
            worldOffset = Vec3i(0, 2, -1),
        )
        val pieceC = AssemblyPiece(
            id = "C",
            displayName = "C",
            optionColorId = 2,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "C"),
                LocalVoxel(Vec3i(0, 0, -1), BlockTone.DARK, "C"),
                LocalVoxel(Vec3i(1, 0, -1), BlockTone.WHITE, "C"),
            ),
            worldOffset = Vec3i(3, -1, 4),
            rotation = DiscreteRotation.ROT_POS_Z_90,
        )

        val ab = AssemblyPiece.merge(listOf(pieceA, pieceB), mergedId = "group_ab")
            .rotatedAroundWorldAxis(SignedAxis.POS_Y, 1)
            .translatedBy(Vec3i(2, -1, 3))

        val abc = AssemblyPiece.merge(listOf(ab, pieceC), mergedId = "group_abc")
            .rotatedAroundWorldAxis(SignedAxis.NEG_X, 1)
            .rotatedAroundWorldAxis(SignedAxis.POS_Z, 1)
            .translatedBy(Vec3i(-4, 5, -3))

        assertEquals("A+B+C", abc.displayName)
        val expectedAll = abc.signatureSet()

        val outerSplit = abc.split()
        assertEquals(2, outerSplit.size)
        val recoveredAb = outerSplit[0].rotatedAroundWorldPivot(SignedAxis.POS_Z, quarterTurns = 3)
        val recoveredC = outerSplit[1]

        val innerSplit = recoveredAb.split()
        assertEquals(2, innerSplit.size)

        val finalAll = innerSplit[0].signatureSet() + innerSplit[1].signatureSet() + recoveredC.signatureSet()
        // Outer split without extra inner rotation must equal expectedAll; then rotating recoveredAb
        // and splitting must still match recoveredAb.signatureSet().
        assertEquals(expectedAll, outerSplit.flatMap { it.signatureSet() }.toSet())
        assertEquals(recoveredAb.signatureSet() + recoveredC.signatureSet(), finalAll)
    }

    @Test
    fun jsonSerializationRoundTripPreservesCompositeAndSplit() {
        val pieceA = AssemblyPiece(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A")),
            worldOffset = Vec3i(1, 2, 3),
        )
        val pieceB = AssemblyPiece(
            id = "B",
            displayName = "B",
            optionColorId = 1,
            voxels = listOf(LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "B")),
            worldOffset = Vec3i(2, 2, 3),
        )
        val merged = AssemblyPiece.merge(listOf(pieceA, pieceB), mergedId = "group_1")
            .rotatedAroundWorldAxis(SignedAxis.POS_Y, 1)

        val encoded = Json.encodeToString(merged)
        val decoded = Json.decodeFromString<AssemblyPiece>(encoded)

        assertEquals(merged, decoded)
        assertEquals(merged.signatureSet(), decoded.split().flatMap { it.signatureSet() }.toSet())
    }
}
