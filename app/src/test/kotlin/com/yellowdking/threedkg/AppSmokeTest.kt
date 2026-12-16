package com.yellowdking.threedkg

import com.yellowdking.threedkg.core.math.DiscreteRotation
import org.junit.Assert.assertEquals
import org.junit.Test

class AppSmokeTest {
    @Test
    fun coreEngineIsLinked() {
        assertEquals(24, DiscreteRotation.ALL_24.size)
    }
}
