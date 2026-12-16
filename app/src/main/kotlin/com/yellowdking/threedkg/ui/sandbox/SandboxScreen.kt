package com.yellowdking.threedkg.ui.sandbox

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yellowdking.threedkg.core.camera.CameraPreset
import com.yellowdking.threedkg.core.camera.ProjectionMode
import com.yellowdking.threedkg.core.math.ScreenFlipDirection
import com.yellowdking.threedkg.core.math.ViewAxisMapper
import com.yellowdking.threedkg.core.model.AssemblyPiece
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

@Composable
fun SandboxScreen(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val sandbox = uiState.sandbox
    val overlapReport = remember(sandbox.pieces) { sandbox.overlapReport }

    LaunchedEffect(uiState.hapticTickCounter) {
        if (uiState.hapticTickCounter > 0L) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    val renderSnapshot = remember(
        sandbox.pieces,
        sandbox.selectedPieceIds,
        sandbox.xrayFocusedPieceId,
        sandbox.explodeFactor,
        overlapReport,
        uiState.sandboxCamera,
        uiState.editor.gridSize,
        uiState.subtleTintEnabled,
    ) {
        RenderSceneSnapshot(
            pieces = sandbox.pieces,
            selectedPieceIds = sandbox.selectedPieceIds,
            camera = uiState.sandboxCamera,
            gridSize = uiState.editor.gridSize,
            subtleTintEnabled = uiState.subtleTintEnabled,
            explodeFactor = sandbox.explodeFactor,
            overlapCells = overlapReport.overlappingCells.keys,
            xrayFocusedPieceId = sandbox.xrayFocusedPieceId,
            showReferenceCage = false,
        )
    }

    val depthAxisLabel = remember(uiState.sandboxCamera) {
        when (ViewAxisMapper.resolveBasis(uiState.sandboxCamera.viewMatrix()).depthAxis.axisIndex) {
            0 -> "左右"
            1 -> "上下"
            else -> "前后"
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        VoxelViewport(
            snapshot = renderSnapshot,
            onTap = { x, y, w, h ->
                viewModel.dispatch(WorkspaceIntent.SandboxTapViewport(x, y, w, h))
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
            onTryStartPieceDrag = viewModel::tryStartPieceDrag,
            onPieceDragMove = viewModel::movePieceDrag,
            onPieceDragEnd = viewModel::endPieceDrag,
            modifier = Modifier.fillMaxSize(),
        )

        SandboxTopControls(
            uiState = uiState,
            overlapCount = overlapReport.overlapCellCount,
            onDispatch = viewModel::dispatch,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )

        if (sandbox.primarySelectedPiece != null) {
            ThirdAxisStepperBar(
                axisLabel = depthAxisLabel,
                onStep = { steps -> viewModel.dispatch(WorkspaceIntent.SandboxStepDepth(steps)) },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .displayCutoutPadding()
                    .padding(end = 12.dp),
            )
        }

        SandboxBottomDock(
            uiState = uiState,
            onDispatch = viewModel::dispatch,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun SandboxTopControls(
    uiState: WorkspaceUiState,
    overlapCount: Int,
    onDispatch: (WorkspaceIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sandbox = uiState.sandbox
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WorkspaceModeTabs(
                    activeMode = WorkspaceMode.SANDBOX,
                    onSelectMode = { onDispatch(WorkspaceIntent.SwitchMode(it)) },
                )
                FloatingCapsule {
                    CompactChipButton(
                        label = "题目",
                        selected = false,
                        onClick = { onDispatch(WorkspaceIntent.SetPuzzleSheetVisible(true)) },
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }

            FloatingCapsule {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    CompactChipButton(
                        label = if (uiState.sandboxCamera.projectionMode == ProjectionMode.ORTHOGRAPHIC) {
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

        // Collapsible Option Capsule Bar + Overlap Status
        FloatingCapsule(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OverlapStatusPill(overlapCount = overlapCount)
                        CompactChipButton(
                            label = if (uiState.optionsBarExpanded) "收起" else "展开",
                            selected = false,
                            onClick = { onDispatch(WorkspaceIntent.ToggleOptionsBarExpanded) },
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactChipButton(
                            label = "多选",
                            selected = sandbox.multiSelectMode,
                            onClick = { onDispatch(WorkspaceIntent.SandboxToggleMultiSelect) },
                        )
                        CompactChipButton(
                            label = if (sandbox.pieces.isEmpty()) "示例" else "重排",
                            selected = false,
                            onClick = {
                                val hasEditorVoxels = uiState.editor.slots.any { it.voxels.isNotEmpty() }
                                if (hasEditorVoxels) {
                                    onDispatch(WorkspaceIntent.SandboxSyncFromEditor)
                                } else {
                                    onDispatch(WorkspaceIntent.SandboxLoadDemo)
                                }
                            },
                        )
                        TextButton(
                            onClick = { onDispatch(WorkspaceIntent.SandboxUndo) },
                            enabled = sandbox.canUndo,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text("撤销", style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(
                            onClick = { onDispatch(WorkspaceIntent.SandboxRedo) },
                            enabled = sandbox.canRedo,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text("重做", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (uiState.optionsBarExpanded) {
                    if (sandbox.pieces.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "暂无模块",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF6B7280),
                            )
                            TextButton(
                                onClick = { onDispatch(WorkspaceIntent.SandboxLoadDemo) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("加载示例")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (piece in sandbox.pieces) {
                                OptionCapsuleItem(
                                    piece = piece,
                                    selected = piece.id in sandbox.selectedPieceIds,
                                    xrayActive = sandbox.xrayFocusedPieceId == piece.id,
                                    onSelect = {
                                        onDispatch(WorkspaceIntent.SandboxSelectPiece(piece.id))
                                    },
                                    onToggleVisible = {
                                        onDispatch(WorkspaceIntent.SandboxToggleVisibility(piece.id))
                                    },
                                    onXrayStart = {
                                        onDispatch(WorkspaceIntent.SandboxSetXrayFocus(piece.id))
                                    },
                                    onXrayEnd = {
                                        onDispatch(WorkspaceIntent.SandboxSetXrayFocus(null))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlapStatusPill(overlapCount: Int) {
    val hasOverlap = overlapCount > 0
    val bgColor = if (hasOverlap) Color(0xFFFEE2E2) else Color(0xFFDCFCE7)
    val fgColor = if (hasOverlap) Color(0xFFDC2626) else Color(0xFF15803D)
    val label = if (hasOverlap) "重叠 ${overlapCount} 格" else "无重叠"
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
        )
    }
}

@Composable
private fun OptionCapsuleItem(
    piece: AssemblyPiece,
    selected: Boolean,
    xrayActive: Boolean,
    onSelect: () -> Unit,
    onToggleVisible: () -> Unit,
    onXrayStart: () -> Unit,
    onXrayEnd: () -> Unit,
) {
    val accent = Color(OptionPalette.specFor(piece.optionColorId).argb.toInt())
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnXrayStart by rememberUpdatedState(onXrayStart)
    val currentOnXrayEnd by rememberUpdatedState(onXrayEnd)

    val containerColor = when {
        xrayActive -> accent.copy(alpha = 0.24f)
        selected -> accent.copy(alpha = 0.14f)
        !piece.visible -> Color(0xFFF3F4F6)
        else -> Color(0xFFFAFAFA)
    }
    val borderColor = when {
        selected || xrayActive -> accent
        else -> Color(0xFFE5E7EB)
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.pointerInput(piece.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var cancelled = false
                    val upEarly = withTimeoutOrNull(220L) {
                        val up = waitForUpOrCancellation()
                        if (up == null) cancelled = true
                        up
                    }
                    if (!cancelled && upEarly == null) {
                        currentOnXrayStart()
                        try {
                            waitForUpOrCancellation()
                        } finally {
                            currentOnXrayEnd()
                        }
                    } else if (upEarly != null) {
                        currentOnSelect()
                    }
                }
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (piece.visible) accent else Color(0xFF9CA3AF), CircleShape),
            )
            Text(
                text = piece.displayName,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (piece.visible) Color(0xFF111827) else Color(0xFF9CA3AF),
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (piece.visible) Color(0xFFE5E7EB) else Color(0xFFF3F4F6))
                .clickable(onClick = onToggleVisible)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = if (piece.visible) "显" else "隐",
                style = MaterialTheme.typography.labelSmall,
                color = if (piece.visible) Color(0xFF374151) else Color(0xFF9CA3AF),
            )
        }
    }
}

@Composable
private fun SandboxBottomDock(
    uiState: WorkspaceUiState,
    onDispatch: (WorkspaceIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sandbox = uiState.sandbox
    val selected = sandbox.primarySelectedPiece

    FloatingCapsule(modifier = modifier.fillMaxWidth(), elevationDp = 6) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (sandbox.canMerge) {
                FilledTonalButton(
                    onClick = { onDispatch(WorkspaceIntent.SandboxMergeSelected) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color(0xFF2563EB),
                        contentColor = Color.White,
                    ),
                ) {
                    Text("合并为整体 (${sandbox.selectedPieceIds.size})")
                }
            } else if (selected != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val flips = listOf(
                        ScreenFlipDirection.TILT_UP to "上翻",
                        ScreenFlipDirection.TILT_DOWN to "下翻",
                        ScreenFlipDirection.TILT_LEFT to "左翻",
                        ScreenFlipDirection.TILT_RIGHT to "右翻",
                        ScreenFlipDirection.SPIN_CW to "顺转",
                        ScreenFlipDirection.SPIN_CCW to "逆转",
                    )
                    for ((dir, label) in flips) {
                        FilledTonalButton(
                            onClick = { onDispatch(WorkspaceIntent.SandboxFlipSelected(dir)) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (selected.isComposite) {
                        FilledTonalButton(
                            onClick = { onDispatch(WorkspaceIntent.SandboxSplitSelected) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0xFFFEF3C7),
                                contentColor = Color(0xFF92400E),
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text("拆分", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // Exploded view slider (0% ~ 100%)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "拆散",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF374151),
                )
                Slider(
                    value = sandbox.explodeFactor,
                    onValueChange = { onDispatch(WorkspaceIntent.SandboxSetExplode(it)) },
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .systemGestureExclusion(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF2563EB),
                        activeTrackColor = Color(0xFF2563EB),
                    ),
                )
                Text(
                    text = "${(sandbox.explodeFactor * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF6B7280),
                )
            }
        }
    }
}
