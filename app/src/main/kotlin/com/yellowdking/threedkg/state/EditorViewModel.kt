package com.yellowdking.threedkg.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yellowdking.threedkg.core.camera.CameraPreset
import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.editor.EditorEngine
import com.yellowdking.threedkg.core.editor.EditorState
import com.yellowdking.threedkg.core.editor.EditorTool
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.picking.VoxelRaycaster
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

data class EditorUiState(
    val editor: EditorState = EditorState(),
    val camera: OrbitCameraState = OrbitCameraState(
        target = EditorState().gridCenter,
        orthoHalfHeight = 3.2f,
    ),
    val subtleTintEnabled: Boolean = false,
    val savedPuzzles: List<PuzzleSnapshot> = emptyList(),
    val showCameraPresets: Boolean = false,
    val showPuzzleSheet: Boolean = false,
    val editHapticCounter: Long = 0L,
)

sealed interface EditorIntent {
    data class SelectSlot(val slotId: String) : EditorIntent
    data class SelectTool(val tool: EditorTool) : EditorIntent
    data class SetBrushTone(val tone: BlockTone) : EditorIntent
    data class SetGridSize(val size: Int) : EditorIntent
    data class SetSliceMaxLayer(val maxLayer: Int?) : EditorIntent
    data object Undo : EditorIntent
    data object Redo : EditorIntent
    data object ClearActiveSlot : EditorIntent
    data class TapViewport(
        val screenX: Float,
        val screenY: Float,
        val viewportWidthPx: Int,
        val viewportHeightPx: Int,
    ) : EditorIntent

    data class OrbitCamera(val deltaYawRad: Float, val deltaPitchRad: Float) : EditorIntent
    data class PanCamera(val deltaRightPx: Float, val deltaUpPx: Float, val viewportHeightPx: Int) : EditorIntent
    data class ZoomCamera(val scaleFactor: Float) : EditorIntent
    data object ToggleProjection : EditorIntent
    data object ToggleSubtleTint : EditorIntent
    data object ToggleCameraPresets : EditorIntent
    data class ApplyCameraPreset(val preset: CameraPreset) : EditorIntent

    data class SetPuzzleSheetVisible(val visible: Boolean) : EditorIntent
    data class SavePuzzleToLibrary(val name: String) : EditorIntent
    data class LoadPuzzle(val puzzle: PuzzleSnapshot) : EditorIntent
    data class RenamePuzzle(val id: String, val newName: String) : EditorIntent
    data class DeletePuzzle(val id: String) : EditorIntent
    data class CreateNewPuzzle(val gridSize: Int) : EditorIntent
}

class EditorViewModel(
    private val repository: PuzzleRepository,
) : ViewModel() {

    private val persistMutex = Mutex()
    private val _uiState = MutableStateFlow(loadInitialUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    fun dispatch(intent: EditorIntent) {
        when (intent) {
            is EditorIntent.SelectSlot -> updateEditor { EditorEngine.selectSlot(it, intent.slotId) }
            is EditorIntent.SelectTool -> updateEditor { EditorEngine.selectTool(it, intent.tool) }
            is EditorIntent.SetBrushTone -> updateEditor { EditorEngine.setBrushTone(it, intent.tone) }
            is EditorIntent.SetSliceMaxLayer -> updateEditor(persist = false) {
                EditorEngine.setSliceMaxLayer(it, intent.maxLayer)
            }

            is EditorIntent.SetGridSize -> {
                var changed = false
                _uiState.update { state ->
                    val nextEditor = EditorEngine.setGridSize(state.editor, intent.size)
                    changed = nextEditor.slots != state.editor.slots || nextEditor.gridSize != state.editor.gridSize
                    val nextCamera = if (nextEditor.gridSize != state.editor.gridSize) {
                        state.camera.copy(
                            target = nextEditor.gridCenter,
                            orthoHalfHeight = defaultHalfHeightFor(nextEditor.gridSize),
                        )
                    } else {
                        state.camera
                    }
                    state.copy(editor = nextEditor, camera = nextCamera)
                }
                if (changed) persistCurrentWorkspace()
            }

            EditorIntent.Undo -> updateEditor(triggerHaptic = true) { EditorEngine.undo(it) }
            EditorIntent.Redo -> updateEditor(triggerHaptic = true) { EditorEngine.redo(it) }
            EditorIntent.ClearActiveSlot -> updateEditor(triggerHaptic = true) {
                EditorEngine.clearActiveSlot(it)
            }

            is EditorIntent.TapViewport -> {
                var didMutate = false
                _uiState.update { state ->
                    val aspect = intent.viewportWidthPx.toFloat() /
                        intent.viewportHeightPx.coerceAtLeast(1).toFloat()
                    val ray = VoxelRaycaster.unprojectScreenRay(
                        screenX = intent.screenX,
                        screenY = intent.screenY,
                        viewportWidth = intent.viewportWidthPx.toFloat(),
                        viewportHeight = intent.viewportHeightPx.toFloat(),
                        viewMatrix = state.camera.viewMatrix(),
                        projMatrix = state.camera.projMatrix(aspect),
                    ) ?: return@update state

                    val result = EditorEngine.handleRayTap(state.editor, ray)
                    if (!result.mutated) return@update state
                    didMutate = true
                    state.copy(
                        editor = result.state,
                        editHapticCounter = state.editHapticCounter + 1L,
                    )
                }
                if (didMutate) persistCurrentWorkspace()
            }

            is EditorIntent.OrbitCamera -> _uiState.update {
                it.copy(camera = it.camera.orbitBy(intent.deltaYawRad, intent.deltaPitchRad))
            }

            is EditorIntent.PanCamera -> _uiState.update {
                val unitsPerPx = (2f * it.camera.orthoHalfHeight) /
                    intent.viewportHeightPx.coerceAtLeast(1)
                it.copy(
                    camera = it.camera.panByWorldScreenDelta(
                        intent.deltaRightPx * unitsPerPx,
                        intent.deltaUpPx * unitsPerPx,
                    ),
                )
            }

            is EditorIntent.ZoomCamera -> _uiState.update {
                it.copy(camera = it.camera.zoomBy(intent.scaleFactor))
            }

            EditorIntent.ToggleProjection -> _uiState.update {
                it.copy(camera = it.camera.toggleProjection())
            }

            EditorIntent.ToggleSubtleTint -> _uiState.update {
                it.copy(subtleTintEnabled = !it.subtleTintEnabled)
            }

            EditorIntent.ToggleCameraPresets -> _uiState.update {
                it.copy(showCameraPresets = !it.showCameraPresets)
            }

            is EditorIntent.ApplyCameraPreset -> _uiState.update {
                it.copy(
                    camera = it.camera.withPreset(intent.preset, newTarget = it.editor.gridCenter),
                    showCameraPresets = false,
                )
            }

            is EditorIntent.SetPuzzleSheetVisible -> _uiState.update {
                it.copy(showPuzzleSheet = intent.visible)
            }

            is EditorIntent.SavePuzzleToLibrary -> {
                val snapshot = _uiState.value.editor.toPuzzleSnapshot(System.currentTimeMillis())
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

            is EditorIntent.LoadPuzzle -> {
                val loaded = EditorEngine.fromSnapshot(intent.puzzle)
                _uiState.update { state ->
                    state.copy(
                        editor = loaded,
                        camera = OrbitCameraState(
                            target = loaded.gridCenter,
                            orthoHalfHeight = defaultHalfHeightFor(loaded.gridSize),
                            projectionMode = state.camera.projectionMode,
                        ),
                        showPuzzleSheet = false,
                    )
                }
                persistCurrentWorkspace()
            }

            is EditorIntent.RenamePuzzle -> {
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

            is EditorIntent.DeletePuzzle -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val updated = persistMutex.withLock {
                        repository.deleteFromLibrary(intent.id)
                    }
                    _uiState.update { it.copy(savedPuzzles = updated) }
                }
            }

            is EditorIntent.CreateNewPuzzle -> {
                val freshSnapshot = PuzzleSnapshot.createEmpty(
                    id = "puzzle_${UUID.randomUUID()}",
                    name = "新题目",
                    gridSize = intent.gridSize.coerceIn(3, 5),
                    nowMs = System.currentTimeMillis(),
                )
                val freshEditor = EditorEngine.fromSnapshot(freshSnapshot)
                _uiState.update { state ->
                    state.copy(
                        editor = freshEditor,
                        camera = OrbitCameraState(
                            target = freshEditor.gridCenter,
                            orthoHalfHeight = defaultHalfHeightFor(freshEditor.gridSize),
                            projectionMode = state.camera.projectionMode,
                        ),
                        showPuzzleSheet = false,
                    )
                }
                persistCurrentWorkspace()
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
                editHapticCounter = if (triggerHaptic) state.editHapticCounter + 1L else state.editHapticCounter,
            )
        }
        if (changed && persist) {
            persistCurrentWorkspace()
        }
    }

    private fun persistCurrentWorkspace() {
        val snapshot = _uiState.value.editor.toPuzzleSnapshot(System.currentTimeMillis())
        viewModelScope.launch(Dispatchers.IO) {
            persistMutex.withLock {
                repository.saveCurrentWorkspace(snapshot)
            }
        }
    }

    private fun loadInitialUiState(): EditorUiState {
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
        return EditorUiState(
            editor = editor,
            camera = OrbitCameraState(
                target = editor.gridCenter,
                orthoHalfHeight = defaultHalfHeightFor(editor.gridSize),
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
                    return EditorViewModel(repository) as T
                }
            }
    }
}
