package com.yellowdking.threedkg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yellowdking.threedkg.core.camera.CameraPreset
import com.yellowdking.threedkg.core.camera.OrbitCameraState
import com.yellowdking.threedkg.core.camera.ProjectionMode
import com.yellowdking.threedkg.core.math.ScreenFlipDirection
import com.yellowdking.threedkg.core.math.ViewAxisMapper
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.OptionPalette
import com.yellowdking.threedkg.core.scene.DemoScenes
import com.yellowdking.threedkg.render.RenderSceneSnapshot
import com.yellowdking.threedkg.ui.VoxelViewport

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    background = Color(0xFFF3F5F8),
                    surface = Color(0xFFFFFFFF),
                    primary = Color(0xFF2563EB),
                    onSurface = Color(0xFF111827),
                ),
            ) {
                Phase2RendererShowcase()
            }
        }
    }
}

@Composable
private fun Phase2RendererShowcase() {
    var pieces by remember { mutableStateOf(DemoScenes.createPhase2ShowcaseScene()) }
    var selectedPieceId by remember { mutableStateOf(pieces.first().id) }
    var camera by remember { mutableStateOf(OrbitCameraState()) }
    var subtleTintEnabled by remember { mutableStateOf(false) }

    val snapshot = remember(pieces, selectedPieceId, camera, subtleTintEnabled) {
        RenderSceneSnapshot(
            pieces = pieces,
            selectedPieceIds = setOf(selectedPieceId),
            camera = camera,
            gridSize = DemoScenes.DEFAULT_GRID_SIZE,
            subtleTintEnabled = subtleTintEnabled,
            explodeFactor = 0f,
        )
    }

    val flipSelected: (ScreenFlipDirection) -> Unit = { direction ->
        val axis = ViewAxisMapper.worldRotationAxisForFlip(camera.viewMatrix(), direction)
        pieces = pieces.map { piece ->
            if (piece.id == selectedPieceId) {
                piece.rotatedAroundWorldPivot(axis = axis, quarterTurns = 1)
            } else {
                piece
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        VoxelViewport(
            snapshot = snapshot,
            onOrbitDelta = { dYaw, dPitch ->
                camera = camera.orbitBy(dYaw, dPitch)
            },
            onPanDelta = { dx, dy, heightPx ->
                val unitsPerPx = (2f * camera.orthoHalfHeight) / heightPx.coerceAtLeast(1)
                camera = camera.panByWorldScreenDelta(dx * unitsPerPx, dy * unitsPerPx)
            },
            onZoomScale = { scale ->
                camera = camera.zoomBy(scale)
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Top minimal floating controls
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xF2FFFFFF),
                shadowElevation = 2.dp,
            ) {
                Text(
                    text = "3Dkg",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xF2FFFFFF),
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { camera = camera.toggleProjection() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (camera.projectionMode == ProjectionMode.ORTHOGRAPHIC) {
                                "正交"
                            } else {
                                "透视"
                            },
                        )
                    }
                    TextButton(
                        onClick = { subtleTintEnabled = !subtleTintEnabled },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = if (subtleTintEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color(0xFF4B5563)
                            },
                        ),
                    ) {
                        Text(text = if (subtleTintEnabled) "微染 开" else "微染 关")
                    }
                    TextButton(
                        onClick = { camera = OrbitCameraState().withPreset(CameraPreset.ISOMETRIC) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(text = "复位")
                    }
                }
            }
        }

        // Bottom minimal piece & view-adaptive flip controls
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xF5FFFFFF),
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PieceSelectorRow(
                    pieces = pieces,
                    selectedPieceId = selectedPieceId,
                    onSelect = { selectedPieceId = it },
                    onResetScene = {
                        val fresh = DemoScenes.createPhase2ShowcaseScene()
                        pieces = fresh
                        selectedPieceId = fresh.first().id
                    },
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlipActionButton("左翻") { flipSelected(ScreenFlipDirection.TILT_LEFT) }
                    FlipActionButton("右翻") { flipSelected(ScreenFlipDirection.TILT_RIGHT) }
                    FlipActionButton("上翻") { flipSelected(ScreenFlipDirection.TILT_UP) }
                    FlipActionButton("下翻") { flipSelected(ScreenFlipDirection.TILT_DOWN) }
                }
            }
        }
    }
}

@Composable
private fun PieceSelectorRow(
    pieces: List<AssemblyPiece>,
    selectedPieceId: String,
    onSelect: (String) -> Unit,
    onResetScene: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (piece in pieces) {
            val accent = Color(OptionPalette.specFor(piece.optionColorId).argb.toInt())
            val selected = piece.id == selectedPieceId
            FilterChip(
                selected = selected,
                onClick = { onSelect(piece.id) },
                label = { Text(piece.displayName) },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(accent, CircleShape),
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent.copy(alpha = 0.14f),
                    selectedLabelColor = Color(0xFF111827),
                ),
            )
        }
        TextButton(
            onClick = onResetScene,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(text = "重置")
        }
    }
}

@Composable
private fun FlipActionButton(
    label: String,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}
