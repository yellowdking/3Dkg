package com.yellowdking.threedkg.core.model

/**
 * High-contrast accent palette used for option edge lines and silhouette outlines.
 */
data class OptionColorSpec(
    val colorId: Int,
    val label: String,
    val argb: Long,
)

object OptionPalette {
    val DEFAULT_SPECS: List<OptionColorSpec> = listOf(
        OptionColorSpec(colorId = 0, label = "A", argb = 0xFF2563EBL),
        OptionColorSpec(colorId = 1, label = "B", argb = 0xFFEA580CL),
        OptionColorSpec(colorId = 2, label = "C", argb = 0xFF059669L),
        OptionColorSpec(colorId = 3, label = "D", argb = 0xFF7C3AEDL),
        OptionColorSpec(colorId = 4, label = "E", argb = 0xFFDB2777L),
        OptionColorSpec(colorId = 5, label = "F", argb = 0xFF0891B2L),
    )

    fun specFor(colorId: Int): OptionColorSpec {
        val idx = Math.floorMod(colorId, DEFAULT_SPECS.size)
        return DEFAULT_SPECS[idx]
    }

    fun colorIdForOptionId(originOptionId: String, fallbackColorId: Int = 0): Int {
        val normalized = originOptionId.trim().uppercase()
        val match = DEFAULT_SPECS.firstOrNull { it.label == normalized }
        return match?.colorId ?: fallbackColorId
    }

    fun rgbFloatsForColorId(colorId: Int): FloatArray {
        val argb = specFor(colorId).argb
        val r = ((argb ushr 16) and 0xFFL) / 255f
        val g = ((argb ushr 8) and 0xFFL) / 255f
        val b = (argb and 0xFFL) / 255f
        return floatArrayOf(r, g, b)
    }

    fun rgbFloatsForOptionId(originOptionId: String, fallbackColorId: Int = 0): FloatArray {
        return rgbFloatsForColorId(colorIdForOptionId(originOptionId, fallbackColorId))
    }
}
