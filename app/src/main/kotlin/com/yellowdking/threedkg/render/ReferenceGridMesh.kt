package com.yellowdking.threedkg.render

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Light-gray base floor coordinate grid and `N x N x N` reference cage lines.
 */
internal class ReferenceGridMesh {
    private val vaoId: Int
    private val vboId: Int
    private var vertexCount = 0
    private var builtGridSize = -1

    init {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        val stride = 7 * Float.SIZE_BYTES
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, 3 * Float.SIZE_BYTES)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun ensureGridSize(gridSize: Int) {
        if (gridSize == builtGridSize) return
        builtGridSize = gridSize

        val minC = -0.5f
        val maxC = gridSize - 0.5f
        val floorY = -0.502f
        val data = ArrayList<Float>()

        fun addLine(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            r: Float, g: Float, b: Float, a: Float,
        ) {
            data.add(x0); data.add(y0); data.add(z0)
            data.add(r); data.add(g); data.add(b); data.add(a)
            data.add(x1); data.add(y1); data.add(z1)
            data.add(r); data.add(g); data.add(b); data.add(a)
        }

        // Floor coordinate grid
        for (i in 0..gridSize) {
            val p = i - 0.5f
            val isBorder = i == 0 || i == gridSize
            val r = if (isBorder) 0.72f else 0.80f
            val g = if (isBorder) 0.76f else 0.84f
            val b = if (isBorder) 0.82f else 0.89f
            val a = if (isBorder) 0.90f else 0.72f
            addLine(p, floorY, minC, p, floorY, maxC, r, g, b, a)
            addLine(minC, floorY, p, maxC, floorY, p, r, g, b, a)
        }

        // Reference cage vertical & top edges
        val cr = 0.78f
        val cg = 0.82f
        val cb = 0.87f
        val ca = 0.55f
        addLine(minC, floorY, minC, minC, maxC, minC, cr, cg, cb, ca)
        addLine(maxC, floorY, minC, maxC, maxC, minC, cr, cg, cb, ca)
        addLine(maxC, floorY, maxC, maxC, maxC, maxC, cr, cg, cb, ca)
        addLine(minC, floorY, maxC, minC, maxC, maxC, cr, cg, cb, ca)

        addLine(minC, maxC, minC, maxC, maxC, minC, cr, cg, cb, ca)
        addLine(maxC, maxC, minC, maxC, maxC, maxC, cr, cg, cb, ca)
        addLine(maxC, maxC, maxC, minC, maxC, maxC, cr, cg, cb, ca)
        addLine(minC, maxC, maxC, minC, maxC, minC, cr, cg, cb, ca)

        vertexCount = data.size / 7
        val buf = ByteBuffer.allocateDirect(data.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        for (f in data) buf.put(f)
        buf.flip()

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            data.size * Float.SIZE_BYTES,
            buf,
            GLES30.GL_STATIC_DRAW,
        )
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun draw() {
        if (vertexCount <= 0) return
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, vertexCount)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
    }
}
