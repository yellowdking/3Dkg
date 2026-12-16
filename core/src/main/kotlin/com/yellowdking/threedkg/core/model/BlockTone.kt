package com.yellowdking.threedkg.core.model

import kotlinx.serialization.Serializable

/**
 * Exam voxel polarity: white block vs. dark/gray block.
 */
@Serializable
enum class BlockTone {
    WHITE,
    DARK,
}
