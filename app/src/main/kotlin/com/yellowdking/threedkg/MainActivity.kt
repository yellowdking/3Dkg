package com.yellowdking.threedkg

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yellowdking.threedkg.data.PuzzleRepository
import com.yellowdking.threedkg.state.WorkspaceIntent
import com.yellowdking.threedkg.state.WorkspaceMode
import com.yellowdking.threedkg.state.WorkspaceViewModel
import com.yellowdking.threedkg.ui.editor.EditorScreen
import com.yellowdking.threedkg.ui.editor.PuzzleLibrarySheet
import com.yellowdking.threedkg.ui.sandbox.SandboxScreen

class MainActivity : ComponentActivity() {
    private val workspaceViewModel: WorkspaceViewModel by viewModels {
        WorkspaceViewModel.factory(PuzzleRepository(applicationContext.filesDir))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
            ),
        )
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    background = Color(0xFFF3F5F8),
                    surface = Color(0xFFFFFFFF),
                    primary = Color(0xFF2563EB),
                    onSurface = Color(0xFF111827),
                ),
            ) {
                WorkspaceRoot(viewModel = workspaceViewModel)
            }
        }
    }
}

@Composable
private fun WorkspaceRoot(viewModel: WorkspaceViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val hasOverlayToDismiss = uiState.showPuzzleSheet ||
        uiState.showCameraPresets ||
        (uiState.mode == WorkspaceMode.SANDBOX && uiState.sandbox.multiSelectMode)

    BackHandler(enabled = hasOverlayToDismiss) {
        when {
            uiState.showPuzzleSheet -> {
                viewModel.dispatch(WorkspaceIntent.SetPuzzleSheetVisible(false))
            }
            uiState.showCameraPresets -> {
                viewModel.dispatch(WorkspaceIntent.ToggleCameraPresets)
            }
            uiState.mode == WorkspaceMode.SANDBOX && uiState.sandbox.multiSelectMode -> {
                viewModel.dispatch(WorkspaceIntent.SandboxToggleMultiSelect)
            }
        }
    }

    when (uiState.mode) {
        WorkspaceMode.EDITOR -> EditorScreen(
            uiState = uiState,
            viewModel = viewModel,
        )

        WorkspaceMode.SANDBOX -> SandboxScreen(
            uiState = uiState,
            viewModel = viewModel,
        )
    }

    if (uiState.showPuzzleSheet) {
        PuzzleLibrarySheet(
            currentName = uiState.editor.puzzleName,
            currentGridSize = uiState.editor.gridSize,
            savedPuzzles = uiState.savedPuzzles,
            onDismiss = { viewModel.dispatch(WorkspaceIntent.SetPuzzleSheetVisible(false)) },
            onSaveCurrent = { name -> viewModel.dispatch(WorkspaceIntent.SavePuzzleToLibrary(name)) },
            onCreateNew = { size -> viewModel.dispatch(WorkspaceIntent.CreateNewPuzzle(size)) },
            onLoadPuzzle = { puzzle -> viewModel.dispatch(WorkspaceIntent.LoadPuzzle(puzzle)) },
            onRenamePuzzle = { id, newName ->
                viewModel.dispatch(WorkspaceIntent.RenamePuzzle(id, newName))
            },
            onDeletePuzzle = { id -> viewModel.dispatch(WorkspaceIntent.DeletePuzzle(id)) },
        )
    }
}
