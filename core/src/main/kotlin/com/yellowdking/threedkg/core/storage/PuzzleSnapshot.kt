package com.yellowdking.threedkg.core.storage

import com.yellowdking.threedkg.core.math.DiscreteRotation
import com.yellowdking.threedkg.core.math.Vec3i
import com.yellowdking.threedkg.core.model.AssemblyPiece
import com.yellowdking.threedkg.core.model.LocalVoxel
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Single option/target slot stored in a puzzle snapshot.
 */
@Serializable
data class PuzzleSlot(
    val id: String,
    val displayName: String,
    val optionColorId: Int,
    val voxels: List<LocalVoxel> = emptyList(),
) {
    fun toAssemblyPiece(): AssemblyPiece = AssemblyPiece(
        id = id,
        displayName = displayName,
        optionColorId = optionColorId,
        voxels = voxels,
        worldOffset = Vec3i.ZERO,
        rotation = DiscreteRotation.IDENTITY,
    )
}

/**
 * Serializable JSON snapshot of an entire puzzle workspace (all slots + Sandbox assembly state).
 */
@Serializable
data class PuzzleSnapshot(
    val id: String,
    val name: String,
    val gridSize: Int = 3,
    val slots: List<PuzzleSlot> = defaultSlots(),
    val sandboxPieces: List<AssemblyPiece> = emptyList(),
    val updatedAtEpochMs: Long = 0L,
) {
    fun totalVoxelCount(): Int = slots.sumOf { it.voxels.size }

    companion object {
        fun defaultSlots(): List<PuzzleSlot> = listOf(
            PuzzleSlot(id = "A", displayName = "A", optionColorId = 0),
            PuzzleSlot(id = "B", displayName = "B", optionColorId = 1),
            PuzzleSlot(id = "C", displayName = "C", optionColorId = 2),
            PuzzleSlot(id = "D", displayName = "D", optionColorId = 3),
            PuzzleSlot(id = "TARGET", displayName = "目标", optionColorId = 4),
        )

        fun createEmpty(
            id: String,
            name: String = "未命名",
            gridSize: Int = 3,
            nowMs: Long = 0L,
        ): PuzzleSnapshot = PuzzleSnapshot(
            id = id,
            name = name,
            gridSize = gridSize,
            slots = defaultSlots(),
            sandboxPieces = emptyList(),
            updatedAtEpochMs = nowMs,
        )
    }
}

/**
 * Pure Kotlin `kotlinx.serialization` JSON codec for workspace and library snapshots.
 */
object PuzzleJsonCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeSnapshot(snapshot: PuzzleSnapshot): String = json.encodeToString(snapshot)

    fun decodeSnapshot(raw: String): PuzzleSnapshot = json.decodeFromString(raw)

    fun encodeLibrary(puzzles: List<PuzzleSnapshot>): String = json.encodeToString(puzzles)

    fun decodeLibrary(raw: String): List<PuzzleSnapshot> = json.decodeFromString(raw)
}
