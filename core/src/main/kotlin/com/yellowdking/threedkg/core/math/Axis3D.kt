package com.yellowdking.threedkg.core.math

/**
 * The six signed cardinal axes of the right-handed 3D world lattice.
 */
enum class SignedAxis(
    val unit: Vec3i,
    val axisIndex: Int,
    val sign: Int,
) {
    POS_X(Vec3i(1, 0, 0), 0, 1),
    NEG_X(Vec3i(-1, 0, 0), 0, -1),
    POS_Y(Vec3i(0, 1, 0), 1, 1),
    NEG_Y(Vec3i(0, -1, 0), 1, -1),
    POS_Z(Vec3i(0, 0, 1), 2, 1),
    NEG_Z(Vec3i(0, 0, -1), 2, -1);

    fun opposite(): SignedAxis = when (this) {
        POS_X -> NEG_X
        NEG_X -> POS_X
        POS_Y -> NEG_Y
        NEG_Y -> POS_Y
        POS_Z -> NEG_Z
        NEG_Z -> POS_Z
    }

    fun toVec3f(): Vec3f = unit.toVec3f()

    companion object {
        fun of(axisIndex: Int, sign: Int): SignedAxis = when {
            axisIndex == 0 && sign > 0 -> POS_X
            axisIndex == 0 && sign < 0 -> NEG_X
            axisIndex == 1 && sign > 0 -> POS_Y
            axisIndex == 1 && sign < 0 -> NEG_Y
            axisIndex == 2 && sign > 0 -> POS_Z
            axisIndex == 2 && sign < 0 -> NEG_Z
            else -> throw IllegalArgumentException("Invalid axis=$axisIndex sign=$sign")
        }

        fun fromUnitOrNull(v: Vec3i): SignedAxis? = entries.firstOrNull { it.unit == v }
    }
}
