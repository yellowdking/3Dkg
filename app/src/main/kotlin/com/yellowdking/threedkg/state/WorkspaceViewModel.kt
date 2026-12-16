package com.yellowdking.threedkg.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yellowdking.threedkg.core.camera.CameraPreset
import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.editor.EditorEngine
import com.yellowdking.threedkg.core.editor.EditorState
import com.yellowdking.threedkg.core.editor.EditorTool
import com.yellowdking.threedkg.core.math.ScreenFlipDirection
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.picking.VoxelRaycaster
import com.yellowdking.threedkg.core.sandbox.MagneticDragMath
import com.yellowdking.threedkg.core.sandbox.MagneticDragSession
import com.yellowdking.threedkg.core.sandbox.SandboxEngine
import com.yellowdking.threedkg.core.sandbox.SandboxState
import com.yellowdking.threedkg.core.storage.PuzzleSnapshot
import com.yellowdking.threedkg.data.PuzzleRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

enum class WorkspaceMode {
    EDITOR,
    SANDBOX,
}

data class WorkspaceUiState(
    val mode: WorkspaceMode = WorkspaceMode.EDITOR,
    val editor: EditorState = EditorState(),
    val sandbox: SandboxState = SandboxState(),
    val editorCamera: OrbitCameraState = OrbitCameraState(
        target = EditorState().gridCenter,
        orthoHalfHeight = 3.0f,
    ),
    val sandboxCamera: OrbitCameraState = OrbitCameraState(
        orthoHalfHeight = 4.2f,
    ),
    val subtleTintEnabled: Boolean = false,
    val savedPuzzles: List<PuzzleSnapshot> = emptyList(),
    val showCameraPresets: Boolean = false,
    val showPuzzleSheet: Boolean = false,
    val optionsBarExpanded: Boolean = true,
    val hapticTickCounter: Long = 0L,
) {
    val activeCamera: OrbitCameraState
        get() = if (mode == WorkspaceMode.EDITOR) editorCamera else sandboxCamera
}

sealed interface WorkspaceIntent {
    data class SwitchMode(val mode: WorkspaceMode) : WorkspaceIntent

    // Shared camera & display
    data class OrbitCamera(val deltaYawRad: Float, val deltaPitchRad: Float) : WorkspaceIntent
    data class PanCamera(val deltaRightPx: Float, val deltaUpPx: Float, val viewportHeightPx: Int) : WorkspaceIntent
    data class ZoomCamera(val scaleFactor: Float) : WorkspaceIntent
    data object ToggleProjection : WorkspaceIntent
    data object ToggleSubtleTint : WorkspaceIntent
    data object ToggleCameraPresets : WorkspaceIntent
    data class ApplyCameraPreset(val preset: CameraPreset) : WorkspaceIntent

    // Editor intents
    data class SelectSlot(val slotId: String) : WorkspaceIntent
    data class SelectTool(val tool: EditorTool) : WorkspaceIntent
    data class SetBrushTone(val tone: BlockTone) : WorkspaceIntent
    data class SetGridSize(val size: Int) : WorkspaceIntent
    data class SetSliceMaxLayer(val maxLayer: Int?) : WorkspaceIntent
    data object EditorUndo : WorkspaceIntent
    data object EditorRedo : WorkspaceIntent
    data object ClearActiveSlot : WorkspaceIntent
    data class EditorTapViewport(
        val screenX: Float,
        val screenY: Float,
        val viewportWidthPx: Int,
        val viewportHeightPx: Int,
    ) : WorkspaceIntent

    // Sandbox intents
    data class SandboxTapViewport(
        val screenX: Float,
        val screenY: Float,
        val viewportWidthPx: Int,
        val viewportHeightPx: Int,
    ) : WorkspaceIntent

    data class SandboxSelectPiece(val pieceId: String?) : WorkspaceIntent
    data object SandboxToggleMultiSelect : WorkspaceIntent
    data class SandboxToggleVisibility(val pieceId: String) : WorkspaceIntent
    data class SandboxSetXrayFocus(val pieceId: String?) : WorkspaceIntent
    data class SandboxFlipSelected(val direction: ScreenFlipDirection) : WorkspaceIntent
    data class SandboxStepDepth(val steps: Int) : WorkspaceIntent
    data object SandboxMergeSelected : WorkspaceIntent
    data object SandboxSplitSelected : WorkspaceIntent
    data class SandboxSetExplode(val factor: Float) : WorkspaceIntent
    data object SandboxSyncFromEditor : WorkspaceIntent
    data object SandboxLoadDemo : WorkspaceIntent
    data object SandboxUndo : WorkspaceIntent
    data object SandboxRedo : WorkspaceIntent
    data object ToggleOptionsBarExpanded : WorkspaceIntent

    // Local puzzle library
    data class SetPuzzleSheetVisible(val visible: Boolean) : WorkspaceIntent
    data class SavePuzzleToLibrary(val name: String) : WorkspaceIntent
    data class LoadPuzzle(val puzzle: PuzzleSnapshot) : WorkspaceIntent
    data class RenamePuzzle(val id: String, val newName: String) : WorkspaceIntent
    data class DeletePuzzle(val id: String) : WorkspaceIntent
    data class CreateNewPuzzle(val gridSize: Int) : WorkspaceIntent
}

class WorkspaceViewModel(
    private val repository: PuzzleRepository,
) : ViewModel() {

    private val persistMutex = Mutex()
    private val _uiState = MutableStateFlow(loadInitialUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private var activeDragSession: MagneticDragSession? = null
    private var preDragPieces: List<AssemblyPiece>? = null
    private var sandboxCameraInitialized = _uiState.value.sandbox.pieces.isNotEmpty()

    fun dispatch(intent: WorkspaceIntent) {
        when (intent) {
            is WorkspaceIntent.SwitchMode -> {
                var synced = false
                _uiState.update { state ->
                    if (state.mode == intent.mode) return@update state
                    if (intent.mode == WorkspaceMode.SANDBOX) {
                        val nextSandbox = SandboxEngine.syncWithEditorSlots(state.sandbox, state.editor.slots)
                        synced = nextSandbox.pieces != state.sandbox.pieces
                        val nextSandboxCam = if (!sandboxCameraInitialized && nextSandbox.pieces.isNotEmpty()) {
                            sandboxCameraInitialized = true
                            state.sandboxCamera.copy(target = nextSandbox.sceneCenter())
                        } else {
                            state.sandboxCamera
                        }
                        state.copy(
                            mode = WorkspaceMode.SANDBOX,
                            sandbox = nextSandbox,
                            sandboxCamera = nextSandboxCam,
                            showCameraPresets = false,
                        )
                    } else {
                        state.copy(
                            mode = WorkspaceMode.EDITOR,
                            sandbox = state.sandbox.copy(xrayFocusedPieceId = null),
                            showCameraPresets = false,
                        )
                    }
                }
                if (synced) persistCurrentWorkspace()
            }

            is WorkspaceIntent.OrbitCamera -> updateActiveCamera {
                it.orbitBy(intent.deltaYawRad, intent.deltaPitchRad)
            }

            is WorkspaceIntent.PanCamera -> updateActiveCamera { cam ->
                val unitsPerPx = (2f * cam.orthoHalfHeight) / intent.viewportHeightPx.coerceAtLeast(1)
                cam.panByWorldScreenDelta(intent.deltaRightPx * unitsPerPx, intent.deltaUpPx * unitsPerPx)
            }

            is WorkspaceIntent.ZoomCamera -> updateActiveCamera { it.zoomBy(intent.scaleFactor) }
            WorkspaceIntent.ToggleProjection -> updateActiveCamera { it.toggleProjection() }
            WorkspaceIntent.ToggleSubtleTint -> _uiState.update {
                it.copy(subtleTintEnabled = !it.subtleTintEnabled)
            }

            WorkspaceIntent.ToggleCameraPresets -> _uiState.update {
                it.copy(showCameraPresets = !it.showCameraPresets)
            }

            is WorkspaceIntent.ApplyCameraPreset -> _uiState.update { state ->
                if (state.mode == WorkspaceMode.EDITOR) {
                    state.copy(
                        editorCamera = state.editorCamera.withPreset(intent.preset, state.editor.gridCenter),
                        showCameraPresets = false,
                    )
                } else {
                    state.copy(
                        sandboxCamera = state.sandboxCamera.withPreset(intent.preset, state.sandbox.sceneCenter()),
                        showCameraPresets = false,
                    )
                }
            }

            // --- Editor ---
            is WorkspaceIntent.SelectSlot -> updateEditor { EditorEngine.selectSlot(it, intent.slotId) }
            is WorkspaceIntent.SelectTool -> updateEditor { EditorEngine.selectTool(it, intent.tool) }
            is WorkspaceIntent.SetBrushTone -> updateEditor { EditorEngine.setBrushTone(it, intent.tone) }
            is WorkspaceIntent.SetSliceMaxLayer -> updateEditor(persist = false) {
                EditorEngine.setSliceMaxLayer(it, intent.maxLayer)
            }

            is WorkspaceIntent.SetGridSize -> {
                var changed = false
                _uiState.update { state ->
                    val nextEditor = EditorEngine.setGridSize(state.editor, intent.size)
                    changed = nextEditor.slots != state.editor.slots || nextEditor.gridSize != state.editor.gridSize
                    val nextCam = if (nextEditor.gridSize != state.editor.gridSize) {
                        state.editorCamera.copy(
                            target = nextEditor.gridCenter,
                            orthoHalfHeight = defaultHalfHeightFor(nextEditor.gridSize),
                        )
                    } else {
                        state.editorCamera
                    }
                    state.copy(editor = nextEditor, editorCamera = nextCam)
                }
                if (changed) persistCurrentWorkspace()
            }

            WorkspaceIntent.EditorUndo -> updateEditor(triggerHaptic = true) { EditorEngine.undo(it) }
            WorkspaceIntent.EditorRedo -> updateEditor(triggerHaptic = true) { EditorEngine.redo(it) }
            WorkspaceIntent.ClearActiveSlot -> updateEditor(triggerHaptic = true) {
                EditorEngine.clearActiveSlot(it)
            }

            is WorkspaceIntent.EditorTapViewport -> {
                var didMutate = false
                _uiState.update { state ->
                    val aspect = intent.viewportWidthPx.toFloat() /
                        intent.viewportHeightPx.coerceAtLeast(1).toFloat()
                    val ray = VoxelRaycaster.unprojectScreenRay(
                        screenX = intent.screenX,
                        screenY = intent.screenY,
                        viewportWidth = intent.viewportWidthPx.toFloat(),
                        viewportHeight = intent.viewportHeightPx.toFloat(),
                        viewMatrix = state.editorCamera.viewMatrix(),
                        projMatrix = state.editorCamera.projMatrix(aspect),
                    ) ?: return@update state

                    val result = EditorEngine.handleRayTap(state.editor, ray)
                    if (!result.mutated) return@update state
                    didMutate = true
                    state.copy(
                        editor = result.state,
                        hapticTickCounter = state.hapticTickCounter + 1L,
                    )
                }
                if (didMutate) persistCurrentWorkspace()
            }

            // --- Sandbox ---
            is WorkspaceIntent.SandboxTapViewport -> {
                _uiState.update { state ->
                    val aspect = intent.viewportWidthPx.toFloat() /
                        intent.viewportHeightPx.coerceAtLeast(1).toFloat()
                    val ray = VoxelRaycaster.unprojectScreenRay(
                        screenX = intent.screenX,
                        screenY = intent.screenY,
                        viewportWidth = intent.viewportWidthPx.toFloat(),
                        viewportHeight = intent.viewportHeightPx.toFloat(),
                        viewMatrix = state.sandboxCamera.viewMatrix(),
                        projMatrix = state.sandboxCamera.projMatrix(aspect),
                    ) ?: return@update state
                    val hit = VoxelRaycaster.raycastPieces(ray, state.sandbox.pieces)
                    state.copy(sandbox = SandboxEngine.selectPiece(state.sandbox, hit?.pieceId))
                }
            }

            is WorkspaceIntent.SandboxSelectPiece -> updateSandbox(persist = false) {
                SandboxEngine.selectPiece(it, intent.pieceId)
            }

            WorkspaceIntent.SandboxToggleMultiSelect -> updateSandbox(persist = false) {
                SandboxEngine.toggleMultiSelect(it)
            }

            is WorkspaceIntent.SandboxToggleVisibility -> updateSandbox(persist = true) {
                SandboxEngine.toggleVisibility(it, intent.pieceId)
            }

            is WorkspaceIntent.SandboxSetXrayFocus -> updateSandbox(persist = false) {
                SandboxEngine.setXrayFocus(it, intent.pieceId)
            }

            is WorkspaceIntent.SandboxFlipSelected -> updateSandbox(persist = true, triggerHaptic = true) {
                SandboxEngine.flipSelected(it, _uiState.value.sandboxCamera.viewMatrix(), intent.direction)
            }

            is WorkspaceIntent.SandboxStepDepth -> updateSandbox(persist = true, triggerHaptic = true) {
                SandboxEngine.stepSelectedAlongDepthAxis(
                    it,
                    _uiState.value.sandboxCamera.viewMatrix(),
                    intent.steps,
                )
            }

            WorkspaceIntent.SandboxMergeSelected -> updateSandbox(persist = true, triggerHaptic = true) {
                SandboxEngine.mergeSelected(it)
            }

            WorkspaceIntent.SandboxSplitSelected -> updateSandbox(persist = true, triggerHaptic = true) {
                SandboxEngine.splitSelected(it)
            }

            is WorkspaceIntent.SandboxSetExplode -> updateSandbox(persist = false) {
                SandboxEngine.setExplodeFactor(it, intent.factor)
            }

            WorkspaceIntent.SandboxSyncFromEditor -> {
                _uiState.update { state ->
                    val reset = SandboxEngine.resetLayoutFromSlots(state.editor.slots)
                    sandboxCameraInitialized = true
                    state.copy(
                        sandbox = reset,
                        sandboxCamera = state.sandboxCamera.copy(target = reset.sceneCenter()),
                    )
                }
                persistCurrentWorkspace()
            }

            WorkspaceIntent.SandboxLoadDemo -> {
                _uiState.update { state ->
                    val demo = SandboxEngine.loadDemoScene()
                    sandboxCameraInitialized = true
                    state.copy(
                        sandbox = demo,
                        sandboxCamera = state.sandboxCamera.copy(target = demo.sceneCenter()),
                    )
                }
                persistCurrentWorkspace()
            }

            WorkspaceIntent.SandboxUndo -> updateSandbox(persist = true, triggerHaptic = true) {
                SandboxEngine.undo(it)
            }

            WorkspaceIntent.SandboxRedo -> updateSandbox(persist = true, triggerHaptic = true) {
                SandboxEngine.redo(it)
            }

            WorkspaceIntent.ToggleOptionsBarExpanded -> _uiState.update {
                it.copy(optionsBarExpanded = !it.optionsBarExpanded)
            }

            // --- Local Puzzle Library ---
            is WorkspaceIntent.SetPuzzleSheetVisible -> _uiState.update {
                it.copy(showPuzzleSheet = intent.visible)
            }

            is WorkspaceIntent.SavePuzzleToLibrary -> {
                val snapshot = buildSnapshot(_uiState.value)
                val cleanName = intent.name.trim().ifEmpty { snapshot.name }
                viewModelScope.launch(Dispatchers.IO) {
                    val updatedList = persistMutex.withLock {
                        val saved = repository.saveToLibrary(snapshot, cleanName)
                        repository.saveCurrentWorkspace(snapshot.copy(name = cleanName))
                        saved
                    }
                    _uiState.update { state ->
                        state.copy(
                            editor = state.editor.copy(puzzleName = cleanName),
                            savedPuzzles = updatedList,
                        )
                    }
                }
            }

            is WorkspaceIntent.LoadPuzzle -> {
                val loadedEditor = EditorEngine.fromSnapshot(intent.puzzle)
                val loadedSandbox = SandboxEngine.fromSavedPieces(intent.puzzle.sandboxPieces)
                sandboxCameraInitialized = loadedSandbox.pieces.isNotEmpty()
                _uiState.update { state ->
                    state.copy(
                        editor = loadedEditor,
                        sandbox = loadedSandbox,
                        editorCamera = OrbitCameraState(
                            target = loadedEditor.gridCenter,
                            orthoHalfHeight = defaultHalfHeightFor(loadedEditor.gridSize),
                            projectionMode = state.editorCamera.projectionMode,
                        ),
                        sandboxCamera = OrbitCameraState(
                            target = loadedSandbox.sceneCenter(),
                            orthoHalfHeight = 4.2f,
                            projectionMode = state.sandboxCamera.projectionMode,
                        ),
                        showPuzzleSheet = false,
                    )
                }
                persistCurrentWorkspace()
            }

            is WorkspaceIntent.RenamePuzzle -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val updated = persistMutex.withLock {
                        repository.renameInLibrary(intent.id, intent.newName)
                    }
                    _uiState.update { state ->
                        val nextEditor = if (state.editor.puzzleId == intent.id && intent.newName.isNotBlank()) {
                            state.editor.copy(puzzleName = intent.newName.trim())
                        } else {
                            state.editor
                        }
                        state.copy(editor = nextEditor, savedPuzzles = updated)
                    }
                }
            }

            is WorkspaceIntent.DeletePuzzle -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val updated = persistMutex.withLock {
                        repository.deleteFromLibrary(intent.id)
                    }
                    _uiState.update { it.copy(savedPuzzles = updated) }
                }
            }

            is WorkspaceIntent.CreateNewPuzzle -> {
                val freshSnapshot = PuzzleSnapshot.createEmpty(
                    id = "puzzle_${UUID.randomUUID()}",
                    name = "新题目",
                    gridSize = intent.gridSize.coerceIn(3, 5),
                    nowMs = System.currentTimeMillis(),
                )
                val freshEditor = EditorEngine.fromSnapshot(freshSnapshot)
                sandboxCameraInitialized = false
                _uiState.update { state ->
                    state.copy(
                        editor = freshEditor,
                        sandbox = SandboxState(),
                        editorCamera = OrbitCameraState(
                            target = freshEditor.gridCenter,
                            orthoHalfHeight = defaultHalfHeightFor(freshEditor.gridSize),
                            projectionMode = state.editorCamera.projectionMode,
                        ),
                        sandboxCamera = OrbitCameraState(
                            orthoHalfHeight = 4.2f,
                            projectionMode = state.sandboxCamera.projectionMode,
                        ),
                        showPuzzleSheet = false,
                    )
                }
                persistCurrentWorkspace()
            }
        }
    }

    fun tryStartPieceDrag(screenX: Float, screenY: Float, viewportW: Int, viewportH: Int): Boolean {
        val state = _uiState.value
        if (state.mode != WorkspaceMode.SANDBOX) return false
        val selected = state.sandbox.primarySelectedPiece ?: return false
        val aspect = viewportW.toFloat() / viewportH.coerceAtLeast(1).toFloat()
        val viewMatrix = state.sandboxCamera.viewMatrix()
        val ray = VoxelRaycaster.unprojectScreenRay(
            screenX = screenX,
            screenY = screenY,
            viewportWidth = viewportW.toFloat(),
            viewportHeight = viewportH.toFloat(),
            viewMatrix = viewMatrix,
            projMatrix = state.sandboxCamera.projMatrix(aspect),
        ) ?: return false

        val session = MagneticDragMath.beginDrag(selected, ray, viewMatrix) ?: return false
        activeDragSession = session
        preDragPieces = state.sandbox.pieces
        return true
    }

    fun movePieceDrag(screenX: Float, screenY: Float, viewportW: Int, viewportH: Int) {
        val session = activeDragSession ?: return
        val state = _uiState.value
        val aspect = viewportW.toFloat() / viewportH.coerceAtLeast(1).toFloat()
        val ray = VoxelRaycaster.unprojectScreenRay(
            screenX = screenX,
            screenY = screenY,
            viewportWidth = viewportW.toFloat(),
            viewportHeight = viewportH.toFloat(),
            viewMatrix = state.sandboxCamera.viewMatrix(),
            projMatrix = state.sandboxCamera.projMatrix(aspect),
        ) ?: return

        val update = MagneticDragMath.updateDrag(session, ray) ?: return
        activeDragSession = update.session
        if (update.stepDelta != Vec3i.ZERO) {
            _uiState.update { cur ->
                val nextSandbox = SandboxEngine.translateSelected(
                    cur.sandbox,
                    update.stepDelta,
                    recordHistory = false,
                )
                cur.copy(
                    sandbox = nextSandbox,
                    hapticTickCounter = cur.hapticTickCounter + 1L,
                )
            }
        }
    }

    fun endPieceDrag() {
        val baseline = preDragPieces
        activeDragSession = null
        preDragPieces = null
        if (baseline != null) {
            var moved = false
            _uiState.update { state ->
                if (state.sandbox.pieces == baseline) return@update state
                moved = true
                state.copy(sandbox = SandboxEngine.commitDragHistory(state.sandbox, baseline))
            }
            if (moved) persistCurrentWorkspace()
        }
    }

    private fun updateActiveCamera(transform: (OrbitCameraState) -> OrbitCameraState) {
        _uiState.update { state ->
            if (state.mode == WorkspaceMode.EDITOR) {
                state.copy(editorCamera = transform(state.editorCamera))
            } else {
                state.copy(sandboxCamera = transform(state.sandboxCamera))
            }
        }
    }

    private fun updateEditor(
        persist: Boolean = true,
        triggerHaptic: Boolean = false,
        transform: (EditorState) -> EditorState,
    ) {
        var changed = false
        _uiState.update { state ->
            val next = transform(state.editor)
            if (next == state.editor) return@update state
            changed = true
            state.copy(
                editor = next,
                hapticTickCounter = if (triggerHaptic) state.hapticTickCounter + 1L else state.hapticTickCounter,
            )
        }
        if (changed && persist) persistCurrentWorkspace()
    }

    private fun updateSandbox(
        persist: Boolean,
        triggerHaptic: Boolean = false,
        transform: (SandboxState) -> SandboxState,
    ) {
        var changed = false
        _uiState.update { state ->
            val next = transform(state.sandbox)
            if (next == state.sandbox) return@update state
            changed = true
            state.copy(
                sandbox = next,
                hapticTickCounter = if (triggerHaptic) state.hapticTickCounter + 1L else state.hapticTickCounter,
            )
        }
        if (changed && persist) persistCurrentWorkspace()
    }

    private fun persistCurrentWorkspace() {
        val snapshot = buildSnapshot(_uiState.value)
        viewModelScope.launch(Dispatchers.IO) {
            persistMutex.withLock {
                repository.saveCurrentWorkspace(snapshot)
            }
        }
    }

    private fun buildSnapshot(state: WorkspaceUiState): PuzzleSnapshot = PuzzleSnapshot(
        id = state.editor.puzzleId,
        name = state.editor.puzzleName,
        gridSize = state.editor.gridSize,
        slots = state.editor.slots,
        sandboxPieces = state.sandbox.pieces,
        updatedAtEpochMs = System.currentTimeMillis(),
    )

    private fun loadInitialUiState(): WorkspaceUiState {
        val restored = repository.loadCurrentWorkspace()
        val library = repository.listSavedPuzzles()
        val editor = if (restored != null) {
            EditorEngine.fromSnapshot(restored)
        } else {
            EditorEngine.fromSnapshot(
                PuzzleSnapshot.createEmpty(
                    id = "puzzle_${UUID.randomUUID()}",
                    name = "未命名",
                    gridSize = 3,
                    nowMs = System.currentTimeMillis(),
                ),
            )
        }
        val sandbox = if (restored != null && restored.sandboxPieces.isNotEmpty()) {
            SandboxEngine.fromSavedPieces(restored.sandboxPieces)
        } else {
            SandboxState()
        }
        return WorkspaceUiState(
            editor = editor,
            sandbox = sandbox,
            editorCamera = OrbitCameraState(
                target = editor.gridCenter,
                orthoHalfHeight = defaultHalfHeightFor(editor.gridSize),
            ),
            sandboxCamera = OrbitCameraState(
                target = sandbox.sceneCenter(),
                orthoHalfHeight = 4.2f,
            ),
            savedPuzzles = library,
        )
    }

    companion object {
        private fun defaultHalfHeightFor(gridSize: Int): Float = when (gridSize) {
            3 -> 3.0f
            4 -> 3.7f
            else -> 4.3f
        }

        fun factory(repository: PuzzleRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WorkspaceViewModel(repository) as T
                }
            }
    }
}
