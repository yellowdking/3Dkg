package com.yellowdking.threedkg.core.storage

import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import org.junit.Assert.assertEquals
import org.junit.Test

class PuzzleJsonCodecTest {
    @Test
    fun snapshotAndLibraryRoundTripPreserveMultiSlotVoxelsAndGridSize() {
        val base = PuzzleSnapshot.createEmpty(id = "p_1", name = "2025国考真题", gridSize = 5, nowMs = 12345L)
        val populatedSlots = base.slots.map { slot ->
            when (slot.id) {
                "A" -> slot.copy(
                    voxels = listOf(
                        LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                        LocalVoxel(Vec3i(4, 4, 4), BlockTone.DARK, "A"),
                    ),
                )

                "TARGET" -> slot.copy(
                    voxels = listOf(
                        LocalVoxel(Vec3i(2, 1, 2), BlockTone.DARK, "TARGET"),
                    ),
                )

                else -> slot
            }
        }
        val snapshot = base.copy(slots = populatedSlots)

        val decoded = PuzzleJsonCodec.decodeSnapshot(PuzzleJsonCodec.encodeSnapshot(snapshot))
        assertEquals(snapshot, decoded)
        assertEquals(3, decoded.totalVoxelCount())

        val library = listOf(snapshot, PuzzleSnapshot.createEmpty(id = "p_2", name = "备用", gridSize = 4))
        val decodedLib = PuzzleJsonCodec.decodeLibrary(PuzzleJsonCodec.encodeLibrary(library))
        assertEquals(library, decodedLib)
    }
}
