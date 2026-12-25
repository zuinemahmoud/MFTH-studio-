package com.example.pulseforge.commands

import com.example.pulseforge.model.PulseForgeProject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single authoritative mutation hub with bounded Undo/Redo history.
 * Used by UI controls, Quick Actions, and future AI action execution.
 */
class CommandManager(
    initialProject: PulseForgeProject,
    private val maxHistory: Int = 64,
    private val onProjectChanged: (PulseForgeProject) -> Unit = {}
) {
    private val undoStack = ArrayDeque<PulseForgeProject>()
    private val redoStack = ArrayDeque<PulseForgeProject>()

    private val _project = MutableStateFlow(initialProject)
    val project: StateFlow<PulseForgeProject> = _project.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    @Synchronized
    fun execute(command: PulseCommand, recordUndo: Boolean = true): PulseForgeProject {
        val current = _project.value
        val next = command.apply(current)
        if (next == current) return current

        if (recordUndo) {
            undoStack.addLast(current)
            if (undoStack.size > maxHistory) {
                undoStack.removeFirst()
            }
            redoStack.clear()
        }

        val stamped = next.copy(updatedAtEpochMs = System.currentTimeMillis())
        _project.value = stamped
        syncHistoryFlags()
        onProjectChanged(stamped)
        return stamped
    }

    /**
     * Used during continuous slider drags so intermediate frames update audio immediately
     * without flooding Undo history. Call [commitSnapshot] when the drag begins or finishes.
     */
    @Synchronized
    fun pushUndoCheckpoint(snapshot: PulseForgeProject = _project.value) {
        if (undoStack.lastOrNull() != snapshot) {
            undoStack.addLast(snapshot)
            if (undoStack.size > maxHistory) {
                undoStack.removeFirst()
            }
            redoStack.clear()
            syncHistoryFlags()
        }
    }

    @Synchronized
    fun undo(): PulseForgeProject? {
        val previous = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(_project.value)
        _project.value = previous
        syncHistoryFlags()
        onProjectChanged(previous)
        return previous
    }

    @Synchronized
    fun redo(): PulseForgeProject? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(_project.value)
        _project.value = next
        syncHistoryFlags()
        onProjectChanged(next)
        return next
    }

    private fun syncHistoryFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }
}
