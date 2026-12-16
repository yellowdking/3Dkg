package com.yellowdking.threedkg.render

import android.opengl.GLES30
import com.yellowdking.threedkg.core.math.Vec3i
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Renders pulsing semi-transparent red conflict boxes and edges over overlapping world grid cells
 * in Pass 1b (`ColorTexture` only).
 */
internal class OverlapBoxMesh {
    private val vaoId: Int
    private val vboId: Int

    private var capacityFloats = 4096
    private var staging = FloatArray(capacityFloats)
    private var stagingBuf: FloatBuffer = allocateDirect(capacityFloats)
    private var fillVertexCount = 0
    private var lineVertexCount = 0

    init {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            capacityFloats * Float.SIZE_BYTES,
            null,
            GLES30.GL_DYNAMIC_DRAW,
        )
        val stride = 7 * Float.SIZE_BYTES
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, 3 * Float.SIZE_BYTES)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun update(cells: Set<Vec3i>, pulse01: Float) {
        if (cells.isEmpty()) {
            fillVertexCount = 0
            lineVertexCount = 0
            return
        }

        // 36 fill vertices (12 triangles) + 24 line vertices (12 edges) per cell
        val fillVertsPerCell = 36
        val lineVertsPerCell = 24
        val totalFloats = cells.size * (fillVertsPerCell + lineVertsPerCell) * 7
        if (totalFloats > capacityFloats) {
            while (capacityFloats < totalFloats) capacityFloats *= 2
            staging = FloatArray(capacityFloats)
            stagingBuf = allocateDirect(capacityFloats)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER,
                capacityFloats * Float.SIZE_BYTES,
                null,
                GLES30.GL_DYNAMIC_DRAW,
            )
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        }

        var idx = 0
        fun pushVert(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, a: Float) {
            staging[idx++] = x
            staging[idx++] = y
            staging[idx++] = z
            staging[idx++] = r
            staging[idx++] = g
            staging[idx++] = b
            staging[idx++] = a
        }

        val fillAlpha = 0.22f + 0.18f * pulse01.coerceIn(0f, 1f)
        val fr = 0.937f
        val fg = 0.267f
        val fb = 0.267f
        val h = 0.514f

        // Triangles first
        for (c in cells) {
            val x0 = c.x - h; val x1 = c.x + h
            val y0 = c.y - h; val y1 = c.y + h
            val z0 = c.z - h; val z1 = c.z + h
            fun quad(
                ax: Float, ay: Float, az: Float,
                bx: Float, by: Float, bz: Float,
                cx: Float, cy: Float, cz: Float,
                dx: Float, dy: Float, dz: Float,
            ) {
                pushVert(ax, ay, az, fr, fg, fb, fillAlpha)
                pushVert(bx, by, bz, fr, fg, fb, fillAlpha)
                pushVert(cx, cy, cz, fr, fg, fb, fillAlpha)
                pushVert(ax, ay, az, fr, fg, fb, fillAlpha)
                pushVert(cx, cy, cz, fr, fg, fb, fillAlpha)
                pushVert(dx, dy, dz, fr, fg, fb, fillAlpha)
            }
            quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1) // +Z
            quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0) // -Z
            quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1) // +X
            quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0) // -X
            quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0) // +Y
            quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1) // -Y
        }

        val er = 0.863f
        val eg = 0.149f
        val eb = 0.149f
        val ea = 0.72f + 0.24f * pulse01.coerceIn(0f, 1f)
        val eh = 0.518f

        // Edges next
        for (c in cells) {
            val x0 = c.x - eh; val x1 = c.x + eh
            val y0 = c.y - eh; val y1 = c.y + eh
            val z0 = c.z - eh; val z1 = c.z + eh
            fun seg(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) {
                pushVert(ax, ay, az, er, eg, eb, ea)
                pushVert(bx, by, bz, er, eg, eb, ea)
            }
            seg(x0, y0, z0, x1, y0, z0); seg(x1, y0, z0, x1, y0, z1)
            seg(x1, y0, z1, x0, y0, z1); seg(x0, y0, z1, x0, y0, z0)
            seg(x0, y1, z0, x1, y1, z0); seg(x1, y1, z0, x1, y1, z1)
            seg(x1, y1, z1, x0, y1, z1); seg(x0, y1, z1, x0, y1, z0)
            seg(x0, y0, z0, x0, y1, z0); seg(x1, y0, z0, x1, y1, z0)
            seg(x1, y0, z1, x1, y1, z1); seg(x0, y0, z1, x0, y1, z1)
        }

        fillVertexCount = cells.size * fillVertsPerCell
        lineVertexCount = cells.size * lineVertsPerCell

        stagingBuf.clear()
        stagingBuf.put(staging, 0, idx)
        stagingBuf.flip()

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, idx * Float.SIZE_BYTES, stagingBuf)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun draw() {
        if (fillVertexCount == 0 && lineVertexCount == 0) return
        GLES30.glBindVertexArray(vaoId)
        if (fillVertexCount > 0) {
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, fillVertexCount)
        }
        if (lineVertexCount > 0) {
            GLES30.glDrawArrays(GLES30.GL_LINES, fillVertexCount, lineVertexCount)
        }
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
    }

    private fun allocateDirect(count: Int): FloatBuffer =
        ByteBuffer.allocateDirect(count * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
}
