package com.yellowdking.threedkg.core.camera

import com.yellowdking.threedkg.core.math.Mat4f
import com.yellowdking.threedkg.core.math.Vec3f
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class ProjectionMode {
    ORTHOGRAPHIC,
    PERSPECTIVE,
}

enum class CameraPreset {
    ISOMETRIC,
    TOP,
    FRONT,
    BACK,
    LEFT,
    RIGHT,
}

/**
 * Gimbal-safe orbit camera supporting both Orthographic (1:1 exam diagram match) and
 * Perspective projection with matched apparent viewport scale.
 */
data class OrbitCameraState(
    val target: Vec3f = Vec3f(2.0f, 0.8f, 1.5f),
    val yawRadians: Float = ISO_YAW_RADIANS,
    val pitchRadians: Float = ISO_PITCH_RADIANS,
    val orthoHalfHeight: Float = 4.2f,
    val fovYRadians: Float = DEFAULT_FOV_Y_RADIANS,
    val nearPlane: Float = 0.1f,
    val farPlane: Float = 120f,
    val projectionMode: ProjectionMode = ProjectionMode.ORTHOGRAPHIC,
) {
    fun cameraBack(): Vec3f {
        val cp = cos(pitchRadians)
        return Vec3f(
            x = cp * sin(yawRadians),
            y = sin(pitchRadians),
            z = cp * cos(yawRadians),
        ).normalized()
    }

    fun cameraRight(): Vec3f = Vec3f(
        x = cos(yawRadians),
        y = 0f,
        z = -sin(yawRadians),
    ).normalized()

    fun cameraUp(): Vec3f = cameraBack().cross(cameraRight()).normalized()

    fun effectiveDistance(): Float {
        val halfTan = tan(fovYRadians * 0.5f).coerceAtLeast(1e-4f)
        return (orthoHalfHeight / halfTan).coerceAtLeast(6.0f)
    }

    fun eyePosition(): Vec3f = target + cameraBack() * effectiveDistance()

    fun viewMatrix(): Mat4f {
        val r = cameraRight()
        val u = cameraUp()
        val b = cameraBack()
        val eye = eyePosition()
        return Mat4f(
            floatArrayOf(
                r.x, u.x, b.x, 0f,
                r.y, u.y, b.y, 0f,
                r.z, u.z, b.z, 0f,
                -r.dot(eye), -u.dot(eye), -b.dot(eye), 1f,
            )
        )
    }

    fun projMatrix(aspectRatio: Float): Mat4f {
        val safeAspect = aspectRatio.coerceAtLeast(0.05f)
        return when (projectionMode) {
            ProjectionMode.ORTHOGRAPHIC -> Mat4f.ortho(
                left = -orthoHalfHeight * safeAspect,
                right = orthoHalfHeight * safeAspect,
                bottom = -orthoHalfHeight,
                top = orthoHalfHeight,
                near = nearPlane,
                far = farPlane,
            )

            ProjectionMode.PERSPECTIVE -> Mat4f.perspective(
                fovYRadians = fovYRadians,
                aspect = safeAspect,
                near = nearPlane,
                far = farPlane,
            )
        }
    }

    fun orbitBy(deltaYawRadians: Float, deltaPitchRadians: Float): OrbitCameraState {
        val maxPitch = (PI * 0.5).toFloat()
        val nextYaw = wrapAngle(yawRadians + deltaYawRadians)
        val nextPitch = (pitchRadians + deltaPitchRadians).coerceIn(-maxPitch, maxPitch)
        return copy(yawRadians = nextYaw, pitchRadians = nextPitch)
    }

    fun panByWorldScreenDelta(deltaRightUnits: Float, deltaUpUnits: Float): OrbitCameraState {
        val nextTarget = target - cameraRight() * deltaRightUnits + cameraUp() * deltaUpUnits
        return copy(target = nextTarget)
    }

    fun zoomBy(scaleFactor: Float): OrbitCameraState {
        val safeScale = scaleFactor.coerceAtLeast(0.1f)
        val nextHalfHeight = (orthoHalfHeight / safeScale).coerceIn(1.4f, 16.0f)
        return copy(orthoHalfHeight = nextHalfHeight)
    }

    fun toggleProjection(): OrbitCameraState {
        val next = when (projectionMode) {
            ProjectionMode.ORTHOGRAPHIC -> ProjectionMode.PERSPECTIVE
            ProjectionMode.PERSPECTIVE -> ProjectionMode.ORTHOGRAPHIC
        }
        return copy(projectionMode = next)
    }

    fun withPreset(preset: CameraPreset, newTarget: Vec3f = target): OrbitCameraState {
        val halfPi = (PI * 0.5).toFloat()
        val pi = PI.toFloat()
        return when (preset) {
            CameraPreset.ISOMETRIC -> copy(
                target = newTarget,
                yawRadians = ISO_YAW_RADIANS,
                pitchRadians = ISO_PITCH_RADIANS,
            )

            CameraPreset.TOP -> copy(target = newTarget, yawRadians = 0f, pitchRadians = halfPi)
            CameraPreset.FRONT -> copy(target = newTarget, yawRadians = 0f, pitchRadians = 0f)
            CameraPreset.BACK -> copy(target = newTarget, yawRadians = pi, pitchRadians = 0f)
            CameraPreset.LEFT -> copy(target = newTarget, yawRadians = -halfPi, pitchRadians = 0f)
            CameraPreset.RIGHT -> copy(target = newTarget, yawRadians = halfPi, pitchRadians = 0f)
        }
    }

    companion object {
        val ISO_YAW_RADIANS: Float = (PI / 4.0).toFloat()
        val ISO_PITCH_RADIANS: Float = atan(1.0 / sqrt(2.0)).toFloat()
        val DEFAULT_FOV_Y_RADIANS: Float = (38.0 * PI / 180.0).toFloat()

        private fun wrapAngle(radians: Float): Float {
            val twoPi = (PI * 2.0).toFloat()
            var a = radians % twoPi
            if (a > PI.toFloat()) a -= twoPi
            if (a < -PI.toFloat()) a += twoPi
            return a
        }
    }
}
