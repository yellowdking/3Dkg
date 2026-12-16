package com.yellowdking.threedkg.render

import android.opengl.GLES30
import com.yellowdking.threedkg.core.math.Vec3i
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Light-gray base floor coordinate grid and `N x N x N` reference cage lines.
 */
internal class ReferenceGridMesh {
    private val vaoId: Int
    private val vboId: Int
    private var vertexCount = 0
    private var builtGridSize = -1
    private var builtShowCage = true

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

    fun ensureGridSize(gridSize: Int, showCage: Boolean = true) {
        if (gridSize == builtGridSize && showCage == builtShowCage) return
        builtGridSize = gridSize
        builtShowCage = showCage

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
        if (showCage) {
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
        }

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

/**
 * Dynamic line overlay for the active Layer Slicer cut frame and faint translucent wireframes
 * of sliced-away upper blocks (rendered into `ColorTexture` only).
 */
internal class SliceOverlayMesh {
    private val vaoId: Int
    private val vboId: Int

    private var capacityFloats = 4096
    private var staging = FloatArray(capacityFloats)
    private var stagingBuf: FloatBuffer = allocateDirect(capacityFloats)
    private var vertexCount = 0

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

    fun update(
        gridSize: Int,
        sliceMaxLayer: Int?,
        slicedVoxelPositions: List<Vec3i>,
    ) {
        if (sliceMaxLayer == null) {
            vertexCount = 0
            return
        }

        // 4 edges for slice plane frame + 12 edges per sliced wireframe voxel
        val totalSegments = 4 + slicedVoxelPositions.size * 12
        val neededFloats = totalSegments * 2 * 7
        if (neededFloats > capacityFloats) {
            while (capacityFloats < neededFloats) capacityFloats *= 2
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
        fun pushSeg(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            r: Float, g: Float, b: Float, a: Float,
        ) {
            staging[idx++] = x0; staging[idx++] = y0; staging[idx++] = z0
            staging[idx++] = r; staging[idx++] = g; staging[idx++] = b; staging[idx++] = a
            staging[idx++] = x1; staging[idx++] = y1; staging[idx++] = z1
            staging[idx++] = r; staging[idx++] = g; staging[idx++] = b; staging[idx++] = a
        }

        // Slice cut-plane ring at y = sliceMaxLayer - 0.5f
        val minC = -0.5f
        val maxC = gridSize - 0.5f
        val cutY = sliceMaxLayer.toFloat() - 0.5f
        pushSeg(minC, cutY, minC, maxC, cutY, minC, 0.145f, 0.388f, 0.922f, 0.50f)
        pushSeg(maxC, cutY, minC, maxC, cutY, maxC, 0.145f, 0.388f, 0.922f, 0.50f)
        pushSeg(maxC, cutY, maxC, minC, cutY, maxC, 0.145f, 0.388f, 0.922f, 0.50f)
        pushSeg(minC, cutY, maxC, minC, cutY, minC, 0.145f, 0.388f, 0.922f, 0.50f)

        // Faint wireframes for upper sliced-away cubes
        val wr = 0.392f
        val wg = 0.455f
        val wb = 0.545f
        val wa = 0.20f
        for (p in slicedVoxelPositions) {
            val x0 = p.x - 0.495f
            val x1 = p.x + 0.495f
            val y0 = p.y - 0.495f
            val y1 = p.y + 0.495f
            val z0 = p.z - 0.495f
            val z1 = p.z + 0.495f

            pushSeg(x0, y0, z0, x1, y0, z0, wr, wg, wb, wa)
            pushSeg(x1, y0, z0, x1, y0, z1, wr, wg, wb, wa)
            pushSeg(x1, y0, z1, x0, y0, z1, wr, wg, wb, wa)
            pushSeg(x0, y0, z1, x0, y0, z0, wr, wg, wb, wa)

            pushSeg(x0, y1, z0, x1, y1, z0, wr, wg, wb, wa)
            pushSeg(x1, y1, z0, x1, y1, z1, wr, wg, wb, wa)
            pushSeg(x1, y1, z1, x0, y1, z1, wr, wg, wb, wa)
            pushSeg(x0, y1, z1, x0, y1, z0, wr, wg, wb, wa)

            pushSeg(x0, y0, z0, x0, y1, z0, wr, wg, wb, wa)
            pushSeg(x1, y0, z0, x1, y1, z0, wr, wg, wb, wa)
            pushSeg(x1, y0, z1, x1, y1, z1, wr, wg, wb, wa)
            pushSeg(x0, y0, z1, x0, y1, z1, wr, wg, wb, wa)
        }

        vertexCount = totalSegments * 2
        stagingBuf.clear()
        stagingBuf.put(staging, 0, idx)
        stagingBuf.flip()

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, idx * Float.SIZE_BYTES, stagingBuf)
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

    private fun allocateDirect(count: Int): FloatBuffer =
        ByteBuffer.allocateDirect(count * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
}
