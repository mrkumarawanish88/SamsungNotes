package com.notes.handwriting.engine

import com.notes.handwriting.model.Stroke
import com.notes.handwriting.model.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialStrokeIndexTest {

    private fun makeStroke(id: String, yStart: Float, yEnd: Float, createdAt: Long = 1L): Stroke {
        return Stroke.fromPoints(
            id = id,
            points = listOf(
                StrokePoint(100f, yStart, 0.5f),
                StrokePoint(200f, yEnd, 0.7f)
            ),
            colorArgb = 0xFF000000.toInt(),
            baseWidthPx = 4f,
            createdAt = createdAt
        )
    }

    @Test
    fun `queryRange returns only strokes overlapping viewport`() {
        val index = SpatialStrokeIndex(bandHeightPx = 512f)
        index.add(makeStroke("s1", 100f, 200f, 1L))
        index.add(makeStroke("s2", 400f, 1200f, 2L)) // spans multiple bands
        index.add(makeStroke("s3", 3000f, 3200f, 3L))

        val visible = index.queryRange(900f, 1500f)
        assertEquals(listOf("s2"), visible.map { it.id })
    }

    @Test
    fun `hitTest finds stroke near segment and ignores distant strokes`() {
        val index = SpatialStrokeIndex(bandHeightPx = 512f)
        index.add(makeStroke("s1", 100f, 100f, 1L))
        index.add(makeStroke("s2", 500f, 500f, 2L))

        val hits = index.hitTest(150f, 108f, radius = 15f)
        assertEquals(listOf("s1"), hits.map { it.id })
    }

    @Test
    fun `remove deletes stroke from all bands`() {
        val index = SpatialStrokeIndex(bandHeightPx = 512f)
        index.add(makeStroke("s1", 100f, 1500f, 1L))
        assertEquals(1, index.size)

        index.remove("s1")
        assertEquals(0, index.size)
        assertTrue(index.queryRange(0f, 2000f).isEmpty())
    }

    @Test
    fun `large notebook query remains fast`() {
        val index = SpatialStrokeIndex(bandHeightPx = 512f)
        for (i in 0 until 5000) {
            val y = i * 40f
            index.add(makeStroke("s_$i", y, y + 20f, i.toLong()))
        }
        val visible = index.queryRange(100_000f, 102_000f)
        assertTrue(visible.size in 40..60)
    }
}
