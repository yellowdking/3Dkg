package com.yellowdking.threedkg.core.sandbox

import com.yellowdking.threedkg.core.math.DiscreteRotation
import com.yellowdking.threedkg.core.math.IntBounds3
import com.yellowdking.threedkg.core.math.Mat4f
import com.yellowdking.threedkg.core.math.ScreenFlipDirection
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.math.ViewAxisMapper
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.scene.DemoScenes
import com.yellowdking.threedkg.core.scene.OverlapDetector
import com.yellowdking.threedkg.core.scene.OverlapReport
import com.yellowdking.threedkg.core.storage.PuzzleSlot

data class SandboxState(
    val pieces: List<AssemblyPiece> = emptyList(),
    val selectedPieceIds: Set<String> = emptySet(),
    val multiSelectMode: Boolean = false,
    val xrayFocusedPieceId: String? = null,
    val explodeFactor: Float = 0f,
    val nextGroupIndex: Int = 1,
    val undoStack: List<List<AssemblyPiece>> = emptyList(),
    val redoStack: List<List<AssemblyPiece>> = emptyList(),
) {
    val overlapReport: OverlapReport
        get() = OverlapDetector.analyze(pieces, includeHidden = false)

    val primarySelectedPiece: AssemblyPiece?
        get() = if (selectedPieceIds.size == 1) {
            val id = selectedPieceIds.first()
            pieces.firstOrNull { it.id == id }
        } else {
            null
        }

    val canMerge: Boolean
        get() = selectedPieceIds.count { id -> pieces.any { it.id == id } } >= 2

    val canSplit: Boolean
        get() = primarySelectedPiece?.isComposite == true

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun sceneCenter(): Vec3f {
        val visiblePositions = pieces
            .filter { it.visible && it.voxels.isNotEmpty() }
            .flatMap { it.worldPositions() }
        if (visiblePositions.isEmpty()) {
            return Vec3f(1.5f, 1.0f, 1.5f)
        }
        val b = IntBounds3.of(visiblePositions)
        return Vec3f(
            x = (b.min.x + b.max.x) * 0.5f,
            y = (b.min.y + b.max.y) * 0.5f,
            z = (b.min.z + b.max.z) * 0.5f,
        )
    }
}

/**
 * Pure-Kotlin MVI/UDF reducer for the Free Assembly Sandbox:
 * view-adaptive 90° flips, magnetic grid translations, non-blocking overlap detection,
 * hierarchical composite merge/split, visibility & X-ray focus, and exploded view.
 */
object SandboxEngine {
    const val MAX_HISTORY = 50
    private val GROUP_ID_REGEX = Regex("^group_(\\d+)$")

    fun fromSavedPieces(pieces: List<AssemblyPiece>): SandboxState {
        val nextIdx = computeNextGroupIndex(pieces)
        val firstVisibleId = pieces.firstOrNull { it.visible }?.id
        return SandboxState(
            pieces = pieces,
            selectedPieceIds = if (firstVisibleId != null) setOf(firstVisibleId) else emptySet(),
            nextGroupIndex = nextIdx,
        )
    }

    /**
     * Converts non-empty Editor slots (`A`..`D`, falling back to all non-empty slots if only `TARGET`
     * was populated) into centered tabletop pieces laid out without initial overlaps.
     */
    fun buildFreshPiecesFromSlots(slots: List<PuzzleSlot>): List<AssemblyPiece> {
        val primarySlots = slots.filter { it.voxels.isNotEmpty() && it.id != "TARGET" }
        val chosen = primarySlots.ifEmpty { slots.filter { it.voxels.isNotEmpty() } }
        if (chosen.isEmpty()) return emptyList()

        val result = ArrayList<AssemblyPiece>(chosen.size)
        var cursorX = 0
        var cursorZ = 0
        var rowMaxDepth = 0

        for (i in chosen.indices) {
            val slot = chosen[i]
            val rawBounds = IntBounds3.of(slot.voxels.map { it.localPos })
            val localAnchor = rawBounds.centerFloor()
            val centeredVoxels = slot.voxels.map { v ->
                v.copy(localPos = v.localPos - localAnchor, originOptionId = slot.id)
            }
            val minShifted = rawBounds.min - localAnchor
            val maxShifted = rawBounds.max - localAnchor
            val widthX = maxShifted.x - minShifted.x + 1
            val depthZ = maxShifted.z - minShifted.z + 1

            if (i > 0 && i % 2 == 0) {
                cursorX = 0
                cursorZ += rowMaxDepth + 1
                rowMaxDepth = 0
            }

            val worldOffset = Vec3i(
                x = cursorX - minShifted.x,
                y = -minShifted.y,
                z = cursorZ - minShifted.z,
            )
            result.add(
                AssemblyPiece(
                    id = slot.id,
                    displayName = slot.displayName,
                    optionColorId = slot.optionColorId,
                    voxels = centeredVoxels,
                    worldOffset = worldOffset,
                    rotation = DiscreteRotation.IDENTITY,
                ),
            )

            cursorX += widthX + 1
            if (depthZ > rowMaxDepth) rowMaxDepth = depthZ
        }

        return result
    }

    /**
     * Syncs newly populated Editor slots into the Sandbox without discarding existing
     * assembly transforms or merged groups.
     */
    fun syncWithEditorSlots(
        state: SandboxState,
        slots: List<PuzzleSlot>,
    ): SandboxState {
        if (state.pieces.isEmpty()) {
            val fresh = buildFreshPiecesFromSlots(slots)
            val firstId = fresh.firstOrNull()?.id
            return state.copy(
                pieces = fresh,
                selectedPieceIds = if (firstId != null) setOf(firstId) else emptySet(),
            )
        }

        val existingLeafIds = HashSet<String>()
        for (p in state.pieces) {
            collectLeafIds(p, existingLeafIds)
        }

        val candidates = slots.filter {
            it.voxels.isNotEmpty() && it.id != "TARGET" && it.id !in existingLeafIds
        }
        if (candidates.isEmpty()) return state

        val allExistingPoints = state.pieces.flatMap { it.worldPositions() }
        var nextX = if (allExistingPoints.isNotEmpty()) {
            IntBounds3.of(allExistingPoints).max.x + 2
        } else {
            0
        }

        val additions = ArrayList<AssemblyPiece>(candidates.size)
        for (slot in candidates) {
            val rawBounds = IntBounds3.of(slot.voxels.map { it.localPos })
            val anchor = rawBounds.centerFloor()
            val centered = slot.voxels.map { v ->
                v.copy(localPos = v.localPos - anchor, originOptionId = slot.id)
            }
            val minShifted = rawBounds.min - anchor
            val maxShifted = rawBounds.max - anchor
            val widthX = maxShifted.x - minShifted.x + 1
            additions.add(
                AssemblyPiece(
                    id = slot.id,
                    displayName = slot.displayName,
                    optionColorId = slot.optionColorId,
                    voxels = centered,
                    worldOffset = Vec3i(nextX - minShifted.x, -minShifted.y, -minShifted.z),
                    rotation = DiscreteRotation.IDENTITY,
                ),
            )
            nextX += widthX + 1
        }

        return state.copy(pieces = state.pieces + additions)
    }

    fun resetLayoutFromSlots(slots: List<PuzzleSlot>): SandboxState {
        val fresh = buildFreshPiecesFromSlots(slots)
        val firstId = fresh.firstOrNull()?.id
        return SandboxState(
            pieces = fresh,
            selectedPieceIds = if (firstId != null) setOf(firstId) else emptySet(),
        )
    }

    fun loadDemoScene(): SandboxState = fromSavedPieces(DemoScenes.createPhase2ShowcaseScene())

    fun selectPiece(state: SandboxState, pieceId: String?): SandboxState {
        if (pieceId == null) {
            return if (state.selectedPieceIds.isEmpty()) state else state.copy(selectedPieceIds = emptySet())
        }
        val target = state.pieces.firstOrNull { it.id == pieceId && it.visible } ?: return state
        return if (state.multiSelectMode) {
            val next = if (target.id in state.selectedPieceIds) {
                state.selectedPieceIds - target.id
            } else {
                state.selectedPieceIds + target.id
            }
            state.copy(selectedPieceIds = next)
        } else {
            state.copy(selectedPieceIds = setOf(target.id))
        }
    }

    fun toggleMultiSelect(state: SandboxState): SandboxState {
        val nextMulti = !state.multiSelectMode
        val nextSelected = if (!nextMulti && state.selectedPieceIds.size > 1) {
            val firstId = state.pieces.firstOrNull { it.id in state.selectedPieceIds }?.id
            if (firstId != null) setOf(firstId) else emptySet()
        } else {
            state.selectedPieceIds
        }
        return state.copy(multiSelectMode = nextMulti, selectedPieceIds = nextSelected)
    }

    fun toggleVisibility(state: SandboxState, pieceId: String): SandboxState {
        var found = false
        var nowVisible = true
        val nextPieces = state.pieces.map { p ->
            if (p.id == pieceId) {
                found = true
                nowVisible = !p.visible
                p.copy(visible = nowVisible)
            } else {
                p
            }
        }
        if (!found) return state
        val nextSelected = if (!nowVisible) state.selectedPieceIds - pieceId else state.selectedPieceIds
        val nextXray = if (!nowVisible && state.xrayFocusedPieceId == pieceId) {
            null
        } else {
            state.xrayFocusedPieceId
        }
        return state.copy(
            pieces = nextPieces,
            selectedPieceIds = nextSelected,
            xrayFocusedPieceId = nextXray,
        )
    }

    fun setXrayFocus(state: SandboxState, pieceId: String?): SandboxState {
        if (pieceId == null) {
            return if (state.xrayFocusedPieceId == null) state else state.copy(xrayFocusedPieceId = null)
        }
        val valid = state.pieces.any { it.id == pieceId && it.visible }
        val next = if (valid) pieceId else null
        return if (state.xrayFocusedPieceId == next) state else state.copy(xrayFocusedPieceId = next)
    }

    fun setExplodeFactor(state: SandboxState, factor: Float): SandboxState {
        val clamped = factor.coerceIn(0f, 1f)
        return if (state.explodeFactor == clamped) state else state.copy(explodeFactor = clamped)
    }

    fun flipSelected(
        state: SandboxState,
        viewMatrix: Mat4f,
        direction: ScreenFlipDirection,
    ): SandboxState {
        val selected = state.primarySelectedPiece ?: return state
        val axis = ViewAxisMapper.worldRotationAxisForFlip(viewMatrix, direction)
        val rotated = selected.rotatedAroundWorldPivot(axis = axis, quarterTurns = 1)
        val nextPieces = state.pieces.map { if (it.id == selected.id) rotated else it }
        return commitPieces(state, nextPieces)
    }

    fun translateSelected(
        state: SandboxState,
        delta: Vec3i,
        recordHistory: Boolean = true,
    ): SandboxState {
        if (delta == Vec3i.ZERO) return state
        val selected = state.primarySelectedPiece ?: return state
        val moved = selected.translatedBy(delta)
        val nextPieces = state.pieces.map { if (it.id == selected.id) moved else it }
        return if (recordHistory) {
            commitPieces(state, nextPieces)
        } else {
            state.copy(pieces = nextPieces)
        }
    }

    fun commitDragHistory(
        state: SandboxState,
        preDragPieces: List<AssemblyPiece>,
    ): SandboxState {
        if (state.pieces == preDragPieces) return state
        return state.copy(
            undoStack = pushHistory(state.undoStack, preDragPieces),
            redoStack = emptyList(),
        )
    }

    fun stepSelectedAlongDepthAxis(
        state: SandboxState,
        viewMatrix: Mat4f,
        steps: Int,
    ): SandboxState {
        if (steps == 0) return state
        val depthAxis = ViewAxisMapper.resolveBasis(viewMatrix).depthAxis
        return translateSelected(state, depthAxis.unit * steps, recordHistory = true)
    }

    fun mergeSelected(state: SandboxState): SandboxState {
        val toMerge = state.pieces.filter { it.id in state.selectedPieceIds }
        if (toMerge.size < 2) return state

        val mergedId = "group_${state.nextGroupIndex}"
        val merged = AssemblyPiece.merge(
            pieces = toMerge,
            mergedId = mergedId,
        )

        val firstIdx = state.pieces.indexOfFirst { it.id in state.selectedPieceIds }
        val nextPieces = ArrayList<AssemblyPiece>(state.pieces.size - toMerge.size + 1)
        var inserted = false
        for (i in state.pieces.indices) {
            val p = state.pieces[i]
            if (p.id in state.selectedPieceIds) {
                if (i == firstIdx && !inserted) {
                    nextPieces.add(merged)
                    inserted = true
                }
            } else {
                nextPieces.add(p)
            }
        }

        return commitPieces(state, nextPieces).copy(
            selectedPieceIds = setOf(merged.id),
            multiSelectMode = false,
            nextGroupIndex = state.nextGroupIndex + 1,
        )
    }

    fun splitSelected(state: SandboxState): SandboxState {
        val target = state.primarySelectedPiece ?: return state
        if (!target.isComposite) return state

        val children = target.split()
        val nextPieces = ArrayList<AssemblyPiece>(state.pieces.size + children.size - 1)
        for (p in state.pieces) {
            if (p.id == target.id) {
                nextPieces.addAll(children)
            } else {
                nextPieces.add(p)
            }
        }

        val firstChildId = children.firstOrNull()?.id
        return commitPieces(state, nextPieces).copy(
            selectedPieceIds = if (firstChildId != null) setOf(firstChildId) else emptySet(),
            xrayFocusedPieceId = if (state.xrayFocusedPieceId == target.id) null else state.xrayFocusedPieceId,
        )
    }

    fun undo(state: SandboxState): SandboxState {
        if (state.undoStack.isEmpty()) return state
        val previous = state.undoStack.last()
        val validSelection = state.selectedPieceIds.filterTo(LinkedHashSet()) { id ->
            previous.any { it.id == id && it.visible }
        }.ifEmpty {
            previous.firstOrNull { it.visible }?.let { setOf(it.id) } ?: emptySet()
        }
        return state.copy(
            pieces = previous,
            selectedPieceIds = validSelection,
            xrayFocusedPieceId = null,
            undoStack = state.undoStack.dropLast(1),
            redoStack = pushHistory(state.redoStack, state.pieces),
        )
    }

    fun redo(state: SandboxState): SandboxState {
        if (state.redoStack.isEmpty()) return state
        val next = state.redoStack.last()
        val validSelection = state.selectedPieceIds.filterTo(LinkedHashSet()) { id ->
            next.any { it.id == id && it.visible }
        }.ifEmpty {
            next.firstOrNull { it.visible }?.let { setOf(it.id) } ?: emptySet()
        }
        return state.copy(
            pieces = next,
            selectedPieceIds = validSelection,
            xrayFocusedPieceId = null,
            undoStack = pushHistory(state.undoStack, state.pieces),
            redoStack = state.redoStack.dropLast(1),
        )
    }

    private fun commitPieces(
        state: SandboxState,
        newPieces: List<AssemblyPiece>,
    ): SandboxState = state.copy(
        pieces = newPieces,
        undoStack = pushHistory(state.undoStack, state.pieces),
        redoStack = emptyList(),
    )

    private fun pushHistory(
        stack: List<List<AssemblyPiece>>,
        entry: List<AssemblyPiece>,
    ): List<List<AssemblyPiece>> {
        val appended = stack + listOf(entry)
        return if (appended.size > MAX_HISTORY) appended.drop(appended.size - MAX_HISTORY) else appended
    }

    private fun collectLeafIds(piece: AssemblyPiece, out: MutableSet<String>) {
        if (!piece.isComposite) {
            out.add(piece.id)
        } else {
            for (child in piece.sourceChildren) {
                collectLeafIds(child, out)
            }
        }
    }

    private fun computeNextGroupIndex(pieces: List<AssemblyPiece>): Int {
        var maxIdx = 0
        fun scan(piece: AssemblyPiece) {
            val match = GROUP_ID_REGEX.matchEntire(piece.id)
            if (match != null) {
                val n = match.groupValues[1].toIntOrNull() ?: 0
                if (n > maxIdx) maxIdx = n
            }
            for (c in piece.sourceChildren) scan(c)
        }
        for (p in pieces) scan(p)
        return maxIdx + 1
    }
}
