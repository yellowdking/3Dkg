package com.yellowdking.threedkg.core.model

import com.yellowdking.threedkg.core.math.DiscreteRotation
import com.yellowdking.threedkg.core.math.IntBounds3
import com.yellowdking.threedkg.core.math.SignedAxis
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import kotlinx.serialization.Serializable

/**
 * Rigid voxel assembly piece or hierarchical composite group.
 *
 * All world coordinates are derived strictly from integer arithmetic:
 * `worldPos = worldOffset + rotation.rotate(voxel.localPos)`.
 */
@Serializable
data class AssemblyPiece(
    val id: String,
    val displayName: String,
    val optionColorId: Int,
    val voxels: List<LocalVoxel>,
    val worldOffset: Vec3i = Vec3i.ZERO,
    val rotation: DiscreteRotation = DiscreteRotation.IDENTITY,
    val sourceChildren: List<AssemblyPiece> = emptyList(),
    val visible: Boolean = true,
) {
    val isComposite: Boolean
        get() = sourceChildren.isNotEmpty()

    fun worldVoxels(): List<WorldVoxel> = voxels.map { v ->
        WorldVoxel(
            pieceId = id,
            worldPos = worldOffset + rotation.rotate(v.localPos),
            tone = v.tone,
            originOptionId = v.originOptionId,
        )
    }

    fun worldPositions(): List<Vec3i> = voxels.map { v ->
        worldOffset + rotation.rotate(v.localPos)
    }

    fun worldBounds(): IntBounds3 {
        require(voxels.isNotEmpty()) { "Piece '$id' has no voxels" }
        return IntBounds3.of(worldPositions())
    }

    fun worldCentroid(): Vec3f {
        require(voxels.isNotEmpty()) { "Piece '$id' has no voxels" }
        var sx = 0f
        var sy = 0f
        var sz = 0f
        for (p in worldPositions()) {
            sx += p.x.toFloat()
            sy += p.y.toFloat()
            sz += p.z.toFloat()
        }
        val n = voxels.size.toFloat()
        return Vec3f(sx / n, sy / n, sz / n)
    }

    fun translatedBy(delta: Vec3i): AssemblyPiece = copy(worldOffset = worldOffset + delta)

    fun rotatedAroundWorldAxis(
        axis: SignedAxis,
        quarterTurns: Int = 1,
    ): AssemblyPiece = copy(
        rotation = rotation.rotatedAroundWorldAxis(axis, quarterTurns),
    )

    /**
     * Rotates the piece around an integer [pivot] in world space (defaults to its bounding center),
     * keeping both anchor offset and orientation strictly integer-exact.
     */
    fun rotatedAroundWorldPivot(
        axis: SignedAxis,
        pivot: Vec3i = worldBounds().centerFloor(),
        quarterTurns: Int = 1,
    ): AssemblyPiece {
        val deltaRot = DiscreteRotation.worldAxisRotation(axis, quarterTurns)
        val newOffset = pivot + deltaRot.rotate(worldOffset - pivot)
        return copy(
            worldOffset = newOffset,
            rotation = deltaRot * rotation,
        )
    }

    /**
     * Splits a composite group back into its direct children at their exact current world
     * positions and orientations. Non-composite pieces return `listOf(this)`.
     */
    fun split(): List<AssemblyPiece> {
        if (!isComposite) return listOf(this)
        return sourceChildren.map { child ->
            child.copy(
                worldOffset = worldOffset + rotation.rotate(child.worldOffset),
                rotation = rotation * child.rotation,
                visible = visible,
            )
        }
    }

    companion object {
        /**
         * Merges two or more [pieces] into a new [AssemblyPiece] centered at the integer
         * floor-center of their combined world bounding box, preserving each voxel's
         * [LocalVoxel.originOptionId] and storing child relative transforms for lossless [split].
         */
        fun merge(
            pieces: List<AssemblyPiece>,
            mergedId: String,
            mergedDisplayName: String = pieces.joinToString("+") { it.displayName },
            mergedColorId: Int = pieces.firstOrNull()?.optionColorId ?: 0,
        ): AssemblyPiece {
            require(pieces.size >= 2) { "At least 2 pieces are required to merge" }
            require(pieces.all { it.voxels.isNotEmpty() }) { "Cannot merge an empty piece" }

            val allWorldPositions = ArrayList<Vec3i>()
            val expandedEntries = ArrayList<Pair<Vec3i, LocalVoxel>>()

            for (piece in pieces) {
                for (voxel in piece.voxels) {
                    val worldPos = piece.worldOffset + piece.rotation.rotate(voxel.localPos)
                    allWorldPositions.add(worldPos)
                    expandedEntries.add(worldPos to voxel)
                }
            }

            val anchor = IntBounds3.of(allWorldPositions).centerFloor()
            val mergedVoxels = expandedEntries.map { (worldPos, voxel) ->
                LocalVoxel(
                    localPos = worldPos - anchor,
                    tone = voxel.tone,
                    originOptionId = voxel.originOptionId,
                )
            }

            val relativeChildren = pieces.map { child ->
                child.copy(
                    worldOffset = child.worldOffset - anchor,
                    rotation = child.rotation,
                )
            }

            return AssemblyPiece(
                id = mergedId,
                displayName = mergedDisplayName,
                optionColorId = mergedColorId,
                voxels = mergedVoxels,
                worldOffset = anchor,
                rotation = DiscreteRotation.IDENTITY,
                sourceChildren = relativeChildren,
                visible = true,
            )
        }
    }
}
