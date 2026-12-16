package com.yellowdking.threedkg.core.model

import com.yellowdking.threedkg.core.math.Vec3i
import kotlinx.serialization.Serializable

/**
 * Single unit cube in a piece's local coordinate frame.
 *
 * [originOptionId] stays bound to the voxel itself even after multiple pieces are merged
 * so edge coloring still identifies each block's original option.
 */
@Serializable
data class LocalVoxel(
    val localPos: Vec3i,
    val tone: BlockTone,
    val originOptionId: String,
)
