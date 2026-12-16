package com.yellowdking.threedkg.core.editor

import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import com.yellowdking.threedkg.core.picking.Ray3f
import com.yellowdking.threedkg.core.picking.VoxelRaycaster
import com.yellowdking.threedkg.core.storage.PuzzleSlot
import com.yellowdking.threedkg.core.storage.PuzzleSnapshot

enum class EditorTool {
    ADD,
    PAINT,
    ERASE,
}

data class EditorState(
    val puzzleId: String = "workspace_default",
    val puzzleName: String = "未命名",
    val gridSize: Int = 3,
    val slots: List<PuzzleSlot> = PuzzleSnapshot.defaultSlots(),
    val activeSlotId: String = "A",
    val activeTool: EditorTool = EditorTool.ADD,
    val brushTone: BlockTone = BlockTone.WHITE,
    val sliceMaxLayer: Int? = null,
    val undoStack: List<List<PuzzleSlot>> = emptyList(),
    val redoStack: List<List<PuzzleSlot>> = emptyList(),
) {
    val activeSlot: PuzzleSlot
        get() = slots.firstOrNull { it.id == activeSlotId } ?: slots.first()

    val effectiveMaxLayer: Int
        get() = (sliceMaxLayer ?: gridSize).coerceIn(1, gridSize)

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    val gridCenter: Vec3f
        get() {
            val c = (gridSize - 1) * 0.5f
            return Vec3f(c, c, c)
        }

    fun toPuzzleSnapshot(nowMs: Long = 0L): PuzzleSnapshot = PuzzleSnapshot(
        id = puzzleId,
        name = puzzleName,
        gridSize = gridSize,
        slots = slots,
        updatedAtEpochMs = nowMs,
    )
}

data class EditorTapResult(
    val state: EditorState,
    val mutated: Boolean,
    val affectedPos: Vec3i? = null,
)

/**
 * Pure Kotlin MVI/UDF reducer for the Module Editor (Add / Paint / Erase, Layer Slicer, Undo/Redo).
 */
object EditorEngine {
    const val MAX_HISTORY = 50
    val SUPPORTED_GRID_SIZES = listOf(3, 4, 5)

    fun fromSnapshot(snapshot: PuzzleSnapshot): EditorState {
        val safeGrid = if (snapshot.gridSize in SUPPORTED_GRID_SIZES) snapshot.gridSize else 3
        val safeSlots = snapshot.slots.ifEmpty { PuzzleSnapshot.defaultSlots() }
        return EditorState(
            puzzleId = snapshot.id,
            puzzleName = snapshot.name,
            gridSize = safeGrid,
            slots = safeSlots,
            activeSlotId = safeSlots.first().id,
        )
    }

    fun selectSlot(state: EditorState, slotId: String): EditorState {
        if (state.slots.none { it.id == slotId } || state.activeSlotId == slotId) {
            return state
        }
        return state.copy(activeSlotId = slotId)
    }

    fun selectTool(state: EditorState, tool: EditorTool): EditorState =
        if (state.activeTool == tool) state else state.copy(activeTool = tool)

    fun setBrushTone(state: EditorState, tone: BlockTone): EditorState =
        if (state.brushTone == tone) state else state.copy(brushTone = tone)

    fun setSliceMaxLayer(state: EditorState, maxLayer: Int?): EditorState {
        val normalized = maxLayer?.coerceIn(1, state.gridSize)
        return if (state.sliceMaxLayer == normalized) state else state.copy(sliceMaxLayer = normalized)
    }

    fun setGridSize(state: EditorState, newSize: Int): EditorState {
        require(newSize in SUPPORTED_GRID_SIZES) { "Unsupported grid size: $newSize" }
        if (state.gridSize == newSize) return state

        val clippedSlots = state.slots.map { slot ->
            val kept = slot.voxels.filter { v ->
                v.localPos.x in 0 until newSize &&
                    v.localPos.y in 0 until newSize &&
                    v.localPos.z in 0 until newSize
            }
            if (kept.size == slot.voxels.size) slot else slot.copy(voxels = kept)
        }

        val changed = clippedSlots != state.slots
        val nextUndo = if (changed) pushHistory(state.undoStack, state.slots) else state.undoStack
        val nextRedo = if (changed) emptyList() else state.redoStack
        return state.copy(
            gridSize = newSize,
            slots = clippedSlots,
            sliceMaxLayer = state.sliceMaxLayer?.coerceIn(1, newSize),
            undoStack = nextUndo,
            redoStack = nextRedo,
        )
    }

    fun handleRayTap(state: EditorState, ray: Ray3f): EditorTapResult {
        val slot = state.activeSlot
        val maxY = state.effectiveMaxLayer
        val occupied = HashMap<Vec3i, LocalVoxel>(slot.voxels.size)
        val visiblePositions = ArrayList<Vec3i>(slot.voxels.size)
        for (v in slot.voxels) {
            occupied[v.localPos] = v
            if (v.localPos.y < maxY) {
                visiblePositions.add(v.localPos)
            }
        }

        val voxelHit = VoxelRaycaster.raycastVoxels(ray, visiblePositions)

        return when (state.activeTool) {
            EditorTool.ADD -> {
                val targetPos = voxelHit?.spawnNeighborPos
                    ?: VoxelRaycaster.raycastFloorGrid(ray, state.gridSize)?.gridPos
                    ?: return EditorTapResult(state, mutated = false)

                if (targetPos.x !in 0 until state.gridSize ||
                    targetPos.y !in 0 until maxY ||
                    targetPos.z !in 0 until state.gridSize ||
                    targetPos in occupied
                ) {
                    return EditorTapResult(state, mutated = false)
                }

                val newVoxel = LocalVoxel(
                    localPos = targetPos,
                    tone = state.brushTone,
                    originOptionId = slot.id,
                )
                val updatedSlots = replaceSlotVoxels(state.slots, slot.id, slot.voxels + newVoxel)
                EditorTapResult(
                    state = commitSlots(state, updatedSlots),
                    mutated = true,
                    affectedPos = targetPos,
                )
            }

            EditorTool.PAINT -> {
                val hit = voxelHit ?: return EditorTapResult(state, mutated = false)
                val existing = occupied[hit.voxelPos] ?: return EditorTapResult(state, mutated = false)
                val nextTone = if (existing.tone == BlockTone.WHITE) BlockTone.DARK else BlockTone.WHITE
                val updatedVoxels = slot.voxels.map { v ->
                    if (v.localPos == hit.voxelPos) v.copy(tone = nextTone) else v
                }
                val updatedSlots = replaceSlotVoxels(state.slots, slot.id, updatedVoxels)
                EditorTapResult(
                    state = commitSlots(state, updatedSlots).copy(brushTone = nextTone),
                    mutated = true,
                    affectedPos = hit.voxelPos,
                )
            }

            EditorTool.ERASE -> {
                val hit = voxelHit ?: return EditorTapResult(state, mutated = false)
                val updatedVoxels = slot.voxels.filterNot { it.localPos == hit.voxelPos }
                if (updatedVoxels.size == slot.voxels.size) {
                    return EditorTapResult(state, mutated = false)
                }
                val updatedSlots = replaceSlotVoxels(state.slots, slot.id, updatedVoxels)
                EditorTapResult(
                    state = commitSlots(state, updatedSlots),
                    mutated = true,
                    affectedPos = hit.voxelPos,
                )
            }
        }
    }

    fun undo(state: EditorState): EditorState {
        if (state.undoStack.isEmpty()) return state
        val previous = state.undoStack.last()
        return state.copy(
            slots = previous,
            undoStack = state.undoStack.dropLast(1),
            redoStack = pushHistory(state.redoStack, state.slots),
        )
    }

    fun redo(state: EditorState): EditorState {
        if (state.redoStack.isEmpty()) return state
        val next = state.redoStack.last()
        return state.copy(
            slots = next,
            undoStack = pushHistory(state.undoStack, state.slots),
            redoStack = state.redoStack.dropLast(1),
        )
    }

    fun clearActiveSlot(state: EditorState): EditorState {
        val slot = state.activeSlot
        if (slot.voxels.isEmpty()) return state
        val updatedSlots = replaceSlotVoxels(state.slots, slot.id, emptyList())
        return commitSlots(state, updatedSlots)
    }

    private fun replaceSlotVoxels(
        slots: List<PuzzleSlot>,
        slotId: String,
        newVoxels: List<LocalVoxel>,
    ): List<PuzzleSlot> = slots.map { s ->
        if (s.id == slotId) s.copy(voxels = newVoxels) else s
    }

    private fun commitSlots(
        state: EditorState,
        newSlots: List<PuzzleSlot>,
    ): EditorState = state.copy(
        slots = newSlots,
        undoStack = pushHistory(state.undoStack, state.slots),
        redoStack = emptyList(),
    )

    private fun pushHistory(
        stack: List<List<PuzzleSlot>>,
        entry: List<PuzzleSlot>,
    ): List<List<PuzzleSlot>> {
        val appended = stack + listOf(entry)
        return if (appended.size > MAX_HISTORY) appended.drop(appended.size - MAX_HISTORY) else appended
    }
}
