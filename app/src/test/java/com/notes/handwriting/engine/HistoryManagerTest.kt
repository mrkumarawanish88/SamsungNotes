package com.notes.handwriting.engine

import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryManagerTest {

    private fun stroke(id: String) = Stroke.fromPoints(
        id = id,
        points = listOf(StrokePoint(0f, 0f, 0.5f), StrokePoint(10f, 10f, 0.5f)),
        colorArgb = 0xFF000000.toInt(),
        baseWidthPx = 4f
    )

    @Test
    fun `undo and redo cycle works and clears redo on new push`() {
        val history = HistoryManager(maxOperations = 150)
        history.push(HistoryOperation.AddStroke(stroke("1")))
        history.push(HistoryOperation.AddStroke(stroke("2")))

        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        val undone = history.popUndo() as HistoryOperation.AddStroke
        assertEquals("2", undone.stroke.id)
        assertTrue(history.canRedo)

        // New push should clear redo stack
        history.push(HistoryOperation.AddStroke(stroke("3")))
        assertFalse(history.canRedo)
    }

    @Test
    fun `history caps at maxOperations above 100`() {
        val history = HistoryManager(maxOperations = 120)
        for (i in 1..150) {
            history.push(HistoryOperation.AddStroke(stroke("s_$i")))
        }
        assertEquals(120, history.undoCount)
    }
}
