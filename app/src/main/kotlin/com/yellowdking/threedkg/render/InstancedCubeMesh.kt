package com.yellowdking.threedkg.render

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/**
 * Single-draw-call instanced unit cube mesh (`[-0.5, +0.5]^3`) with per-instance transforms,
 * option edge colors, and ID buffer metadata.
 */
internal class InstancedCubeMesh {
    private val vaoId: Int
    private val vboStaticId: Int
    private val iboStaticId: Int
    private val vboInstanceId: Int

    private var instanceCapacity = INITIAL_INSTANCE_CAPACITY
    private var stagingArray = FloatArray(instanceCapacity * INSTANCE_FLOATS)
    private var stagingBuffer: FloatBuffer = allocateDirectFloatBuffer(stagingArray.size)
    private var instanceCount = 0

    init {
        val vaos = IntArray(1)
        val bufs = IntArray(3)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(3, bufs, 0)
        vaoId = vaos[0]
        vboStaticId = bufs[0]
        iboStaticId = bufs[1]
        vboInstanceId = bufs[2]

        GLES30.glBindVertexArray(vaoId)

        val vertBuffer = allocateDirectFloatBuffer(CUBE_VERTICES.size).apply {
            put(CUBE_VERTICES)
            position(0)
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboStaticId)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            CUBE_VERTICES.size * Float.SIZE_BYTES,
            vertBuffer,
            GLES30.GL_STATIC_DRAW,
        )

        val staticStride = 8 * Float.SIZE_BYTES
        // aPos
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, staticStride, 0)
        // aNormal
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, staticStride, 3 * Float.SIZE_BYTES)
        // aUv
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, staticStride, 6 * Float.SIZE_BYTES)

        val indexBuffer: ShortBuffer = ByteBuffer
            .allocateDirect(CUBE_INDICES.size * Short.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                put(CUBE_INDICES)
                position(0)
            }
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboStaticId)
        GLES30.glBufferData(
            GLES30.GL_ELEMENT_ARRAY_BUFFER,
            CUBE_INDICES.size * Short.SIZE_BYTES,
            indexBuffer,
            GLES30.GL_STATIC_DRAW,
        )

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboInstanceId)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            instanceCapacity * INSTANCE_STRIDE_BYTES,
            null,
            GLES30.GL_DYNAMIC_DRAW,
        )

        val attrCounts = intArrayOf(3, 4, 3, 3, 4)
        var byteOffset = 0
        for (i in attrCounts.indices) {
            val loc = 3 + i
            GLES30.glEnableVertexAttribArray(loc)
            GLES30.glVertexAttribPointer(
                loc,
                attrCounts[i],
                GLES30.GL_FLOAT,
                false,
                INSTANCE_STRIDE_BYTES,
                byteOffset,
            )
            GLES30.glVertexAttribDivisor(loc, 1)
            byteOffset += attrCounts[i] * Float.SIZE_BYTES
        }

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun updateInstances(
        count: Int,
        writer: (FloatArray) -> Unit,
    ) {
        instanceCount = count
        if (count <= 0) return

        if (count > instanceCapacity) {
            while (instanceCapacity < count) {
                instanceCapacity *= 2
            }
            stagingArray = FloatArray(instanceCapacity * INSTANCE_FLOATS)
            stagingBuffer = allocateDirectFloatBuffer(stagingArray.size)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboInstanceId)
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER,
                instanceCapacity * INSTANCE_STRIDE_BYTES,
                null,
                GLES30.GL_DYNAMIC_DRAW,
            )
        }

        writer(stagingArray)
        stagingBuffer.clear()
        stagingBuffer.put(stagingArray, 0, count * INSTANCE_FLOATS)
        stagingBuffer.flip()

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboInstanceId)
        GLES30.glBufferSubData(
            GLES30.GL_ARRAY_BUFFER,
            0,
            count * INSTANCE_STRIDE_BYTES,
            stagingBuffer,
        )
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun drawAll() {
        if (instanceCount <= 0) return
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawElementsInstanced(
            GLES30.GL_TRIANGLES,
            CUBE_INDICES.size,
            GLES30.GL_UNSIGNED_SHORT,
            0,
            instanceCount,
        )
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        GLES30.glDeleteBuffers(3, intArrayOf(vboStaticId, iboStaticId, vboInstanceId), 0)
    }

    companion object {
        const val INSTANCE_FLOATS = 17
        private const val INSTANCE_STRIDE_BYTES = INSTANCE_FLOATS * Float.SIZE_BYTES
        private const val INITIAL_INSTANCE_CAPACITY = 256

        private fun allocateDirectFloatBuffer(floatCount: Int): FloatBuffer =
            ByteBuffer.allocateDirect(floatCount * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()

        // 24 CCW vertices (4 per face), layout: pos(3), normal(3), uv(2)
        private val CUBE_VERTICES = floatArrayOf(
            // +Z Front
            -0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 0f, 0f,
            0.5f, -0.5f, 0.5f, 0f, 0f, 1f, 1f, 0f,
            0.5f, 0.5f, 0.5f, 0f, 0f, 1f, 1f, 1f,
            -0.5f, 0.5f, 0.5f, 0f, 0f, 1f, 0f, 1f,
            // -Z Back
            0.5f, -0.5f, -0.5f, 0f, 0f, -1f, 0f, 0f,
            -0.5f, -0.5f, -0.5f, 0f, 0f, -1f, 1f, 0f,
            -0.5f, 0.5f, -0.5f, 0f, 0f, -1f, 1f, 1f,
            0.5f, 0.5f, -0.5f, 0f, 0f, -1f, 0f, 1f,
            // +X Right
            0.5f, -0.5f, 0.5f, 1f, 0f, 0f, 0f, 0f,
            0.5f, -0.5f, -0.5f, 1f, 0f, 0f, 1f, 0f,
            0.5f, 0.5f, -0.5f, 1f, 0f, 0f, 1f, 1f,
            0.5f, 0.5f, 0.5f, 1f, 0f, 0f, 0f, 1f,
            // -X Left
            -0.5f, -0.5f, -0.5f, -1f, 0f, 0f, 0f, 0f,
            -0.5f, -0.5f, 0.5f, -1f, 0f, 0f, 1f, 0f,
            -0.5f, 0.5f, 0.5f, -1f, 0f, 0f, 1f, 1f,
            -0.5f, 0.5f, -0.5f, -1f, 0f, 0f, 0f, 1f,
            // +Y Top
            -0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 0f, 0f,
            0.5f, 0.5f, 0.5f, 0f, 1f, 0f, 1f, 0f,
            0.5f, 0.5f, -0.5f, 0f, 1f, 0f, 1f, 1f,
            -0.5f, 0.5f, -0.5f, 0f, 1f, 0f, 0f, 1f,
            // -Y Bottom
            -0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 0f, 0f,
            0.5f, -0.5f, -0.5f, 0f, -1f, 0f, 1f, 0f,
            0.5f, -0.5f, 0.5f, 0f, -1f, 0f, 1f, 1f,
            -0.5f, -0.5f, 0.5f, 0f, -1f, 0f, 0f, 1f,
        )

        private val CUBE_INDICES = shortArrayOf(
            0, 1, 2, 0, 2, 3,
            4, 5, 6, 4, 6, 7,
            8, 9, 10, 8, 10, 11,
            12, 13, 14, 12, 14, 15,
            16, 17, 18, 16, 18, 19,
            20, 21, 22, 20, 22, 23,
        )
    }
}
