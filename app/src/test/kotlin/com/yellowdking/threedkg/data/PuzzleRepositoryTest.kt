package com.yellowdking.threedkg.data

import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.LocalVoxel
import com.yellowdking.threedkg.core.storage.PuzzleSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.nio.file.Files

class PuzzleRepositoryTest {
    @Test
    fun workspaceAutoSaveAndLibraryCrudSurviveRepositoryReinstantiation() {
        val tempDir = Files.createTempDirectory("3dkg_repo_test").toFile()
        try {
            val repo1 = PuzzleRepository(tempDir)
            val base = PuzzleSnapshot.createEmpty(id = "p_100", name = "测试题1", gridSize = 5)
            val edited = base.copy(
                slots = base.slots.map { slot ->
                    if (slot.id == "A") {
                        slot.copy(
                            voxels = listOf(
                                LocalVoxel(Vec3i(0, 0, 0), BlockTone.WHITE, "A"),
                                LocalVoxel(Vec3i(2, 1, 2), BlockTone.DARK, "A"),
                            ),
                        )
                    } else {
                        slot
                    }
                },
            )

            repo1.saveCurrentWorkspace(edited)
            repo1.saveToLibrary(edited, "国考立体拼合-1")

            // Simulate App restart with a fresh repository instance
            val repo2 = PuzzleRepository(tempDir)
            val restored = repo2.loadCurrentWorkspace()
            assertNotNull(restored)
            assertEquals(5, restored!!.gridSize)
            assertEquals(2, restored.totalVoxelCount())

            val renamed = repo2.renameInLibrary("p_100", "国考立体拼合-已改名")
            assertEquals(1, renamed.size)
            assertEquals("国考立体拼合-已改名", renamed.first().name)

            val afterDelete = repo2.deleteFromLibrary("p_100")
            assertEquals(0, afterDelete.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
