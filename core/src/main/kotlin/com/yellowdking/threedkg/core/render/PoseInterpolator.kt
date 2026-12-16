package com.yellowdking.threedkg.core.render

import com.yellowdking.threedkg.core.math.Quatf
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.model.AssemblyPiece
import kotlin.math.abs

/**
 * Interpolated world-space transform used exclusively by the OpenGL render layer.
 */
data class PieceRenderPose(
    val offset: Vec3f,
    val rotation: Quatf,
)

/**
 * Decouples discrete integer logic state changes from smooth 60/120fps render animations.
 *
 * Rotations interpolate over 140ms using `EaseOutCubic` + shortest-arc Slerp,
 * while grid translations interpolate over 70ms using `EaseOutCubic`.
 */
class PoseInterpolator {
    private class Entry(
        var startOffset: Vec3f,
        var currentOffset: Vec3f,
        var targetOffset: Vec3f,
        var offsetElapsed: Float,
        var offsetDuration: Float,
        var startQuat: Quatf,
        var currentQuat: Quatf,
        var targetQuat: Quatf,
        var quatElapsed: Float,
        var quatDuration: Float,
    ) {
        fun isAnimating(): Boolean =
            offsetElapsed < offsetDuration || quatElapsed < quatDuration
    }

    private val entries = LinkedHashMap<String, Entry>()

    fun syncTargets(
        pieces: List<AssemblyPiece>,
        explodedOffsets: Map<String, Vec3f> = emptyMap(),
    ) {
        val activeIds = HashSet<String>(pieces.size)
        for (piece in pieces) {
            activeIds.add(piece.id)
            val targetOffset = piece.worldOffset.toVec3f() + (explodedOffsets[piece.id] ?: Vec3f.ZERO)
            val targetQuat = piece.rotation.toQuaternion()
            val existing = entries[piece.id]
            if (existing == null) {
                entries[piece.id] = Entry(
                    startOffset = targetOffset,
                    currentOffset = targetOffset,
                    targetOffset = targetOffset,
                    offsetElapsed = 0f,
                    offsetDuration = 0f,
                    startQuat = targetQuat,
                    currentQuat = targetQuat,
                    targetQuat = targetQuat,
                    quatElapsed = 0f,
                    quatDuration = 0f,
                )
            } else {
                val rotChanged = abs(existing.targetQuat.dot(targetQuat)) < 0.9999f
                val posChanged = (existing.targetOffset - targetOffset).lengthSquared() > 1e-6f
                if (rotChanged) {
                    existing.startQuat = existing.currentQuat
                    existing.targetQuat = targetQuat
                    existing.quatElapsed = 0f
                    existing.quatDuration = ROTATION_DURATION_SEC
                }
                if (posChanged) {
                    existing.startOffset = existing.currentOffset
                    existing.targetOffset = targetOffset
                    existing.offsetElapsed = 0f
                    existing.offsetDuration = if (rotChanged) {
                        ROTATION_DURATION_SEC
                    } else {
                        TRANSLATION_DURATION_SEC
                    }
                }
            }
        }
        entries.keys.retainAll(activeIds)
    }

    fun advance(deltaSeconds: Float): Boolean {
        val dt = deltaSeconds.coerceIn(0f, MAX_STEP_DELTA_SEC)
        var anyAnimating = false
        for (entry in entries.values) {
            if (entry.offsetDuration > 0f && entry.offsetElapsed < entry.offsetDuration) {
                entry.offsetElapsed = (entry.offsetElapsed + dt).coerceAtMost(entry.offsetDuration)
                val progress = easeOutCubic(entry.offsetElapsed / entry.offsetDuration)
                entry.currentOffset = entry.startOffset.lerp(entry.targetOffset, progress)
            } else {
                entry.currentOffset = entry.targetOffset
            }

            if (entry.quatDuration > 0f && entry.quatElapsed < entry.quatDuration) {
                entry.quatElapsed = (entry.quatElapsed + dt).coerceAtMost(entry.quatDuration)
                val progress = easeOutCubic(entry.quatElapsed / entry.quatDuration)
                entry.currentQuat = Quatf.slerp(entry.startQuat, entry.targetQuat, progress)
            } else {
                entry.currentQuat = entry.targetQuat
            }

            if (entry.isAnimating()) {
                anyAnimating = true
            }
        }
        return anyAnimating
    }

    fun isAnimating(): Boolean = entries.values.any { it.isAnimating() }

    fun poseOf(pieceId: String): PieceRenderPose? {
        val entry = entries[pieceId] ?: return null
        return PieceRenderPose(offset = entry.currentOffset, rotation = entry.currentQuat)
    }

    companion object {
        const val ROTATION_DURATION_SEC = 0.140f
        const val TRANSLATION_DURATION_SEC = 0.070f
        const val MAX_STEP_DELTA_SEC = 0.075f

        fun easeOutCubic(t: Float): Float {
            val u = 1f - t.coerceIn(0f, 1f)
            return 1f - u * u * u
        }
    }
}
