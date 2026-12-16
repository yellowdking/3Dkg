package com.yellowdking.threedkg.core.picking

import com.yellowdking.threedkg.core.math.Mat4f
import com.yellowdking.threedkg.core.math.SignedAxis
import com.yellowdking.threedkg.core.math.Vec3f
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI

class VoxelRaycasterTest {
    @Test
    fun hitsAllSixFacesWithExactNormalsAndSpawnNeighbors() {
        val target = Vec3i(1, 2, -1)
        for (axis in SignedAxis.entries) {
            val dir = -axis.toVec3f()
            val origin = target.toVec3f() + axis.toVec3f() * 5f
            val hit = VoxelRaycaster.intersectVoxel(Ray3f(origin, dir), target, pieceId = "A")
            assertNotNull("Expected hit on face $axis", hit)
            assertEquals(axis, hit!!.faceNormal)
            assertEquals(target + axis.unit, hit.spawnNeighborPos)
            assertEquals(4.5f, hit.distance, 1e-4f)
        }
    }

    @Test
    fun occlusionNearestHitAndLayerSlicerFilter() {
        val cubeVoxels = buildList {
            for (x in 0..2) {
                for (y in 0..2) {
                    for (z in 0..2) {
                        add(Vec3i(x, y, z))
                    }
                }
            }
        }

        // Ray straight down from above (1, 10, 1) hits top layer y=2 first
        val topRay = Ray3f(Vec3f(1f, 10f, 1f), Vec3f(0f, -1f, 0f))
        val topHit = VoxelRaycaster.raycastVoxels(topRay, cubeVoxels)
        assertNotNull(topHit)
        assertEquals(Vec3i(1, 2, 1), topHit!!.voxelPos)
        assertEquals(SignedAxis.POS_Y, topHit.faceNormal)

        // When Layer Slicer hides y > 1, the same ray picks the inner block (1, 1, 1)
        val slicedHit = VoxelRaycaster.raycastVoxels(topRay, cubeVoxels) { pos -> pos.y <= 1 }
        assertNotNull(slicedHit)
        assertEquals(Vec3i(1, 1, 1), slicedHit!!.voxelPos)
        assertEquals(SignedAxis.POS_Y, slicedHit.faceNormal)
    }

    @Test
    fun orthoAndPerspectiveScreenUnprojectionPickExpectedVoxelFace() {
        val targetVoxel = Vec3i(2, 1, 0)
        val piece = AssemblyPiece(
            id = "A",
            displayName = "A",
            optionColorId = 0,
            voxels = listOf(
                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                LocalVoxel(Vec3i(2, 1, 0), BlockTone.DARK, "A"),
            ),
        )

        val view = Mat4f.lookAt(
            eye = Vec3f(6f, 5f, 8f),
            target = Vec3f(1f, 1f, 0f),
            up = Vec3f(0f, 1f, 0f),
        )
        val width = 1080f
        val height = 1920f
        val aspect = width / height
        val faceCenterWorld = Vec3f(targetVoxel.x.toFloat(), targetVoxel.y.toFloat(), targetVoxel.z + 0.5f)

        val orthoProj = Mat4f.ortho(-4f * aspect, 4f * aspect, -4f, 4f, 0.1f, 100f)
        val perspProj = Mat4f.perspective((45.0 * PI / 180.0).toFloat(), aspect, 0.1f, 100f)

        for (proj in listOf(orthoProj, perspProj)) {
            val ndc = (proj * view).transformPoint(faceCenterWorld)
            val screenX = (ndc.x + 1f) * 0.5f * width
            val screenY = (1f - ndc.y) * 0.5f * height

            val ray = VoxelRaycaster.unprojectScreenRay(screenX, screenY, width, height, view, proj)
            assertNotNull(ray)
            val hit = VoxelRaycaster.raycastPieces(ray!!, listOf(piece))
            assertNotNull(hit)
            assertEquals("A", hit!!.pieceId)
            assertEquals(targetVoxel, hit.voxelPos)
            assertEquals(SignedAxis.POS_Z, hit.faceNormal)
        }
    }

    @Test
    fun floorGridPickingChecksGridBounds() {
        val hitInside = VoxelRaycaster.raycastFloorGrid(
            ray = Ray3f(Vec3f(2.2f, 5f, 1.8f), Vec3f(0f, -1f, 0f)),
            gridSize = 4,
        )
        assertNotNull(hitInside)
        assertEquals(Vec3i(2, 0, 2), hitInside!!.gridPos)
        assertEquals(SignedAxis.POS_Y, hitInside.faceNormal)

        val hitOutside = VoxelRaycaster.raycastFloorGrid(
            ray = Ray3f(Vec3f(4.1f, 5f, 1.0f), Vec3f(0f, -1f, 0f)),
            gridSize = 4,
        )
        assertNull(hitOutside)

        val upwardRay = VoxelRaycaster.raycastFloorGrid(
            ray = Ray3f(Vec3f(1f, 1f, 1f), Vec3f(0f, 1f, 0f)),
            gridSize = 4,
        )
        assertNull(upwardRay)
    }
}
