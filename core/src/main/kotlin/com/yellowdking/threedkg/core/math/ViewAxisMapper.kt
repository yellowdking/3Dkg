package com.yellowdking.threedkg.core.math

/**
 * Screen-relative 90-degree flip actions shown in the Sandbox rotation HUD.
 */
enum class ScreenFlipDirection {
    TILT_UP,
    TILT_DOWN,
    TILT_LEFT,
    TILT_RIGHT,
    SPIN_CW,
    SPIN_CCW,
}

/**
 * Right-handed world principal axes aligned with the current camera screen directions.
 *
 * - [right] points toward screen +X;
 * - [up] points toward screen +Y;
 * - [back] points out of the screen toward the viewer (`right x up == back`).
 */
data class CameraWorldBasis(
    val right: SignedAxis,
    val up: SignedAxis,
    val back: SignedAxis,
) {
    init {
        require(right.unit.cross(up.unit) == back.unit) {
            "CameraWorldBasis must be right-handed: right=$right, up=$up, back=$back"
        }
    }

    val dragHorizontalAxis: SignedAxis get() = right
    val dragVerticalAxis: SignedAxis get() = up
    val depthAxis: SignedAxis get() = back
}

/**
 * Dynamically maps the active camera view matrix to the closest right-handed cardinal world basis
 * so screen-relative flips ("tilt right", "tilt up", "spin CW") and magnetic plane drags
 * always match the user's visual expectation.
 */
object ViewAxisMapper {
    fun resolveBasis(viewMatrix: Mat4f): CameraWorldBasis {
        return resolveBasis(
            cameraRight = viewMatrix.cameraRight(),
            cameraUp = viewMatrix.cameraUp(),
            cameraBack = viewMatrix.cameraBack(),
        )
    }

    fun resolveBasis(
        cameraRight: Vec3f,
        cameraUp: Vec3f,
        cameraBack: Vec3f,
    ): CameraWorldBasis {
        var bestBasis: CameraWorldBasis? = null
        var bestScore = Float.NEGATIVE_INFINITY

        for (rot in DiscreteRotation.ALL_24) {
            val rAxis = rot.columnAxis(0)
            val uAxis = rot.columnAxis(1)
            val bAxis = rot.columnAxis(2)
            // Slight deterministic tie-break priority: Up > Right > Back at exact 45-degree angles.
            val score = 1.00002f * uAxis.toVec3f().dot(cameraUp) +
                1.00001f * rAxis.toVec3f().dot(cameraRight) +
                1.0f * bAxis.toVec3f().dot(cameraBack)
            if (score > bestScore) {
                bestScore = score
                bestBasis = CameraWorldBasis(right = rAxis, up = uAxis, back = bAxis)
            }
        }

        return bestBasis ?: CameraWorldBasis(
            right = SignedAxis.POS_X,
            up = SignedAxis.POS_Y,
            back = SignedAxis.POS_Z,
        )
    }

    /**
     * Returns the signed world rotation axis whose +90° right-hand turn produces [flip].
     */
    fun worldRotationAxisForFlip(
        basis: CameraWorldBasis,
        flip: ScreenFlipDirection,
    ): SignedAxis = when (flip) {
        ScreenFlipDirection.TILT_RIGHT -> basis.up
        ScreenFlipDirection.TILT_LEFT -> basis.up.opposite()
        ScreenFlipDirection.TILT_DOWN -> basis.right
        ScreenFlipDirection.TILT_UP -> basis.right.opposite()
        ScreenFlipDirection.SPIN_CCW -> basis.back
        ScreenFlipDirection.SPIN_CW -> basis.back.opposite()
    }

    fun worldRotationAxisForFlip(
        viewMatrix: Mat4f,
        flip: ScreenFlipDirection,
    ): SignedAxis = worldRotationAxisForFlip(resolveBasis(viewMatrix), flip)
}
