package com.yellowdking.threedkg.data

import com.yellowdking.threedkg.core.storage.PuzzleJsonCodec
import com.yellowdking.threedkg.core.storage.PuzzleSnapshot
import java.io.File
import java.util.UUID

/**
 * Local JSON persistence repository for automatic workspace snapshots and named puzzle library.
 */
class PuzzleRepository(
    private val rootDir: File,
) {
    private val workspaceFile = File(rootDir, "current_workspace.json")
    private val libraryFile = File(rootDir, "saved_puzzles.json")

    fun loadCurrentWorkspace(): PuzzleSnapshot? {
        if (!workspaceFile.isFile) return null
        val raw = workspaceFile.readText(Charsets.UTF_8)
        if (raw.isBlank()) return null
        return runCatching { PuzzleJsonCodec.decodeSnapshot(raw) }.getOrNull()
    }

    fun saveCurrentWorkspace(snapshot: PuzzleSnapshot) {
        writeAtomic(workspaceFile, PuzzleJsonCodec.encodeSnapshot(snapshot))
    }

    fun listSavedPuzzles(): List<PuzzleSnapshot> {
        if (!libraryFile.isFile) return emptyList()
        val raw = libraryFile.readText(Charsets.UTF_8)
        if (raw.isBlank()) return emptyList()
        return runCatching { PuzzleJsonCodec.decodeLibrary(raw) }.getOrDefault(emptyList())
    }

    fun saveToLibrary(snapshot: PuzzleSnapshot, customName: String? = null): List<PuzzleSnapshot> {
        val cleanName = customName?.trim().takeUnless { it.isNullOrEmpty() } ?: snapshot.name
        val now = System.currentTimeMillis()
        val existing = listSavedPuzzles()
        val savedId = snapshot.id.ifBlank { "puzzle_${UUID.randomUUID()}" }
        val entry = snapshot.copy(
            id = savedId,
            name = cleanName,
            updatedAtEpochMs = now,
        )
        val next = listOf(entry) + existing.filterNot { it.id == savedId }
        writeAtomic(libraryFile, PuzzleJsonCodec.encodeLibrary(next))
        return next
    }

    fun renameInLibrary(id: String, newName: String): List<PuzzleSnapshot> {
        val clean = newName.trim()
        if (clean.isEmpty()) return listSavedPuzzles()
        val now = System.currentTimeMillis()
        val next = listSavedPuzzles().map { item ->
            if (item.id == id) item.copy(name = clean, updatedAtEpochMs = now) else item
        }
        writeAtomic(libraryFile, PuzzleJsonCodec.encodeLibrary(next))
        return next
    }

    fun deleteFromLibrary(id: String): List<PuzzleSnapshot> {
        val next = listSavedPuzzles().filterNot { it.id == id }
        writeAtomic(libraryFile, PuzzleJsonCodec.encodeLibrary(next))
        return next
    }

    private fun writeAtomic(target: File, content: String) {
        if (!rootDir.exists()) {
            rootDir.mkdirs()
        }
        val tmp = File(rootDir, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
