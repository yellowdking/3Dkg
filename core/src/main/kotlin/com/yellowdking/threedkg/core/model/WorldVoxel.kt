package com.yellowdking.threedkg.core.model

import com.yellowdking.threedkg.core.math.Vec3i

/**
 * Voxel expanded into integer world lattice coordinates for rendering, collision, and picking.
 */
data class WorldVoxel(
    val pieceId: String,
    val worldPos: Vec3i,
    val tone: BlockTone,
    val originOptionId: String,
)
