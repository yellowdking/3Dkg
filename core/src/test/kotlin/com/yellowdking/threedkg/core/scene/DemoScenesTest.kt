package com.yellowdking.threedkg.core.scene

import com.yellowdking.threedkg.core.model.BlockTone
import com.yellowdking.threedkg.core.model.OptionPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoScenesTest {
    @Test
    fun phase2ShowcaseSceneHasNoOverlapsAndContainsCompositeWithDualOrigins() {
        val pieces = DemoScenes.createPhase2ShowcaseScene()
        assertEquals(3, pieces.size)

        val overlap = OverlapDetector.analyze(pieces)
        assertFalse("Showcase scene must start disjoint", overlap.hasOverlap)

        val allWorld = pieces.flatMap { it.worldVoxels() }
        assertTrue(allWorld.any { it.tone == BlockTone.WHITE })
        assertTrue(allWorld.any { it.tone == BlockTone.DARK })
        assertTrue(
            "All showcase voxels should sit inside 5x5x5 reference cage",
            allWorld.all {
                it.worldPos.x in 0 until DemoScenes.DEFAULT_GRID_SIZE &&
                    it.worldPos.y in 0 until DemoScenes.DEFAULT_GRID_SIZE &&
                    it.worldPos.z in 0 until DemoScenes.DEFAULT_GRID_SIZE
            },
        )

        val composite = pieces.first { it.isComposite }
        assertEquals("A+B", composite.displayName)
        assertEquals(setOf("A", "B"), composite.voxels.map { it.originOptionId }.toSet())

        val rgbA = OptionPalette.rgbFloatsForOptionId("A")
        val rgbB = OptionPalette.rgbFloatsForOptionId("B")
        assertTrue(rgbA.size == 3 && rgbB.size == 3)
        assertTrue(rgbA[2] > rgbA[0]) // Blue dominant for A
        assertTrue(rgbB[0] > rgbB[2]) // Orange dominant for B
    }
}
