package com.yellowdking.threedkg.core.sandbox

import com.yellowdking.threedkg.core.math.Mat4f
import com.yellowdking.threedkg.core.math.SignedAxis
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.math.ViewAxisMapper
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.picking.Ray3f
import com.yellowdking.threedkg.core.picking.VoxelRaycaster
import kotlin.math.abs
import kotlin.math.roundToInt

data class MagneticDragSession(
    val pieceId: String,
    val startWorldOffset: Vec3i,
    val axisH: SignedAxis,
    val axisV: SignedAxis,
    val planeNormal: Vec3f,
    val planeAnchor: Vec3f,
    val lastGridDelta: Vec3i = Vec3i.ZERO,
)

data class MagneticDragUpdate(
    val session: MagneticDragSession,
    val stepDelta: Vec3i,
)

/**
 * Pure-Kotlin magnetic integer-grid drag math projecting 2D screen pointer motion onto the
 * two world cardinal axes most perpendicular to the current camera view direction.
 */
object MagneticDragMath {
    fun intersectRayWithPlane(
        ray: Ray3f,
        planePoint: Vec3f,
        planeNormal: Vec3f,
    ): Vec3f? {
        val denom = ray.direction.dot(planeNormal)
        if (abs(denom) < 1e-4f) return null
        val t = (planePoint - ray.origin).dot(planeNormal) / denom
        if (t < 0f) return null
        return ray.at(t)
    }

    fun beginDrag(
        piece: AssemblyPiece,
        downRay: Ray3f,
        viewMatrix: Mat4f,
    ): MagneticDragSession? {
        if (!piece.visible || piece.voxels.isEmpty()) return null
        val hit = VoxelRaycaster.raycastPieces(downRay, listOf(piece)) ?: return null
        val basis = ViewAxisMapper.resolveBasis(viewMatrix)
        return MagneticDragSession(
            pieceId = piece.id,
            startWorldOffset = piece.worldOffset,
            axisH = basis.dragHorizontalAxis,
            axisV = basis.dragVerticalAxis,
            planeNormal = basis.depthAxis.toVec3f(),
            planeAnchor = hit.hitPoint,
        )
    }

    fun updateDrag(
        session: MagneticDragSession,
        currentRay: Ray3f,
    ): MagneticDragUpdate? {
        val curPoint = intersectRayWithPlane(
            ray = currentRay,
            planePoint = session.planeAnchor,
            planeNormal = session.planeNormal,
        ) ?: return null

        val worldDelta = curPoint - session.planeAnchor
        val stepsH = worldDelta.dot(session.axisH.toVec3f()).roundToInt()
        val stepsV = worldDelta.dot(session.axisV.toVec3f()).roundToInt()
        val newGridDelta = session.axisH.unit * stepsH + session.axisV.unit * stepsV
        val stepDelta = newGridDelta - session.lastGridDelta
        return MagneticDragUpdate(
            session = session.copy(lastGridDelta = newGridDelta),
            stepDelta = stepDelta,
        )
    }
}
