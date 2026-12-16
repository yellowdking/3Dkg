package com.yellowdking.threedkg.core.editor

import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import com.yellowdking.threedkg.core.picking.Ray3f
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorEngineTest {
    @Test
    fun addPaintEraseAndUndoRedoWorkAccurately() {
        var state = EditorState(gridSize = 4)

        // Floor placement at (1, 0, 2)
        val floorRay = Ray3f(Vec3f(1.1f, 8f, 2.1f), Vec3f(0f, -1f, 0f))
        val firstAdd = EditorEngine.handleRayTap(state, floorRay)
        assertTrue(firstAdd.mutated)
        assertEquals(Vec3i(1, 0, 2), firstAdd.affectedPos)
        state = firstAdd.state

        // Grow upward (+Y) on top of (1, 0, 2) with DARK brush
        state = EditorEngine.setBrushTone(state, BlockTone.DARK)
        val growUp = EditorEngine.handleRayTap(state, floorRay)
        assertTrue(growUp.mutated)
        assertEquals(Vec3i(1, 1, 2), growUp.affectedPos)
        state = growUp.state
        assertEquals(2, state.activeSlot.voxels.size)
        assertEquals(BlockTone.DARK, state.activeSlot.voxels.last().tone)

        // Paint top block back to WHITE
        state = EditorEngine.selectTool(state, EditorTool.PAINT)
        val painted = EditorEngine.handleRayTap(state, floorRay)
        assertTrue(painted.mutated)
        state = painted.state
        assertEquals(BlockTone.WHITE, state.activeSlot.voxels.first { it.localPos == Vec3i(1, 1, 2) }.tone)
        assertEquals(BlockTone.WHITE, state.brushTone)

        // Erase top block
        state = EditorEngine.selectTool(state, EditorTool.ERASE)
        val erased = EditorEngine.handleRayTap(state, floorRay)
        assertTrue(erased.mutated)
        state = erased.state
        assertEquals(1, state.activeSlot.voxels.size)

        // Undo erase -> restores 2 blocks; redo -> back to 1 block
        state = EditorEngine.undo(state)
        assertEquals(2, state.activeSlot.voxels.size)
        state = EditorEngine.redo(state)
        assertEquals(1, state.activeSlot.voxels.size)

        // New mutation clears redo stack
        state = EditorEngine.selectTool(state, EditorTool.ADD)
        val addAgain = EditorEngine.handleRayTap(state, floorRay)
        assertTrue(addAgain.mutated)
        assertFalse(addAgain.state.canRedo)
    }

    @Test
    fun layerSlicerAllowsEditingEnclosedInteriorIn5x5x5WithoutTouchingHiddenLayers() {
        // Build outer 5x5x5 shell around interior (2, 1, 2), with upper roof at y=2..4 blocking (2, 1, 2)
        val initialVoxels = buildList {
            // Interior block at (2, 1, 2)
            add(LocalVoxel(Vec3i(2, 1, 2), BlockTone.WHITE, "A"))
            // Roof block directly above at (2, 2, 2) and (2, 3, 2)
            add(LocalVoxel(Vec3i(2, 2, 2), BlockTone.DARK, "A"))
            add(LocalVoxel(Vec3i(2, 3, 2), BlockTone.DARK, "A"))
            // Surrounding walls on layer 1
            add(LocalVoxel(Vec3i(1, 1, 2), BlockTone.DARK, "A"))
            add(LocalVoxel(Vec3i(3, 1, 2), BlockTone.DARK, "A"))
        }

        var state = EditorState(gridSize = 5).let { base ->
            base.copy(slots = base.slots.map { if (it.id == "A") it.copy(voxels = initialVoxels) else it })
        }

        val topDownCenterRay = Ray3f(Vec3f(2f, 10f, 2f), Vec3f(0f, -1f, 0f))

        // Without slicing, PAINT hits roof (2, 3, 2)
        state = EditorEngine.selectTool(state, EditorTool.PAINT)
        val unSlicedPaint = EditorEngine.handleRayTap(state, topDownCenterRay)
        assertEquals(Vec3i(2, 3, 2), unSlicedPaint.affectedPos)

        // With Layer Slicer at 2 (visible y in 0..1), PAINT reaches enclosed (2, 1, 2) cleanly
        state = EditorEngine.setSliceMaxLayer(state, 2)
        val slicedPaint = EditorEngine.handleRayTap(state, topDownCenterRay)
        assertTrue(slicedPaint.mutated)
        assertEquals(Vec3i(2, 1, 2), slicedPaint.affectedPos)
        state = slicedPaint.state
        assertEquals(BlockTone.DARK, state.activeSlot.voxels.first { it.localPos == Vec3i(2, 1, 2) }.tone)
        // Upper roof blocks remain untouched
        assertNotNull(state.activeSlot.voxels.firstOrNull { it.localPos == Vec3i(2, 2, 2) })
        assertNotNull(state.activeSlot.voxels.firstOrNull { it.localPos == Vec3i(2, 3, 2) })

        // ADD on top of (2, 1, 2) would spawn at hidden y=2, so it must be rejected
        state = EditorEngine.selectTool(state, EditorTool.ADD)
        val blockedSpawn = EditorEngine.handleRayTap(state, topDownCenterRay)
        assertFalse(blockedSpawn.mutated)
    }

    @Test
    fun gridShrinkClipsOutOfBoundsUndoablyAndClearSlotIsUndoable() {
        var state = EditorState(gridSize = 5)
        state = state.copy(
            slots = state.slots.map {
                if (it.id == "A") {
                    it.copy(
                        voxels = listOf(
                            LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                            LocalVoxel(Vec3i(4, 4, 4), BlockTone.DARK, "A"),
                        ),
                    )
                } else {
                    it
                }
            },
        )

        state = EditorEngine.setGridSize(state, 3)
        assertEquals(3, state.gridSize)
        assertEquals(1, state.activeSlot.voxels.size)
        assertTrue(state.canUndo)

        state = EditorEngine.undo(state)
        assertEquals(2, state.activeSlot.voxels.size)

        state = EditorEngine.clearActiveSlot(state)
        assertEquals(0, state.activeSlot.voxels.size)
        state = EditorEngine.undo(state)
        assertEquals(2, state.activeSlot.voxels.size)
    }
}
