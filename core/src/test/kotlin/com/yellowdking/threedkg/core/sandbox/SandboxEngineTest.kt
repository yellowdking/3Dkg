package com.yellowdking.threedkg.core.sandbox

import com.yellowdking.threedkg.core.camera.CameraPreset
import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.math.ScreenFlipDirection
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import com.yellowdking.threedkg.core.storage.PuzzleSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SandboxEngineTest {
    private fun sampleSlots(): List<PuzzleSlot> = listOf(
        PuzzleSlot(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.DARK, "A"),
                LocalVoxel(Vec3i(0, 1, 0), BlockTone.WHITE, "A"),
            ),
        ),
        PuzzleSlot(
            id = "B",
            displayName = "B",
            optionColorId = 1,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.DARK, "B"),
                LocalVoxel(Vec3i(0, 0, 1), BlockTone.WHITE, "B"),
            ),
        ),
        PuzzleSlot(
            id = "C",
            displayName = "C",
            optionColorId = 2,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "C"),
                LocalVoxel(Vec3i(1, 0, 0), BlockTone.WHITE, "C"),
                LocalVoxel(Vec3i(1, 1, 0), BlockTone.DARK, "C"),
            ),
        ),
    )

    @Test
    fun buildSyncFlipMergeSecondaryMergeSplitAndUndoPreserveZeroDrift() {
        val slots = sampleSlots()
        var state = SandboxEngine.resetLayoutFromSlots(slots)
        assertEquals(3, state.pieces.size)
        assertFalse("Fresh layout must be disjoint", state.overlapReport.hasOverlap)

        val frontView = OrbitCameraState().withPreset(CameraPreset.FRONT).viewMatrix()

        // Move B onto A to confirm non-blocking overlap detection catches collision
        val aPos = state.pieces.first { it.id == "A" }.worldPositions().first()
        val bPos = state.pieces.first { it.id == "B" }.worldPositions().first()
        state = SandboxEngine.selectPiece(state, "B")
        state = SandboxEngine.translateSelected(state, aPos - bPos)
        assertTrue(state.overlapReport.hasOverlap)
        assertTrue(state.overlapReport.overlapCellCount >= 1)

        // Undo collision move -> clean again
        state = SandboxEngine.undo(state)
        assertFalse(state.overlapReport.hasOverlap)

        // Multi-select A & B (B is already selected) and merge -> A+B preserving originOptionId
        state = SandboxEngine.toggleMultiSelect(state)
        state = SandboxEngine.selectPiece(state, "A")
        assertTrue(state.canMerge)
        state = SandboxEngine.mergeSelected(state)
        assertEquals(2, state.pieces.size)
        val ab = state.primarySelectedPiece!!
        assertEquals("A+B", ab.displayName)
        assertEquals(setOf("A", "B"), ab.voxels.map { it.originOptionId }.toSet())

        // Rotate A+B and step along camera depth axis
        state = SandboxEngine.flipSelected(state, frontView, ScreenFlipDirection.TILT_RIGHT)
        state = SandboxEngine.stepSelectedAlongDepthAxis(state, frontView, 1)

        // Secondary merge (A+B) + C -> A+B+C
        state = SandboxEngine.toggleMultiSelect(state)
        state = SandboxEngine.selectPiece(state, "C")
        state = SandboxEngine.mergeSelected(state)
        assertEquals(1, state.pieces.size)
        val abc = state.primarySelectedPiece!!
        assertEquals("A+B+C", abc.displayName)
        assertEquals(setOf("A", "B", "C"), abc.voxels.map { it.originOptionId }.toSet())

        // Rotate combined group
        state = SandboxEngine.flipSelected(state, frontView, ScreenFlipDirection.TILT_UP)
        val expectedWorldVoxels = state.pieces.first().worldVoxels()
            .map { Triple(it.worldPos, it.tone, it.originOptionId) }
            .toSet()

        // Split outer (A+B)+C -> recovers A+B and C, then split A+B -> recovers A and B
        state = SandboxEngine.splitSelected(state)
        assertEquals(2, state.pieces.size)
        state = SandboxEngine.selectPiece(state, "group_1")
        state = SandboxEngine.splitSelected(state)
        assertEquals(3, state.pieces.size)

        val actualWorldVoxels = state.pieces
            .flatMap { it.worldVoxels() }
            .map { Triple(it.worldPos, it.tone, it.originOptionId) }
            .toSet()
        assertEquals(expectedWorldVoxels, actualWorldVoxels)

        // Syncing existing slots must NOT duplicate A, B, or C; adding D appends only D
        val withD = slots + PuzzleSlot(
            id = "D",
            displayName = "D",
            optionColorId = 3,
            voxels = listOf(LocalVoxel(Vec3i.ZERO, BlockTone.DARK, "D")),
        )
        state = SandboxEngine.syncWithEditorSlots(state, withD)
        assertEquals(4, state.pieces.size)
        assertNotNull(state.pieces.firstOrNull { it.id == "D" })
    }

    @Test
    fun visibilityXrayAndExplodeBehaveSafely() {
        var state = SandboxEngine.loadDemoScene()
        state = SandboxEngine.setXrayFocus(state, "C")
        assertEquals("C", state.xrayFocusedPieceId)

        // Hiding C clears selection & xray focus on C
        state = SandboxEngine.selectPiece(state, "C")
        state = SandboxEngine.toggleVisibility(state, "C")
        assertNull(state.xrayFocusedPieceId)
        assertFalse("C" in state.selectedPieceIds)

        val offsetsBefore = state.pieces.map { it.worldOffset }
        state = SandboxEngine.setExplodeFactor(state, 0.75f)
        assertEquals(0.75f, state.explodeFactor, 1e-5f)
        assertEquals(offsetsBefore, state.pieces.map { it.worldOffset })
    }
}
