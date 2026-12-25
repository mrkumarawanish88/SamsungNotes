package com.notes.handwriting.engine

import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartialEraserEngineTest {

    @Test
    fun `erasing middle of stroke splits into two strokes preserving metadata`() {
        val points = (0..20).map { i ->
            StrokePoint(x = i * 10f, y = 100f, pressure = 0.6f)
        }
        val stroke = Stroke.fromPoints(
            id = "orig",
            points = points,
            colorArgb = 0xFF1A73E8.toInt(),
            baseWidthPx = 6f,
            createdAt = 100L
        )

        val result = PartialEraserEngine.erase(listOf(stroke), cx = 100f, cy = 100f, radius = 15f)
        assertNotNull(result)
        assertEquals(listOf("orig"), result!!.removedStrokes.map { it.id })
        assertEquals(2, result.addedStrokes.size)

        val left = result.addedStrokes[0]
        val right = result.addedStrokes[1]
        assertEquals(0xFF1A73E8.toInt(), left.colorArgb)
        assertEquals(6f, left.baseWidthPx)
        assertTrue(left.points.last().x < 85f)
        assertTrue(right.points.first().x > 115f)
    }

    @Test
    fun `erasing outside stroke returns null`() {
        val stroke = Stroke.fromPoints(
            id = "orig",
            points = listOf(StrokePoint(0f, 0f, 0.5f), StrokePoint(50f, 0f, 0.5f)),
            colorArgb = 0xFF000000.toInt(),
            baseWidthPx = 4f
        )
        val result = PartialEraserEngine.erase(listOf(stroke), cx = 25f, cy = 100f, radius = 10f)
        assertNull(result)
    }
}
