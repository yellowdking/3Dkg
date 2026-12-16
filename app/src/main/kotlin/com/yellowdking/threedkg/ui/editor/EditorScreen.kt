package com.yellowdking.threedkg.ui.editor

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yellowdking.threedkg.core.camera.CameraPreset
import com.yellowdking.threedkg.core.camera.ProjectionMode
import com.yellowdking.threedkg.core.editor.EditorEngine
import com.yellowdking.threedkg.core.editor.EditorTool
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.OptionPalette
import com.yellowdking.threedkg.render.RenderSceneSnapshot
import com.yellowdking.threedkg.state.WorkspaceIntent
import com.yellowdking.threedkg.state.WorkspaceMode
import com.yellowdking.threedkg.state.WorkspaceUiState
import com.yellowdking.threedkg.state.WorkspaceViewModel
import com.yellowdking.threedkg.ui.VoxelViewport
import com.yellowdking.threedkg.ui.common.CompactChipButton
import com.yellowdking.threedkg.ui.common.FloatingCapsule
import com.yellowdking.threedkg.ui.common.WorkspaceModeTabs

@Composable
fun EditorScreen(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current

    LaunchedEffect(uiState.hapticTickCounter) {
        if (uiState.hapticTickCounter > 0L) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val activePiece = remember(uiState.editor.activeSlot) {
        uiState.editor.activeSlot.toAssemblyPiece()
    }
    val renderSnapshot = remember(
        activePiece,
        uiState.editorCamera,
        uiState.editor.gridSize,
        uiState.subtleTintEnabled,
        uiState.editor.sliceMaxLayer,
    ) {
        RenderSceneSnapshot(
            pieces = listOf(activePiece),
            selectedPieceIds = setOf(activePiece.id),
            camera = uiState.editorCamera,
            gridSize = uiState.editor.gridSize,
            subtleTintEnabled = uiState.subtleTintEnabled,
            explodeFactor = 0f,
            sliceMaxLayer = uiState.editor.sliceMaxLayer,
            showReferenceCage = true,
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        VoxelViewport(
            snapshot = renderSnapshot,
            onTap = { x, y, w, h ->
                viewModel.dispatch(WorkspaceIntent.EditorTapViewport(x, y, w, h))
            },
            onOrbitDelta = { dYaw, dPitch ->
                viewModel.dispatch(WorkspaceIntent.OrbitCamera(dYaw, dPitch))
            },
            onPanDelta = { dx, dy, h ->
                viewModel.dispatch(WorkspaceIntent.PanCamera(dx, dy, h))
            },
            onZoomScale = { scale ->
                viewModel.dispatch(WorkspaceIntent.ZoomCamera(scale))
            },
            modifier = Modifier.fillMaxSize(),
        )

        TopOverlayControls(
            uiState = uiState,
            onDispatch = viewModel::dispatch,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )

        LayerSlicerBar(
            gridSize = uiState.editor.gridSize,
            sliceMaxLayer = uiState.editor.sliceMaxLayer,
            onSliceChanged = { layer ->
                viewModel.dispatch(WorkspaceIntent.SetSliceMaxLayer(layer))
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .displayCutoutPadding()
                .padding(end = 12.dp),
        )

        BottomToolDock(
            activeTool = uiState.editor.activeTool,
            brushTone = uiState.editor.brushTone,
            onSelectTool = { viewModel.dispatch(WorkspaceIntent.SelectTool(it)) },
            onSelectTone = { viewModel.dispatch(WorkspaceIntent.SetBrushTone(it)) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun TopOverlayControls(
    uiState: WorkspaceUiState,
    onDispatch: (WorkspaceIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Row 1: Mode tabs + Grid size / Puzzle | Projection + Subtle tint + Camera presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WorkspaceModeTabs(
                    activeMode = WorkspaceMode.EDITOR,
                    onSelectMode = { onDispatch(WorkspaceIntent.SwitchMode(it)) },
                )
                FloatingCapsule {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        CompactChipButton(
                            label = "题目",
                            selected = false,
                            onClick = { onDispatch(WorkspaceIntent.SetPuzzleSheetVisible(true)) },
                        )
                        for (size in EditorEngine.SUPPORTED_GRID_SIZES) {
                            CompactChipButton(
                                label = "${size}³",
                                selected = uiState.editor.gridSize == size,
                                onClick = { onDispatch(WorkspaceIntent.SetGridSize(size)) },
                            )
                        }
                    }
                }
            }

            FloatingCapsule(modifier = Modifier.padding(start = 6.dp)) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    CompactChipButton(
                        label = if (uiState.editorCamera.projectionMode == ProjectionMode.ORTHOGRAPHIC) {
                            "正交"
                        } else {
                            "透视"
                        },
                        selected = false,
                        onClick = { onDispatch(WorkspaceIntent.ToggleProjection) },
                    )
                    CompactChipButton(
                        label = "微染",
                        selected = uiState.subtleTintEnabled,
                        onClick = { onDispatch(WorkspaceIntent.ToggleSubtleTint) },
                    )
                    CompactChipButton(
                        label = "视角",
                        selected = uiState.showCameraPresets,
                        onClick = { onDispatch(WorkspaceIntent.ToggleCameraPresets) },
                    )
                }
            }
        }

        if (uiState.showCameraPresets) {
            FloatingCapsule(modifier = Modifier.align(Alignment.End)) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val presets = listOf(
                        CameraPreset.ISOMETRIC to "等轴",
                        CameraPreset.TOP to "顶",
                        CameraPreset.FRONT to "前",
                        CameraPreset.BACK to "后",
                        CameraPreset.LEFT to "左",
                        CameraPreset.RIGHT to "右",
                    )
                    for ((preset, label) in presets) {
                        CompactChipButton(
                            label = label,
                            selected = false,
                            onClick = { onDispatch(WorkspaceIntent.ApplyCameraPreset(preset)) },
                        )
                    }
                }
            }
        }

        // Row 2: Option slots (A/B/C/D/目标) + Undo/Redo/Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingCapsule {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (slot in uiState.editor.slots) {
                        val selected = slot.id == uiState.editor.activeSlotId
                        val accent = Color(OptionPalette.specFor(slot.optionColorId).argb.toInt())
                        val count = slot.voxels.size
                        val label = if (count > 0) "${slot.displayName} $count" else slot.displayName
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) accent.copy(alpha = 0.14f) else Color.Transparent,
                                )
                                .clickable { onDispatch(WorkspaceIntent.SelectSlot(slot.id)) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(accent, CircleShape),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) Color(0xFF111827) else Color(0xFF4B5563),
                            )
                        }
                    }
                }
            }

            FloatingCapsule(modifier = Modifier.padding(start = 8.dp)) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { onDispatch(WorkspaceIntent.EditorUndo) },
                        enabled = uiState.editor.canUndo,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("撤销", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(
                        onClick = { onDispatch(WorkspaceIntent.EditorRedo) },
                        enabled = uiState.editor.canRedo,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("重做", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(
                        onClick = { onDispatch(WorkspaceIntent.ClearActiveSlot) },
                        enabled = uiState.editor.activeSlot.voxels.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("清空", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomToolDock(
    activeTool: EditorTool,
    brushTone: BlockTone,
    onSelectTool: (EditorTool) -> Unit,
    onSelectTone: (BlockTone) -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingCapsule(modifier = modifier, elevationDp = 6) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tools = listOf(
                EditorTool.ADD to "添加",
                EditorTool.PAINT to "涂色",
                EditorTool.ERASE to "擦除",
            )
            for ((tool, label) in tools) {
                val selected = activeTool == tool
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) Color(0xFF2563EB) else Color(0xFFF3F4F6),
                        )
                        .clickable { onSelectTool(tool) }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) Color.White else Color(0xFF374151),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .size(width = 1.dp, height = 22.dp)
                    .background(Color(0xFFE5E7EB)),
            )

            ToneSwatchButton(
                tone = BlockTone.WHITE,
                label = "白",
                selected = brushTone == BlockTone.WHITE,
                onClick = { onSelectTone(BlockTone.WHITE) },
            )
            ToneSwatchButton(
                tone = BlockTone.DARK,
                label = "黑",
                selected = brushTone == BlockTone.DARK,
                onClick = { onSelectTone(BlockTone.DARK) },
            )
        }
    }
}

@Composable
private fun ToneSwatchButton(
    tone: BlockTone,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val swatchColor = if (tone == BlockTone.WHITE) Color(0xFFF8F9FA) else Color(0xFF2D3138)
    val swatchBorder = if (tone == BlockTone.WHITE) Color(0xFFCBD5E1) else Color(0xFF1F2937)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0xFFEFF6FF) else Color.Transparent)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Color(0xFF2563EB) else Color(0xFFE5E7EB),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(swatchColor)
                .border(1.dp, swatchBorder, RoundedCornerShape(4.dp)),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFF111827),
        )
    }
}
