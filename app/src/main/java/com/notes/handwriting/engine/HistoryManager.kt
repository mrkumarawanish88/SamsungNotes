package com.notes.handwriting.engine

import com.notes.handwriting.model.Stroke

sealed class HistoryOperation {
    data class AddStroke(val stroke: Stroke) : HistoryOperation()
    data class EraseStrokes(val removed: List<Stroke>) : HistoryOperation()
    data class PartialErase(
        val removed: List<Stroke>,
        val added: List<Stroke>
    ) : HistoryOperation()
    data class EraseAll(
        val removed: List<Stroke>,
        val previousContentHeightPx: Float,
        val previousScrollOffsetY: Float
    ) : HistoryOperation()
}

class HistoryManager(
    private val maxOperations: Int = 150
) {
    private val undoStack = ArrayDeque<HistoryOperation>()
    private val redoStack = ArrayDeque<HistoryOperation>()

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    val undoCount: Int
        get() = undoStack.size

    val redoCount: Int
        get() = redoStack.size

    fun push(operation: HistoryOperation) {
        undoStack.addLast(operation)
        while (undoStack.size > maxOperations) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun popUndo(): HistoryOperation? {
        if (undoStack.isEmpty()) return null
        val op = undoStack.removeLast()
        redoStack.addLast(op)
        return op
    }

    fun popRedo(): HistoryOperation? {
        if (redoStack.isEmpty()) return null
        val op = redoStack.removeLast()
        undoStack.addLast(op)
        return op
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
